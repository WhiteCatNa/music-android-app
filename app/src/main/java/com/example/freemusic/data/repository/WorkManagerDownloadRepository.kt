package com.example.freemusic.data.repository

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.freemusic.data.download.DownloadFileStore
import com.example.freemusic.data.download.DownloadWorker
import com.example.freemusic.data.download.validPath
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
    private val changes = Mutex()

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
        changes.withLock { schedule(track) }
    }

    private suspend fun schedule(track: Track): DownloadRequestResult {
        val url = track.downloadUrl
        if (!DownloadPolicy.canDownload(track) || url.isNullOrBlank()) {
            return DownloadRequestResult.NotAllowed
        }
        if (playableLocalPath(track.id) != null) {
            return DownloadRequestResult.AlreadyDownloaded
        }
        if (workFor(track.id).any { !it.state.isFinished }) return DownloadRequestResult.Enqueued
        if (!fileStore.hasEnoughSpace(MIN_FREE_BYTES)) {
            return DownloadRequestResult.InsufficientStorage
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

        return try {
            workManager.enqueueUniqueWork(DownloadWorker.workName(track.id), ExistingWorkPolicy.KEEP, request).result.get()
            DownloadRequestResult.Enqueued
        } catch (error: java.util.concurrent.ExecutionException) {
            android.util.Log.w("Downloads", "无法安排下载", error)
            downloadDao.delete(track.id)
            DownloadRequestResult.Failed
        }
    }

    override suspend fun cancel(trackId: String) = delete(trackId)

    override suspend fun delete(trackId: String) = withContext(dispatcher) {
        changes.withLock {
            workManager.cancelUniqueWork(DownloadWorker.workName(trackId)).result.get()
            downloadDao.delete(trackId)
            fileStore.deleteAll(trackId)
        }
    }

    override suspend fun playableLocalPath(trackId: String): String? = playableLocalPaths(listOf(trackId))[trackId]

    override suspend fun playableLocalPaths(ids: List<String>): Map<String, String> = withContext(dispatcher) {
        val paths = mutableMapOf<String, String>()
        ids.distinct().chunked(900).forEach { batch ->
            downloadDao.completed(batch).forEach { row ->
                val path = row.validPath()
                if (path != null) paths[row.trackId] = path else downloadDao.reconcile(row.trackId, row.updatedAt, DownloadStatus.FAILED)
            }
        }
        paths
    }

    private fun workFor(id: String) = workManager.getWorkInfosForUniqueWork(DownloadWorker.workName(id)).get()

    /** 只在任务切换状态时核对。通知栏取消、系统重排及进程重启都走同一条路径。 */
    suspend fun monitorDownloads() = withContext(dispatcher) {
        var checkFiles = true
        workManager.getWorkInfosByTagFlow(DownloadWorker.TAG)
            .map { infos -> infos.associate { it.id to it.state } }
            .distinctUntilChanged()
            .collect {
                changes.withLock {
                    downloadDao.all().forEach { row ->
                        when (row.status) {
                            DownloadStatus.QUEUED, DownloadStatus.RUNNING -> reconcileWork(row)
                            DownloadStatus.COMPLETED -> if (checkFiles && row.validPath() == null) {
                                downloadDao.reconcile(row.trackId, row.updatedAt, DownloadStatus.FAILED)
                            }
                            else -> Unit
                        }
                    }
                    checkFiles = false
                }
            }
    }

    private suspend fun reconcileWork(row: DownloadEntity) {
        val jobs = workFor(row.trackId)
        val active = jobs.firstOrNull { !it.state.isFinished }
        // 查询 WorkManager 期间，Worker 可能已经写入了完成状态。
        if (downloadDao.find(row.trackId) != row) return
        when {
            active != null -> {
                if (active.state != WorkInfo.State.RUNNING && row.status != DownloadStatus.QUEUED) {
                    downloadDao.reconcile(row.trackId, row.updatedAt, DownloadStatus.QUEUED)
                }
            }
            jobs.any { it.state == WorkInfo.State.CANCELLED } -> {
                downloadDao.delete(row.trackId)
                fileStore.partialFile(row.trackId).delete()
            }
            else -> downloadDao.reconcile(row.trackId, row.updatedAt, DownloadStatus.FAILED)
        }
    }

    private companion object {
        const val MIN_FREE_BYTES = 16L * 1024 * 1024
        const val BACKOFF_SECONDS = 30L
    }
}
