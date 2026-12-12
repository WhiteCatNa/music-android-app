package com.example.freemusic.data

import com.example.freemusic.data.remote.AudiusApi
import com.example.freemusic.data.repository.AudiusMusicRepository
import com.example.freemusic.domain.model.AppError
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.TrackSource
import com.example.freemusic.domain.repository.MusicRepository
import com.example.freemusic.onlineTrack
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

@OptIn(ExperimentalCoroutinesApi::class)
class AudiusMusicRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var api: AudiusApi

    private val fallbackTracks = listOf(onlineTrack("fallback"))

    private val fallback =
        object : MusicRepository {
            override suspend fun getFeaturedTracks() = Outcome.Success(fallbackTracks)

            override suspend fun searchTracks(query: String) = Outcome.Success(fallbackTracks)

            override suspend fun getTrack(id: String): Track? = fallbackTracks.firstOrNull { it.id == id }
        }

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        api =
            Retrofit
                .Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(MoshiConverterFactory.create(Moshi.Builder().build()))
                .build()
                .create(AudiusApi::class.java)
    }

    @After
    fun tearDown() = server.shutdown()

    private fun repository() = AudiusMusicRepository(
        api = api,
        fallback = fallback,
        dispatcher = Dispatchers.IO,
    )

    @Test
    fun slowCatalogTimesOutAndCancelsOutstandingRequest() = runTest {
        var cancelled = false
        val stalled = object : AudiusApi by api {
            override suspend fun trending(limit: Int, time: String): Nothing = try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        val repo = AudiusMusicRepository(stalled, fallback, UnconfinedTestDispatcher(testScheduler))
        assertEquals(Outcome.Failure(AppError.Timeout), repo.getFeaturedTracks())
        assertEquals(8_000L, testScheduler.currentTime)
        assertTrue(cancelled)
    }

    @Test
    fun cancellingSearchDoesNotEmitAnErrorOrWaitForTimeout() = runTest {
        val stalled = object : AudiusApi by api {
            override suspend fun search(query: String, limit: Int): Nothing = awaitCancellation()
        }
        val repo = AudiusMusicRepository(stalled, fallback, UnconfinedTestDispatcher(testScheduler))
        val search = launch {
            repo.searchTracks("test")
            error("搜索已取消，不应发布结果")
        }
        testScheduler.runCurrent()
        search.cancel()
        search.join()
        assertEquals(0L, testScheduler.currentTime)
        assertTrue(search.isCancelled)
    }

    @Test
    fun `成功响应填入曲目字段`() = runTest {
        server.enqueue(MockResponse().setBody(RESPONSE_ALLOWED))

        val outcome = repository().getFeaturedTracks()
        val track = (outcome as Outcome.Success).data.single()

        assertEquals("D7KyD", track.id)
        assertEquals("Sunset Drive", track.title)
        assertEquals("Neon Cats", track.artist)
        assertEquals("Electronic", track.album)
        assertEquals(212_000L, track.durationMs)
        assertEquals("https://api.audius.co/v1/tracks/D7KyD/stream", track.streamUrl)
        assertEquals("https://artwork.audius.co/480.jpg", track.artworkUrl)
        assertEquals("CC BY-SA", track.licenseName)
        assertEquals("https://audius.co/neon-cats/sunset-drive", track.licenseUrl)
        assertEquals(TrackSource.ONLINE, track.source)
    }

    @Test
    fun `曲库声明可下载且未 gated 时才开放离线`() = runTest {
        server.enqueue(MockResponse().setBody(RESPONSE_ALLOWED))
        val track = (repository().getFeaturedTracks() as Outcome.Success).data.single()

        assertTrue(track.downloadAllowed)
        assertEquals("https://api.audius.co/v1/tracks/D7KyD/download", track.downloadUrl)
    }

    @Test
    fun `未授权下载时不保留下载地址`() = runTest {
        server.enqueue(MockResponse().setBody(RESPONSE_DOWNLOAD_FORBIDDEN))
        val track = (repository().getFeaturedTracks() as Outcome.Success).data.single()

        assertFalse(track.downloadAllowed)
        assertNull(track.downloadUrl)
        assertEquals("https://api.audius.co/v1/tracks/locked/stream", track.streamUrl)
    }

    @Test
    fun `stream gated 的曲目被丢弃`() = runTest {
        server.enqueue(MockResponse().setBody(RESPONSE_STREAM_GATED))
        val tracks = (repository().getFeaturedTracks() as Outcome.Success).data

        assertTrue(tracks.isEmpty())
    }

    @Test
    fun `没有 id 的条目被丢弃`() = runTest {
        server.enqueue(MockResponse().setBody(RESPONSE_NO_ID))
        val tracks = (repository().getFeaturedTracks() as Outcome.Success).data

        assertTrue(tracks.isEmpty())
    }

    @Test
    fun `服务端错误变成 Server`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        val outcome = repository().searchTracks("夜")

        assertEquals(Outcome.Failure(AppError.Server(500)), outcome)
    }

    @Test
    fun `网络中断变成 Network`() = runTest {
        server.shutdown()
        val outcome = repository().searchTracks("夜")

        assertEquals(Outcome.Failure(AppError.Network), outcome)
    }

    @Test
    fun `空查询走 trending`() = runTest {
        server.enqueue(MockResponse().setBody(RESPONSE_ALLOWED))
        val outcome = repository().searchTracks("   ")

        assertTrue(outcome is Outcome.Success)
        assertEquals("/tracks/trending?limit=40&time=week", server.takeRequest().path)
    }

    @Test
    fun `真实 trending JSON 能解析成可播放曲目`() = runTest {
        val body = javaClass.getResource("/audius-trending-sample.json")!!.readText()
        server.enqueue(MockResponse().setBody(body))

        val tracks = (repository().getFeaturedTracks() as Outcome.Success).data

        assertTrue(tracks.isNotEmpty())
        tracks.forEach { track ->
            assertTrue(track.id.isNotBlank())
            assertTrue(track.title.isNotBlank())
            assertTrue(track.streamUrl.startsWith("https://api.audius.co/v1/tracks/"))
            assertTrue(track.streamUrl.endsWith("/stream"))
            assertEquals(TrackSource.ONLINE, track.source)
        }
    }

    @Test
    fun `示例曲库的 id 优先走兜底 不打 Audius`() = runTest {
        val track = repository().getTrack("fallback")

        assertEquals(fallbackTracks.single(), track)
        assertEquals(0, server.requestCount)
    }

    private companion object {
        const val RESPONSE_ALLOWED = """
        {
          "data": [{
            "id": "D7KyD",
            "title": "Sunset Drive",
            "duration": 212,
            "genre": "Electronic",
            "permalink": "/neon-cats/sunset-drive",
            "license": "CC BY-SA",
            "is_downloadable": true,
            "is_download_gated": false,
            "is_stream_gated": false,
            "is_available": true,
            "is_delete": false,
            "is_streamable": true,
            "artwork": { "480x480": "https://artwork.audius.co/480.jpg" },
            "user": { "name": "Neon Cats" },
            "access": { "stream": true, "download": true },
            "stream": { "url": "https://creatornode.audius.co/tracks/stream/D7KyD", "mirrors": [] },
            "download": { "url": "https://creatornode.audius.co/tracks/download/D7KyD", "mirrors": [] }
          }]
        }
        """

        const val RESPONSE_DOWNLOAD_FORBIDDEN = """
        {
          "data": [{
            "id": "locked",
            "title": "Locked",
            "duration": 100,
            "is_downloadable": false,
            "is_download_gated": false,
            "is_stream_gated": false,
            "is_available": true,
            "is_delete": false,
            "is_streamable": true,
            "user": { "name": "Neon Cats" },
            "access": { "stream": true, "download": false },
            "stream": { "url": "https://creatornode.audius.co/tracks/stream/locked", "mirrors": [] },
            "download": { "url": "https://creatornode.audius.co/tracks/download/locked", "mirrors": [] }
          }]
        }
        """

        const val RESPONSE_STREAM_GATED = """
        {
          "data": [{
            "id": "gated",
            "title": "Paywall",
            "duration": 100,
            "is_stream_gated": true,
            "is_available": true,
            "is_delete": false,
            "is_streamable": true,
            "user": { "name": "Neon Cats" },
            "access": { "stream": false, "download": false },
            "stream": { "url": "https://creatornode.audius.co/tracks/stream/gated", "mirrors": [] }
          }]
        }
        """

        const val RESPONSE_NO_ID = """
        {
          "data": [{
            "title": "Broken",
            "duration": 100,
            "is_stream_gated": false,
            "is_available": true,
            "is_delete": false,
            "is_streamable": true
          }]
        }
        """
    }
}
