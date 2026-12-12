package com.example.freemusic

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.freemusic.data.local.FreeMusicDatabase
import com.example.freemusic.data.remote.BiliAudioApi
import com.example.freemusic.data.remote.NeteaseAudioApi
import com.example.freemusic.data.remote.audioSong
import com.example.freemusic.data.repository.audioHeader
import com.example.freemusic.di.NetworkModule
import com.example.freemusic.domain.model.Track
import com.example.freemusic.player.AudioDataSource
import com.example.freemusic.player.AudioResolver
import com.example.freemusic.player.OfflineAudioResolver
import com.example.freemusic.player.PlaybackCompletion
import com.example.freemusic.player.PlaybackRequests
import com.example.freemusic.player.PlaybackTraffic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** 使用独立测试 APK 内合成的静音分片，拦截清单与媒体请求，全程无需联网。 */
@androidx.annotation.OptIn(UnstableApi::class)
class BiliAudioPlaybackTest {
    private val audio = "https://test.bilivideo.com/track-30216.m4s"
    private val mirror = "https://alt.bilivideo.com/track-30216.m4s"
    private val opened = CopyOnWriteArrayList<String>()
    private val failed = AtomicBoolean(false)
    private val firstMirrorByte = AtomicReference<Long?>(null)
    private val traffic = PlaybackTraffic()

