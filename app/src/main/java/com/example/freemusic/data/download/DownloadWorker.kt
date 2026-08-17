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
import com.example.freemusic.data.local.entity.DownloadEntity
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
        } catch (error: Exception) {
            // 协程被取消时不算失败，直接把取消异常抛回去，否则会被当成网络错误反复重试。
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "下载失败 trackId=$trackId", error)
            updateStatus(trackId, DownloadStatus.FAILED, 0)
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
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
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")

            val resumed = response.code == HTTP_PARTIAL_CONTENT
            val body = response.body ?: throw IOException("响应没有 body")
            val contentLength = body.contentLength().takeIf { it > 0 } ?: -1L
            val totalBytes = if (resumed && contentLength > 0) contentLength + alreadyDownloaded else contentLength

            if (!fileStore.hasEnoughSpace(totalBytes)) {
                updateStatus(trackId, DownloadStatus.FAILED, 0)
                return Result.failure(workDataOf(KEY_ERROR to ERROR_NO_SPACE))
            }

            if (!resumed && alreadyDownloaded > 0L) partial.delete()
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

            finalizeDownload(trackId, partial, response.header("Content-Type"), url)
        }
        return Result.success()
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
        val existing = downloadDao.find(trackId)
        downloadDao.upsert(
            DownloadEntity(
                trackId = trackId,
                status = status,
                progressPercent = percent,
                localPath = localPath ?: existing?.localPath.takeIf { status != DownloadStatus.FAILED },
                bytesDownloaded = bytesDownloaded,
                totalBytes = totalBytes,
                updatedAt = System.currentTimeMillis(),
            ),
        )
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

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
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
        private const val NOTIFICATION_ID = 4411

        fun workName(trackId: String): String = "$WORK_NAME_PREFIX$trackId"
    }
}
