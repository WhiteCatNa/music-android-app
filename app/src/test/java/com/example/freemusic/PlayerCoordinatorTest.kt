package com.example.freemusic

import com.example.freemusic.data.DownloadRegistry
import com.example.freemusic.data.SampleMusicRepository
import com.example.freemusic.player.PlaybackResolver
import com.example.freemusic.player.PlayerCoordinator
import com.example.freemusic.player.PlayerEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerCoordinatorTest {
    @Test
    fun playLaunchUsesDownloadedFileWhenAvailable() = runTest {
        val track = SampleMusicRepository().getTrack("mozart-violin-3")!!
        val localFile = File.createTempFile("freemusic-test", ".mp3").apply { writeText("stub") }
        val engine = FakePlayerEngine()
        val coordinator = PlayerCoordinator(
            playerEngine = engine,
            playbackResolver = PlaybackResolver(
                registryFor(mapOf(track.id to localFile.absolutePath))
            )
        )

        coordinator.play(track, listOf(track))

        assertEquals(localFile.toURI().toString(), coordinator.playerState.value.currentMediaUri)
        assertEquals(1, engine.playCalls)
        localFile.delete()
    }

    @Test
    fun pauseAndResumeUpdateState() = runTest {
        val tracks = SampleMusicRepository().getFeaturedTracks()
        val engine = FakePlayerEngine()
        val coordinator = PlayerCoordinator(
            playerEngine = engine,
            playbackResolver = PlaybackResolver(registryFor())
        )

        coordinator.play(tracks.first(), tracks)
        coordinator.pause()
        assertFalse(coordinator.playerState.value.isPlaying)
        coordinator.resume()
        assertTrue(coordinator.playerState.value.isPlaying)
    }
}

private fun registryFor(downloads: Map<String, String> = emptyMap()): DownloadRegistry =
    object : DownloadRegistry {
        override fun expectedFilePath(trackId: String): String = downloads[trackId] ?: "/tmp/$trackId.mp3"
        override fun markQueued(trackId: String, localPath: String) = Unit
        override fun getLocalPath(trackId: String): String? = downloads[trackId]
        override fun hasPlayableDownload(trackId: String): Boolean = downloads.containsKey(trackId)
    }

private class FakePlayerEngine : PlayerEngine {
    var playCalls = 0
    var pauseCalls = 0
    var lastItems: List<String> = emptyList()

    override fun setQueue(uris: List<String>, startIndex: Int, startPositionMs: Long) {
        lastItems = uris
    }

    override fun prepare() = Unit

    override fun play() {
        playCalls += 1
    }

    override fun pause() {
        pauseCalls += 1
    }

    override fun release() = Unit
}
