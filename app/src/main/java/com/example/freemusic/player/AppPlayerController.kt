package com.example.freemusic.player

import android.content.Context
import com.example.freemusic.data.DownloadRegistry
import com.example.freemusic.data.SharedPrefsDownloadRegistry
import com.example.freemusic.domain.PlayerState
import com.example.freemusic.domain.Track
import kotlinx.coroutines.flow.StateFlow

class AppPlayerController private constructor(
    private val coordinator: PlayerCoordinator
) {
    constructor(
        context: Context,
        downloadRegistry: DownloadRegistry = SharedPrefsDownloadRegistry(context)
    ) : this(
        coordinator = PlayerCoordinator(
            playerEngine = ExoPlayerEngine(context),
            playbackResolver = PlaybackResolver(downloadRegistry)
        )
    )

    val playerState: StateFlow<PlayerState> = coordinator.playerState

    fun play(track: Track, queue: List<Track>) {
        coordinator.play(track, queue)
    }

    fun pause() {
        coordinator.pause()
    }

    fun resume() {
        coordinator.resume()
    }

    fun skipNext() {
        coordinator.skipNext()
    }

    fun skipPrevious() {
        coordinator.skipPrevious()
    }

    fun release() {
        coordinator.release()
    }
}
