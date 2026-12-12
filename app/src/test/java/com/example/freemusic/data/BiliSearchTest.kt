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
import com.example.freemusic.domain.model.BiliLink
import com.example.freemusic.domain.model.MusicShare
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
    private var publications = """{"code":0,"data":{"page":{"pn":1,"ps":30,"count":61},"list":{"vlist":[
        ${hit.replace("duration", "length")},${hit.replace(id, "BV1abcDE5555").replace("\"mid\":123", "\"mid\":456")},
        ${hit.replace(id, "BV1abcDE4444").replace("清风", "翻唱")}]}}}"""
    private val entry = """{"type":2,"page":1,"attr":0,"bvid":"$id","title":"乐队《清风》官方 MV","duration":242,
        "upper":{"mid":123,"name":"乐队"},"link":"https://example.org/never"}"""
    private var folder = """{"code":0,"data":{"info":{"id":123456,"state":0,"attr":0,"title":"夜间听歌"},
        "medias":[$entry,$entry],"has_more":true}}"""
    private val album = """{"code":0,"data":{"bvid":"$id","owner":{"mid":123,"name":"乐队"},"state":0,"rights":{"pay":0},
        "title":"清风 · 完整专辑","tid":193,"duration":1000,"cid":321,"videos":5,"pages":[
        {"page":1,"cid":321,"part":"序曲","duration":153},
        {"page":2,"cid":322,"part":"《夏夜》","duration":242},
        {"page":3,"cid":323,"part":"录制片段","duration":200},
        {"page":4,"cid":324,"part":"独白","duration":47},
        {"page":5,"cid":325,"part":"P5","duration":358}]}}"""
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
            "/x/v3/fav/resource/list" -> folder
            "/x/space/wbi/arc/search" -> publications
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
    fun publisherLookupsUseOnlyMatchingAccountsAndNeverIncludePageTrackingFields() = runBlocking {
        val url = "https://space.bilibili.com/123/upload/video?share=test"
        assertEquals("UID123", BiliLink.parse(url)?.canonical)
        assertEquals("UID123", BiliLink.parse("https://space.bilibili.com/123")?.canonical)
        val page = requireNotNull(source.search(url, 1).getOrNull())
        assertEquals("乐队 · 音乐投稿", page.collection)
        assertEquals(listOf("bilibili-$id"), page.tracks.map { it.id })
        assertTrue(page.hasMore)
        assertEquals(3, requests.size)
        assertEquals("/x/space/wbi/arc/search", requests.last().url.encodedPath)
        assertEquals("123", requests.last().url.queryParameter("mid"))
        assertEquals(32, requests.last().url.queryParameter("w_rid")?.length)
        assertFalse(requests.last().url.toString().contains("share"))
        publications = publications.replace("\"pn\":1", "\"pn\":3")
        val last = requireNotNull(source.search("UID123 清风", 3).getOrNull())
        assertFalse(last.hasMore)
        assertEquals("3", requests.last().url.queryParameter("pn"))
        assertEquals("清风", requests.last().url.queryParameter("keyword"))
        assertEquals(4, requests.size)
        assertTrue(source.search("UID123", 1) is Outcome.Failure)
    }

    @Test
    fun publicFoldersUseOnlyTheNumericIdAndFetchMusicOnePageAtATime() = runBlocking {
        val url = "https://space.bilibili.com/998/favlist?fid=123456&ftype=create&share=abc"
        assertEquals("ml123456", BiliLink.parse(url)?.canonical)
        val first = requireNotNull(source.search(url, 1).getOrNull())
        assertEquals("夜间听歌", first.collection)
        assertTrue(first.hasMore)
        val track = first.tracks.single()
        assertEquals("bilibili-$id", track.id)
        assertEquals("UP 主 · 乐队", track.artist)
        val second = "https://www.bilibili.com/medialist/play/ml123456?business=space"
        assertEquals(first, source.search(second, 2).getOrNull())
        assertFalse(requireNotNull(source.search("ML123456", 50).getOrNull()).hasMore)
        assertEquals(listOf("1", "2", "50"), requests.map { it.url.queryParameter("pn") })
        for (request in requests) {
            assertEquals("api.bilibili.com", request.url.host)
            assertEquals("/x/v3/fav/resource/list", request.url.encodedPath)
            assertEquals("123456", request.url.queryParameter("media_id"))
            assertEquals("3", request.url.queryParameter("tid"))
            assertNull(request.header("Cookie"))
            assertFalse(request.url.toString().contains("share"))
        }
        assertEquals(audio, BiliAudioApi(client).resolve(requireNotNull(BiliAudioRef.restore(track.id, track.streamUrl))).primary)
    }

    @Test
    fun customPublicFoldersReadThePrivacyBitAndKeepItemStatusSeparate() = runBlocking {
        val original = folder
        val hidden = entry.replace(id, "BV1abcDE1235").replace("\"attr\":0", "\"attr\":1")
        for (flags in listOf(0, 2, 22, 54)) {
            folder = original.replaceFirst("\"attr\":0", "\"attr\":$flags").replace("$entry,$entry", "$entry,$hidden")
            val page = requireNotNull(source.search("ml123456", 1).getOrNull()) { "flags=$flags" }
            assertEquals("夜间听歌", page.collection)
            assertEquals(listOf("bilibili-$id"), page.tracks.map { it.id })
        }
        assertTrue(requests.all { it.header("Cookie") == null && it.url.encodedPath.endsWith("fav/resource/list") })
    }

    @Test
    fun privateOrInvalidFolderFlagsCannotBeCoercedToPublic() = runBlocking {
        val original = folder
        for (flags in listOf("1", "3", "23", "55", "-2", "0.5", "null", "4294967296", "true", "\"bad\"")) {
            folder = original.replaceFirst("\"attr\":0", "\"attr\":$flags")
            assertTrue("flags=$flags", source.search("ml123456", 1) is Outcome.Failure)
        }
        folder = original.replaceFirst("\"attr\":0,", "")
        assertTrue(source.search("ml123456", 1) is Outcome.Failure)
        folder = original.replaceFirst("\"state\":0", "\"state\":0.5")
        assertTrue(source.search("ml123456", 1) is Outcome.Failure)
    }

    @Test
    fun currentFolderLinksKeepOnlyTheListIdAndIgnoreIndividualVideoParameters() = runBlocking {
        val url = "https://www.bilibili.com/list/ml123456?bvid=BV1abcDE5555&spm_id_from=123"
        assertEquals("ml123456", MusicShare.fromIntent("分享歌单 $url"))
        assertEquals("ml123456", BiliLink.parse("https://m.bilibili.com/list/ml123456/")?.canonical)
        assertEquals("夜间听歌", source.search(url, 1).getOrNull()?.collection)
        val request = requests.single()
        assertEquals("123456", request.url.queryParameter("media_id"))
        assertNull(request.url.queryParameter("bvid"))
        assertFalse(request.url.toString().contains("spm"))
        assertNull(MusicShare.fromIntent("https://www.bilibili.com.invalid/list/ml123456"))
        assertNull(BiliLink.parse("https://www.bilibili.com/list/ml123456/more"))
    }

    @Test
    fun privateDeletedOrWrongFoldersAreRejectedAndHiddenItemsNeverBecomeTracks() = runBlocking {
        val original = folder
        for (bad in listOf(
            original.replaceFirst("\"attr\":0", "\"attr\":1"),
            original.replaceFirst("\"attr\":0", "\"attr\":22,\"is_private\":true"),
            original.replaceFirst("\"state\":0", "\"state\":-1"),
            original.replace("123456", "654321"),
            """{"code":-403}""",
        )) {
            folder = bad
            assertTrue(source.search("ml123456", 1) is Outcome.Failure)
        }
        val invalid = listOf(
            entry.replace("\"page\":1", "\"page\":3"),
            entry.replace("\"type\":2", "\"type\":21"),
            entry.replace("\"attr\":0", "\"attr\":9"),
            entry.replace("\"attr\":0", "\"attr\":0.25"),
            entry.replace("\"attr\":0", "\"attr\":0,\"is_self_view\":true"),
            entry.replace("242", "31"),
            entry.replace("乐队《清风》官方 MV", "街景"),
            entry.replace("官方 MV", "翻唱"),
            entry.replace("\"type\":2", "\"type\":2,\"is_pay\":1"),
        )
        folder = original.replace("$entry,$entry", invalid.joinToString())
        assertTrue(requireNotNull(source.search("ml123456", 1).getOrNull()).tracks.isEmpty())
        assertTrue(requests.all { it.url.encodedPath.endsWith("fav/resource/list") })
    }

    @Test
    fun albumLinksExposeNamedSongsAndResolveOnlyTheSelectedCidAfterStorage() = runBlocking {
        view = album
        val all = requireNotNull(source.search(id, 1).getOrNull())
        assertEquals(listOf("序曲", "《夏夜》"), all.tracks.map { it.title })
        assertEquals("清风 · 完整专辑", all.collection)
        val url = "https://www.bilibili.com/video/$id/?share=secret&p=2"
        assertEquals("$id?p=2", BiliLink.parse(url)?.canonical)
        val found = requireNotNull(source.search(url, 1).getOrNull())
        val track = found.tracks.single().toEntity().toDomain()
        assertEquals(all.tracks.last(), track)
        assertEquals("https://www.bilibili.com/video/$id/?p=2", track.licenseUrl)
        assertFalse(track.downloadAllowed)
        assertNull(BiliAudioRef.restore(all.tracks.first().id, track.streamUrl))
        assertNull(BiliAudioRef.restore(track.id, track.streamUrl + "?extra"))
        assertTrue(requests.all { it.url.encodedPath.endsWith("/view") })
        val audioTrack = requireNotNull(BiliAudioRef.restore(track.id, track.streamUrl))
        val stream = BiliAudioApi(client).resolve(audioTrack)
        assertEquals(audio, stream.primary)
        assertEquals("322", requests.last().url.queryParameter("cid"))
        assertEquals(track.licenseUrl, requests.last().header("Referer"))
        assertTrue(requests.none { it.url.toString().contains("secret") })
    }

    @Test
    fun changedOrderDurationOrPermissionNeverFallsBackToTheFirstPart() = runBlocking {
        view = album
        val track = requireNotNull(source.search("$id?p=2", 1).getOrNull()).tracks.single()
        val ref = requireNotNull(BiliAudioRef.restore(track.id, track.streamUrl))
        for (bad in listOf(
            album.replace("322", "320"),
            album.replace("322", "321"),
            album.replace("242", "241"),
            album.replace("\"page\":2", "\"page\":1"),
            album.replace("完整专辑", "演唱会片段"),
            album.replace("\"pay\":0", "\"pay\":0,\"no_background\":1"),
            album.replace("\"page\":2", "\"page\":2,\"is_pay\":1"),
            album.replace("193", "31"),
        )) {
            view = bad
            assertThrows(FileNotFoundException::class.java) { BiliAudioApi(client).resolve(ref) }
        }
        assertTrue(requests.all { it.url.encodedPath.endsWith("/view") })
    }

    @Test
    fun invalidPartsAndFoldersNeverTriggerAnotherSearchOrOpenPastedAddresses() = runBlocking {
        for (bad in listOf(
            "$id?p=0",
            "$id?p=2&p=3",
            "$id?p=201",
            "$id?p=2%26x",
            "https://space.bilibili.com.invalid/99/favlist?fid=123",
            "https://space.bilibili.com/99/favlist?fid=12&fid=34",
            "https://www.bilibili.com/medialist/play/ml0",
        )) {
            assertNull(BiliLink.parse(bad))
            assertTrue(requireNotNull(source.search(bad, 1).getOrNull()).tracks.isEmpty())
        }
        assertTrue(requests.isEmpty())
        assertTrue(requireNotNull(source.search("$id?p=2", 1).getOrNull()).tracks.isEmpty())
        assertTrue(BiliCatalog.matches(BiliCatalog.songs.first().bvid + "?p=2").isEmpty())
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
