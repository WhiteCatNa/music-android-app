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

    /**
     * 进程被杀会让 RUNNING/QUEUED 状态卡死。启动时把它们回滚成 FAILED，
     * 用户可以重新触发，也不会看到永远停在 30% 的假进度。
     */
    @Query(
        """
        UPDATE downloads SET status = :failed, progressPercent = 0
        WHERE status IN (:queued, :running)
        """,
    )
    suspend fun resetInterrupted(
        failed: DownloadStatus = DownloadStatus.FAILED,
        queued: DownloadStatus = DownloadStatus.QUEUED,
        running: DownloadStatus = DownloadStatus.RUNNING,
    )
}
