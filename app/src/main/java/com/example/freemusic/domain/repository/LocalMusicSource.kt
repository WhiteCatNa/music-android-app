package com.example.freemusic.domain.repository

import com.example.freemusic.domain.model.Track
import kotlinx.coroutines.flow.Flow

/**
 * 设备本地曲库。抽成接口是为了让领域层不直接依赖 MediaStore 与 Uri 这些 Android framework 类型，
 * 否则任何用到它的逻辑都只能跑仪器化测试。
 */
interface LocalMusicSource {
    suspend fun getRecentTracks(limit: Int = DEFAULT_RECENT_LIMIT): List<Track>

    suspend fun searchTracks(query: String, limit: Int = DEFAULT_SEARCH_LIMIT): List<Track>

    suspend fun loadPage(query: String, after: LocalPageKey?, limit: Int): LocalPage

    suspend fun getById(id: String): Track?

    suspend fun countTracks(): Int

    fun observeMediaStoreChanges(): Flow<Unit>

    companion object {
        const val DEFAULT_RECENT_LIMIT = 24
        const val DEFAULT_SEARCH_LIMIT = 60
    }
}

/** 多首音频可能在同一秒被加入，使用 MediaStore ID 作为第二排序条件。 */
data class LocalPageKey(val addedAt: Long, val mediaId: Long)

data class LocalPage(val tracks: List<Track>, val next: LocalPageKey?)
