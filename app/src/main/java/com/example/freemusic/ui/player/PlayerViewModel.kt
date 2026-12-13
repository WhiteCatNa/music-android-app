package com.example.freemusic.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.freemusic.R
import com.example.freemusic.domain.model.DownloadRequestResult
import com.example.freemusic.domain.model.DownloadState
import com.example.freemusic.domain.model.PlayerState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.alternate
import com.example.freemusic.domain.repository.DownloadRepository
import com.example.freemusic.domain.repository.LibraryRepository
import com.example.freemusic.player.PlaybackTimer
import com.example.freemusic.player.PlaybackTraffic
import com.example.freemusic.player.PlayerConnection
import com.example.freemusic.ui.UiMessage
import com.example.freemusic.ui.toMessageRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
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
    val traffic: PlaybackTraffic,
    val timer: PlaybackTimer,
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
                val message = when {
                    state.currentTrack?.isBiliAudio == true -> R.string.bili_unavailable
                    state.currentTrack?.isNetease == true -> R.string.netease_unavailable
                    else -> error.toMessageRes()
                }
                val alternate = state.currentTrack?.alternate()
                val button = if (alternate == null) null else R.string.find_version
                mutableMessage.update { UiMessage.of(message, actionRes = button).copy(alternate = alternate) }
                playerConnection.clearError()
            }
        }
    }

    fun play(track: Track, queue: List<Track>) = playerConnection.play(track, queue)

    fun replaceCurrent(originalId: String, track: Track) = playerConnection.replaceCurrent(originalId, track)

    fun togglePlayPause() = playerConnection.togglePlayPause()

    fun skipNext() = playerConnection.skipNext()

    fun skipPrevious() = playerConnection.skipPrevious()

    fun seekToLine(ms: Long) = playerConnection.seekTo(ms)

    fun seekToFraction(fraction: Float) = playerConnection.seekToFraction(fraction)

    fun playQueueItem(index: Int) = playerConnection.playAt(index)

    fun appendToQueue(track: Track) {
        playerConnection.append(track) { added ->
            val message = if (added) R.string.queue_appended else R.string.queue_already_present
            postMessage(UiMessage.of(message, listOf(track.title)))
        }
    }

    fun removeQueueItem(index: Int) = playerConnection.removeFromQueue(index)

    fun toggleShuffle() = playerConnection.toggleShuffle()

    fun cycleRepeatMode() = playerConnection.cycleRepeatMode()

    fun toggleFavorite(track: Track) {
        change { libraryRepository.toggleFavorite(track) }
    }

    fun download(track: Track) {
        change {
            val messageRes =
                when (downloadRepository.enqueue(track)) {
                    DownloadRequestResult.Failed -> R.string.download_failed
                    DownloadRequestResult.Enqueued -> R.string.download_queued
                    DownloadRequestResult.AlreadyDownloaded -> R.string.download_completed
                    DownloadRequestResult.NotAllowed -> R.string.download_not_allowed
                    DownloadRequestResult.InsufficientStorage -> R.string.download_insufficient_space
                }
            mutableMessage.update { UiMessage.of(messageRes) }
        }
    }

    fun cancelDownload(track: Track) {
        change { downloadRepository.cancel(track.id) }
    }

    fun deleteDownload(track: Track) {
        change {
            downloadRepository.delete(track.id)
            mutableMessage.update { UiMessage.of(R.string.download_deleted) }
        }
    }

    private fun change(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Player", "未能更新收藏或下载", error)
                postMessage(UiMessage.of(R.string.error_generic))
            }
        }
    }

    fun postMessage(uiMessage: UiMessage) = mutableMessage.update { uiMessage }

    fun consumeMessage() = mutableMessage.update { null }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
