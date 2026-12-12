package com.example.freemusic

import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.AssetDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.freemusic.data.local.FreeMusicDatabase
import com.example.freemusic.data.remote.BiliAudioApi
import com.example.freemusic.data.remote.NeteaseAudioApi
import com.example.freemusic.di.NetworkModule
import com.example.freemusic.domain.model.Track
import com.example.freemusic.player.AudioDataSource
import com.example.freemusic.player.AudioResolver
import com.example.freemusic.player.OfflineAudioResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** 使用独立测试 APK 内合成的静音分片，拦截清单与媒体请求，全程无需联网。 */
@androidx.annotation.OptIn(UnstableApi::class)
class BiliAudioPlaybackTest {
    private val audio = "https://test.bilivideo.com/track-30216.m4s"
    private val opened = CopyOnWriteArrayList<String>()

    private fun metadata(): BiliAudioApi {
        val view = """{"code":0,"data":{"bvid":"BV1abcDE1234","tid":193,"title":"Ocean Studio","owner":{"mid":1745584728},
            "state":0,"cid":123,"duration":307,"rights":{"pay":0}}}"""
        val manifest = """{"code":0,"data":{"timelength":307000,"dash":{"duration":307,
            "video":[{"baseUrl":"https://test.bilivideo.com/picture.m4s"}],
            "audio":[{"id":30216,"mimeType":"audio/mp4","codecs":"mp4a.40.2","baseUrl":"$audio"}]}}}"""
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
        verifyPlayback(TestCatalogModule.searchFixture().tracks.single(), audio, "silent-aac.m4s")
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

    private suspend fun verifyPlayback(track: Track, target: String, file: String, cloud: NeteaseAudioApi? = null) {
        val runner = InstrumentationRegistry.getInstrumentation()
        val db = Room.inMemoryDatabaseBuilder(runner.targetContext, FreeMusicDatabase::class.java).build()
        val metadata = metadata()
        val factory = DataSource.Factory {
            val local = ResolvingDataSource(AssetDataSource(runner.context)) { spec ->
                opened += spec.uri.toString()
                check(spec.uri.toString() == target)
                spec.withUri("asset:///$file".toUri())
            }
            AudioDataSource(local, AudioResolver(OfflineAudioResolver(db.downloadDao()), metadata, cloud))
        }
        withContext(Dispatchers.Main) {
            val player = ExoPlayer.Builder(runner.targetContext).setMediaSourceFactory(DefaultMediaSourceFactory(factory)).build()
            try {
                player.setMediaItem(MediaItem.Builder().setUri(track.streamUrl).setCustomCacheKey(track.id).build())
                player.prepare()
                player.play()
                withTimeout(45_000L) {
                    while (!player.isPlaying || player.currentPosition < 50L) {
                        player.playerError?.let { throw it }
                        delay(80)
                    }
                }
                assertTrue(player.currentTracks.isTypeSelected(C.TRACK_TYPE_AUDIO))
                assertFalse(player.currentTracks.containsType(C.TRACK_TYPE_VIDEO))
                player.seekTo(60_000L)
                withTimeout(30_000L) {
                    while (!player.isPlaying || player.currentPosition <= 60_100L) {
                        player.playerError?.let { throw it }
                        delay(80)
                    }
                }
                assertEquals(setOf(target), opened.toSet())
            } finally {
                player.release()
                db.close()
            }
        }
    }
}
