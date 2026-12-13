package com.example.freemusic.data

import com.example.freemusic.data.remote.BiliAudioApi
import com.example.freemusic.data.remote.BiliAudioStream
import com.example.freemusic.data.remote.NeteaseAudioApi
import com.example.freemusic.data.repository.AudiusMusicRepository
import com.example.freemusic.data.repository.BiliSearch
import com.example.freemusic.data.repository.JamendoCatalog
import com.example.freemusic.data.repository.MusicSite
import com.example.freemusic.data.repository.NeteaseCatalog
import com.example.freemusic.data.repository.SourceInspector
import com.example.freemusic.data.repository.audioHeader
import com.example.freemusic.domain.model.AppError
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.NeteaseRef
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.alternate
import com.example.freemusic.localTrack
import com.example.freemusic.onlineTrack
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException
import java.nio.ByteBuffer
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SourceInspectorTest {
    private fun box(type: String, payload: ByteArray) = ByteBuffer.allocate(8 + payload.size)
        .putInt(8 + payload.size).put(type.toByteArray()).put(payload).array()

    private fun audio(handler: String = "soun", codec: String = "mp4a", second: Boolean = false): ByteArray {
        val head = box("ftyp", "iso6".toByteArray())
        val info = box("hdlr", ByteArray(8) + handler.toByteArray())
        val entry = ByteArray(7) + 1.toByte() + box(codec, ByteArray(28))
        val type = box("minf", box("stbl", box("stsd", entry)))
        val track = box("trak", box("mdia", info + type))
        return head + box("moov", if (second) track + track else track)
    }

    @Test
    fun recognizesOnlyOneAudioTrackWithinTheBoundedMp4Prefix() {
        assertTrue(audioHeader(audio(), true))
        assertFalse(audioHeader("0000ftypiso6".toByteArray(), true))
        assertFalse(audioHeader(audio("vide"), true))
        assertFalse(audioHeader(audio(codec = "avc1"), true))
        assertFalse(audioHeader(audio(second = true), true))
        assertFalse(audioHeader(audio().copyOf(40), true))
        assertFalse(audioHeader(audio().apply { this[0] = 127 }, true))
        assertFalse(audioHeader(audio().apply { this[3] = 0 }, true))
    }

    @Test
    fun searchAndMediaStayIndependentAndOneFailureDoesNotCancelTheOtherChecks() = runBlocking {
        val searches = mockk<BiliSearch>()
        val streams = mockk<BiliAudioApi>()
        val cloud = mockk<NeteaseCatalog>()
        val mp3 = mockk<NeteaseAudioApi>()
        val audius = mockk<AudiusMusicRepository>()
        val jamendo = mockk<JamendoCatalog>()
        val ref = NeteaseRef(123L, 180000L)
        val track = onlineTrack(ref.id).copy(streamUrl = ref.uri)
        coEvery { searches.search("周杰伦", 1) } returns Outcome.Failure(AppError.Network)
        every { streams.resolve(any(), any()) } returns BiliAudioStream("https://example.bilivideo.com/track.m4s", null)
        coEvery { cloud.search("陈奕迅") } returns Outcome.Success(listOf(track))
        every { mp3.resolve(ref, any()) } throws FileNotFoundException()
        coEvery { jamendo.search(any()) } returns Outcome.Success(emptyList())
        coEvery { audius.searchTracks(any()) } returns Outcome.Failure(AppError.Timeout)
        val ranges = CopyOnWriteArrayList<String>()
        val http = OkHttpClient.Builder().addInterceptor {
            ranges += it.request().header("Range").orEmpty()
            Response.Builder().code(206).message("OK").protocol(Protocol.HTTP_1_1).request(it.request())
                .body(audio().toResponseBody()).build()
        }.build()
        val results = SourceInspector(searches, streams, cloud, mp3, audius, jamendo, http, Dispatchers.IO)
            .checkAll().toList().associateBy { it.site }
        assertEquals(4, results.size)
        assertEquals(listOf("bytes=0-1023"), ranges)
        assertFalse(results.getValue(MusicSite.BILI).search)
        assertFalse(results.getValue(MusicSite.BILI).hasMatch)
        assertTrue(results.getValue(MusicSite.NETEASE).hasMatch)
        assertFalse(results.getValue(MusicSite.JAMENDO).hasMatch)
        assertTrue(results.getValue(MusicSite.BILI).responded)
        assertTrue(results.getValue(MusicSite.NETEASE).search)
        assertFalse(results.getValue(MusicSite.NETEASE).responded)
        assertNull(results.getValue(MusicSite.JAMENDO).sample)
        assertFalse(results.getValue(MusicSite.AUDIUS).responded)
        assertFalse(audioHeader("<html>access denied</html>".toByteArray(), false))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun searchStallDoesNotDelayOrDiscardTheIndependentJaySample() = runTest {
        val searches = mockk<BiliSearch>()
        val streams = mockk<BiliAudioApi>()
        val song = BiliCatalog.byId.getValue("bilibili-BV1ua411p7iA")
        coEvery { searches.search("周杰伦", 1) } coAnswers { awaitCancellation() }
        every { streams.resolve(song.ref, any()) } returns BiliAudioStream("https://test.bilivideo.com/audio.m4s", null)
        val started = mutableListOf<Long>()
        val client = OkHttpClient.Builder().addInterceptor { request ->
            started += testScheduler.currentTime
            Response.Builder().code(206).message("OK").protocol(Protocol.HTTP_1_1).request(request.request())
                .body(audio().toResponseBody()).build()
        }.build()
        val inspector = SourceInspector(
            searches,
            streams,
            mockk(),
            mockk(),
            mockk(),
            mockk(),
            client,
            StandardTestDispatcher(testScheduler),
        )
        val checks = inspector.checkAll().toList()
        val result = checks.single { it.site == MusicSite.BILI }
        assertEquals(4, checks.size)
        assertEquals(listOf(0L), started)
        assertEquals(song.track, result.sample)
        assertFalse(result.search)
        assertTrue(result.responded)
        assertEquals(8_500L, testScheduler.currentTime)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aStalledAudioCheckReturnsAtItsDeadlineAndWillNotOpenTheBackup() = runTest {
        val song = BiliCatalog.songs.first()
        val streams = mockk<BiliAudioApi>()
        every { streams.resolve(song.ref, any()) } returns BiliAudioStream(
            "https://test.bilivideo.com/item.m4s",
            "https://second.bilivideo.com/item.m4s",
        )
        val calls = CopyOnWriteArrayList<okhttp3.Call>()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val http = OkHttpClient.Builder().addInterceptor {
            calls += it.call()
            entered.countDown()
            try {
                // 模拟不响应线程中断的系统解析器。
                try {
                    release.await(8, TimeUnit.SECONDS)
                } catch (_: InterruptedException) {
                    release.await(8, TimeUnit.SECONDS)
                }
                Response.Builder().code(503).message("busy").protocol(Protocol.HTTP_1_1).request(it.request())
                    .body("unavailable".toResponseBody()).build()
            } finally {
                finished.countDown()
            }
        }.build()
        val inspector = SourceInspector(mockk(), streams, mockk(), mockk(), mockk(), mockk(), http, Dispatchers.IO)
        val result = async { inspector.inspect(song.track) }
        runCurrent()
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            advanceTimeBy(18_000L)
            runCurrent()
            assertTrue(result.isCompleted)
            assertEquals(AudioStatus.TIMED_OUT, result.await())
            assertTrue(calls.single().isCanceled())
            assertEquals(1L, finished.count)
        } finally {
            release.countDown()
        }
        assertTrue(finished.await(5, TimeUnit.SECONDS))
        assertEquals(1, calls.size)
    }

    @Test
    fun selectedSongUsesItsOwnAudioWithBoundedReadsAndRejectsUnknownUrls() = runBlocking {
        val song = BiliCatalog.songs[5]
        val streams = mockk<BiliAudioApi>()
        every { streams.resolve(song.ref, any()) } returns BiliAudioStream("https://test.bilivideo.com/audio.m4s", null)
        val requests = CopyOnWriteArrayList<okhttp3.Request>()
        val http = OkHttpClient.Builder().addInterceptor {
            requests += it.request()
            Response.Builder().code(206).message("OK").protocol(Protocol.HTTP_1_1).request(it.request())
                .body(audio().toResponseBody()).build()
        }.build()
        val inspector = SourceInspector(mockk(), streams, mockk(), mockk(), mockk(), mockk(), http, Dispatchers.IO)
        assertEquals(AudioStatus.RESPONDED, inspector.inspect(song.track))
        assertEquals("bytes=0-1023", requests.single().header("Range"))
        assertEquals(song.ref.page, requests.single().header("Referer"))
        assertEquals(AudioStatus.UNAVAILABLE, inspector.inspect(localTrack("private")))
        val forged = onlineTrack("jamendo-test").copy(streamUrl = "https://mp3d.jamendo.com.invalid/track")
        assertEquals(AudioStatus.UNAVAILABLE, inspector.inspect(forged))
        assertEquals(AudioStatus.UNAVAILABLE, inspector.inspect(song.track.copy(streamUrl = "biliaudio://search/bad")))
        assertEquals(1, requests.size)
    }

    @Test
    fun permissionFrequencyTimeoutAndNetworkFailuresAreNotReportedAsMissingSongs() = runBlocking {
        val song = BiliCatalog.songs.first()
        val streams = mockk<BiliAudioApi>()
        every { streams.resolve(song.ref, any()) } returns BiliAudioStream("https://test.bilivideo.com/audio.m4s", null)
        var code = 200
        val http = OkHttpClient.Builder().addInterceptor {
            Response.Builder().code(code).message("status").protocol(Protocol.HTTP_1_1).request(it.request())
                .body("unavailable".toResponseBody()).build()
        }.build()
        val inspector = SourceInspector(mockk(), streams, mockk(), mockk(), mockk(), mockk(), http, Dispatchers.IO)
        for ((response, reason) in mapOf(
            403 to AudioStatus.RESTRICTED,
            412 to AudioStatus.LIMITED,
            429 to AudioStatus.LIMITED,
            408 to AudioStatus.TIMED_OUT,
            503 to AudioStatus.FAILED,
            404 to AudioStatus.UNAVAILABLE,
        )) {
            code = response
            assertEquals(reason, inspector.inspect(song.track))
        }
    }

    @Test
    fun versionSearchUsesArtistAndTitleAndDoesNotExportFileNames() {
        val pick = BiliCatalog.songs.first().track
        assertEquals("周杰伦 最伟大的作品", pick.alternate()?.query)
        assertEquals("NETEASE", pick.alternate()?.source?.name)
        val uploaded = pick.copy(artist = "UP 主 · 示例", title = "现场《示例曲》MV")
        assertEquals("示例曲", uploaded.alternate()?.query)
        assertNull(localTrack("private").alternate())
    }
}
