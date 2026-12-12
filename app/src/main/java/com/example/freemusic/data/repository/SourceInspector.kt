package com.example.freemusic.data.repository

import com.example.freemusic.data.remote.BiliAudioApi
import com.example.freemusic.data.remote.NeteaseAudioApi
import com.example.freemusic.data.remote.isConnectionFailure
import com.example.freemusic.data.remote.readBytesUpTo
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.NeteaseRef
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.getOrNull
import com.example.freemusic.domain.model.map
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject

enum class MusicSite(val label: String, val keyword: String) {
    BILI("哔哩哔哩", "周杰伦"),
    NETEASE("网易云音乐", "陈奕迅"),
    AUDIUS("Audius", "RAC"),
    JAMENDO("Jamendo", "The.madpix.project"),
}

data class SourceCheck(
    val site: MusicSite,
    val search: Boolean,
    val sample: Track?,
    val responded: Boolean,
    val hasMatch: Boolean = sample !=
        null,
)

/** 仅在用户点击检测后执行。使用固定的公开关键词，不上传播放记录。检测不改变播放队列。 */
class SourceInspector @Inject constructor(
    private val bili: BiliSearch,
    private val biliAudio: BiliAudioApi,
    private val cloud: NeteaseCatalog,
    private val cloudAudio: NeteaseAudioApi,
    private val audius: AudiusMusicRepository,
    private val jamendo: JamendoCatalog,
    client: OkHttpClient,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val http = client.newBuilder().cache(null).followSslRedirects(false).callTimeout(5, TimeUnit.SECONDS).build()

    fun checkAll() = channelFlow {
        for (site in MusicSite.entries) {
            launch(io) {
                val check = try {
                    withTimeoutOrNull(25_000) { check(site) }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null
                }
                send(check ?: SourceCheck(site, false, null, false))
            }
        }
    }

    private suspend fun check(site: MusicSite): SourceCheck {
        val query = site.keyword
        val result = when (site) {
            MusicSite.BILI -> bili.search(query, 1).map { it.tracks }
            MusicSite.NETEASE -> cloud.search(query)
            MusicSite.AUDIUS -> audius.searchTracks(query)
            MusicSite.JAMENDO -> jamendo.search(query)
        }
        val sample = if (site == MusicSite.BILI) BiliCatalog.songs.first().track else result.getOrNull()?.firstOrNull()
        val audio = try {
            sample != null && checkSample(site, sample)
        } catch (_: IOException) {
            false
        }
        return SourceCheck(site, result is Outcome.Success, sample, audio, !result.getOrNull().isNullOrEmpty())
    }

    private fun checkSample(site: MusicSite, track: Track): Boolean = when (site) {
        MusicSite.BILI -> checkBili()
        MusicSite.NETEASE -> NeteaseRef.restore(track.id, track.streamUrl)?.let { cloudAudio.resolve(it) } != null
        else -> probe(Request.Builder().url(track.streamUrl), false)
    }

    private fun checkBili(): Boolean {
        val ref = BiliCatalog.songs.first().ref
        val stream = biliAudio.resolve(ref)
        val request = Request.Builder().header("Referer", ref.page)
        return try {
            probe(request.url(stream.primary), true)
        } catch (_: ServerUnavailable) {
            probe(request.url(stream.backup ?: return false), true)
        } catch (error: IOException) {
            error.isConnectionFailure() && probe(request.url(stream.backup ?: return false), true)
        }
    }

    private fun probe(request: Request.Builder, mp4: Boolean): Boolean {
        val client = if (mp4) http.newBuilder().followRedirects(false).build() else http
        val part = request.header("Range", "bytes=0-1023").header("Accept-Encoding", "identity").build()
        return client.newCall(part).execute().use { response ->
            if (response.code in 500..599) throw ServerUnavailable()
            val body = response.body
            if (!response.isSuccessful || body == null || body.contentType()?.type == "video") return@use false
            audioHeader(body.byteStream().readBytesUpTo(1024), mp4)
        }
    }
}

private class ServerUnavailable : IOException()

internal fun audioHeader(data: ByteArray, mp4: Boolean): Boolean {
    if (data.size < 12) return false
    if (mp4) return String(data, 4, 4, Charsets.US_ASCII) in setOf("ftyp", "styp", "sidx", "moof")
    val mpeg = data[0].toInt() == -1 && data[1].toInt() and 224 == 224
    return mpeg || String(data, 0, 3, Charsets.US_ASCII) == "ID3"
}
