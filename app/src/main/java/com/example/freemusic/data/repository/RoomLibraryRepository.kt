package com.example.freemusic.data.repository

import androidx.room.withTransaction
import com.example.freemusic.data.local.FreeMusicDatabase
import com.example.freemusic.data.local.entity.FavoriteEntity
import com.example.freemusic.data.local.entity.PlaylistEntity
import com.example.freemusic.data.local.entity.PlaylistTrackCrossRef
import com.example.freemusic.data.local.toDomain
import com.example.freemusic.data.local.toEntity
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.Playlist
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.LibraryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomLibraryRepository
@Inject
constructor(
    private val database: FreeMusicDatabase,
    @IoDispatcher private val dispatcher: CoroutineDispatcher,
) : LibraryRepository {
    private val trackDao = database.trackDao()
    private val favoriteDao = database.favoriteDao()
    private val playlistDao = database.playlistDao()
    private val historyDao = database.playHistoryDao()

    override fun observeFavoriteIds(): Flow<Set<String>> = favoriteDao.observeIds().map { it.toSet() }.flowOn(dispatcher)

    override fun observeFavorites(): Flow<List<Track>> = favoriteDao.observeTracks().map { it.toDomain() }.flowOn(dispatcher)

    override suspend fun toggleFavorite(track: Track): Boolean = withContext(dispatcher) {
        database.withTransaction {
            if (favoriteDao.isFavorite(track.id)) {
                favoriteDao.delete(track.id)
                false
            } else {
                // 先落曲目快照再建收藏关系，否则外键约束会拒绝写入。
                trackDao.upsert(track.toEntity())
                favoriteDao.insert(FavoriteEntity(track.id, System.currentTimeMillis()))
                true
            }
        }
    }

    override fun observePlaylists(): Flow<List<Playlist>> =
        playlistDao.observePlaylists().map { summaries -> summaries.map { it.toDomain() } }.flowOn(dispatcher)

    override fun observePlaylistTracks(playlistId: Long): Flow<List<Track>> =
        playlistDao.observeTracks(playlistId).map { it.toDomain() }.flowOn(dispatcher)

    override suspend fun createPlaylist(name: String): Long = withContext(dispatcher) {
        database.withTransaction { ensurePlaylist(name) }
    }

    private suspend fun ensurePlaylist(name: String): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "歌单名称不能为空" }
        val inserted = playlistDao.insert(PlaylistEntity(name = trimmed, createdAt = System.currentTimeMillis()))
        return if (inserted != -1L) inserted else checkNotNull(playlistDao.findByName(trimmed)).id
    }

    override suspend fun saveCollection(name: String, tracks: List<Track>, playlistId: Long?): Int = withContext(dispatcher) {
        if (tracks.isEmpty()) return@withContext 0
        database.withTransaction {
            val id = playlistId ?: ensurePlaylist(name)
            val existing = playlistDao.crossRefs(id)
            val seen = existing.mapTo(mutableSetOf()) { it.trackId }
            val added = tracks.filter { seen.add(it.id) }
            if (added.isNotEmpty()) {
                val start = (existing.maxOfOrNull { it.position } ?: -1) + 1
                trackDao.upsert(added.map { it.toEntity() })
                playlistDao.upsertCrossRefs(
                    added.mapIndexed { index, track ->
                        PlaylistTrackCrossRef(playlistId = id, trackId = track.id, position = start + index)
                    },
                )
            }
            added.size
        }
    }

    override suspend fun renamePlaylist(playlistId: Long, name: String) = withContext(dispatcher) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "歌单名称不能为空" }
        playlistDao.rename(playlistId, trimmed)
    }

    override suspend fun deletePlaylist(playlistId: Long) = withContext(dispatcher) {
        playlistDao.delete(playlistId)
    }

    override suspend fun addToPlaylist(playlistId: Long, track: Track): Boolean = withContext(dispatcher) {
        database.withTransaction {
            trackDao.upsert(track.toEntity())
            playlistDao.insertCrossRef(
                PlaylistTrackCrossRef(
                    playlistId = playlistId,
                    trackId = track.id,
                    position = playlistDao.nextPosition(playlistId),
                ),
            ) != -1L
        }
    }

    override suspend fun removeFromPlaylist(playlistId: Long, trackId: String) = withContext(dispatcher) {
        playlistDao.removeAndCompact(playlistId, trackId)
    }

    override suspend fun movePlaylistTrack(playlistId: Long, fromPosition: Int, toPosition: Int) = withContext(dispatcher) {
        playlistDao.reorder(playlistId, fromPosition, toPosition)
    }

    override fun observeRecentlyPlayed(limit: Int): Flow<List<Track>> =
        historyDao.observeRecent(limit).map { it.toDomain() }.flowOn(dispatcher)

    override suspend fun recordPlayback(track: Track) = withContext(dispatcher) {
        database.withTransaction {
            trackDao.upsert(track.toEntity())
            historyDao.record(track.id, System.currentTimeMillis())
        }
    }

    override suspend fun cacheTracks(tracks: List<Track>) = withContext(dispatcher) {
        if (tracks.isEmpty()) return@withContext
        trackDao.upsert(tracks.map { it.toEntity() })
    }

    override suspend fun getTracks(ids: List<String>): List<Track> = withContext(dispatcher) {
        val tracks = ids.distinct().chunked(900).flatMap { trackDao.findAll(it) }.toDomain().associateBy { it.id }
        ids.mapNotNull { tracks[it] }
    }

    override suspend fun getTrack(trackId: String): Track? = withContext(dispatcher) {
        trackDao.findById(trackId)?.toDomain()
    }
}
