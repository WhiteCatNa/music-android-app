package com.example.freemusic.data

import android.app.Application
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.example.freemusic.data.local.toDomain
import com.example.freemusic.data.local.toEntity
import com.example.freemusic.data.remote.AudioAccess
import com.example.freemusic.data.remote.BiliAudioApi
import com.example.freemusic.data.remote.BiliSearchSession
import com.example.freemusic.data.remote.Mp4Header
import com.example.freemusic.data.repository.BiliSearch
import com.example.freemusic.di.NetworkModule
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliLink
import com.example.freemusic.domain.model.BiliMusicRef
import com.example.freemusic.domain.model.BiliSource
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.getOrNull
import com.example.freemusic.player.AudioDataSource
import com.example.freemusic.player.AudioResolver
import com.example.freemusic.player.OfflineAudioResolver
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class BiliMusicTest {
    private val file = requireNotNull(javaClass.getResourceAsStream("/silent-native.m4a")).use { it.readBytes() }
    private val item = """{"id":123,"uid":789,"title":"海风","duration":96,"author":"星野","uname":"星野工作室",
        "statistic":{"sid":123},"attr":0,"limit":0,"limitdesc":""}"""
    private val music = """{"code":0,"data":$item}"""
    private val original = "https://a.bilivideo.com/ugaxcode/123-192k.m4a"
    private val mirror = original.replace("a.bilivideo", "b.bilivideo")
    private val reply = """{"code":0,"data":{"sid":123,"type":1,"size":${file.size},"cdns":["$original","$mirror"]}}"""
    private var info = music
    private var manifest = reply
    private var firstStatus = 206
    private val ref = BiliMusicRef(123, 789, 96)
    private val requests = CopyOnWriteArrayList<Request>()
    private var menu = """{"code":0,"data":{"curPage":1,"pageCount":2,"pageSize":30,"data":[$item,$item,
        ${item.replace("limit\":0", "limit\":1")},${item.replace("96", "30")}]}}"""

    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val req = chain.request()
        requests += req
        val response = Response.Builder().protocol(Protocol.HTTP_1_1).message("test").code(200).request(req)
        val body = when (req.url.encodedPath) {
            "/audio/music-service-c/web/song/info" -> info.toResponseBody()
            "/audio/music-service-c/web/song/of-menu" -> menu.toResponseBody()
            "/audio/music-service-c/web/url" -> manifest.toResponseBody()
            "/ugaxcode/123-192k.m4a" -> {
                val range = requireNotNull(req.header("Range")).removePrefix("bytes=")
                val (start, end) = range.split('-').map { it.toInt() }
                response.code(if (req.url.host.startsWith("a.")) firstStatus else 206)
                response.header("Content-Range", "bytes $range/${file.size}")
                file.copyOfRange(start, end + 1).toResponseBody("audio/mp4".toMediaType())
            }
            else -> error("Unrecognized request")
        }
        response.body(body).build()
    }.build()
    private val search = NetworkModule.provideBiliSearchApi(client)
    private val source = BiliSearch(search, BiliSearchSession(search), Dispatchers.IO)
    private val api = BiliAudioApi(client)

    @Test
    fun sharedAudioSongRoundTripsAndRevalidatesTheNativeM4aWithTwoSmallRanges() = runBlocking {
        val link = "https://www.bilibili.com/audio/au123/?share=abc"
        assertEquals("au123", BiliLink.parse(link)?.canonical)
        val song = requireNotNull(source.search(link, 1).getOrNull()).tracks.single().toEntity().toDomain()
        assertEquals("海风", song.title)
        assertEquals(ref.page, song.licenseUrl)
        assertFalse(song.downloadAllowed)
        assertTrue(song.isBiliAudio)
        assertEquals(ref, BiliSource.restore(song.id, song.streamUrl))
        assertNull(BiliSource.restore("bilibili-au124", song.streamUrl))
        assertNull(BiliSource.restore(song.id, song.streamUrl + "?extra"))
        assertEquals(1, requests.size)
        val result = api.resolve(ref)
        assertEquals(original, result.primary)
        assertEquals(mirror, result.backup)
        assertEquals(file.size.toLong(), result.size)
        val reads = requests.mapNotNull { it.header("Range") }
        assertEquals(listOf("bytes=0-4095", "bytes=24860-25585"), reads)
        assertTrue(requests.all { it.url.isHttps && it.header("Cookie") == null && !it.url.toString().contains("share") })
    }

    @Test
    fun menuLinksFetchMetadataOnlyAndRejectDuplicateAndRestrictedItems() = runBlocking {
        val link = "https://www.bilibili.com/audio/am998?other=1"
        assertEquals("am998", BiliLink.parse(link)?.canonical)
        val page = requireNotNull(source.search(link, 1).getOrNull())
        assertTrue(page.hasMore)
        assertEquals(ref.id, page.tracks.single().id)
        assertEquals("998", requests.single().url.queryParameter("sid"))
        assertEquals("30", requests.single().url.queryParameter("ps"))
        menu = menu.replace("curPage\":1", "curPage\":2")
        assertFalse(requireNotNull(source.search("am998", 2).getOrNull()).hasMore)
        assertTrue(source.search("am998", 1) is Outcome.Failure)
        assertTrue(requests.all { it.url.encodedPath.endsWith("of-menu") })
    }

    @Test
    fun subscriptionLimitsOrChangingOwnerStopBeforeAnyStreamRequest() {
        for (bad in listOf(
            music.replace("789", "111"),
            music.replace("96", "95"),
            music.replace("limit\":0", "limit\":1"),
            music.replace("attr\":0", "attr\":1"),
            music.replace("limitdesc\":\"\"", "limitdesc\":\"restricted\""),
            """{"code":72010027}""",
        )) {
            info = bad
            assertThrows(FileNotFoundException::class.java) { api.resolve(ref) }
        }
        assertTrue(requests.all { it.url.encodedPath.endsWith("/song/info") })
    }

    @Test
    fun previewDrmInsecureHostsAndOtherMediaAreNotOpened() {
        for (bad in listOf(
            reply.replace("type\":1", "type\":-1"),
            reply.replace("type\":1", "type\":1,\"is_preview\":1"),
            reply.replace("type\":1", "type\":1,\"is_drm\":true"),
            reply.replace("123", "111"),
            reply.replace("https:", "http:"),
            reply.replace("bilivideo.com", "bilivideo.com.invalid"),
            reply.replace("m4a", "mp4"),
            reply.replace("https://", "https://user@"),
        )) {
            manifest = bad
            assertThrows(FileNotFoundException::class.java) { api.resolve(ref) }
        }
        assertTrue(requests.all { it.url.host == "www.bilibili.com" })
    }

    @Test
    fun validatesMovieAndAudioTimesAndHandlesBrokenBoxLengths() {
        val start = requireNotNull(Mp4Header(file.copyOf(4096)).afterMedia())
        val movie = file.copyOfRange(start, file.size)
        assertTrue(Mp4Header(movie).matchesDuration(96))
        assertFalse(Mp4Header(movie).matchesDuration(30))
        assertFalse(Mp4Header(movie.copyOf(77)).matchesDuration(96))
        assertFalse(Mp4Header(movie.copyOf().apply { this[0] = -1 }).matchesDuration(96))
        val dash = requireNotNull(javaClass.getResourceAsStream("/silent-aac.m4s")).use { it.readBytes().copyOf(1024) }
        assertTrue(Mp4Header(dash).isAudio())
    }

    @Test
    fun onlyNetworkFailuresMayUseTheMirrorAndActualStreamMustKeepItsLength() {
        firstStatus = 403
        assertEquals(AudioStatus.RESTRICTED, assertThrows(AudioAccess::class.java) { api.resolve(ref) }.status)
        assertTrue(requests.none { it.url.host == "b.bilivideo.com" })
        firstStatus = 503
        assertEquals(mirror, api.resolve(ref).primary)
        firstStatus = 206
        val upstream = mockk<DataSource>(relaxed = true)
        every { upstream.open(any()) } returns file.size.toLong() - 1
        val resolver = AudioResolver(OfflineAudioResolver(mockk()), api)
        val data = AudioDataSource(upstream, resolver)
        val spec = DataSpec.Builder().setUri(ref.searchUri).setKey(ref.id).build()
        assertThrows(IOException::class.java) { data.open(spec) }
    }
}
