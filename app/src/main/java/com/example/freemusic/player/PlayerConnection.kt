package com.example.freemusic.player

import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import com.example.freemusic.di.ApplicationScope
import com.example.freemusic.di.DefaultDispatcher
import com.example.freemusic.di.MainDispatcher
import com.example.freemusic.domain.model.PlaybackError
import com.example.freemusic.domain.model.PlayerState
import com.example.freemusic.domain.model.RepeatMode
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.LibraryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    private val store: PlaybackStore,
    @DefaultDispatcher private val background: CoroutineDispatcher,
    private val libraryRepository: LibraryRepository,
    @ApplicationScope private val scope: CoroutineScope,
    @MainDispatcher private val mainDispatcher: CoroutineDispatcher,
) {
    private val mutableState = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = mutableState.asStateFlow()

    private val link = ControllerLink(context, ::attach) {
        stopProgressTicker()
        mutableState.update { it.copy(isPlaying = false, isBuffering = false) }
    }
    private var selection: Job? = null

    /** 与播放器媒体项一一对应的领域队列，用 mediaId 关联。 */
    private var queue: List<Track> = emptyList()
    private var progressJob: Job? = null
    private var lastRecordedTrackId: String? = null

    private val listener =
        object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                syncFromPlayer()
                if (player.playbackState == Player.STATE_ENDED) lastRecordedTrackId = null
                if (player.isPlaying) recordCurrentPlayback()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) startProgressTicker() else stopProgressTicker()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                lastRecordedTrackId = null
            }

            override fun onPlayerError(error: PlaybackException) {
                mutableState.update { it.copy(error = error.toDomain()) }
            }
        }

    init {
        scope.launch(mainDispatcher) {
            try {
                store.observe(state)
            } finally {
                // 控制器的生命周期跟随应用作用域。关闭后不再收到旧队列的状态事件。
                link.current?.let { player ->
                    player.removeListener(listener)
                    player.release()
                }
            }
        }
        // 首帧组成期间不启动连接超时计时。旧队列仍通过 attach 恢复，用户点播始终可以直接连接。
        scope.launch {
            if (store.hasQueue()) withController { /* 恢复后等待用户续播。 */ }
        }
    }

    private suspend fun attach(player: MediaController) {
        if (player.mediaItemCount == 0) {
            val saved = state.value.takeIf { it.currentTrack != null } ?: store.restore()
            if (saved != null) {
                val items = buildItems(saved.queue)
                queue = saved.queue
                player.setMediaItems(items, saved.currentIndex, saved.positionMs)
                player.shuffleModeEnabled = saved.shuffleEnabled
                player.repeatMode = when (saved.repeatMode) {
                    RepeatMode.ONE -> Player.REPEAT_MODE_ONE
                    RepeatMode.ALL -> Player.REPEAT_MODE_ALL
                    RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                }
            }
        } else {
            val ids = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }
            if (queue.map { it.id } != ids) queue = libraryRepository.getTracks(ids)
        }
        player.addListener(listener)
        syncFromPlayer()
        if (player.isPlaying) startProgressTicker()
    }

    fun play(track: Track, tracks: List<Track>) {
        val startIndex = tracks.indexOfFirst { it.id == track.id }
        // 找不到起始曲目说明调用方传了不匹配的队列，退化成只播这一首，
        // 而不是像早期实现那样静默从队列第一首开始播。
        val (resolvedQueue, resolvedIndex) = if (startIndex >= 0) tracks to startIndex else listOf(track) to 0

        selection?.cancel()
        selection = execute { mediaController ->
            val items = buildItems(resolvedQueue)
            currentCoroutineContext().ensureActive()
            if (link.current !== mediaController) return@execute
            queue = resolvedQueue
            mutableState.update { it.copy(error = null) }
            mediaController.setMediaItems(items, resolvedIndex, C.TIME_UNSET)
            mediaController.prepare()
            mediaController.play()
        }
    }

    /** 用户确认后仅替换当前项。若等待期间已切歌或该版本已在队列中，则放弃旧操作。 */
    fun replaceCurrent(originalId: String, track: Track) = withController { player ->
        val index = player.currentMediaItemIndex
        val sameTrack = queue.getOrNull(index)?.id == originalId && player.currentMediaItem?.mediaId == originalId
        if (!sameTrack || selection?.isActive == true || queue.any { it.id == track.id }) return@withController
        val updated = queue.toMutableList().apply { this[index] = track }
        val item = track.toMediaItem()
        player.replaceMediaItem(index, item)
        queue = updated
        player.seekTo(index, 0L)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
        syncFromPlayer()
    }

    /** 只追加到队尾，不替换媒体项，不打断正在播放的歌曲。 */
    fun append(track: Track, onResult: (Boolean) -> Unit) {
        val pending = selection
        execute { player ->
            pending?.join()
            if (link.current !== player || selection !== pending) return@execute
            if (queue.any { it.id == track.id }) {
                onResult(false)
                return@execute
            }
            val item = track.toMediaItem()
            if (player.playbackState == Player.STATE_ENDED || player.mediaItemCount == 0) player.pause()
            player.addMediaItem(item)
            queue = queue + track
            syncFromPlayer()
            onResult(true)
        }
    }

    fun togglePlayPause() = withController {
        if (it.isPlaying || (it.playbackState == Player.STATE_BUFFERING && it.playWhenReady)) {
            it.pause()
        } else {
            if (it.playbackState == Player.STATE_ENDED) it.seekToDefaultPosition()
            if (it.playbackState == Player.STATE_IDLE) it.prepare()
            it.play()
        }
    }

    fun pause() {
        selection?.cancel()
        withController { it.pause() }
    }

    fun resume() = withController { it.play() }

    /** 交给播放器自己切换媒体项，保留无缝衔接，也不会重建整个队列。 */
    fun skipNext() = withController {
        if (it.hasNextMediaItem()) it.moveAfterError { seekToNextMediaItem() }
    }

    private fun Player.moveAfterError(move: Player.() -> Unit) {
        val failed = playerError != null
        move()
        if (failed) {
            prepare()
            play()
        }
    }

    fun skipPrevious() = withController {
        if (it.currentPosition > RESTART_THRESHOLD_MS || !it.hasPreviousMediaItem()) {
            it.seekTo(0)
        } else {
            it.moveAfterError { seekToPreviousMediaItem() }
        }
    }

    fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs.coerceAtLeast(0)) }

    fun seekToFraction(fraction: Float) = withController {
        val duration = it.duration.takeIf { ms -> ms > 0 } ?: state.value.durationMs
        if (duration > 0) {
            it.seekTo((duration * fraction.coerceIn(0f, 1f)).toLong())
        }
    }

    fun playAt(index: Int) = withController {
        if (index in queue.indices) {
            it.seekTo(index, 0L)
            if (it.playbackState == Player.STATE_IDLE) it.prepare()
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
        if (queue.size == 1) return@withController
        queue = queue.toMutableList().apply { removeAt(index) }
        mediaController.removeMediaItem(index)
        syncFromPlayer()
    }

    fun clearError() = mutableState.update { it.copy(error = null) }

    private fun withController(block: (MediaController) -> Unit) {
        execute { block(it) }
    }

    private fun execute(block: suspend (MediaController) -> Unit): Job = scope.launch(mainDispatcher) {
        try {
            block(link.get())
        } catch (error: CancellationException) {
            currentCoroutineContext().ensureActive()
            mutableState.update { it.copy(error = PlaybackError.Unknown("SESSION_CANCELLED", error.message)) }
        } catch (error: Exception) {
            Log.w("PlayerConnection", "播放指令失败", error)
            mutableState.update { it.copy(error = PlaybackError.Unknown("SESSION_FAILED", error.message)) }
        }
    }

    private fun syncFromPlayer() {
        val player = link.current ?: return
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
                isPlaying = player.isPlaying || (player.playbackState == Player.STATE_BUFFERING && player.playWhenReady),
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                failure = player.playerError?.toDomain(),
                positionMs = if (player.playbackState == Player.STATE_ENDED) 0L else player.currentPosition.coerceAtLeast(0L),
                durationMs = reportedDuration ?: current?.durationMs ?: 0L,
                bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode.toDomainRepeatMode(),
                hasNext = player.hasNextMediaItem(),
                hasPrevious = current != null,
            )
        }
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob =
            scope.launch(mainDispatcher) {
                while (isActive) {
                    val player = link.current ?: break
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
        scope.launch {
            try {
                libraryRepository.recordPlayback(track)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("PlayerConnection", "未能记录播放历史", error)
            }
        }
    }

    private suspend fun buildItems(tracks: List<Track>): List<MediaItem> = withContext(background) {
        tracks.map {
            ensureActive()
            it.toMediaItem()
        }
    }

    private companion object {
        const val PROGRESS_INTERVAL_MS = 500L

        /** 播放超过 3 秒后按上一首先回到开头，符合主流播放器的习惯。 */
        const val RESTART_THRESHOLD_MS = 3_000L
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun Track.toMediaItem(): MediaItem = MediaItem
    .Builder()
    .setMediaId(id)
    .setUri(streamUrl.toUri())
    .setCustomCacheKey(if (isLocal) null else id)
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
