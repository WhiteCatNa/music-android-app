package com.example.freemusic.data.remote

import com.example.freemusic.data.repository.eligibleSongs
import com.example.freemusic.domain.model.NeteaseRef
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

    fun resolve(ref: NeteaseRef): String {
        if (!ref.valid || !stillPublic(ref)) unavailable()
        var url = "https://music.163.com/song/media/outer/url?id=${ref.number}.mp3".toHttpUrl()
        repeat(3) {
            val request = Request.Builder().url(url).header("Range", "bytes=0-${SAMPLE_BYTES - 1}")
                .header("Accept-Encoding", "identity").build()
            http.newCall(request).execute().use { response ->
                if (!response.isRedirect) {
                    if (!response.isComplete(ref.durationMs)) unavailable()
                    return url.toString()
                }
                val target = url.resolve(response.header("Location") ?: unavailable()) ?: unavailable()
                val trusted = target.isHttps && target.port == 443 && target.host.endsWith(".music.126.net")
                if (!trusted || target.username.isNotEmpty() || target.password.isNotEmpty()) unavailable()
                url = target
            }
        }
        unavailable()
    }

    private fun stillPublic(ref: NeteaseRef): Boolean {
        val info = api.check("[${ref.number}]").execute()
        if (!info.isSuccessful) {
            info.errorBody()?.close()
            return false
        }
        return try {
            info.body()?.readMetadata()?.eligibleSongs()?.any { it.streamUrl == ref.uri } == true
        } catch (_: JSONException) {
            false
        }
    }

    private fun Response.isComplete(duration: Long): Boolean {
        val data = body ?: return false
        val mime = data.contentType()?.let { "${it.type}/${it.subtype}" }
        if (mime !in setOf("audio/mpeg", "audio/mp3", "application/octet-stream")) return false
        val size = when (code) {
            200 -> data.contentLength()
            206 -> header("Content-Range")?.takeIf { it.startsWith("bytes 0-") }?.substringAfter('/')?.toLongOrNull()
            else -> null
        } ?: return false
        val sample = data.byteStream().readBytesUpTo(SAMPLE_BYTES)
        return Mp3Duration.matches(sample, size, duration)
    }

    private fun unavailable(): Nothing = throw FileNotFoundException("No full public MP3")

    private companion object {
        const val SAMPLE_BYTES = 16_384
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
