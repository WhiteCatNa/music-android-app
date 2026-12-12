package com.example.freemusic.data

import android.app.Application
import androidx.core.net.toUri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.example.freemusic.data.local.dao.DownloadDao
import com.example.freemusic.data.remote.BiliAudioApi
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.player.AudioDataSource
import com.example.freemusic.player.AudioResolver
import com.example.freemusic.player.OfflineAudioResolver
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.FileNotFoundException
import java.net.SocketTimeoutException

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class BiliAudioApiTest {
    private val song = BiliCatalog.songs.first()
    private val requests = mutableListOf<Request>()
    private val view = """{"code":0,"data":{"bvid":"${song.bvid}","state":0,"duration":307,
        "rights":{"pay":0},"owner":{"mid":1745584728},"cid":123}}"""
    private val low = """{"id":30216,"base_url":"https://a.bilivideo.cn:4483/test-30216.m4s",
        "mime_type":"audio/mp4","codecs":"mp4a.40.5"}"""
    private val normal = """{"id":30232,"baseUrl":"https://a.bilivideo.com/test-30232.m4s",
        "mimeType":"audio/mp4","codecs":"mp4a.40.2"}"""
    private val manifest = """{"code":0,"data":{"timelength":307613,"is_preview":0,"dash":{"duration":307,
        "video":[{"baseUrl":"https://a.bilivideo.com/picture.m4s"}],"audio":[$normal,$low]}}}"""

    private fun api(info: String = view, playback: String = manifest): BiliAudioApi {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request
            assertEquals("https", request.url.scheme)
            assertEquals("api.bilibili.com", request.url.host)
            if (!request.url.encodedPath.endsWith("/nav")) assertEquals(song.bvid, request.url.queryParameter("bvid"))
            assertEquals(null, request.header("Cookie"))
            val body = when (request.url.encodedPath) {
                "/x/web-interface/view" -> info
                "/x/web-interface/nav" ->
                    """{"code":-101,"data":{"wbi_img":{
                    "img_url":"https://i/7cd084941338484aae1ad9425b84077c.png",
                    "sub_url":"https://i/4932caff0ff746eab6f01bf08b70ac45.png"}}}"""
                "/x/player/wbi/playurl" -> {
                    assertEquals(32, request.url.queryParameter("w_rid")?.length)
                    assertTrue(requireNotNull(request.url.queryParameter("wts")).toLong() > 0)
                    assertEquals("16", request.url.queryParameter("fnval"))
                    assertEquals("123", request.url.queryParameter("cid"))
                    playback
                }
                else -> error("Unexpected request ${request.url}")
            }
            Response.Builder().protocol(Protocol.HTTP_1_1).code(200).message("OK").request(request).body(body.toResponseBody()).build()
        }.build()
        return BiliAudioApi(client)
    }

    @Test
    fun lowestStandardAacIsResolvedOnceAcrossSeeksAndNeverStoredInTrack() {
        val resolver = AudioResolver(OfflineAudioResolver(mockk<DownloadDao>()), api())
        val track = song.track
        val spec = DataSpec.Builder().setUri(track.streamUrl.toUri()).setKey(track.id).build()
        assertTrue(requests.isEmpty())
        val chosen = resolver.resolveDataSpec(spec)
        assertEquals("https://a.bilivideo.cn:4483/test-30216.m4s", chosen.uri.toString())
        assertEquals(track.licenseUrl, chosen.httpRequestHeaders["Referer"])
        val seek = resolver.resolveDataSpec(spec.subrange(8192))
        assertEquals(chosen.uri, seek.uri)
        assertEquals(8192, seek.position)
        assertEquals(3, requests.size)
        assertFalse(track.streamUrl.contains("bilivideo"))
    }

    @Test
    fun normalAacWorksWhenTheLowerRateIsMissing() {
        val audio = api(playback = manifest.replace(",$low", "")).resolve(song.ref)
        assertEquals("https://a.bilivideo.com/test-30232.m4s", audio.primary)
    }

    private fun mirrors(): String {
        val urls = """"backup_url":["https://example.org/invalid.m4s","https://b.bilivideo.com/test-30216.m4s"],"""
        return manifest.replace(low, low.replace("{", "{$urls"))
    }

    @Test
    fun retriesTheSameAudioOnlyOnNetworkFailureAndKeepsTheRangeForSeeks() {
        val resolver = AudioResolver(OfflineAudioResolver(mockk<DownloadDao>()), api(playback = mirrors()))
        val requests = mutableListOf<DataSpec>()
        val upstream = mockk<DataSource>(relaxed = true)
        every { upstream.open(capture(requests)) } throws SocketTimeoutException() andThen 500L andThen 250L
        val source = AudioDataSource(upstream, resolver)
        val spec = DataSpec.Builder().setUri(song.track.streamUrl.toUri()).setKey(song.track.id).build()
        assertEquals(500L, source.open(spec.subrange(500)))
        source.close()
        assertEquals(250L, source.open(spec.subrange(750)))
        assertEquals(listOf(500L, 500L, 750L), requests.map { it.position })
        assertEquals(listOf("a.bilivideo.cn", "b.bilivideo.com", "b.bilivideo.com"), requests.map { it.uri.host })
        assertTrue(requests.all { it.httpRequestHeaders["Referer"] == song.track.licenseUrl })
        assertEquals(3, this.requests.size)
    }

    @Test
    fun accessDeniedNeverTriggersAConnectionToTheBackup() {
        val resolver = AudioResolver(OfflineAudioResolver(mockk<DownloadDao>()), api(playback = mirrors()))
        val upstream = mockk<DataSource>(relaxed = true)
        val spec = DataSpec.Builder().setUri(song.track.streamUrl.toUri()).setKey(song.track.id).build()
        every { upstream.open(any()) } throws HttpDataSource.InvalidResponseCodeException(
            403,
            "Forbidden",
            null,
            emptyMap(),
            spec,
            byteArrayOf(),
        )
        assertThrows(HttpDataSource.InvalidResponseCodeException::class.java) { AudioDataSource(upstream, resolver).open(spec) }
        verify(exactly = 1) { upstream.open(any()) }
    }

    @Test
    fun noFallbackToVideoCombinedMp4DrmTrialOrPartialAudio() {
        val noAudio = manifest.replace("$normal,$low", "")
        for (body in listOf(
            noAudio,
            """{"code":0,"data":{"durl":[{"url":"https://a.bilivideo.com/movie.mp4"}]}}""",
            manifest.replace("audio/mp4", "video/mp4"),
            manifest.replace("mp4a.", "avc1."),
            manifest.replace("307613", "30000"),
            manifest.replace("duration\":307", "duration\":30"),
            manifest.replace("is_preview\":0", "is_preview\":1"),
            manifest.replace("is_preview\":0", "is_drm\":true"),
            manifest.replace("is_preview\":0", "v_voucher\":\"required\""),
            manifest.replace("https://a.", "https://example.invalid/"),
            manifest.replace("https:", "http:"),
            manifest.replace(".m4s", ".mp4"),
            """{"code":-403}""",
            "<html>not available</html>",
        )) {
            assertThrows(FileNotFoundException::class.java) { api(playback = body).resolve(song.ref) }
        }
    }

    @Test
    fun wrongOwnerChangedVideoOrPaidSongNeverRequestsAManifest() {
        for (bad in listOf(
            view.replace("1745584728", "123"),
            view.replace(song.bvid, "BV1abcde0000"),
            view.replace("pay\":0", "pay\":1"),
            view.replace("state\":0", "state\":-2"),
            view.replace("307", "30"),
            """{"code":-101}""",
        )) {
            assertThrows(FileNotFoundException::class.java) { api(info = bad).resolve(song.ref) }
        }
        assertTrue(requests.all { it.url.encodedPath.endsWith("/view") })
    }

    @Test
    fun restrictedAudioDoesNotStartBackgroundPlayback() {
        for (flag in listOf("ugc_pay", "arc_pay", "ugc_pay_preview", "no_background", "is_upower_exclusive")) {
            val restricted = view.replace(""""pay":0""", """"pay":0,"$flag":1""")
            assertThrows(FileNotFoundException::class.java) { api(info = restricted).resolve(song.ref) }
        }
        assertTrue(requests.all { it.url.encodedPath.endsWith("/view") })
    }

    @Test
    fun unknownOrMismatchedIdsAreRejectedBeforeNetworkAccess() {
        assertThrows(FileNotFoundException::class.java) { api().resolve(song.ref.copy(bvid = "anything")) }
        val resolver = AudioResolver(OfflineAudioResolver(mockk<DownloadDao>()), api())
        val spec = DataSpec.Builder().setUri(song.track.streamUrl.toUri()).setKey("other").build()
        assertThrows(FileNotFoundException::class.java) { resolver.resolveDataSpec(spec) }
        val local = DataSpec("content://media/external/audio/media/1".toUri())
        assertEquals(local, resolver.resolveDataSpec(local))
        assertTrue(requests.isEmpty())
    }
}
