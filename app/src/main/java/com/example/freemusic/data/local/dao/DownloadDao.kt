package com.example.freemusic.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.freemusic.data.local.entity.DownloadEntity
import com.example.freemusic.data.local.entity.TrackEntity
import com.example.freemusic.domain.model.DownloadStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE trackId = :trackId")
    fun observe(trackId: String): Flow<DownloadEntity?>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN downloads d ON d.trackId = t.id
        WHERE d.status = :status
        ORDER BY d.updatedAt DESC
        """,
    )
    fun observeCompletedTracks(status: DownloadStatus = DownloadStatus.COMPLETED): Flow<List<TrackEntity>>

    @Query("SELECT * FROM downloads WHERE trackId = :trackId")
    suspend fun find(trackId: String): DownloadEntity?

    @Upsert
    suspend fun upsert(entity: DownloadEntity)

    @Query("DELETE FROM downloads WHERE trackId = :trackId")
    suspend fun delete(trackId: String)

    @Query("SELECT * FROM downloads WHERE trackId IN (:ids) AND status = :status")
    suspend fun completed(ids: List<String>, status: DownloadStatus = DownloadStatus.COMPLETED): List<DownloadEntity>

    /** 仅由 Media3 的加载线程调用，避免控制器在创建长队列时逐一检查文件。 */
    @Query(
        """
        SELECT d.* FROM downloads d INNER JOIN tracks t ON t.id = d.trackId
        WHERE d.trackId = :id AND t.streamUrl = :url AND d.status = 'COMPLETED'
        """,
    )
    fun forPlayback(id: String, url: String): DownloadEntity?

    @Query("SELECT * FROM downloads")
    suspend fun all(): List<DownloadEntity>

    @Query(
        """
        UPDATE downloads SET status = :status, progressPercent = :progress, localPath = :path,
        bytesDownloaded = :bytes, totalBytes = :total, updatedAt = :now
        WHERE trackId = :trackId AND status IN ('QUEUED', 'RUNNING')
        """,
    )
    suspend fun setProgress(trackId: String, status: DownloadStatus, progress: Int, path: String?, bytes: Long, total: Long, now: Long)

    @Query("UPDATE downloads SET status = :status, progressPercent = 0, localPath = NULL WHERE trackId = :id AND updatedAt = :stamp")
    fun reconcile(id: String, stamp: Long, status: DownloadStatus)
}
