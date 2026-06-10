package com.example.freemusic.player

import com.example.freemusic.domain.PlayerState
import com.example.freemusic.domain.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class PlayerCoordinator(
    private val playerEngine: PlayerEngine,
    private val playbackResolver: PlaybackResolver
) {
    private val mutableState = MutableStateFlow(PlayerState())
    val playerState: StateFlow<PlayerState> = mutableState

    fun play(track: Track, queue: List<Track>) {
        val startIndex = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playerEngine.setQueue(playbackResolver.resolveQueue(queue), startIndex, 0L)
        playerEngine.prepare()
        playerEngine.play()
        mutableState.value = PlayerState(
            currentTrack = track,
            isPlaying = true,
            queue = queue,
            currentMediaUri = playbackResolver.resolveUri(track)
        )
    }

    fun pause() {
        playerEngine.pause()
        mutableState.value = mutableState.value.copy(isPlaying = false)
    }

    fun resume() {
        playerEngine.play()
        mutableState.value = mutableState.value.copy(isPlaying = true)
    }

    fun skipNext() {
        val state = mutableState.value
        val current = state.currentTrack ?: return
        val next = state.queue.getOrNull(state.queue.indexOfFirst { it.id == current.id } + 1) ?: return
        play(next, state.queue)
    }

    fun skipPrevious() {
        val state = mutableState.value
        val current = state.currentTrack ?: return
        val previous = state.queue.getOrNull(state.queue.indexOfFirst { it.id == current.id } - 1) ?: return
        play(previous, state.queue)
    }

    fun release() {
        playerEngine.release()
    }
}
