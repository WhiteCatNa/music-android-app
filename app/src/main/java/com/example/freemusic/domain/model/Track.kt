package com.example.freemusic.domain.model

/**
 * 曲目来源。取代早期用 id 前缀 "local-" 判断本地曲目的做法，
 * 那种约定在曲目跨层传递时很容易被破坏。
 */
enum class TrackSource {
    ONLINE,
    LOCAL,
}

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val streamUrl: String,
    val artworkUrl: String,
    val licenseName: String,
    val licenseUrl: String,
    val downloadAllowed: Boolean,
    val downloadUrl: String? = null,
    val source: TrackSource = TrackSource.ONLINE,
) {
    val isLocal: Boolean get() = source == TrackSource.LOCAL

    val isNetease: Boolean get() = streamUrl.startsWith("cloudmusic://song/")

    val isBiliAudio: Boolean get() = streamUrl.startsWith("biliaudio://")

    val platform: String?
        get() = when {
            isLocal -> null
            isNetease -> "网易云音乐"
            isBiliAudio -> "哔哩哔哩"
            id.startsWith("jamendo-") -> "Jamendo"
            streamUrl.startsWith("https://api.audius.co/") -> "Audius"
            else -> null
        }
}

fun Long.toDurationText(): String {
    val totalSeconds = (this / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
