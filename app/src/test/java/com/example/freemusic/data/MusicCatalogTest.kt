package com.example.freemusic.data

import com.example.freemusic.data.remote.OpenverseApi
import com.example.freemusic.data.repository.JamendoCatalog
import com.example.freemusic.data.repository.MusicCatalog
import com.example.freemusic.domain.DownloadPolicy
import com.example.freemusic.domain.model.AppError
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.getOrNull
import com.example.freemusic.domain.repository.MusicRepository
import com.example.freemusic.onlineTrack
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class MusicCatalogTest {
    private val server = MockWebServer()
    private val audius = mockk<MusicRepository>()
    private val api = Retrofit.Builder()
        .baseUrl(server.url("/v1/"))
        .addConverterFactory(MoshiConverterFactory.create())
        .build()
        .create(OpenverseApi::class.java)
    private val jamendo = JamendoCatalog(api, Dispatchers.IO)
    private val netease = mockk<com.example.freemusic.data.repository.NeteaseCatalog> {
        coEvery { search(any()) } returns Outcome.Success(emptyList())
    }
    private val catalog = MusicCatalog(audius, jamendo, mockk(), netease)

    // Openverse 公布的 Jamendo 响应格式，时长为毫秒。只保留本应用读取的字段。
    private val id = "8624ba61-57f1-4f98-8a85-ece206c319cf"
    private val song = """
        {
          "id": "$id", "source": "jamendo", "category": "music", "title": "Wish You Were Here",
          "creator": "The.madpix.project", "duration": 270000, "filetype": "mp3",
          "url": "https://mp3d.jamendo.com/download/track/1214935/mp32",
          "license": "by-nc-sa", "license_version": "3.0", "mature": false,
          "foreign_landing_url": "https://www.jamendo.com/track/1214935",
          "audio_set": {"title":"Wish You Were Here", "url":"https://usercontent.jamendo.com?type=album&id=145774"}
        }
    """.trimIndent()

    @After
    fun stop() = server.shutdown()

    private fun results(vararg tracks: String) {
        server.enqueue(MockResponse().setBody("""{"results":[${tracks.joinToString(",")}]}"""))
    }

    @Test
    fun mapsArtistSourceDurationAndLicenseWithoutEnablingDownloads() = runTest {
        results(song, song)
        val track = requireNotNull(jamendo.search("雨 & love").getOrNull()).single()
        assertEquals("jamendo-$id", track.id)
        assertEquals("Jamendo", track.platform)
        assertEquals("The.madpix.project", track.artist)
        assertEquals("Wish You Were Here", track.album)
        assertTrue(track.streamUrl.startsWith("https://mp3d.jamendo.com/"))
        assertTrue(track.artworkUrl.startsWith("https://usercontent.jamendo.com/"))
        assertEquals(270_000L, track.durationMs)
        assertEquals("Jamendo · CC BY-NC-SA 3.0", track.licenseName)
        assertFalse(DownloadPolicy.canDownload(track))
        val request = requireNotNull(server.takeRequest().requestUrl)
        assertEquals("/v1/audio/", request.encodedPath)
        assertEquals("jamendo", request.queryParameter("source"))
        assertEquals("music", request.queryParameter("category"))
        assertEquals("雨 & love", request.queryParameter("q"))
    }

    @Test
    fun discardsSamplesUnlicensedOrUnsafeUrlsAndUnrelatedProviders() = runTest {
        results(
            song.replace("270000", "30000"),
            song.replace("by-nc-sa", "private"),
            song.replace("mp3d.jamendo.com", "jamendo.com.invalid"),
            song.replace("https://mp3d", "http://mp3d"),
            song.replace("www.jamendo.com", "example.org"),
            song.replace("music", "sound_effect"),
            song.replace("The.madpix.project", ""),
            song.replace("false", "true"),
            song.replace("jamendo", "unknown"),
            "{}",
        )
        assertTrue(requireNotNull(jamendo.search("sample").getOrNull()).isEmpty())
    }

    @Test
    fun restoresTrackOnlyFromItsOwnPlatform() = runTest {
        server.enqueue(MockResponse().setBody(song.replace("\"mp3\"", "\"mp32\"")))
        assertEquals("Wish You Were Here", catalog.getTrack("jamendo-$id")?.title)
        assertEquals("/v1/audio/$id/", server.takeRequest().path)
        assertNull(catalog.getTrack("jamendo-../bad"))
        assertNull(catalog.getTrack("local-123"))
        assertEquals(1, server.requestCount)
        coVerify(exactly = 0) { audius.getTrack(any()) }
        val other = onlineTrack("abc")
        coEvery { audius.getTrack("abc") } returns other
        assertEquals(other, catalog.getTrack("abc"))
    }

    @Test
    fun prefersTheCloudChartAndDoesNotStartAnUnneededBackup() = runTest {
        val tracks = listOf(onlineTrack("netease-123"))
        coEvery { netease.featured() } returns Outcome.Success(tracks)
        assertEquals(tracks, catalog.getFeaturedTracks().getOrNull())
        coVerify(exactly = 0) { audius.getFeaturedTracks() }
    }

    @Test
    fun slowOrEmptyChartFallsBackToOnlyRealResults() = runTest {
        val tracks = listOf(onlineTrack("fallback"))
        coEvery { audius.getFeaturedTracks() } returns Outcome.Success(tracks)
        coEvery { netease.featured() } coAnswers { awaitCancellation() }
        assertEquals(tracks, catalog.getFeaturedTracks().getOrNull())
        coEvery { netease.featured() } returns Outcome.Success(emptyList())
        assertEquals(tracks, catalog.getFeaturedTracks().getOrNull())
    }

    @Test
    fun returnsFastResultsWhileAnotherProviderIsStillLoading() = runTest {
        every { audius.searchSources("wish") } returns flow { awaitCancellation() }
        results(song)
        assertEquals("jamendo-$id", catalog.searchSources(" wish ").first().getOrNull()?.single()?.id)
    }

    @Test
    fun onePlatformMayBeRateLimitedWithoutLosingTheOther() = runTest {
        val other = onlineTrack("abc")
        every { audius.searchSources("test") } returns flowOf(Outcome.Success(listOf(other)))
        server.enqueue(MockResponse().setResponseCode(429))
        assertEquals(listOf(other), catalog.searchTracks("test").getOrNull())
        every { audius.searchSources("again") } returns flowOf(Outcome.Failure(AppError.Timeout))
        results(song)
        assertEquals("jamendo-$id", catalog.searchTracks("again").getOrNull()?.single()?.id)
    }
}
