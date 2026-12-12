package com.example.freemusic.data.download

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.freemusic.MainActivity
import com.example.freemusic.R
import com.example.freemusic.data.local.dao.DownloadDao
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.DownloadStatus
import com.example.freemusic.notification.NotificationChannels
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

/**
 * 单曲离线下载。相比早期直接丢给 [java.util.concurrent.Executors] 的实现，
 * 这里获得了：进程重启后的自动重试、断点续传、可见的进度、以及可取消。
 */
@HiltWorker
class DownloadWorker
@AssistedInject
constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val client: OkHttpClient,
    private val downloadDao: DownloadDao,
    private val fileStore: DownloadFileStore,
    @IoDispatcher private val dispatcher: CoroutineDispatcher,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(dispatcher) {
        val trackId = inputData.getString(KEY_TRACK_ID) ?: return@withContext Result.failure()
        val url = inputData.getString(KEY_URL) ?: return@withContext Result.failure()
        val title = inputData.getString(KEY_TITLE).orEmpty()

        runCatching { setForeground(createForegroundInfo(title, 0)) }

        try {
            download(trackId, url, title)
        } catch (error: IOException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "下载失败 trackId=$trackId", error)
            val retry = runAttemptCount + 1 < MAX_ATTEMPTS
            updateStatus(trackId, if (retry) DownloadStatus.QUEUED else DownloadStatus.FAILED, 0)
            if (retry) Result.retry() else Result.failure()
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "下载任务终止 trackId=$trackId", error)
            updateStatus(trackId, DownloadStatus.FAILED, 0)
            Result.failure()
        }
    }

    private suspend fun download(trackId: String, url: String, title: String): Result {
        val partial = fileStore.partialFile(trackId)
        val alreadyDownloaded = if (partial.exists()) partial.length() else 0L
        updateStatus(trackId, DownloadStatus.RUNNING, 0, bytesDownloaded = alreadyDownloaded)

        val request = Request.Builder()
            .url(url)
            .apply {
                // 续传：告诉服务端从已有字节之后继续。服务端不支持时会返回 200，走全量重下。
                if (alreadyDownloaded > 0L) header("Range", "bytes=$alreadyDownloaded-")
            }
            .build()

        client.newCall(request).execute().use { response ->
            val body = checkedBody(response, partial)
            val resumed = response.code == HTTP_PARTIAL_CONTENT
            val totalBytes = if (resumed) {
                resumedLength(response.header("Content-Range"), alreadyDownloaded, body.contentLength()) ?: run {
                    partial.delete()
                    throw IOException("下载区间不匹配")
                }
            } else {
                body.contentLength()
            }

            if (!resumed && alreadyDownloaded > 0L) partial.delete()
            val remaining = if (resumed) totalBytes - alreadyDownloaded else totalBytes
            if (!fileStore.hasEnoughSpace(remaining)) {
                updateStatus(trackId, DownloadStatus.FAILED, 0)
                return Result.failure(workDataOf(KEY_ERROR to ERROR_NO_SPACE))
            }

            partial.parentFile?.mkdirs()

            writeBody(
                input = body.byteStream(),
                target = partial,
                append = resumed,
                initialBytes = if (resumed) alreadyDownloaded else 0L,
                totalBytes = totalBytes,
                trackId = trackId,
                title = title,
            )

            currentCoroutineContext().ensureActive()
            if (partial.length() == 0L || (totalBytes >= 0L && partial.length() != totalBytes)) {
                throw IOException("下载文件长度与响应不符")
            }
            finalizeDownload(trackId, partial, response.header("Content-Type"), url)
        }
        return Result.success()
    }

    private fun checkedBody(response: Response, partial: File): ResponseBody {
        if (response.code == 416) partial.delete()
        if (response.code != 200 && response.code != HTTP_PARTIAL_CONTENT) throw IOException("HTTP ${response.code}")
        val body = response.body
        val type = body?.contentType()
        if (body == null || type?.type == "text" || type?.subtype == "json") throw IOException("响应不是音频")
        return body
    }

    private suspend fun writeBody(
        input: InputStream,
        target: File,
        append: Boolean,
        initialBytes: Long,
        totalBytes: Long,
        trackId: String,
        title: String,
    ) {
        input.use { source ->
            FileOutputStream(target, append).use { output ->
                copyStream(source, output, initialBytes, totalBytes, trackId, title)
            }
        }
    }

    private suspend fun copyStream(
        source: InputStream,
        output: FileOutputStream,
        initialBytes: Long,
        totalBytes: Long,
        trackId: String,
        title: String,
    ) {
        val buffer = ByteArray(BUFFER_SIZE)
        var written = initialBytes
        var lastPublishedPercent = -1

        while (true) {
            currentCoroutineContext().ensureActive()
            val read = source.read(buffer)
            if (read == -1) break
            output.write(buffer, 0, read)
            written += read

            val percent = if (totalBytes > 0) ((written * 100) / totalBytes).toInt() else 0
            // 每 2% 才回写一次，避免大文件下载把数据库和通知栏刷爆。
            if (percent != lastPublishedPercent && percent % PROGRESS_STEP == 0) {
                lastPublishedPercent = percent
                setProgress(workDataOf(KEY_PROGRESS to percent))
                updateStatus(trackId, DownloadStatus.RUNNING, percent, written, totalBytes)
                runCatching { setForeground(createForegroundInfo(title, percent)) }
            }
        }
        output.flush()
    }

    /** 只有完整写完才改名成正式文件，中断留下的 .part 不会被当成可播放内容。 */
    private suspend fun finalizeDownload(trackId: String, partial: File, contentType: String?, url: String) {
        val target = fileStore.finalFile(trackId, extensionForContentType(contentType, url))
        if (target.exists()) target.delete()
        if (!partial.renameTo(target)) throw IOException("无法重命名到 ${target.name}")

        updateStatus(
            trackId = trackId,
            status = DownloadStatus.COMPLETED,
            percent = 100,
            bytesDownloaded = target.length(),
            totalBytes = target.length(),
            localPath = target.absolutePath,
        )
    }

    private suspend fun updateStatus(
        trackId: String,
        status: DownloadStatus,
        percent: Int,
        bytesDownloaded: Long = 0L,
        totalBytes: Long = 0L,
        localPath: String? = null,
    ) {
        downloadDao.setProgress(trackId, status, percent, localPath, bytesDownloaded, totalBytes, System.currentTimeMillis())
    }

    private fun createForegroundInfo(title: String, percent: Int): ForegroundInfo {
        val cancelIntent =
            androidx.work.WorkManager
                .getInstance(context)
                .createCancelPendingIntent(id)

        val contentIntent =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE,
            )

        val notification =
            NotificationCompat
                .Builder(context, NotificationChannels.DOWNLOADS)
                .setContentTitle(context.getString(R.string.download_notification_title, title))
                .setSmallIcon(R.drawable.ic_music_note)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(contentIntent)
                .setProgress(100, percent, percent <= 0)
                .addAction(0, context.getString(R.string.download_cancel), cancelIntent)
                .build()

        val notificationId = id.hashCode() or 1
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    companion object {
        const val KEY_TRACK_ID = "trackId"
        const val KEY_URL = "url"
        const val KEY_TITLE = "title"
        const val KEY_PROGRESS = "progress"
        const val KEY_ERROR = "error"
        const val ERROR_NO_SPACE = "no_space"

        const val WORK_NAME_PREFIX = "download-"
        const val TAG = "freemusic-download"

        private const val BUFFER_SIZE = 16 * 1024
        private const val PROGRESS_STEP = 2
        private const val MAX_ATTEMPTS = 3
        private const val HTTP_PARTIAL_CONTENT = 206

        fun workName(trackId: String): String = "$WORK_NAME_PREFIX$trackId"
    }
}

internal fun resumedLength(header: String?, offset: Long, length: Long): Long? {
    val match = Regex("bytes ([0-9]+)-([0-9]+)/([0-9]+)").matchEntire(header.orEmpty()) ?: return null
    val start = match.groupValues[1].toLongOrNull()
    val end = match.groupValues[2].toLongOrNull() ?: return null
    val total = match.groupValues[3].toLongOrNull() ?: return null
    return total.takeIf {
        start == offset && offset < total && end == total - 1 && (length < 0 || length == total - offset)
    }
}
