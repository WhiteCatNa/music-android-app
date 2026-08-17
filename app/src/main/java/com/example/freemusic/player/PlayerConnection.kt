package com.example.freemusic.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.freemusic.di.ApplicationScope
import com.example.freemusic.di.MainDispatcher
import com.example.freemusic.domain.model.PlaybackError
import com.example.freemusic.domain.model.PlayerState
import com.example.freemusic.domain.model.RepeatMode
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.DownloadRepository
import com.example.freemusic.domain.repository.LibraryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * UI 与 [PlaybackService] 之间的桥。
 *
 * 关键约束：[state] 只由 [Player.Listener] 回调和进度轮询写入，任何操作方法都不做乐观更新。
 * 早期实现由调用方手动维护状态，导致自动切歌、缓冲、音频焦点丢失时界面和实际播放不一致。
 */
@Singleton
class PlayerConnection
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val downloadRepository: DownloadRepository,
    private val libraryRepository: LibraryRepository,
    @ApplicationScope private val scope: CoroutineScope,
    @MainDispatcher private val mainDispatcher: CoroutineDispatcher,
) {
    private val mutableState = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = mutableState.asStateFlow()

    private val controllerReady = CompletableDeferred<MediaController>()
    private var controller: MediaController? = null

    /** 与播放器媒体项一一对应的领域队列，用 mediaId 关联。 */
    private var queue: List<Track> = emptyList()
    private var progressJob: Job? = null
    private var lastRecordedTrackId: String? = null

    private val listener =
        object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                syncFromPlayer()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) startProgressTicker() else stopProgressTicker()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // 自动切歌也走这里，所以界面上的曲目信息不会停留在上一首。
                syncFromPlayer()
                recordCurrentPlayback()
            }

            override fun onPlayerError(error: PlaybackException) {
                mutableState.update { it.copy(error = error.toDomain()) }
            }
        }

    init {
        connect()
    }

    private fun connect() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { mediaController ->
                        controller = mediaController
                        mediaController.addListener(listener)
                        controllerReady.complete(mediaController)
                        syncFromPlayer()
                    }.onFailure { error ->
                        mutableState.update {
                            it.copy(error = PlaybackError.Unknown("SESSION_CONNECT_FAILED", error.message))
                        }
                    }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun play(track: Track, tracks: List<Track>) {
        val startIndex = tracks.indexOfFirst { it.id == track.id }
        // 找不到起始曲目说明调用方传了不匹配的队列，退化成只播这一首，
        // 而不是像早期实现那样静默从队列第一首开始播。
        val (resolvedQueue, resolvedIndex) = if (startIndex >= 0) tracks to startIndex else listOf(track) to 0

        scope.launch(mainDispatcher) {
            val mediaController = controllerReady.await()
            val items = resolvedQueue.map { it.toMediaItem() }
            queue = resolvedQueue
            mutableState.update { it.copy(error = null) }
            mediaController.setMediaItems(items, resolvedIndex, C.TIME_UNSET)
            mediaController.prepare()
            mediaController.play()
            recordCurrentPlayback()
        }
    }

    fun togglePlayPause() = withController { if (it.isPlaying) it.pause() else it.play() }

    fun pause() = withController { it.pause() }

    fun resume() = withController { it.play() }

    /** 交给播放器自己切换媒体项，保留无缝衔接，也不会重建整个队列。 */
    fun skipNext() = withController { if (it.hasNextMediaItem()) it.seekToNextMediaItem() }

    fun skipPrevious() = withController {
        if (it.currentPosition > RESTART_THRESHOLD_MS || !it.hasPreviousMediaItem()) {
            it.seekTo(0)
        } else {
            it.seekToPreviousMediaItem()
        }
    }

    fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs.coerceAtLeast(0)) }

    fun seekToFraction(fraction: Float) = withController {
        val duration = it.duration
        if (duration != C.TIME_UNSET && duration > 0) {
            it.seekTo((duration * fraction.coerceIn(0f, 1f)).toLong())
        }
    }

    fun playAt(index: Int) = withController {
        if (index in queue.indices) {
            it.seekTo(index, 0L)
            it.play()
        }
    }

    fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }

    fun cycleRepeatMode() = withController {
        it.repeatMode =
            when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
    }

    fun removeFromQueue(index: Int) = withController { mediaController ->
        if (index !in queue.indices) return@withController
        mediaController.removeMediaItem(index)
        queue = queue.toMutableList().apply { removeAt(index) }
        syncFromPlayer()
    }

    fun clearError() = mutableState.update { it.copy(error = null) }

    private fun withController(block: (MediaController) -> Unit) {
        scope.launch(mainDispatcher) { block(controllerReady.await()) }
    }

    private fun syncFromPlayer() {
        val player = controller ?: return
        val index = player.currentMediaItemIndex
        val current =
            queue.getOrNull(index)
                ?: player.currentMediaItem?.mediaId?.let { id -> queue.firstOrNull { it.id == id } }
        val reportedDuration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }

        mutableState.update { previous ->
            previous.copy(
                currentTrack = current,
                queue = queue,
                currentIndex = if (queue.isEmpty()) -1 else index,
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = reportedDuration ?: current?.durationMs ?: 0L,
                bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode.toDomainRepeatMode(),
                hasNext = player.hasNextMediaItem(),
                hasPrevious = player.hasPreviousMediaItem(),
            )
        }
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob =
            scope.launch(mainDispatcher) {
                while (isActive) {
                    val player = controller ?: break
                    mutableState.update {
                        it.copy(
                            positionMs = player.currentPosition.coerceAtLeast(0L),
                            bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                        )
                    }
                    delay(PROGRESS_INTERVAL_MS)
                }
            }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun recordCurrentPlayback() {
        val track = mutableState.value.currentTrack ?: return
        if (track.id == lastRecordedTrackId) return
        lastRecordedTrackId = track.id
        scope.launch { libraryRepository.recordPlayback(track) }
    }

    private suspend fun Track.toMediaItem(): MediaItem {
        val localPath = downloadRepository.playableLocalPath(id)
        val uri = if (localPath != null) File(localPath).toUri() else streamUrl.toUri()
        return MediaItem
            .Builder()
            .setMediaId(id)
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata
                    .Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(artworkUrl.takeIf { it.isNotBlank() }?.toUri())
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build(),
            ).build()
    }

    private companion object {
        const val PROGRESS_INTERVAL_MS = 500L

        /** 播放超过 3 秒后按上一首先回到开头，符合主流播放器的习惯。 */
        const val RESTART_THRESHOLD_MS = 3_000L
    }
}

private fun Int.toDomainRepeatMode(): RepeatMode = when (this) {
    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
    else -> RepeatMode.OFF
}

private fun PlaybackException.toDomain(): PlaybackError = when (errorCode) {
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
    PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
    -> PlaybackError.SourceUnavailable

    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    -> PlaybackError.Network

    else -> PlaybackError.Unknown(errorCodeName, message)
}
