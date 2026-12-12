package com.example.freemusic.data

import android.app.Application
import androidx.media3.datasource.DataSourceInputStream
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.example.freemusic.data.remote.BiliAudioApi
import com.example.freemusic.data.remote.BiliAudioStream
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.player.AudioDataSource
import com.example.freemusic.player.AudioResolver
import com.example.freemusic.player.OfflineAudioResolver
import com.example.freemusic.player.PlaybackRequests
import com.example.freemusic.player.PlaybackTraffic
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class PlaybackRequestsTest {
    private val bytes = requireNotNull(javaClass.getResourceAsStream("/silent-aac.m4s")).use { it.readBytes() }
    private val primary = "https://a.bilivideo.com/track-30216.m4s"
    private val backup = primary.replace("a.bilivideo", "b.bilivideo")
    private val song = BiliCatalog.songs.first()
    private val spec = DataSpec.Builder().setUri(song.track.streamUrl).setKey(song.track.id).build()
    private val requests = CopyOnWriteArrayList<Request>()
    private val traffic = PlaybackTraffic()

    private fun stream(serve: (Request, Response.Builder) -> Response): AudioDataSource {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request
            serve(request, Response.Builder().request(request).message("fixture").protocol(Protocol.HTTP_1_1))
        }.build()
        val upstream = OkHttpDataSource.Factory(PlaybackRequests(client)).createDataSource()
        val api = mockk<BiliAudioApi>()
        every { api.resolve(song.ref) } returns BiliAudioStream(primary, backup)
        return AudioDataSource(upstream, AudioResolver(OfflineAudioResolver(mockk()), api)).also { it.addTransferListener(traffic) }
    }

    private fun ByteArray.audio() = toResponseBody("audio/mp4".toMediaType())

    @Test
    fun openingChecksThePrefixWithoutDiscardingAudioOrCountingItTwice() = runBlocking {
        val source = stream { _, response -> response.code(200).body(bytes.audio()).build() }
        val actual = DataSourceInputStream(source, spec).use { it.readBytes() }
        assertArrayEquals(bytes, actual)
        assertEquals(1, requests.size)
        assertEquals(song.ref.page, requests.single().header("Referer"))
        val usage = traffic.observe(song.track.id).first()
        assertEquals(bytes.size.toLong(), usage.song)
        assertEquals(usage.total, usage.song)
        assertEquals(usage.bili, usage.song)
    }

    @Test
    fun ignoredSeekIsRejectedAndRetriesOnlyTheSameSmallRangeOnTheSecondNode() = runBlocking {
        val expected = bytes.copyOfRange(10_000, 10_250)
        val source = stream { req, response ->
            if (req.url.host == "a.bilivideo.com") {
                response.code(200).body(bytes.audio()).build()
            } else {
                response.code(206).header("Content-Range", "bytes 10000-10249/${bytes.size}").body(expected.audio()).build()
            }
        }
        val actual = DataSourceInputStream(source, spec.subrange(10_000, 250)).use { it.readBytes() }
        assertArrayEquals(expected, actual)
        assertEquals(listOf(primary, backup), requests.map { it.url.toString() })
        assertTrue(requests.all { it.header("Range") == "bytes=10000-10249" })
        assertEquals(250L, traffic.observe().first().total)
    }

    @Test
    fun earlyEndOnTheHttpStreamResumesWithNoDroppedOrRepeatedBytes() = runBlocking {
        val boundary = 18123
        val source = stream { req, response ->
            if (req.url.host == "a.bilivideo.com") {
                val short = bytes.copyOf(boundary).audio()
                val interrupted = object : ResponseBody() {
                    override fun contentType() = short.contentType()
                    override fun contentLength() = bytes.size.toLong()
                    override fun source() = short.source()
                }
                response.code(200).body(interrupted).build()
            } else {
                response.code(206).header("Content-Range", "bytes $boundary-${bytes.lastIndex}/${bytes.size}")
                    .body(bytes.copyOfRange(boundary, bytes.size).audio()).build()
            }
        }
        val actual = DataSourceInputStream(source, spec).use { it.readBytes() }
        assertArrayEquals(bytes, actual)
        assertEquals(listOf(null, "bytes=$boundary-"), requests.map { it.header("Range") })
        assertEquals(bytes.size.toLong(), traffic.observe().first().total)
    }

    @Test
    fun misalignedOrShortRangesAreNotDeliveredToTheDecoder() = runBlocking {
        for (range in listOf("bytes 101-199/500", "bytes 100-200/500", "bytes 100-199/199", "bytes 100-199/*")) {
            val source = stream { _, response ->
                response.code(206).header("Content-Range", range).body(ByteArray(100).audio()).build()
            }
            assertThrows(IOException::class.java) { DataSourceInputStream(source, spec.subrange(100, 100)).use { it.readBytes() } }
        }
        assertEquals(0L, traffic.observe().first().total)
    }

    @Test
    fun rejectsVideoHtmlAndFurtherRedirectsWithoutOpeningMirrorsOrForwardingReferers() = runBlocking {
        for (kind in listOf("video/mp4", "text/html", "audio/mp4", "redirect")) {
            val source = stream { _, response ->
                val content = if (kind == "redirect") "text/plain" else kind
                val data = if (kind == "audio/mp4") "0000ftypbad!".toByteArray() else bytes
                response.code(if (kind == "redirect") 302 else 200).header("Location", "https://example.org/video.mp4")
                    .body(data.toResponseBody(content.toMediaType())).build()
            }
            assertThrows(IOException::class.java) { DataSourceInputStream(source, spec).use { it.readBytes() } }
        }
        assertTrue(requests.all { it.url.toString() == primary })
        assertEquals(4, requests.size)
        assertEquals(0L, traffic.observe().first().total)
    }
}
