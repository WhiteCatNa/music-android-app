package com.example.freemusic.data.repository

import android.util.Log
import com.example.freemusic.data.remote.AudiusApi
import com.example.freemusic.data.remote.dto.AudiusTrackDto
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.AppError
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.TrackSource
import com.example.freemusic.domain.repository.MusicRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Audius 在线曲库。只读接口不需要密钥，可选的 api_key 只用来提高限额。
 * 流媒体与下载分开处理：gated / 未授权下载的曲目不会带上 downloadUrl。
 */
@Singleton
class AudiusMusicRepository
@Inject
constructor(
    private val api: AudiusApi,
    private val fallback: MusicRepository,
    @IoDispatcher private val dispatcher: CoroutineDispatcher,
) : MusicRepository {
    override suspend fun getFeaturedTracks(): Outcome<List<Track>> = request { api.trending().data.orEmpty().toPlayableTracks() }

    override suspend fun searchTracks(query: String): Outcome<List<Track>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return getFeaturedTracks()
        return request { api.search(trimmed).data.orEmpty().toPlayableTracks() }
    }

    override suspend fun getTrack(id: String): Track? {
        fallback.getTrack(id)?.let { return it }
        return withContext(dispatcher) {
            runCatching { api.byId(id).data?.toPlayableTrack() }.getOrNull()
        }
    }

    private suspend fun <T> request(block: suspend () -> T): Outcome<T> = withContext(dispatcher) {
        try {
            Outcome.Success(block())
        } catch (error: SocketTimeoutException) {
            Log.w(TAG, "曲库请求超时", error)
            Outcome.Failure(AppError.Timeout)
        } catch (error: IOException) {
            Log.w(TAG, "曲库请求网络失败", error)
            Outcome.Failure(AppError.Network)
        } catch (error: HttpException) {
            Log.w(TAG, "曲库返回 HTTP ${error.code()}", error)
            Outcome.Failure(AppError.Server(error.code()))
        } catch (error: Exception) {
            Log.e(TAG, "曲库请求失败", error)
            Outcome.Failure(AppError.Unknown(error))
        }
    }

    private companion object {
        const val TAG = "AudiusRepository"
    }
}

private fun List<AudiusTrackDto>.toPlayableTracks(): List<Track> = mapNotNull { it.toPlayableTrack() }

private fun AudiusTrackDto.toPlayableTrack(): Track? {
    val trackId = id?.takeIf { it.isNotBlank() } ?: return null
    if (!canStream()) return null

    val streamUrl = "${AudiusApi.BASE_URL}tracks/$trackId/stream"
    val canDownload = isDownloadable && !isDownloadGated && access?.download == true
    val downloadUrl = if (canDownload) {
        "${AudiusApi.BASE_URL}tracks/$trackId/download"
    } else {
        null
    }

    return Track(
        id = trackId,
        title = title?.takeIf { it.isNotBlank() } ?: "未命名曲目",
        artist = user?.name?.takeIf { it.isNotBlank() } ?: "未知艺人",
        album = genre?.takeIf { it.isNotBlank() } ?: "单曲",
        durationMs = duration * 1000L,
        streamUrl = streamUrl,
        artworkUrl = artwork?.medium ?: artwork?.large ?: artwork?.small.orEmpty(),
        licenseName = license?.takeIf { it.isNotBlank() } ?: "Audius",
        licenseUrl = permalink.toAudiusPage(),
        downloadAllowed = canDownload,
        downloadUrl = downloadUrl,
        source = TrackSource.ONLINE,
    )
}

private fun AudiusTrackDto.canStream(): Boolean {
    if (isDelete || isStreamGated) return false
    if (!isAvailable || !isStreamable) return false
    return access?.stream != false
}

private fun String?.toAudiusPage(): String {
    val value = this?.trim().orEmpty()
    if (value.isEmpty()) return AudiusApi.SITE_URL
    if (value.startsWith("http://") || value.startsWith("https://")) return value
    return AudiusApi.SITE_URL + if (value.startsWith("/")) value else "/$value"
}
