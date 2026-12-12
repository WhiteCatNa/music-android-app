package com.example.freemusic.data

import com.example.freemusic.data.remote.ShortLinkResolver
import com.example.freemusic.domain.model.MusicShare
import com.example.freemusic.domain.model.ShortMusicLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicShareTest {
    private val requests = mutableListOf<Request>()
    private var redirect = "https://www.bilibili.com/video/BV1abcDE1234/?p=3&share=private"
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        requests += request
        Response.Builder().code(302).protocol(Protocol.HTTP_1_1).message("redirect").request(request)
            .header("Location", redirect).body("".toResponseBody()).build()
    }.build()
    private val resolver = ShortLinkResolver(client, Dispatchers.IO)

    @Test
    fun extractsOneSupportedLinkFromSharedTextWithoutUploadingCaptionsOrTrackingFields() {
        assertEquals("BV1abcDE1234?p=3", MusicShare.fromIntent("【投稿】 $redirect （来自 B 站）"))
        val message = "分享《夜航星》 https://y.music.163.com/m/song?id=123&userid=987（来自网易云音乐）"
        assertEquals("https://music.163.com/song?id=123", MusicShare.fromIntent(message))
        assertEquals("https://b23.tv/a_bc5", MusicShare.fromIntent("听歌！ https://b23.tv/a_bc5?foo=1"))
        assertEquals("am123", MusicShare.fromIntent("https://www.bilibili.com/audio/am123/"))
        assertNull(MusicShare.fromIntent("普通私密文字"))
        assertNull(MusicShare.fromIntent("UID123 不应分享的内容"))
        assertNull(MusicShare.fromIntent("$message $redirect"))
        assertNull(MusicShare.fromIntent("https://example.org/?next=$redirect"))
        assertNull(MusicShare.fromIntent("https://b23.tv.invalid/test"))
        assertNull(MusicShare.fromIntent("a".repeat(5000) + redirect))
    }

    @Test
    fun shortLinkResolutionRequestsOneHeaderOnlyAndDiscardsCrossSiteDestinations() = runBlocking {
        val link = requireNotNull(ShortMusicLink.parse("http://b23.tv/aBC23?from=xyz"))
        assertEquals("BV1abcDE1234?p=3", resolver.resolve(link))
        assertEquals("https://b23.tv/aBC23", requests.single().url.toString())
        for (bad in listOf("https://b23.tv/second", "https://music.163.com/song?id=1", "https://www.bilibili.com@bad.test/")) {
            redirect = bad
            assertNull(resolver.resolve(link))
        }
        assertEquals(4, requests.size)
        assertTrue(requests.all { it.method == "HEAD" && it.header("Cookie") == null && it.url.host == "b23.tv" })
        redirect = "https://music.163.com/#/playlist?id=345&user=123"
        val cloud = requireNotNull(ShortMusicLink.parse("163cn.tv/abcdEF"))
        assertEquals("https://music.163.com/playlist?id=345", resolver.resolve(cloud))
        assertEquals("https://163cn.tv/abcdEF", requests.last().url.toString())
    }

    @Test
    fun rejectsUserInfoPortTraversalEncodedPathsAndControlCharacters() {
        for (text in listOf(
            "https://b23.tv@bad.test/test",
            "https://b23.tv:8443/abcde",
            "https://b23.tv/abcde/..",
            "https://163cn.tv/a%2Fb",
            "https://b23.tv/one/two",
            "file:///b23.tv/test",
            "b23.tv/a\nbcd",
        )) {
            assertNull(ShortMusicLink.parse(text))
        }
    }
}
