package com.example.freemusic.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.DownloadState
import com.example.freemusic.domain.model.DownloadStatus
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.toDurationText
import com.example.freemusic.ui.theme.LocalNeonPalette
import com.example.freemusic.ui.util.isCompactWidth
import kotlinx.coroutines.delay

@Composable
fun TrackRow(
    track: Track,
    favorite: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    onFavorite: ((Track) -> Unit)? = null,
    onAddToPlaylist: ((Track) -> Unit)? = null,
) {
    val palette = LocalNeonPalette.current
    val compact = isCompactWidth()
    val artworkSize = if (compact) 58.dp else 66.dp
    val rowDescription =
        stringResource(
            R.string.track_row_description,
            track.title,
            track.artist,
            track.durationMs.toDurationText(),
        )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        border =
        BorderStroke(
            1.dp,
            when {
                isCurrent -> palette.accentMint
                track.isLocal -> palette.accentSky.copy(alpha = 0.35f)
                else -> palette.outline
            },
        ),
        modifier =
        modifier
            .fillMaxWidth()
            .testTag("track-${track.id}"),
    ) {
        Column(
            modifier =
            Modifier
                .clickable(onClickLabel = stringResource(R.string.player_play), onClick = onPlay)
                .semantics { contentDescription = rowDescription }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 0.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrackGlyph(track = track, size = artworkSize, isAnimating = isCurrent && isPlaying)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(
                        track.artist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = palette.textSecondary,
                    )
                    Text(
                        if (track.isLocal) stringResource(R.string.track_local_prefix, track.album) else track.album,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = palette.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (!compact) {
                    TrackActions(track, favorite, onPlay, onFavorite, onAddToPlaylist)
                }
            }
            if (compact) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TrackActions(track, favorite, onPlay, onFavorite, onAddToPlaylist)
                }
            }
        }
    }
}

@Composable
private fun TrackActions(
    track: Track,
    favorite: Boolean,
    onPlay: () -> Unit,
    onFavorite: ((Track) -> Unit)?,
    onAddToPlaylist: ((Track) -> Unit)?,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (onFavorite != null) {
            LikeButton(track = track, favorite = favorite, onFavorite = onFavorite)
        }
        IconButton(onClick = onPlay) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = stringResource(R.string.player_play),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (onAddToPlaylist != null) {
            IconButton(onClick = { onAddToPlaylist(track) }) {
                Icon(
                    Icons.AutoMirrored.Filled.PlaylistAdd,
                    contentDescription = stringResource(R.string.track_add_to_playlist),
                )
            }
        }
    }
}

@Composable
private fun LikeButton(track: Track, favorite: Boolean, onFavorite: (Track) -> Unit) {
    val palette = LocalNeonPalette.current
    var pop by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pop) 1.3f else 1f,
        animationSpec = tween(durationMillis = 150),
        label = "likePop",
    )
    val tint by animateColorAsState(
        targetValue = if (favorite) palette.accentPink else palette.accentMint,
        animationSpec = tween(durationMillis = 220),
        label = "likeColor",
    )

    LaunchedEffect(pop) {
        if (pop) {
            delay(160)
            pop = false
        }
    }

    IconButton(
        onClick = {
            pop = true
            onFavorite(track)
        },
    ) {
        Icon(
            imageVector = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription =
            stringResource(
                if (favorite) R.string.track_favorite_remove else R.string.track_favorite_add,
            ),
            tint = tint,
            modifier = Modifier.scale(scale),
        )
    }
}

@Composable
fun FavoriteToggle(favorite: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalNeonPalette.current
    IconButton(onClick = onToggle, modifier = modifier) {
        Icon(
            imageVector = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription =
            stringResource(
                if (favorite) R.string.track_favorite_remove else R.string.track_favorite_add,
            ),
            tint = if (favorite) palette.accentPink else palette.accentMint,
        )
    }
}

@Composable
fun CompactTrackRow(
    track: Track,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    downloadState: DownloadState? = null,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val palette = LocalNeonPalette.current
    val rowDescription =
        stringResource(
            R.string.track_row_description,
            track.title,
            track.artist,
            track.durationMs.toDurationText(),
        )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        border =
        BorderStroke(
            1.dp,
            if (track.isLocal) palette.accentSky.copy(alpha = 0.35f) else palette.outline,
        ),
        modifier =
        modifier
            .fillMaxWidth()
            .testTag("track-${track.id}"),
    ) {
        Row(
            modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.player_play), onClick = onPlay)
                .semantics { contentDescription = rowDescription }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArtworkCover(track = track, size = 54.dp, cornerRadius = 16.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(
                    track.artist,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = sourceLabel(track, downloadState),
                    color = if (track.isLocal) palette.accentSky else palette.accentPink,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Text(track.durationMs.toDurationText(), color = palette.textSecondary)
            if (trailingAction != null) {
                Spacer(Modifier.width(4.dp))
                trailingAction()
            }
        }
    }
}

@Composable
private fun sourceLabel(track: Track, downloadState: DownloadState?): String = when {
    track.isLocal -> stringResource(R.string.player_source_local)
    downloadState?.status == DownloadStatus.COMPLETED -> stringResource(R.string.player_source_downloaded)
    downloadState?.status == DownloadStatus.RUNNING ->
        stringResource(R.string.download_in_progress, downloadState.progressPercent)

    else -> stringResource(R.string.player_source_online)
}

@Composable
fun DeleteIconButton(contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            Icons.Default.Delete,
            contentDescription = contentDescription,
            tint = LocalNeonPalette.current.textSecondary,
        )
    }
}
