package com.example.freemusic.data

import android.app.Application
import androidx.core.net.toUri
import androidx.media3.datasource.DataSpec
import com.example.freemusic.data.local.dao.DownloadDao
import com.example.freemusic.data.local.toDomain
import com.example.freemusic.data.local.toEntity
import com.example.freemusic.data.remote.BiliAudioApi
import com.example.freemusic.data.remote.BiliSearchSession
import com.example.freemusic.data.remote.searchKey
import com.example.freemusic.data.remote.searchPage
import com.example.freemusic.data.remote.webParameters
import com.example.freemusic.data.repository.BiliSearch
import com.example.freemusic.di.NetworkModule
import com.example.freemusic.domain.model.BiliAudioRef
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.getOrNull
import com.example.freemusic.player.AudioResolver
import com.example.freemusic.player.OfflineAudioResolver
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.FileNotFoundException
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class BiliSearchTest {
    private val id = "BV1abcDE1234"
    private val img = "7cd084941338484aae1ad9425b84077c"
    private val sub = "4932caff0ff746eab6f01bf08b70ac45"
    private val hit = """{"type":"video","typeid":"193","title":"<em class='keyword'>清风</em> &amp; rain",
        "author":"乐队","mid":123,"bvid":"$id","duration":"4:02","is_pay":0}"""
    private var results = """{"code":0,"data":{"numPages":2,"result":[$hit,$hit]}}"""
    private var view = """{"code":0,"data":{"bvid":"$id","owner":{"mid":123,"name":"乐队"},"state":0,"rights":{"pay":0},
        "title":"清风","tid":193,"duration":242,"cid":321}}"""
    private val audio = "https://a.bilivideo.com/track-30216.m4s"
    private val requests = CopyOnWriteArrayList<Request>()
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        requests += request
        val body = when (request.url.encodedPath) {
            "/" -> "No content"
            "/x/web-interface/nav" -> """{"code":-101,"data":{"wbi_img":{"img_url":"https://i/$img.png","sub_url":"https://i/$sub.png"}}}"""
            "/x/web-interface/wbi/search/type" -> results
            "/x/web-interface/view" -> view
            "/x/player/wbi/playurl" ->
                """{"code":0,"data":{"timelength":242000,"dash":{"duration":242,
                "video":[{"baseUrl":"https://a.bilivideo.com/video.m4s"}],
                "audio":[{"id":30216,"baseUrl":"$audio","mimeType":"audio/mp4","codecs":"mp4a.40.2"}]}}}"""
            else -> error("Unexpected request")
        }
        Response.Builder().code(200).message("OK").protocol(Protocol.HTTP_1_1).request(request)
            .addHeader("Set-Cookie", "buvid3=guest; Domain=.bilibili.com; Path=/; Secure")
            .addHeader("Set-Cookie", "unused=value; Domain=.bilibili.com; Path=/; Secure")
            .body(body.toResponseBody()).build()
    }.build()
    private val api = NetworkModule.provideBiliSearchApi(client)
    private val source = BiliSearch(api, BiliSearchSession(api), Dispatchers.IO)

    @Test
    fun searchUsesGuestMetadataAndOnlyRequestsAudioWhenSavedTrackIsPlayed() = runBlocking {
        val page = requireNotNull(source.search(" 清风 & rain ", 1).getOrNull())
        val track = page.tracks.single().toEntity().toDomain()
        assertTrue(page.hasMore)
        assertEquals("清风 & rain", track.title)
        assertEquals("UP 主 · 乐队", track.artist)
        assertEquals(242000L, track.durationMs)
        assertFalse(track.downloadAllowed)
        assertEquals(3, requests.size)
        assertNull(requests.first().header("Cookie"))
        assertEquals("buvid3=guest", requests.last().header("Cookie"))
        val url = requests.last().url
        assertEquals("清风 & rain", url.queryParameter("keyword"))
        assertEquals("3", url.queryParameter("tids"))
        assertEquals("1", url.queryParameter("page"))
        assertEquals(32, url.queryParameter("w_rid")?.length)
        assertFalse(requireNotNull(source.search("清风 & rain", 2).getOrNull()).hasMore)
        assertEquals(4, requests.size)
        assertEquals("2", requests.last().url.queryParameter("page"))
        val resolver = AudioResolver(OfflineAudioResolver(mockk<DownloadDao>()), BiliAudioApi(client))
        val spec = DataSpec.Builder().setUri(track.streamUrl.toUri()).setKey(track.id).build()
        assertEquals(audio, resolver.resolveDataSpec(spec).uri.toString())
        assertEquals(7, requests.size)
        assertNull(requests.last().header("Cookie"))
        assertNull(BiliAudioRef.restore(track.id, track.streamUrl + "?foo=1"))
        assertNull(BiliAudioRef.restore("bilibili-BV1abcDE1235", track.streamUrl))
    }

    @Test
    fun aMatchingPublisherIdOutranksAnUnrelatedAccountWithTheSameDisplayName() = runBlocking {
        val namesake = hit.replace("清风", "晴天").replace("乐队", "杰威尔音乐")
        val publisher = namesake.replace(id, "BV1abcDE1235").replace("\"mid\":123", "\"mid\":1745584728")
        results = """{"code":0,"data":{"numPages":1,"result":[$namesake,$publisher]}}"""
        val rows = requireNotNull(source.search("Jay Chou 晴天", 1).getOrNull()).tracks
        assertEquals(listOf("bilibili-BV1abcDE1235", "bilibili-$id"), rows.map { it.id })
        assertTrue(rows.all { it.artist.startsWith("UP 主 ·") })
    }

    @Test
    fun pastingAnIdOrLinkNeverLoadsTheSuppliedAddressOrSendsItToSearch() = runBlocking {
        val song = BiliCatalog.songs.first()
        assertEquals(song.track, source.search(song.bvid, 1).getOrNull()?.tracks?.single())
        assertTrue(requireNotNull(source.search("https://www.bilibili.com.example.org/video/$id", 1).getOrNull()).tracks.isEmpty())
        assertTrue(requireNotNull(source.search("【分享】 https://b23.tv/sample", 1).getOrNull()).tracks.isEmpty())
        assertTrue(requireNotNull(source.search("b23.tv/sample", 1).getOrNull()).tracks.isEmpty())
        assertEquals(id, BiliAudioRef.extractId("【分享】 https://m.bilibili.com/video/$id/?share=456"))
        assertTrue(requests.isEmpty())
        val direct = source.search("https://www.bilibili.com/video/$id/?share=123", 1).getOrNull()
        assertEquals("bilibili-$id", direct?.tracks?.single()?.id)
        assertEquals("https://api.bilibili.com/x/web-interface/view?bvid=$id", requests.single().url.toString())
        assertEquals(direct, source.search(id, 1).getOrNull())
        view = view.replace("\"pay\":0", "\"pay\":1")
        assertTrue(requireNotNull(source.search(id, 1).getOrNull()).tracks.isEmpty())
    }

    @Test
    fun restrictionsAndPublisherChangesAreRecheckedBeforePlayback() {
        val track = JSONObject(results).searchPage(1).tracks.single()
        val ref = requireNotNull(BiliAudioRef.restore(track.id, track.streamUrl))
        val original = view
        val player = BiliAudioApi(client)
        val changed = listOf(
            original.replace("242", "3600"),
            original.replace("\"mid\":123", "\"mid\":124"),
            original.replace("\"pay\":0", "\"pay\":0,\"no_background\":1"),
        )
        for (updated in changed) {
            view = updated
            assertThrows(FileNotFoundException::class.java) { player.resolve(ref) }
        }
        assertTrue(requests.all { it.url.encodedPath.endsWith("/view") })
    }

    @Test
    fun filtersShortClipsPaidMediaAndUnrelatedVideosWithoutConfusingAccessErrorsWithNoResults() = runBlocking {
        val rejected = listOf(
            hit.replace("4:02", "0:25"),
            hit.replace("4:02", "16:00"),
            hit.replace("4:02", "4:65"),
            hit.replace("清风", "翻唱"),
            hit.replace("清风", "试听"),
            hit.replace("193", "31"),
            hit.replace("is_pay\":0", "is_pay\":1"),
            hit.replace(id, "invalid"),
        )
        results = """{"code":0,"data":{"numPages":1,"result":[${rejected.joinToString()}]}}"""
        assertTrue(requireNotNull(source.search("清风", 1).getOrNull()).tracks.isEmpty())
        results = """{"code":0,"data":{"numResults":0}}"""
        assertTrue(requireNotNull(source.search("清风", 1).getOrNull()).tracks.isEmpty())
        results = """{"code":-412}"""
        assertTrue(source.search("清风", 1) is Outcome.Failure)
        results = """{"code":0,"data":{"v_voucher":"unavailable"}}"""
        assertTrue(source.search("清风", 1) is Outcome.Failure)
    }

    @Test
    fun publishedMusicSearchSampleKeepsTheMvAndExcludesReviewsAndVarietyShows() {
        // bilibili-API-collect，docs/search/search_request.md「分类搜索」的《少年》样例，仅保留筛选与展示涉及的字段。
        val sample = requireNotNull(javaClass.getResourceAsStream("/bili-search-sample.json"))
        val response = JSONObject(sample.bufferedReader().use { it.readText() })
        assertEquals(20, response.getJSONObject("data").getJSONArray("result").length())
        val page = response.searchPage(1)
        assertEquals(listOf("bilibili-BV1De411p77r"), page.tracks.map { it.id })
        assertEquals("梦然-《少年》官方版", page.tracks.single().title)
        assertTrue(page.hasMore)
    }

    @Test
    fun publicSearchParametersMatchThePublishedExample() {
        val key = searchKey(img, sub)
        assertEquals("ea1db124af3c7062474693fa704f4ff8", key)
        val fields = mapOf("bar" to "514", "foo" to "114", "zab" to "1919810")
        assertEquals("8f6f2b5b3d485fe1886cec6a0be8c5d4", webParameters(fields, key, 1702204169L)["w_rid"])
    }
}
