package com.example.freemusic.data.repository

import com.example.freemusic.data.remote.AudioAccess
import com.example.freemusic.data.remote.AudiusApi
import com.example.freemusic.data.remote.BiliAudioApi
import com.example.freemusic.data.remote.Mp4Header
import com.example.freemusic.data.remote.NeteaseAudioApi
import com.example.freemusic.data.remote.checkAudioResponse
import com.example.freemusic.data.remote.isConnectionFailure
import com.example.freemusic.data.remote.readBytesUpTo
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.BiliMusicRef
import com.example.freemusic.domain.model.BiliSource
import com.example.freemusic.domain.model.NeteaseRef
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.getOrNull
import com.example.freemusic.domain.model.map
import com.example.freemusic.domain.repository.AudioInspector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.FileNotFoundException
import java.io.IOException
import java.net.SocketTimeoutException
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
    val status: AudioStatus?,
    val hasMatch: Boolean = (sample != null),
) {
    val responded get() = status == AudioStatus.RESPONDED
}

/** 仅在用户点击检测后执行。设置页使用固定关键词，搜索页仅核对选中的候选，不上传播放记录。检测不改变播放队列。 */
class SourceInspector @Inject constructor(
    private val bili: BiliSearch,
    private val biliAudio: BiliAudioApi,
    private val cloud: NeteaseCatalog,
    private val cloudAudio: NeteaseAudioApi,
    private val audius: AudiusMusicRepository,
    private val jamendo: JamendoCatalog,
    client: OkHttpClient,
    @IoDispatcher private val io: CoroutineDispatcher,
) : AudioInspector {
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
                send(check ?: SourceCheck(site, false, null, null))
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
        val audio = sample?.let { inspect(it) }
        return SourceCheck(site, result is Outcome.Success, sample, audio, !result.getOrNull().isNullOrEmpty())
    }

    override suspend fun inspect(track: Track): AudioStatus = try {
        withTimeoutOrNull(18_000L) {
            val ok = runInterruptible(io) { checkSample(track) }
            if (ok) AudioStatus.RESPONDED else AudioStatus.UNAVAILABLE
        } ?: AudioStatus.TIMED_OUT
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (access: AudioAccess) {
        access.status
    } catch (_: SocketTimeoutException) {
        AudioStatus.TIMED_OUT
    } catch (_: FileNotFoundException) {
        AudioStatus.UNAVAILABLE
    } catch (_: IOException) {
        AudioStatus.FAILED
    } catch (_: IllegalArgumentException) {
        AudioStatus.UNAVAILABLE
    }

    private fun checkSample(track: Track): Boolean = when {
        track.isLocal -> false
        track.isBiliAudio -> BiliSource.restore(track.id, track.streamUrl)?.let { checkBili(it) } == true
        track.isNetease -> NeteaseRef.restore(track.id, track.streamUrl)?.let { cloudAudio.resolve(it) } != null
        track.id.startsWith(JamendoCatalog.PREFIX) && track.streamUrl.jamendoUrl() != null ->
            probe(Request.Builder().url(track.streamUrl), false)
        track.id.matches(Regex("[a-zA-Z0-9_-]+")) && track.streamUrl == "${AudiusApi.BASE_URL}tracks/${track.id}/stream" ->
            probe(Request.Builder().url(track.streamUrl), false)
        else -> false
    }

    private fun checkBili(ref: BiliSource): Boolean {
        val stream = biliAudio.resolve(ref)
        if (ref is BiliMusicRef) return true // 解析 M4A 时已校验音轨、文件长度和实际时长。
        val request = Request.Builder().header("Referer", ref.page)
        return try {
            probe(request.url(stream.primary), true)
        } catch (error: ServerUnavailable) {
            probe(request.url(stream.backup ?: throw error), true)
        } catch (error: IOException) {
            if (!error.isConnectionFailure() || stream.backup == null) throw error
            probe(request.url(stream.backup), true)
        }
    }

    private fun probe(request: Request.Builder, mp4: Boolean): Boolean {
        val client = if (mp4) http.newBuilder().followRedirects(false).build() else http
        val part = request.header("Range", "bytes=0-1023").header("Accept-Encoding", "identity").build()
        return client.newCall(part).execute().use { response ->
            if (response.code in 500..599) throw ServerUnavailable()
            checkAudioResponse(response.code)
            val body = response.body
            if (!response.isSuccessful || body == null || body.contentType()?.type == "video") return@use false
            audioHeader(body.byteStream().readBytesUpTo(1024), mp4)
        }
    }
}

private class ServerUnavailable : IOException()

internal fun audioHeader(data: ByteArray, mp4: Boolean): Boolean {
    if (data.size < 12) return false
    if (mp4) return Mp4Header(data).isAudio()
    val mpeg = data[0].toInt() == -1 && data[1].toInt() and 224 == 224
    return mpeg || String(data, 0, 3, Charsets.US_ASCII) == "ID3"
}
