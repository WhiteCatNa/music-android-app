package com.example.freemusic.domain.model

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

/**
 * 播放器错误。区分「源不可用」和一般失败，前者通常意味着本地文件被删或链接失效，
 * UI 上需要给出不同的引导。
 */
sealed interface PlaybackError {
    data object SourceUnavailable : PlaybackError

    data object Network : PlaybackError

    data class Unknown(val code: String, val message: String?) : PlaybackError
}

/**
 * 播放状态完全由播放器回调驱动，UI 侧只读。
 * 任何字段都不应由 UI 直接推断或提前乐观更新，否则会和真实播放状态脱节。
 */
data class PlayerState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val error: PlaybackError? = null,
    /** 播放器仍处于错误状态时保留，独立于已读的提示条。 */
    val failure: PlaybackError? = null,
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}
