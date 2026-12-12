package com.example.freemusic.ui

import androidx.annotation.StringRes
import com.example.freemusic.R
import com.example.freemusic.domain.model.Alternate
import com.example.freemusic.domain.model.AppError
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.PlaybackError

/**
 * 一次性的用户提示。带 id 是为了让 Snackbar 能区分「同样文案的两次提示」，
 * 否则连续两次同样的失败只会弹一次。
 */
data class UiMessage(
    val id: Long,
    @StringRes val textRes: Int,
    val formatArgs: List<Any> = emptyList(),
    @StringRes val actionRes: Int? = null,
    val action: (() -> Unit)? = null,
    val alternate: Alternate? = null,
) {
    companion object {
        private var counter = 0L

        fun of(
            @StringRes textRes: Int,
            formatArgs: List<Any> = emptyList(),
            @StringRes actionRes: Int? = null,
            action: (() -> Unit)? = null,
        ): UiMessage = UiMessage(++counter, textRes, formatArgs, actionRes, action)
    }
}

@StringRes
fun AppError.toMessageRes(): Int = when (this) {
    AppError.Network -> R.string.error_network
    AppError.Timeout -> R.string.error_request_timeout
    AppError.CatalogNotConfigured -> R.string.error_generic
    is AppError.Server -> if (code == 429) R.string.error_rate_limit else R.string.error_generic
    is AppError.Unknown -> R.string.error_generic
}

@StringRes
fun PlaybackError.toMessageRes(): Int = when (this) {
    PlaybackError.SourceUnavailable -> R.string.error_playback_source_unavailable
    PlaybackError.Network -> R.string.error_network
    is PlaybackError.Unknown -> R.string.error_playback
}

@StringRes
fun AudioStatus.labelRes(): Int = when (this) {
    AudioStatus.RESPONDED -> R.string.sources_audio_yes
    AudioStatus.UNAVAILABLE -> R.string.check_missing
    AudioStatus.RESTRICTED -> R.string.check_restricted
    AudioStatus.LIMITED -> R.string.check_limited
    AudioStatus.INCOMPLETE -> R.string.check_incomplete
    AudioStatus.TIMED_OUT -> R.string.check_timeout
    AudioStatus.FAILED -> R.string.check_error
}
