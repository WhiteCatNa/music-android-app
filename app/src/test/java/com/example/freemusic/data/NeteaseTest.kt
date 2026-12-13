package com.example.freemusic.data

import android.app.Application
import androidx.core.net.toUri
import androidx.media3.datasource.DataSpec
import com.example.freemusic.data.local.dao.DownloadDao
import com.example.freemusic.data.local.toDomain
import com.example.freemusic.data.local.toEntity
import com.example.freemusic.data.remote.Mp3Duration
import com.example.freemusic.data.remote.NeteaseAudioApi
import com.example.freemusic.data.repository.NeteaseCatalog
import com.example.freemusic.data.repository.eligibleSongs
import com.example.freemusic.di.NetworkModule
import com.example.freemusic.domain.model.NeteaseLink
import com.example.freemusic.domain.model.NeteaseRef
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.getOrNull
import com.example.freemusic.player.AudioResolver
import com.example.freemusic.player.OfflineAudioResolver
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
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
class NeteaseTest {
    private val requests = CopyOnWriteArrayList<Request>()
    private val header = requireNotNull(javaClass.getResourceAsStream("/mp3-header.bin")).use { it.readBytes() }
    private val song = """{"id":123,"duration":75000,"name":"清风","fee":8,"status":1,
        "artists":[{"name":"星野"},{"name":"青山"}],"album":{"name":"夏夜","picUrl":"https://p1.music.126.net/image.jpg"}}"""
    private var details = """{"code":200,"songs":[$song]}"""
    private var results = """{"code":200,"result":{"songs":[{"id":123},{"id":123},{"id":124,"fee":1}]}}"""
    private var playlist = """{"code":200,"result":{"id":3778678,"privacy":0,"tracks":[$song,$song]}}"""
    private var target = "https://m801.music.126.net/public/123.mp3"
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        requests += request
        val response = Response.Builder().code(200).message("OK").protocol(Protocol.HTTP_1_1).request(request)
        val body = when (request.url.encodedPath) {
            "/api/playlist/detail" -> playlist.toResponseBody()
            "/api/search/get/web" -> results.toResponseBody()
            "/api/song/detail" -> details.toResponseBody()
            "/song/media/outer/url" -> {
                response.code(302).header("Location", target)
                "".toResponseBody()
            }
            "/public/123.mp3" -> {
                response.code(206).header("Content-Range", "bytes 0-4095/150378")
                header.toResponseBody("audio/mpeg".toMediaType())
            }
            else -> error("unexpected URL")
        }
        response.body(body).build()
    }.build()
    private val api = NetworkModule.provideNeteaseApi(client)
    private val catalog = NeteaseCatalog(api, Dispatchers.IO)
    private val remote = NeteaseAudioApi(api, client)

    @Test
    fun onlyFetchesMediaAtPlayTimeAndPreservesTheSongAcrossStorageAndSeeks() = runBlocking {
        val track = requireNotNull(catalog.search(" 清风 & 星野 ").getOrNull()).single().toEntity().toDomain()
        assertEquals("星野、青山", track.artist)
        assertEquals("网易云音乐", track.platform)
        assertFalse(track.downloadAllowed)
        assertEquals("cloudmusic://song/123/75000", track.streamUrl)
        assertEquals(2, requests.size)
        assertEquals("清风 & 星野", requests[0].url.queryParameter("s"))
        assertEquals("[123]", requests[1].url.queryParameter("ids"))
        val resolver = AudioResolver(OfflineAudioResolver(mockk<DownloadDao>()), mockk(), remote)
        val spec = DataSpec.Builder().setUri(track.streamUrl.toUri()).setKey(track.id).build()
        assertEquals(target, resolver.resolveDataSpec(spec).uri.toString())
        assertEquals(target, resolver.resolveDataSpec(spec.subrange(3333)).uri.toString())
        assertEquals(5, requests.size)
        assertEquals("bytes=0-16383", requests.last().header("Range"))
        assertTrue(requests.all { it.header("Cookie") == null && it.url.isHttps })
        assertNull(NeteaseRef.restore("netease-124", track.streamUrl))
    }

    @Test
    fun unavailableOrPaidResultsAreNotShownAndRestrictionsAreRechecked() {
        val invalid = listOf(
            song.replace("fee\":8", "fee\":1"),
            song.replace("fee\":8", "fee\":4"),
            song.replace("fee\":8", "unknown\":8"),
            song.replace("75000", "30000"),
            song.replace("清风", "清风试听"),
            song.replace("status\":1", "status\":-1"),
            song.replace("status\":1", "freeTrialInfo\":{}"),
            song.replace("status\":1", "privilege\":{\"pl\":0}"),
        )
        for (item in invalid) {
            details = """{"code":200,"songs":[$item]}"""
            assertTrue(JSONObject(details).eligibleSongs().isEmpty())
            assertThrows(FileNotFoundException::class.java) { remote.resolve(NeteaseRef(123, 75000)) }
        }
        assertTrue(requests.all { it.url.encodedPath == "/api/song/detail" })
    }

    @Test
    fun rejectsRedirectsOutsideTheMusicCdnBeforeOpeningThem() {
        target = "https://music.126.net.example.org/public/123.mp3"
        assertThrows(FileNotFoundException::class.java) { remote.resolve(NeteaseRef(123, 75000)) }
        assertEquals(2, requests.size)
    }

    @Test
    fun upgradesLegacyCdnRedirectsToHttpsAndDeniesCustomPortsOrUserInfo() {
        val expected = target
        target = expected.replace("https:", "http:") + "#fragment"
        assertEquals(expected, remote.resolve(NeteaseRef(123, 75000)))
        for (invalid in listOf(
            expected.replace(".net/", ".net:8443/"),
            expected.replace("m801", "user@m801"),
            expected.replace("m801", "user:pass@m801"),
            expected.replace("https:", "http:").replace(".net/", ".net:8080/"),
        )) {
            target = invalid
            assertThrows(FileNotFoundException::class.java) { remote.resolve(NeteaseRef(123, 75000)) }
        }
        assertTrue(requests.all { it.url.isHttps && it.url.port == 443 })
        assertEquals(1, requests.count { it.url.host == "m801.music.126.net" })
    }

    private fun largeTag(): ByteArray = ByteArray(16_384).apply {
        "ID3".toByteArray().copyInto(this)
        this[3] = 4
        this[7] = 8 // 131072 字节的图文标签
    }

    private fun withCover(
        first: ByteArray = largeTag(),
        secondRange: String = "bytes 131082-133129/281416",
        etag: String = "\"fixed\"",
        secondStatus: Int = 206,
        payload: ByteArray = header.copyOfRange(44, 44 + 2048),
    ): NeteaseAudioApi {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request
            val response = Response.Builder().code(206).message("OK").protocol(Protocol.HTTP_1_1).request(request)
            val bytes = if (request.header("Range") == "bytes=0-16383") {
                response.header("Content-Range", "bytes 0-16383/281416").header("ETag", "\"fixed\"")
                first
            } else {
                response.code(secondStatus).header("Content-Range", secondRange).header("ETag", etag)
                payload
            }
            response.body(bytes.toResponseBody("audio/mpeg".toMediaType())).build()
        }.build()
        return NeteaseAudioApi(api, client)
    }

    @Test
    fun usesOneSmallSecondRangeAfterEmbeddedArtWithoutTransferringTheArtwork() {
        val url = withCover().resolve(NeteaseRef(123, 75000))
        assertEquals("https://music.163.com/song/media/outer/url?id=123.mp3", url)
        assertEquals(listOf(null, "bytes=0-16383", "bytes=131082-133129"), requests.map { it.header("Range") })
        assertEquals("\"fixed\"", requests.last().header("If-Range"))
        assertEquals("identity", requests.last().header("Accept-Encoding"))
    }

    @Test
    fun rejectsSwappedMismatchedAndTruncatedResponsesAfterTheTag() {
        for (service in listOf(
            withCover(secondRange = "bytes 131082-133129/281417"),
            withCover(secondRange = "bytes 131081-133128/281416"),
            withCover(secondRange = "bytes 131082-133130/281416"),
            withCover(etag = "\"other\""),
            withCover(secondStatus = 200),
            withCover(secondStatus = 302),
            withCover(payload = ByteArray(2048)),
        )) {
            assertThrows(FileNotFoundException::class.java) { service.resolve(NeteaseRef(123, 75000)) }
        }
    }

    @Test
    fun invalidOrHugeId3HeadersDoNotFetchAnotherRange() {
        val footerTag = largeTag().apply { this[5] = 16 }
        assertEquals(131092, Mp3Duration.audioOffset(footerTag))
        for (tag in listOf(
            largeTag().apply { this[3] = 5 },
            largeTag().apply { this[5] = 1 },
            largeTag().apply { this[7] = -1 },
            largeTag().apply { this[6] = 16 },
        )) {
            assertNull(Mp3Duration.audioOffset(tag))
            assertThrows(FileNotFoundException::class.java) { withCover(tag).resolve(NeteaseRef(123, 75000)) }
        }
        assertTrue(requests.none { it.header("If-Range") != null })
    }

    @Test
    fun chartMayOnlySupplyPublicUnrestrictedCandidatesWithNoAudioPrefetch() = runBlocking {
        assertEquals("清风", catalog.featured().getOrNull()?.single()?.title)
        assertEquals("3778678", requests.single().url.queryParameter("id"))
        playlist = playlist.replace("fee\":8", "fee\":1")
        assertTrue(requireNotNull(catalog.featured().getOrNull()).isEmpty())
        playlist = playlist.replace("privacy\":0", "privacy\":1")
        assertTrue(catalog.featured() is Outcome.Failure)
        assertTrue(requests.all { it.url.encodedPath == "/api/playlist/detail" })
    }

    @Test
    fun shareLinksFetchTheRightTrackOrPublicPlaylistWithoutPassingShareParameters() = runBlocking {
        val url = "https://y.music.163.com/m/song?userid=998&id=123&share=abc"
        assertEquals("https://music.163.com/song?id=123", NeteaseLink.parse(url)?.canonical)
        assertEquals("netease-123", catalog.search(url).getOrNull()?.single()?.id)
        assertEquals("[123]", requests.single().url.queryParameter("ids"))
        assertTrue(requireNotNull(catalog.search("https://music.163.com/song?id=456").getOrNull()).isEmpty())
        val link = "https://music.163.com/#/playlist?id=3778678&share=abc"
        assertEquals("清风", catalog.search(link).getOrNull()?.single()?.title)
        assertEquals("50", requests.last().url.queryParameter("n"))
        assertTrue(requests.all { it.url.host == "music.163.com" && !it.url.toString().contains("share") })
        assertTrue(catalog.search("https://music.163.com/playlist?id=987") is Outcome.Failure)
        playlist = playlist.replace("privacy\":0", "privacy\":10")
        assertTrue(catalog.search(link) is Outcome.Failure)
    }

    @Test
    fun keywordPagingCountsRawItemsAndQueriesOnlyVisibleSongDetails() = runBlocking {
        results = """{"code":200,"result":{"songCount":31,"songs":[{"id":123,"fee":1}]}}"""
        val first = requireNotNull(catalog.page("周董", 1).getOrNull())
        assertTrue(first.hasMore)
        assertTrue(first.tracks.isEmpty())
        assertEquals("0", requests.single().url.queryParameter("offset"))
        results = """{"code":200,"result":{"songCount":31,"songs":[{"id":123}]}}"""
        val second = requireNotNull(catalog.page("周董", 2).getOrNull())
        assertFalse(second.hasMore)
        assertEquals("清风", second.tracks.single().title)
        assertEquals("30", requests[1].url.queryParameter("offset"))
        assertEquals("30", requests[1].url.queryParameter("limit"))
        assertEquals("[123]", requests[2].url.queryParameter("ids"))
        assertTrue(requests.none { it.url.encodedPath.contains("outer") })
    }

    @Test
    fun expandsOnlyThePublicSnapshotInOrderAndNeverRequestsSuppressedTracks() = runBlocking {
        val url = "https://music.163.com/playlist?id=12&userId=58"
        val rows = (1..51).map { song.replace("\"id\":123", "\"id\":$it") }.toMutableList()
        rows[0] = rows[0].replace("\"fee\":8", "\"fee\":1")
        playlist = """{"code":200,"result":{"id":12,"name":" 夜听 ","privacy":0,"trackCount":51,
            "tracks":[${rows.joinToString()}],"trackIds":[{"id":999}]},"privileges":[{"id":2,"pl":0}]}"""
        val first = requireNotNull(catalog.page(url, 1).getOrNull())
        assertTrue(first.hasMore)
        assertEquals("夜听", first.name)
        assertEquals((3..50).map { "netease-$it" }, first.tracks.map { it.id })
        val next = requireNotNull(catalog.page(url, 2).getOrNull())
        assertFalse(next.hasMore)
        assertEquals((3..51).map { "netease-$it" }, next.tracks.map { it.id })
        playlist = playlist.replace("\"privacy\":0", "\"privacy\":1")
        assertTrue(catalog.page(url, 2) is Outcome.Failure)
        assertEquals(listOf("50", "100", "100"), requests.map { it.url.queryParameter("n") })
        assertTrue(requests.all { it.url.encodedPath == "/api/playlist/detail" && !it.url.toString().contains("userId") })
    }

    @Test
    fun shortPlaylistAndIllegalPageNumbersDoNotCauseMoreRequests() = runBlocking {
        val link = "https://music.163.com/playlist?id=3778678"
        playlist = playlist.replace("\"privacy\":0", "\"privacy\":0,\"trackCount\":10000")
        assertFalse(requireNotNull(catalog.page(link, 1).getOrNull()).hasMore)
        for (page in listOf(-10, 0, 7, Int.MAX_VALUE)) {
            assertTrue(requireNotNull(catalog.page(link, page).getOrNull()).tracks.isEmpty())
        }
        assertTrue(requireNotNull(catalog.page("https://music.163.com/song?id=123", 2).getOrNull()).tracks.isEmpty())
        assertTrue(requireNotNull(catalog.page("晴天", 11).getOrNull()).tracks.isEmpty())
        assertEquals(1, requests.size)
    }

    @Test
    fun artistAndTitleOutrankNamesakesButDoNotDropAlternateVersions() = runBlocking {
        val cover = song.replace("清风", "晴天")
        val primary = cover.replace("星野", "周杰伦").replace("123", "125")
        val other = song.replace("星野", "周杰伦").replace("123", "126")
        details = """{"code":200,"songs":[$cover,$other,$primary]}"""
        results = """{"code":200,"result":{"songs":[{"id":126},{"id":123},{"id":125}]}}"""
        val ids = catalog.search("周董 晴天").getOrNull()?.map { it.id }
        assertEquals(listOf("netease-125", "netease-123", "netease-126"), ids)
        assertEquals("周杰伦 晴天", requests.first().url.queryParameter("s"))
    }

    @Test
    fun malformedLinksNeverTriggerRequests() = runBlocking {
        for (link in listOf(
            "https://music.163.com.invalid/song?id=123",
            "https://music.163.com@invalid.org/song?id=123",
            "https://music.163.com/song?id=123&id=456",
            "https://music.163.com/song?id=-2",
            "https://music.163.com/song?id=1%262",
            "https://music.163.com/song?id=1234567890123456789",
            "https://163cn.tv/x",
        )) {
            assertNull(NeteaseLink.parse(link))
            assertTrue(requireNotNull(catalog.search(link).getOrNull()).isEmpty())
        }
        assertTrue(requests.isEmpty())
    }

    @Test
    fun distinguishesEmptyCatalogFromFailedRequests() = runBlocking {
        assertTrue(requireNotNull(catalog.search("https://example.org/").getOrNull()).isEmpty())
        assertTrue(requireNotNull(catalog.search("b23.tv/test").getOrNull()).isEmpty())
        assertTrue(requireNotNull(catalog.search("BV1ua411p7iA").getOrNull()).isEmpty())
        assertTrue(requests.isEmpty())
        results = """{"code":200,"result":{"songCount":0}}"""
        assertTrue(requireNotNull(catalog.search("空").getOrNull()).isEmpty())
        results = """{"code":403}"""
        assertTrue(catalog.search("空") is Outcome.Failure)
    }

    @Test
    fun acceptsEncodedMp3ButRejectsTruncatedOrShortPreviewAndNonAudio() {
        assertTrue(Mp3Duration.matches(header, 150378, 75000))
        assertFalse(Mp3Duration.matches(header, 150378, 209000))
        assertFalse(Mp3Duration.matches(header, 60000, 75000))
        assertFalse(Mp3Duration.matches(ByteArray(4096), 150378, 75000))
        assertFalse(Mp3Duration.matches(header, -1, 75000))
    }
}
