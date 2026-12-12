package com.example.freemusic.data.remote

import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.ShortMusicLink
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runInterruptible
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** 仅在明确点击识别按钮后读取平台短链的重定向响应头，无浏览器、Cookie、页面渲染或媒体请求。 */
class ShortLinkResolver @Inject constructor(client: OkHttpClient, @IoDispatcher private val io: CoroutineDispatcher) {
    private val http = client.newBuilder()
        .apply { interceptors().removeAll { it is HttpLoggingInterceptor } }
        .cache(null).cookieJar(CookieJar.NO_COOKIES)
        .followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .callTimeout(6, TimeUnit.SECONDS).build()

    suspend fun resolve(link: ShortMusicLink): String? = runInterruptible(io) {
        val request = Request.Builder().url(link.url).head().build()
        try {
            http.newCall(request).execute().use { response ->
                if (response.isRedirect) link.destination(response.header("Location").orEmpty()) else null
            }
        } catch (_: IOException) {
            null
        }
    }
}
