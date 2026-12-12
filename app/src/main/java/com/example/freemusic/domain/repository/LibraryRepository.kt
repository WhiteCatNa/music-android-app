package com.example.freemusic.domain.repository

import com.example.freemusic.domain.model.Playlist
import com.example.freemusic.domain.model.Track
import kotlinx.coroutines.flow.Flow

/**
 * 资料库持久化。收藏和歌单都保存曲目快照而不是仅存 id，
 * 这样即便在线曲库下架某首歌、或用户撤销了本地音乐权限，已收藏的条目也不会凭空消失。
 */
interface LibraryRepository {
    fun observeFavoriteIds(): Flow<Set<String>>

    fun observeFavorites(): Flow<List<Track>>

    suspend fun toggleFavorite(track: Track): Boolean

    fun observePlaylists(): Flow<List<Playlist>>

    fun observePlaylistTracks(playlistId: Long): Flow<List<Track>>

    suspend fun createPlaylist(name: String): Long

    /** 在一次事务内保存已加载的曲目，返回实际新增数量。 */
    suspend fun saveCollection(name: String, tracks: List<Track>, playlistId: Long? = null): Int

    suspend fun renamePlaylist(playlistId: Long, name: String)

    suspend fun deletePlaylist(playlistId: Long)

    suspend fun addToPlaylist(playlistId: Long, track: Track): Boolean

    suspend fun removeFromPlaylist(playlistId: Long, trackId: String)

    suspend fun movePlaylistTrack(playlistId: Long, fromPosition: Int, toPosition: Int)

    fun observeRecentlyPlayed(limit: Int = RECENTLY_PLAYED_LIMIT): Flow<List<Track>>

    suspend fun recordPlayback(track: Track)

    suspend fun cacheTracks(tracks: List<Track>)

    suspend fun getTrack(trackId: String): Track?

    suspend fun getTracks(ids: List<String>): List<Track>

    companion object {
        const val RECENTLY_PLAYED_LIMIT = 20
    }
}
