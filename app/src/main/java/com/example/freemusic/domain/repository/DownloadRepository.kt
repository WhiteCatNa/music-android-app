package com.example.freemusic.domain.repository

import com.example.freemusic.domain.model.DownloadRequestResult
import com.example.freemusic.domain.model.DownloadState
import com.example.freemusic.domain.model.Track
import kotlinx.coroutines.flow.Flow

interface DownloadRepository {
    fun observeAll(): Flow<Map<String, DownloadState>>

    fun observe(trackId: String): Flow<DownloadState>

    fun observeDownloadedTracks(): Flow<List<Track>>

    suspend fun enqueue(track: Track): DownloadRequestResult

    suspend fun cancel(trackId: String)

    suspend fun delete(trackId: String)

    /** 返回可直接播放的本地文件路径；文件不存在时返回 null，调用方回退到在线地址。 */
    suspend fun playableLocalPaths(ids: List<String>): Map<String, String>

    suspend fun playableLocalPath(trackId: String): String?
}
