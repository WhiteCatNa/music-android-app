package com.example.freemusic.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.PlayerState
import com.example.freemusic.ui.components.ArtworkCover
import com.example.freemusic.ui.components.TransportControls
import com.example.freemusic.ui.theme.LocalNeonPalette
import com.example.freemusic.ui.util.isCompactWidth

@Composable
fun MiniPlayer(
    playerState: PlayerState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = playerState.currentTrack ?: return
    val palette = LocalNeonPalette.current
    val compact = isCompactWidth(threshold = 380)

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF18223E)),
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        modifier =
        modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
    ) {
        Column {
            Row(
                modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = stringResource(R.string.nav_player), onClick = onExpand)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtworkCover(track = track, size = 48.dp, cornerRadius = 14.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (track.isLocal) {
                            "${track.artist} · ${stringResource(R.string.player_source_local)}"
                        } else {
                            track.artist
                        },
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                TransportControls(
                    playing = playerState.isPlaying,
                    hasPrevious = playerState.hasPrevious,
                    hasNext = playerState.hasNext,
                    onPrevious = onPrevious,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    compact = compact,
                    buttonSize = 46.dp,
                )
            }
            LinearProgressIndicator(
                progress = { playerState.progressFraction },
                modifier =
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(palette.outline),
                color = palette.accentMint,
                trackColor = Color.Transparent,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
    }
}
