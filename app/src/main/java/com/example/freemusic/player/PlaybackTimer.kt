package com.example.freemusic.player

import android.os.SystemClock
import androidx.annotation.MainThread
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.freemusic.di.ApplicationScope
import com.example.freemusic.di.MainDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SleepPlan {
    data object Off : SleepPlan
    data class AfterTrack(val id: String) : SleepPlan
    data class Timed(val deadlineMs: Long) : SleepPlan {
        fun remaining(now: Long) = (deadlineMs - now).coerceAtLeast(0)
    }
}

/** 计时跟随播放服务。用单调时钟计算剩余时间，无需通知、闹钟或后台唤醒权限。 */
@Singleton
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackTimer internal constructor(private val scope: CoroutineScope, private val clock: () -> Long) {
    @Inject
    constructor(
        @ApplicationScope scope: CoroutineScope,
        @MainDispatcher main: CoroutineDispatcher,
    ) : this(CoroutineScope(scope.coroutineContext + main), SystemClock::elapsedRealtime)

    private val active = MutableStateFlow<SleepPlan>(SleepPlan.Off)
    val plan = active.asStateFlow()
    private var alarm: Job? = null
    private var owner: ExoPlayer? = null

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val single = active.value as? SleepPlan.AfterTrack ?: return
            if (mediaItem?.mediaId != single.id || reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) cancel()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) cancel()
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (owner !== player || active.value == SleepPlan.Off) return
            val expired = (active.value as? SleepPlan.Timed)?.remaining(clock()) == 0L
            when {
                player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED -> cancel()
                expired -> pause(player)
            }
        }
    }

    @MainThread
    internal fun connect(player: ExoPlayer) {
        disconnect()
        owner = player
        player.addListener(listener)
    }

    @MainThread
    internal fun disconnect() {
        cancel()
        owner?.removeListener(listener)
        owner = null
    }

    @MainThread
    fun afterTrack(id: String): Boolean {
        val player = owner ?: return false
        if (player.currentMediaItem?.mediaId != id || player.playbackState == Player.STATE_ENDED) return false
        cancel()
        active.value = SleepPlan.AfterTrack(id)
        player.pauseAtEndOfMediaItems = true
        return true
    }

    @MainThread
    fun start(minutes: Int): Boolean {
        val player = owner ?: return false
        if (minutes !in 1..180 || player.currentMediaItem == null || player.playbackState == Player.STATE_ENDED) return false
        cancel()
        val timer = SleepPlan.Timed(clock() + minutes * 60_000L)
        active.value = timer
        alarm = scope.launch {
            // 深度休眠后重新计算，后台不需要每秒刷新倒计时。
            while (active.value === timer && owner === player) {
                val remaining = timer.remaining(clock())
                if (remaining == 0L) {
                    pause(player)
                    break
                }
                delay(minOf(remaining, 60_000L))
            }
        }
        return true
    }

    private fun pause(player: Player) {
        cancel()
        if (player.playWhenReady) player.pause()
    }

    @MainThread
    fun cancel() {
        alarm?.cancel()
        alarm = null
        val afterSong = active.value is SleepPlan.AfterTrack
        active.value = SleepPlan.Off
        if (afterSong) owner?.pauseAtEndOfMediaItems = false
    }
}