    private fun metadata(): BiliAudioApi {
        val view = """{"code":0,"data":{"bvid":"BV1abcDE1234","tid":193,"title":"Ocean Studio","owner":{"mid":1745584728},
            "state":0,"cid":123,"duration":307,"rights":{"pay":0}}}"""
        val manifest = """{"code":0,"data":{"timelength":307000,"dash":{"duration":307,
            "video":[{"baseUrl":"https://test.bilivideo.com/picture.m4s"}],
            "audio":[{"id":30216,"mimeType":"audio/mp4","codecs":"mp4a.40.2","baseUrl":"$audio","backupUrl":["$mirror"]}]}}}"""
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = when (request.url.encodedPath) {
                "/x/web-interface/view" -> view
                "/x/web-interface/nav" ->
                    """{"code":-101,"data":{"wbi_img":{
                    "img_url":"https://i/7cd084941338484aae1ad9425b84077c.png",
                    "sub_url":"https://i/4932caff0ff746eab6f01bf08b70ac45.png"}}}"""
                "/x/player/wbi/playurl" -> manifest
                else -> error("Unexpected request")
            }
            Response.Builder().protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .request(request).body(body.toResponseBody()).build()
        }.build()
        return BiliAudioApi(client)
    }

    @Test
    fun media3PlaysOnlyFragmentedAacAndSupportsSeeking() = runBlocking {
        val prefix = ByteArray(1024)
        InstrumentationRegistry.getInstrumentation().context.assets.open("silent-aac.m4s").use {
            java.io.DataInputStream(it).readFully(prefix)
        }
        assertTrue(audioHeader(prefix, true))
        verifyPlayback(TestCatalogModule.searchFixture().tracks.single(), audio, "silent-aac.m4s")
    }

    @Test
    fun realDecoderResumesAfterMidStreamFailureAndCanStillSeek() = runBlocking {
        verifyPlayback(TestCatalogModule.searchFixture().tracks.single(), audio, "silent-aac.m4s", interruptAt = 4096L)
    }

    @Test
    fun nativeAudioValidatesBothRangesAndPlaysToTheEnd() = runBlocking {
        val info = """{"code":0,"data":{"id":123,"uid":789,"title":"Ocean","duration":96,"uname":"Studio","attr":0,"limit":0}}"""
        val song = JSONObject(info).audioSong(123).tracks.single()
        val target = "https://example.bilivideo.com/ugaxcode/123-192k.m4a"
        val bytes = InstrumentationRegistry.getInstrumentation().context.assets.open("silent-native.m4a").use { it.readBytes() }
        val ranges = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val reply = Response.Builder().protocol(Protocol.HTTP_1_1).code(200).message("OK").request(request)
            val body = when (request.url.encodedPath) {
                "/audio/music-service-c/web/song/info" -> info.toResponseBody()
                "/audio/music-service-c/web/url" ->
                    """{"code":0,"data":{"sid":123,"type":1,"size":${bytes.size},"cdns":["$target"]}}""".toResponseBody()
                "/ugaxcode/123-192k.m4a" -> {
                    val range = requireNotNull(request.header("Range")).removePrefix("bytes=")
                    ranges += range
                    val (start, end) = range.split('-').map { it.toInt() }
                    reply.code(206).header("Content-Range", "bytes $range/${bytes.size}")
                    bytes.copyOfRange(start, end + 1).toResponseBody("audio/mp4".toMediaType())
                }
                else -> error("Unexpected media request")
            }
            reply.body(body).build()
        }.build()
        verifyPlayback(song, target, "silent-native.m4a", metadata = BiliAudioApi(client), wholeFile = true)
        assertEquals(listOf("0-4095", "24860-25585"), ranges.toList())
    }

    @Test
    fun publicMp3ResolvesAndSeeksInMedia3() = runBlocking {
        val track = TestCatalogModule.provideMusicRepository().searchNetease("Ocean")
        val song = (track as com.example.freemusic.domain.model.Outcome.Success).data.single()
        val target = "https://m801.music.126.net/audio.mp3"
        val bytes = InstrumentationRegistry.getInstrumentation().context.assets.open("silent-stream.mp3").use { it.readBytes() }
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val reply = Response.Builder().protocol(Protocol.HTTP_1_1).code(200).message("OK").request(request)
            val body = when (request.url.encodedPath) {
                "/api/song/detail" -> TestCatalogModule.CLOUD_DETAILS.toResponseBody()
                "/song/media/outer/url" -> {
                    reply.code(302).header("Location", target)
                    "".toResponseBody()
                }
                "/audio.mp3" -> {
                    reply.code(206).header("Content-Range", "bytes 0-16383/${bytes.size}")
                    bytes.copyOf(16384).toResponseBody("audio/mpeg".toMediaType())
                }
                else -> error("Unexpected media request")
            }
            reply.body(body).build()
        }.build()
        verifyPlayback(song, target, "silent-stream.mp3", NeteaseAudioApi(NetworkModule.provideNeteaseApi(client), client))
    }

    /** 只替换 HTTP 服务端的响应。范围检查、流量统计、Media3 数据源与解码器都走应用实现。 */
    private fun playbackRequests(bytes: ByteArray, target: String, interruptAt: Long?): PlaybackRequests {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val uri = request.url.toString()
            opened += uri
            val range = request.header("Range")?.removePrefix("bytes=")
            val start = range?.substringBefore('-')?.toIntOrNull() ?: 0
            val end = minOf(range?.substringAfter('-')?.toIntOrNull() ?: bytes.lastIndex, bytes.lastIndex)
            if (uri == mirror && failed.get()) {
                firstMirrorByte.compareAndSet(null, start.toLong())
            } else {
                check(uri == target)
            }
            val reply = Response.Builder().protocol(Protocol.HTTP_1_1).code(200).message("OK").request(request)
            if (range != null) reply.code(206).header("Content-Range", "bytes $start-$end/${bytes.size}")
            val mime = if (uri.endsWith(".mp3")) "audio/mpeg" else "audio/mp4"
            val stop = if (interruptAt != null && !failed.getAndSet(true)) interruptAt.toInt() else end + 1
            val chunk = bytes.copyOfRange(start, stop).toResponseBody(mime.toMediaType())
            val body = object : ResponseBody() {
                override fun contentType() = chunk.contentType()
                override fun contentLength() = end - start + 1L
                override fun source() = chunk.source()
            }
            reply.body(body).build()
        }.build()
        return PlaybackRequests(client)
    }

    private suspend fun verifyPlayback(
        track: Track,
        target: String,
        file: String,
        cloud: NeteaseAudioApi? = null,
        interruptAt: Long? = null,
        metadata: BiliAudioApi = metadata(),
        wholeFile: Boolean = false,
    ) {
        val runner = InstrumentationRegistry.getInstrumentation()
        val db = Room.inMemoryDatabaseBuilder(runner.targetContext, FreeMusicDatabase::class.java).build()
        val bytes = runner.context.assets.open(file).use { it.readBytes() }
        val media = OkHttpDataSource.Factory(playbackRequests(bytes, target, interruptAt))
        val factory = DataSource.Factory {
            val upstream = media.createDataSource().also { it.addTransferListener(traffic) }
            AudioDataSource(upstream, AudioResolver(OfflineAudioResolver(db.downloadDao()), metadata, cloud))
        }
        withContext(Dispatchers.Main) {
            val player = ExoPlayer.Builder(runner.targetContext).setMediaSourceFactory(DefaultMediaSourceFactory(factory)).build()
            try {
                val finished = mutableListOf<String>()
                player.addListener(
                    PlaybackCompletion { id, uri, end ->
                        assertEquals(track.streamUrl, uri)
                        assertTrue(end >= track.durationMs - 1000L)
                        finished += id
                    },
                )
                player.setMediaItem(MediaItem.Builder().setMediaId(track.id).setUri(track.streamUrl).setCustomCacheKey(track.id).build())
                player.prepare()
                player.play()
                // silent-aac.m4s 的字节 4096 位于 4.53 秒附近。先播过断点，再拖动，避免跳过断流。
                val minimumPosition = if (interruptAt != null) 5_000L else 50L
                withTimeout(45_000L) {
                    while (!player.isPlaying || player.currentPosition < minimumPosition) {
                        player.playerError?.let { throw it }
                        delay(80)
                    }
                }
                assertEquals("首次续播的字节位置", interruptAt, firstMirrorByte.get())
                assertTrue(player.currentTracks.isTypeSelected(C.TRACK_TYPE_AUDIO))
                assertFalse(player.currentTracks.containsType(C.TRACK_TYPE_VIDEO))
                if (wholeFile) {
                    withTimeout(190_000L) {
                        while (player.playbackState != Player.STATE_ENDED) {
                            player.playerError?.let { throw it }
                            delay(250)
                        }
                    }
                    assertTrue(player.currentPosition >= track.durationMs - 1000L)
                }
                player.seekTo(60_000L)
                player.play()
                withTimeout(30_000L) {
                    while (!player.isPlaying || player.currentPosition <= 60_100L) {
                        player.playerError?.let { throw it }
                        delay(80)
                    }
                }
                assertEquals(if (wholeFile) listOf(track.id) else emptyList(), finished)
                val usage = traffic.observe(track.id).first()
                assertTrue(usage.total > 0)
                assertEquals(usage.total, usage.song)
                assertEquals(if (track.isBiliAudio) usage.total else 0L, usage.bili)
                assertEquals(interruptAt, firstMirrorByte.get())
                assertEquals(if (interruptAt == null) setOf(target) else setOf(target, mirror), opened.toSet())
            } finally {
                player.release()
                db.close()
            }
        }
    }
}
