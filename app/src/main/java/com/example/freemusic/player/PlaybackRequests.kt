package com.example.freemusic.player

import com.example.freemusic.data.remote.Mp4Header
import com.example.freemusic.data.remote.readBytesUpTo
import okhttp3.Call
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

internal class AudioRangeException : IOException("Invalid audio byte range")

/** 已解析的独立音轨不跟随重定向。其他平台的公开流仍可按原流程跳转到 HTTPS 媒体节点。 */
@Singleton
class PlaybackRequests @Inject constructor(client: OkHttpClient) : Call.Factory {
    private val ordinary = client.newBuilder()
        .apply { interceptors().removeAll { it is HttpLoggingInterceptor } }
        .cache(null).cookieJar(CookieJar.NO_COOKIES).followSslRedirects(false).build()
    private val direct = ordinary.newBuilder().followRedirects(false).retryOnConnectionFailure(false)
        .apply { interceptors().add(0, AudioGuard) }.build()

    override fun newCall(request: Request): Call {
        val url = request.url
        val resolved = url.isBili() || url.host == "music.163.com" || url.host.endsWith(".music.126.net")
        return (if (resolved) direct else ordinary).newCall(request)
    }
}

private fun HttpUrl.isBili() = host.endsWith(".bilivideo.com") || host.endsWith(".bilivideo.cn")

private object AudioGuard : Interceptor {
    private val requested = Regex("""bytes=([0-9]+)-([0-9]*)""")
    private val returned = Regex("""bytes ([0-9]+)-([0-9]+)/([0-9]+)""", RegexOption.IGNORE_CASE)

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!request.url.isHttps || request.method != "GET") throw FileNotFoundException("Unsupported audio request")
        val response = chain.proceed(request.newBuilder().header("Accept-Encoding", "identity").build())
        if (!response.isSuccessful) {
            // Media3 默认会把错误页整个放入异常。只保留状态和响应头，避免额外读取和泄漏。
            response.close()
            return response.newBuilder().body(ByteArray(0).toResponseBody()).build()
        }
        try {
            val position = checkRange(request, response)
            checkContent(request.url, response, position)
            return response
        } catch (error: IOException) {
            response.close()
            throw error
        }
    }

    private fun checkRange(request: Request, response: Response): Long {
        val values = requested.matchEntire(request.header("Range") ?: "bytes=0-")?.groupValues ?: invalidRange()
        val start = values[1].toLongOrNull() ?: invalidRange()
        if (start == 0L && response.code == 200) return start
        if (response.code != 206) invalidRange()
        val range = returned.matchEntire(response.header("Content-Range").orEmpty())?.groupValues ?: invalidRange()
        val end = range[2].toLongOrNull() ?: invalidRange()
        val size = range[3].toLongOrNull() ?: invalidRange()
        val requestedEnd = values[2].toLongOrNull() ?: size - 1
        val valid = range[1].toLongOrNull() == start && end in start until size && end == minOf(requestedEnd, size - 1)
        val length = response.body?.contentLength() ?: -1L
        if (!valid || (length >= 0 && length != end - start + 1)) invalidRange()
        return start
    }

    private fun invalidRange(): Nothing = throw AudioRangeException()

    private fun checkContent(url: HttpUrl, response: Response, position: Long) {
        val body = response.body ?: throw FileNotFoundException("Missing audio")
        val mime = body.contentType()
        val expected = mime?.type == "audio" || mime?.subtype in setOf("octet-stream", "mp4") && mime?.type == "application"
        if (!expected || !response.header("Content-Encoding", "identity").equals("identity", true)) {
            throw FileNotFoundException("Unexpected media response")
        }
        if (position == 0L && url.isBili()) {
            // peek 从同一缓冲区读取，不额外发请求，数据仍会完整交给解码器。
            val prefix = body.source().peek().inputStream().use { it.readBytesUpTo(4096) }
            checkPrefix(url, prefix)
        }
    }

    private fun checkPrefix(url: HttpUrl, prefix: ByteArray) {
        val header = Mp4Header(prefix)
        val tailMetadata = url.encodedPath.endsWith(".m4a") && header.fileHeader && header.afterMedia() != null
        if (!tailMetadata && !header.isAudio()) throw FileNotFoundException("Missing AAC audio")
    }
}
