package com.example.freemusic.data.repository

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.freemusic.data.download.DownloadFileStore
import com.example.freemusic.data.download.DownloadWorker
import com.example.freemusic.data.local.dao.DownloadDao
import com.example.freemusic.data.local.dao.TrackDao
import com.example.freemusic.data.local.entity.DownloadEntity
import com.example.freemusic.data.local.toDomain
import com.example.freemusic.data.local.toEntity
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.DownloadPolicy
import com.example.freemusic.domain.model.DownloadRequestResult
import com.example.freemusic.domain.model.DownloadState
import com.example.freemusic.domain.model.DownloadStatus
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.DownloadRepository
import com.example.freemusic.settings.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkManagerDownloadRepository
@Inject
constructor(
    private val workManager: WorkManager,
    private val downloadDao: DownloadDao,
    private val trackDao: TrackDao,
    private val fileStore: DownloadFileStore,
    private val settingsRepository: SettingsRepository,
    @IoDispatcher private val dispatcher: CoroutineDispatcher,
) : DownloadRepository {
    override fun observeAll(): Flow<Map<String, DownloadState>> = downloadDao
        .observeAll()
        .map { entities -> entities.associate { it.trackId to it.toDomain() } }
        .flowOn(dispatcher)

    override fun observe(trackId: String): Flow<DownloadState> = downloadDao
        .observe(trackId)
        .map { it?.toDomain() ?: DownloadState(trackId) }
        .flowOn(dispatcher)

    override fun observeDownloadedTracks(): Flow<List<Track>> =
        downloadDao.observeCompletedTracks().map { it.toDomain() }.flowOn(dispatcher)

    override suspend fun enqueue(track: Track): DownloadRequestResult = withContext(dispatcher) {
        val url = track.downloadUrl
        if (!DownloadPolicy.canDownload(track) || url.isNullOrBlank()) {
            return@withContext DownloadRequestResult.NotAllowed
        }
        if (playableLocalPath(track.id) != null) {
            return@withContext DownloadRequestResult.AlreadyDownloaded
        }
        if (!fileStore.hasEnoughSpace(MIN_FREE_BYTES)) {
            return@withContext DownloadRequestResult.InsufficientStorage
        }

        // 曲目快照必须先落库，下载记录才能满足外键约束。
        trackDao.upsert(track.toEntity())
        downloadDao.upsert(
            DownloadEntity(
                trackId = track.id,
                status = DownloadStatus.QUEUED,
                progressPercent = 0,
                localPath = null,
                bytesDownloaded = 0L,
                totalBytes = 0L,
                updatedAt = System.currentTimeMillis(),
            ),
        )

        val wifiOnly = settingsRepository.settings.first().downloadOnWifiOnly
        val request =
            OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(
                    workDataOf(
                        DownloadWorker.KEY_TRACK_ID to track.id,
                        DownloadWorker.KEY_URL to url,
                        DownloadWorker.KEY_TITLE to track.title,
                    ),
                ).setConstraints(
                    Constraints
                        .Builder()
                        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                        .setRequiresStorageNotLow(true)
                        .build(),
                ).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                .addTag(DownloadWorker.TAG)
                .build()

        workManager.enqueueUniqueWork(
            DownloadWorker.workName(track.id),
            ExistingWorkPolicy.KEEP,
            request,
        )
        DownloadRequestResult.Enqueued
    }

    override suspend fun cancel(trackId: String) = withContext(dispatcher) {
        workManager.cancelUniqueWork(DownloadWorker.workName(trackId))
        downloadDao.delete(trackId)
        fileStore.deleteAll(trackId)
    }

    override suspend fun delete(trackId: String) = withContext(dispatcher) {
        workManager.cancelUniqueWork(DownloadWorker.workName(trackId))
        fileStore.deleteAll(trackId)
        downloadDao.delete(trackId)
    }

    override suspend fun playableLocalPath(trackId: String): String? = withContext(dispatcher) {
        val record = downloadDao.find(trackId)
        val recorded = record?.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0 }
        if (recorded != null) return@withContext recorded.absolutePath

        // 数据库记录和磁盘状态不一致时以磁盘为准，并顺手修正记录。
        val onDisk = fileStore.findExisting(trackId)?.takeIf { it.length() > 0 }
        if (onDisk == null) {
            if (record != null && record.status == DownloadStatus.COMPLETED) {
                downloadDao.upsert(record.copy(status = DownloadStatus.FAILED, localPath = null, progressPercent = 0))
            }
            null
        } else {
            downloadDao.upsert(
                DownloadEntity(
                    trackId = trackId,
                    status = DownloadStatus.COMPLETED,
                    progressPercent = 100,
                    localPath = onDisk.absolutePath,
                    bytesDownloaded = onDisk.length(),
                    totalBytes = onDisk.length(),
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            onDisk.absolutePath
        }
    }

    suspend fun resetInterruptedDownloads() = withContext(dispatcher) {
        downloadDao.resetInterrupted()
    }

    private companion object {
        const val MIN_FREE_BYTES = 16L * 1024 * 1024
        const val BACKOFF_SECONDS = 30L
    }
}
