package com.example.freemusic.data.remote

import com.example.freemusic.data.repository.eligibleSongs
import com.example.freemusic.data.repository.restrictsSong
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.NeteaseRef
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONException
import java.io.FileNotFoundException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** 只使用平台公开外链。拒绝登录页、付费限制、试听、非音频响应及第三方跳转。 */
@Singleton
class NeteaseAudioApi @Inject constructor(private val api: NeteaseApi, client: OkHttpClient) {
    private val http = client.newBuilder().cache(null).followRedirects(false).followSslRedirects(false)
        .callTimeout(5, TimeUnit.SECONDS).build()

    fun resolve(ref: NeteaseRef): String = resolve(ref, null)

    internal fun resolve(ref: NeteaseRef, probe: AudioProbe?): String {
        if (!ref.valid || !stillPublic(ref, probe)) unavailable()
        var url = "https://music.163.com/song/media/outer/url?id=${ref.number}.mp3".toHttpUrl()
        repeat(3) {
            val request = audioRequest(url, 0, SAMPLE_BYTES).build()
            val sample = http.newCall(request).executeFor(probe).use { response ->
                if (response.isRedirect) {
                    url = response.redirect(url)
                    null
                } else {
                    response.sample(0, SAMPLE_BYTES) ?: unavailable()
                }
            }
            if (sample != null) {
                if (!isComplete(url, sample, ref.durationMs, probe)) throw AudioAccess(AudioStatus.INCOMPLETE)
                return url.toString()
            }
        }
        unavailable()
    }

    private fun Response.redirect(current: HttpUrl): HttpUrl {
        val target = current.resolve(header("Location") ?: unavailable()) ?: unavailable()
        val standard = target.port == HttpUrl.defaultPort(target.scheme)
        val anonymous = target.username.isEmpty() && target.password.isEmpty()
        if (!standard || !target.host.endsWith(".music.126.net") || !anonymous) {
            unavailable()
        }
        // 部分外链给出旧的 HTTP 地址。始终只通过标准 HTTPS 端口请求音频，拒绝明文回退。
        return target.newBuilder().scheme("https").port(443).fragment(null).build()
    }

    private fun audioRequest(url: HttpUrl, start: Int, length: Int) = Request.Builder().url(url)
        .header("Range", "bytes=$start-${start + length - 1}")
        .header("Accept-Encoding", "identity")

    private fun stillPublic(ref: NeteaseRef, probe: AudioProbe?): Boolean {
        val info = api.check("[${ref.number}]").also { probe?.track(it::cancel) }.execute()
        if (!info.isSuccessful) {
            info.errorBody()?.close()
            checkAudioResponse(info.code())
            return false
        }
        return try {
            val body = info.body()?.readMetadata() ?: return false
            checkAudioResponse(body.optInt("code"))
            if (body.restrictsSong(ref.number)) throw AudioAccess(AudioStatus.RESTRICTED)
            body.eligibleSongs().any { it.streamUrl == ref.uri }
        } catch (_: JSONException) {
            false
        }
    }

    private data class Sample(val bytes: ByteArray, val total: Long, val partial: Boolean, val etag: String?)

    private fun isComplete(url: HttpUrl, first: Sample, duration: Long, probe: AudioProbe?): Boolean {
        val offset = Mp3Duration.audioOffset(first.bytes) ?: return false
        if (offset == 0 || offset + FRAME_BYTES <= first.bytes.size) {
            return Mp3Duration.matches(first.bytes, first.total, duration)
        }
        if (!first.partial || first.total < offset + FRAME_BYTES) return false
        val request = audioRequest(url, offset, FRAME_BYTES)
        first.etag?.let { request.header("If-Range", it) }
        val sample = http.newCall(request.build()).executeFor(probe).use { it.sample(offset, FRAME_BYTES) } ?: return false
        val consistent = sample.total == first.total && (first.etag == null || sample.etag == first.etag)
        return consistent && Mp3Duration.matches(sample.bytes, sample.total - offset, duration)
    }

    private fun Response.sample(start: Int, limit: Int): Sample? {
        checkAudioResponse(code)
        val data = body ?: return null
        val mime = data.contentType()?.let { "${it.type}/${it.subtype}" }
        if (mime !in MP3_TYPES || !header("Content-Encoding", "identity").equals("identity", true)) return null
        val size = when {
            code == 200 && start == 0 -> data.contentLength()
            code == 206 -> rangeSize(start, limit, data.contentLength())
            else -> null
        } ?: return null
        if (size !in 1..Mp3Duration.MAX_BYTES) return null
        val etag = header("ETag")?.takeIf { it.startsWith('"') && it.endsWith('"') }
        return Sample(data.byteStream().readBytesUpTo(limit), size, code == 206, etag)
    }

    private fun Response.rangeSize(start: Int, limit: Int, length: Long): Long? {
        val range = CONTENT_RANGE.matchEntire(header("Content-Range").orEmpty())?.groupValues ?: return null
        val end = range[2].toLongOrNull() ?: return null
        val size = range[3].toLongOrNull() ?: return null
        val valid = range[1].toLongOrNull() == start.toLong() && end in start.toLong() until minOf(start + limit.toLong(), size)
        return size.takeIf { valid && (length < 0 || length == end - start + 1) }
    }

    private fun unavailable(): Nothing = throw FileNotFoundException("No full public MP3")

    private companion object {
        const val SAMPLE_BYTES = 16_384
        const val FRAME_BYTES = 2048
        val MP3_TYPES = setOf("audio/mpeg", "audio/mp3", "application/octet-stream")
        val CONTENT_RANGE = Regex("""bytes ([0-9]+)-([0-9]+)/([0-9]+)""")
    }
}

internal fun java.io.InputStream.readBytesUpTo(limit: Int): ByteArray {
    val result = ByteArray(limit)
    var offset = 0
    while (offset < limit) {
        val count = read(result, offset, limit - offset)
        if (count <= 0) break
        offset += count
    }
    return if (offset == limit) result else result.copyOf(offset)
}
