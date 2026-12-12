package com.example.freemusic.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.example.freemusic.data.local.entity.FavoriteEntity
import com.example.freemusic.data.local.entity.PlayHistoryEntity
import com.example.freemusic.data.local.entity.PlaylistEntity
import com.example.freemusic.data.local.entity.PlaylistTrackCrossRef
import com.example.freemusic.data.local.entity.TrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Upsert
    suspend fun upsert(tracks: List<TrackEntity>)

    @Upsert
    suspend fun upsert(track: TrackEntity)

    @Query("SELECT * FROM tracks WHERE id = :trackId")
    suspend fun findById(trackId: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun findAll(ids: List<String>): List<TrackEntity>

    @Query("DELETE FROM tracks WHERE id = :trackId")
    suspend fun delete(trackId: String)

    /**
     * 清理不再被任何功能引用的曲目快照，避免曲目表随浏览记录无限膨胀。
     */
    @Query(
        """
        DELETE FROM tracks
        WHERE id NOT IN (SELECT trackId FROM favorites)
          AND id NOT IN (SELECT trackId FROM playlist_tracks)
          AND id NOT IN (SELECT trackId FROM play_history)
          AND id NOT IN (SELECT trackId FROM downloads)
        """,
    )
    suspend fun pruneUnreferenced(): Int
}

@Dao
interface FavoriteDao {
    @Query("SELECT trackId FROM favorites")
    fun observeIds(): Flow<List<String>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN favorites f ON f.trackId = t.id
        ORDER BY f.favoritedAt DESC
        """,
    )
    fun observeTracks(): Flow<List<TrackEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE trackId = :trackId)")
    suspend fun isFavorite(trackId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE trackId = :trackId")
    suspend fun delete(trackId: String)
}

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.id, p.name, p.createdAt,
               (SELECT COUNT(*) FROM playlist_tracks pt WHERE pt.playlistId = p.id) AS trackCount
        FROM playlists p
        ORDER BY p.createdAt ASC
        """,
    )
    fun observePlaylists(): Flow<List<PlaylistSummary>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON pt.trackId = t.id
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position ASC
        """,
    )
    fun observeTracks(playlistId: Long): Flow<List<TrackEntity>>

    @Query("SELECT * FROM playlists WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :playlistId")
    suspend fun rename(playlistId: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun delete(playlistId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRef(crossRef: PlaylistTrackCrossRef): Long

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun deleteCrossRef(playlistId: Long, trackId: String)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun crossRefs(playlistId: Long): List<PlaylistTrackCrossRef>

    @Upsert
    suspend fun upsertCrossRefs(crossRefs: List<PlaylistTrackCrossRef>)

    @Transaction
    suspend fun reorder(playlistId: Long, fromPosition: Int, toPosition: Int) {
        val current = crossRefs(playlistId).toMutableList()
        if (fromPosition !in current.indices || toPosition !in current.indices) return
        val moved = current.removeAt(fromPosition)
        current.add(toPosition, moved)
        upsertCrossRefs(current.mapIndexed { index, ref -> ref.copy(position = index) })
    }

    /** 移除条目后压缩 position，避免长期使用出现空洞导致重排索引错位。 */
    @Transaction
    suspend fun removeAndCompact(playlistId: Long, trackId: String) {
        deleteCrossRef(playlistId, trackId)
        val remaining = crossRefs(playlistId)
        upsertCrossRefs(remaining.mapIndexed { index, ref -> ref.copy(position = index) })
    }
}

data class PlaylistSummary(val id: Long, val name: String, val createdAt: Long, val trackCount: Int)

@Dao
interface PlayHistoryDao {
    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN play_history h ON h.trackId = t.id
        ORDER BY h.playedAt DESC
        LIMIT :limit
        """,
    )
    fun observeRecent(limit: Int): Flow<List<TrackEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(entry: PlayHistoryEntity): Long

    @Query("UPDATE play_history SET playedAt = :playedAt, playCount = playCount + 1 WHERE trackId = :trackId")
    suspend fun increment(trackId: String, playedAt: Long)

    // Android 8–10 自带的 SQLite 不一定支持 ON CONFLICT DO UPDATE。
    @Transaction
    suspend fun record(trackId: String, playedAt: Long) {
        val inserted = insertIfMissing(PlayHistoryEntity(trackId, playedAt, 1))
        if (inserted == -1L) increment(trackId, playedAt)
    }

    @Query("SELECT * FROM play_history WHERE trackId = :trackId")
    suspend fun find(trackId: String): PlayHistoryEntity?

    @Query("DELETE FROM play_history")
    suspend fun clear()
}
