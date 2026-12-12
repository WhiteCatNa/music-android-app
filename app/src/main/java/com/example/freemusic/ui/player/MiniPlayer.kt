package com.example.freemusic.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.PlayerState
import com.example.freemusic.ui.components.MusicIcons
import com.example.freemusic.ui.theme.LocalAppPalette
import com.example.freemusic.ui.util.isCompactWidth

@Composable
fun MiniPlayer(
    playerState: PlayerState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    onQueueItemSelected: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    modifier: Modifier = Modifier,
    progress: () -> Float = { playerState.progressFraction },
) {
    val track = playerState.currentTrack ?: return
    val palette = LocalAppPalette.current
    val compact = isCompactWidth(threshold = 380)

    var queueOpen by rememberSaveable { mutableStateOf(false) }
    if (queueOpen) {
        PlaybackQueueSheet(playerState, onQueueItemSelected, onRemove, onPlayPause) { queueOpen = false }
    }
    Row(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
            .testTag("mini-player").clickable(onClickLabel = stringResource(R.string.nav_player), onClick = onExpand)
            .padding(start = 16.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).background(Color(0xFF18181B), CircleShape), contentAlignment = Alignment.Center) {
            RecordCover(track, playerState.isPlaying, 33.dp)
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(
                if (playerState.isBuffering) stringResource(R.string.player_buffering) else track.artist,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = palette.textSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (!compact) {
            IconButton(onClick = onPrevious, enabled = playerState.hasPrevious) {
                Icon(MusicIcons.SkipPrevious, stringResource(R.string.player_previous))
            }
        }
        IconButton(onClick = onPlayPause) {
            Box(Modifier.size(33.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    val stroke = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(palette.outline, style = stroke)
                    drawArc(palette.accent, -90f, 360f * progress().coerceIn(0f, 1f), useCenter = false, style = stroke)
                }
                val playing = playerState.isPlaying
                Icon(
                    if (playing) MusicIcons.Pause else Icons.Default.PlayArrow,
                    stringResource(if (playing) R.string.player_pause else R.string.player_play),
                    Modifier.size(21.dp),
                )
            }
        }
        if (!compact) {
            IconButton(onClick = onNext, enabled = playerState.hasNext) {
                Icon(MusicIcons.SkipNext, stringResource(R.string.player_next))
            }
        }
        IconButton(onClick = { queueOpen = true }) {
            Icon(MusicIcons.QueueMusic, stringResource(R.string.queue_expand))
        }
    }
}
