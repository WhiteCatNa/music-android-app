package com.example.freemusic.player

import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi

/**
 * 只接受从起点开始、未跳转且自然结束的一次播放。使用播放器实际播放的时间，
 * 暂停与缓冲不计时。列表自动切换和最后一曲结束分别由 Media3 的两种事件报告。
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal class PlaybackCompletion(
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val completed: (String, String, Long) -> Unit,
) : Player.Listener {
    private var listening: Listening? = null
    private var canStart = true
    private var pausedAtEnd = false

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        pausedAtEnd = !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
            finish(oldPosition.mediaItem?.mediaId, oldPosition.positionMs)
        }
        reset(newPosition.positionMs == 0L)
    }

    override fun onEvents(player: Player, events: Player.Events) {
        val current = player.currentMediaItem
        val id = current?.mediaId
        val uri = current?.localConfiguration?.uri
        val unavailable = player.playerError != null || player.isPlayingAd
        if (id.isNullOrBlank() || uri == null || unavailable) {
            reset(!unavailable)
            return
        }
        if (pausedAtEnd || player.playbackState == Player.STATE_ENDED) {
            finish(id, player.currentPosition)
            return
        }
        if (listening?.id != id && listening != null) reset(true)
        if (player.isPlaying && canStart && listening == null) {
            canStart = false
            if (player.currentPosition in 0..START_LIMIT_MS && uri.scheme in ONLINE_SCHEMES) {
                listening = Listening(id, uri.toString())
            }
        }
        listening?.update(clock(), player.isPlaying, player.duration)
    }

    private fun reset(start: Boolean) {
        listening = null
        pausedAtEnd = false
        canStart = start
    }

    private fun finish(id: String?, end: Long) {
        val heard = listening ?: return
        reset(false)
        heard.update(clock(), false, 0)
        if (heard.id == id && heard.finished(end)) completed(heard.id, heard.uri, end)
    }

    private class Listening(val id: String, val uri: String) {
        private var playingSince: Long? = null
        private var playedMs = 0L
        private var durationMs = 0L

        fun update(now: Long, playing: Boolean, duration: Long) {
            if (duration > 0L) durationMs = duration
            playingSince?.let { playedMs += (now - it).coerceAtLeast(0L) }
            playingSince = if (playing) now else null
        }

        fun finished(end: Long) = durationMs > 0 &&
            end in (durationMs - TOLERANCE_MS)..(durationMs + TOLERANCE_MS) &&
            playedMs >= durationMs - TOLERANCE_MS
    }

    private companion object {
        val ONLINE_SCHEMES = setOf("biliaudio", "cloudmusic", "https")
        const val START_LIMIT_MS = 1000L
        const val TOLERANCE_MS = 1500L
    }
}
