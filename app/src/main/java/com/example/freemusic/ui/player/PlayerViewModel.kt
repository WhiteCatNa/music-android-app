package com.example.freemusic.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.freemusic.R
import com.example.freemusic.domain.model.DownloadRequestResult
import com.example.freemusic.domain.model.DownloadState
import com.example.freemusic.domain.model.PlayerState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.DownloadRepository
import com.example.freemusic.domain.repository.LibraryRepository
import com.example.freemusic.player.PlayerConnection
import com.example.freemusic.ui.UiMessage
import com.example.freemusic.ui.toMessageRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 全局播放视图模型。挂在 Activity 作用域上，让迷你播放器、播放页和列表共享同一份状态。
 */
@HiltViewModel
class PlayerViewModel
@Inject
constructor(
    private val playerConnection: PlayerConnection,
    private val downloadRepository: DownloadRepository,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {
    val playerState: StateFlow<PlayerState> = playerConnection.state

    val downloadStates: StateFlow<Map<String, DownloadState>> =
        downloadRepository
            .observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    val favoriteIds: StateFlow<Set<String>> =
        libraryRepository
            .observeFavoriteIds()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())

    private val mutableMessage = MutableStateFlow<UiMessage?>(null)
    val message: StateFlow<UiMessage?> = mutableMessage.asStateFlow()

    init {
        viewModelScope.launch {
            playerConnection.state.collect { state ->
                val error = state.error ?: return@collect
                mutableMessage.update { UiMessage.of(error.toMessageRes()) }
                playerConnection.clearError()
            }
        }
    }

    fun play(track: Track, queue: List<Track>) = playerConnection.play(track, queue)

    fun togglePlayPause() = playerConnection.togglePlayPause()

    fun skipNext() = playerConnection.skipNext()

    fun skipPrevious() = playerConnection.skipPrevious()

    fun seekToFraction(fraction: Float) = playerConnection.seekToFraction(fraction)

    fun playQueueItem(index: Int) = playerConnection.playAt(index)

    fun removeQueueItem(index: Int) = playerConnection.removeFromQueue(index)

    fun toggleShuffle() = playerConnection.toggleShuffle()

    fun cycleRepeatMode() = playerConnection.cycleRepeatMode()

    fun toggleFavorite(track: Track) {
        viewModelScope.launch { libraryRepository.toggleFavorite(track) }
    }

    fun download(track: Track) {
        viewModelScope.launch {
            val messageRes =
                when (downloadRepository.enqueue(track)) {
                    DownloadRequestResult.Enqueued -> R.string.download_queued
                    DownloadRequestResult.AlreadyDownloaded -> R.string.download_completed
                    DownloadRequestResult.NotAllowed -> R.string.download_not_allowed
                    DownloadRequestResult.InsufficientStorage -> R.string.download_insufficient_space
                }
            mutableMessage.update { UiMessage.of(messageRes) }
        }
    }

    fun deleteDownload(track: Track) {
        viewModelScope.launch {
            downloadRepository.delete(track.id)
            mutableMessage.update { UiMessage.of(R.string.download_deleted) }
        }
    }

    fun postMessage(uiMessage: UiMessage) = mutableMessage.update { uiMessage }

    fun consumeMessage() = mutableMessage.update { null }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
