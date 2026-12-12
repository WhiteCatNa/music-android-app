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
