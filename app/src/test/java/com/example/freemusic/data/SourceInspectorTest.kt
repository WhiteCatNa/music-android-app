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
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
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
import java.util.concurrent.CopyOnWriteArrayList

class SourceInspectorTest {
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
        every { streams.resolve(any()) } returns BiliAudioStream("https://example.bilivideo.com/track.m4s", null)
        coEvery { cloud.search("陈奕迅") } returns Outcome.Success(listOf(track))
        every { mp3.resolve(ref) } throws FileNotFoundException()
        coEvery { jamendo.search(any()) } returns Outcome.Success(emptyList())
        coEvery { audius.searchTracks(any()) } returns Outcome.Failure(AppError.Timeout)
        val ranges = CopyOnWriteArrayList<String>()
        val http = OkHttpClient.Builder().addInterceptor {
            ranges += it.request().header("Range").orEmpty()
            Response.Builder().code(206).message("OK").protocol(Protocol.HTTP_1_1).request(it.request())
                .body("0000ftypiso6".toResponseBody()).build()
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

    @Test
    fun selectedSongUsesItsOwnAudioWithBoundedReadsAndRejectsUnknownUrls() = runBlocking {
        val song = BiliCatalog.songs[5]
        val streams = mockk<BiliAudioApi>()
        every { streams.resolve(song.ref) } returns BiliAudioStream("https://test.bilivideo.com/audio.m4s", null)
        val requests = CopyOnWriteArrayList<okhttp3.Request>()
        val http = OkHttpClient.Builder().addInterceptor {
            requests += it.request()
            Response.Builder().code(206).message("OK").protocol(Protocol.HTTP_1_1).request(it.request())
                .body("0000ftypiso6".toResponseBody()).build()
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
    fun versionSearchUsesArtistAndTitleAndDoesNotExportFileNames() {
        val pick = BiliCatalog.songs.first().track
        assertEquals("周杰伦 最伟大的作品", pick.alternate()?.query)
        assertEquals("NETEASE", pick.alternate()?.source?.name)
        val uploaded = pick.copy(artist = "UP 主 · 示例", title = "现场《示例曲》MV")
        assertEquals("示例曲", uploaded.alternate()?.query)
        assertNull(localTrack("private").alternate())
    }
}
