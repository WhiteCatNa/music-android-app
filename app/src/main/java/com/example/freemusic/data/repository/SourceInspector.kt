package com.example.freemusic.data.repository

import com.example.freemusic.data.remote.AudioAccess
import com.example.freemusic.data.remote.AudioProbe
import com.example.freemusic.data.remote.AudiusApi
import com.example.freemusic.data.remote.BiliAudioApi
import com.example.freemusic.data.remote.Mp4Header
import com.example.freemusic.data.remote.NeteaseAudioApi
import com.example.freemusic.data.remote.checkAudioResponse
import com.example.freemusic.data.remote.executeFor
import com.example.freemusic.data.remote.isConnectionFailure
import com.example.freemusic.data.remote.readBytesUpTo
import com.example.freemusic.data.remote.runProbe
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
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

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
@Singleton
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
    private val probes = io.limitedParallelism(4).asExecutor()
    private val http = client.newBuilder().cache(null).followSslRedirects(false).callTimeout(5, TimeUnit.SECONDS).build()

    fun checkAll() = channelFlow {
        for (site in MusicSite.entries) {
            launch(io) {
                val check = try {
                    withTimeoutOrNull(27_000) { check(site) }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null
                }
                send(check ?: SourceCheck(site, false, null, null))
            }
        }
    }

    private suspend fun check(site: MusicSite): SourceCheck = coroutineScope {
        // 已知作品可独立核对，关键词搜索的异常和超时都不应丢掉已取得的音轨结果。
        val known = if (site == MusicSite.BILI) BiliCatalog.byId["bilibili-BV1ua411p7iA"]?.track else null
        val probe = known?.let { async { inspect(it) } }
        val result = try {
            withTimeoutOrNull(8_500L) { lookup(site) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            null
        }
        val matches = result?.getOrNull()
        val sample = known ?: matches?.firstOrNull()
        val audio = probe?.await() ?: sample?.let { inspect(it) }
        SourceCheck(site, result is Outcome.Success, sample, audio, !matches.isNullOrEmpty())
    }

    private suspend fun lookup(site: MusicSite): Outcome<List<Track>> = when (site) {
        MusicSite.BILI -> bili.search(site.keyword, 1).map { it.tracks }
        MusicSite.NETEASE -> cloud.search(site.keyword)
        MusicSite.AUDIUS -> audius.searchTracks(site.keyword)
        MusicSite.JAMENDO -> jamendo.search(site.keyword)
    }

    override suspend fun inspect(track: Track): AudioStatus = try {
        withTimeoutOrNull(18_000L) {
            val ok = probes.runProbe { checkSample(track, it) }
            if (ok) AudioStatus.RESPONDED else AudioStatus.UNAVAILABLE
        } ?: AudioStatus.TIMED_OUT
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (access: AudioAccess) {
        access.status
    } catch (_: InterruptedIOException) {
        AudioStatus.TIMED_OUT
    } catch (_: FileNotFoundException) {
        AudioStatus.UNAVAILABLE
    } catch (_: IOException) {
        AudioStatus.FAILED
    } catch (_: IllegalArgumentException) {
        AudioStatus.UNAVAILABLE
    }

    private fun checkSample(track: Track, calls: AudioProbe): Boolean = when {
        track.isLocal -> false
        track.isBiliAudio -> BiliSource.restore(track.id, track.streamUrl)?.let { checkBili(it, calls) } == true
        track.isNetease -> NeteaseRef.restore(track.id, track.streamUrl)?.let { cloudAudio.resolve(it, calls) } != null
        track.id.startsWith(JamendoCatalog.PREFIX) && track.streamUrl.jamendoUrl() != null ->
            probe(Request.Builder().url(track.streamUrl), false, calls)
        track.id.matches(Regex("[a-zA-Z0-9_-]+")) && track.streamUrl == "${AudiusApi.BASE_URL}tracks/${track.id}/stream" ->
            probe(Request.Builder().url(track.streamUrl), false, calls)
        else -> false
    }

    private fun checkBili(ref: BiliSource, calls: AudioProbe): Boolean {
        val stream = biliAudio.resolve(ref, calls)
        if (ref is BiliMusicRef) return true // 解析 M4A 时已校验音轨、文件长度和实际时长。
        val request = Request.Builder().header("Referer", ref.page)
        return try {
            probe(request.url(stream.primary), true, calls)
        } catch (error: ServerUnavailable) {
            probe(request.url(stream.backup ?: throw error), true, calls)
        } catch (error: IOException) {
            if (!error.isConnectionFailure() || stream.backup == null) throw error
            probe(request.url(stream.backup), true, calls)
        }
    }

    private fun probe(request: Request.Builder, mp4: Boolean, calls: AudioProbe): Boolean {
        val client = if (mp4) http.newBuilder().followRedirects(false).build() else http
        val part = request.header("Range", "bytes=0-1023").header("Accept-Encoding", "identity").build()
        return client.newCall(part).executeFor(calls).use { response ->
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
