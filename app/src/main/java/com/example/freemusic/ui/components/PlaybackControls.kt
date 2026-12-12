package com.example.freemusic.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.RepeatMode
import com.example.freemusic.domain.model.toDurationText
import com.example.freemusic.ui.theme.LocalAppPalette

@Composable
fun PlayPauseButton(playing: Boolean, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier =
        modifier
            .size(size)
            .clip(CircleShape)
            .border(1.7.dp, MaterialTheme.colorScheme.onSurface, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(
            targetState = playing,
            animationSpec = tween(durationMillis = 220),
            label = "playPauseCrossfade",
        ) { isPlaying ->
            Icon(
                if (isPlaying) MusicIcons.Pause else Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(size * 0.52f),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun TransportControls(
    playing: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    buttonSize: Dp = 64.dp,
) {
    val playPauseLabel = stringResource(if (playing) R.string.player_pause else R.string.player_play)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        if (!compact) {
            IconButton(onClick = onPrevious, enabled = hasPrevious) {
                Icon(
                    MusicIcons.SkipPrevious,
                    contentDescription = stringResource(R.string.player_previous),
                    modifier = Modifier.size(31.dp),
                )
            }
        }
        IconButton(
            onClick = onPlayPause,
            modifier = Modifier.size(buttonSize.coerceAtLeast(48.dp)).semantics { contentDescription = playPauseLabel },
        ) {
            PlayPauseButton(playing = playing, size = buttonSize)
        }
        if (!compact) {
            IconButton(onClick = onNext, enabled = hasNext) {
                Icon(
                    MusicIcons.SkipNext,
                    contentDescription = stringResource(R.string.player_next),
                    modifier = Modifier.size(31.dp),
                )
            }
        }
    }
}

/**
 * 拖动过程中用本地状态接管进度，避免播放器每 500ms 的位置回调把滑块拽回去。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackProgress(positionMs: Long, durationMs: Long, onSeekToFraction: (Float) -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val playbackFraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val displayedFraction = if (dragging) dragFraction else playbackFraction
    val displayedPosition = if (dragging) (durationMs * dragFraction).toLong() else positionMs
    val seekBarLabel = stringResource(R.string.player_seek_bar)

    Column(modifier = modifier.fillMaxWidth()) {
        Slider(
            value = displayedFraction,
            onValueChange = {
                dragging = true
                dragFraction = it
            },
            onValueChangeFinished = {
                onSeekToFraction(dragFraction)
                dragging = false
            },
            enabled = durationMs > 0,
            modifier =
            Modifier
                .fillMaxWidth()
                .semantics { contentDescription = seekBarLabel },
            thumb = {
                Box(Modifier.size(12.dp).background(MaterialTheme.colorScheme.onSurface, CircleShape))
            },
            track = { slider ->
                val color = MaterialTheme.colorScheme.onSurface
                Box(Modifier.fillMaxWidth().height(3.dp).background(color.copy(alpha = 0.24f), CircleShape)) {
                    Box(Modifier.fillMaxWidth(slider.value.coerceIn(0f, 1f)).height(3.dp).background(color, CircleShape))
                }
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                displayedPosition.toDurationText(),
                color = palette.textSecondary,
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                durationMs.toDurationText(),
                color = palette.textSecondary,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
fun ShuffleButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            MusicIcons.Shuffle,
            contentDescription =
            stringResource(
                if (enabled) R.string.player_shuffle_on else R.string.player_shuffle_off,
            ),
            tint = if (enabled) palette.accent else palette.textSecondary,
        )
    }
}

@Composable
fun RepeatButton(mode: RepeatMode, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            imageVector = if (mode == RepeatMode.ONE) MusicIcons.RepeatOne else MusicIcons.Repeat,
            contentDescription =
            stringResource(
                when (mode) {
                    RepeatMode.OFF -> R.string.player_repeat_off
                    RepeatMode.ALL -> R.string.player_repeat_all
                    RepeatMode.ONE -> R.string.player_repeat_one
                },
            ),
            tint = if (mode == RepeatMode.OFF) palette.textSecondary else palette.accent,
        )
    }
}
