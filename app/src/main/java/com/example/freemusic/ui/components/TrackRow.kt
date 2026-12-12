package com.example.freemusic.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.DownloadState
import com.example.freemusic.domain.model.DownloadStatus
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.toDurationText
import com.example.freemusic.ui.theme.LocalAppPalette

@Composable
fun TrackRow(
    track: Track,
    favorite: Boolean,
    onPlay: () -> Unit,
    onFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    downloadState: DownloadState? = null,
    showPlatform: Boolean = false,
) {
    CompactTrackRow(
        track = track,
        onPlay = onPlay,
        downloadState = downloadState,
        showPlatform = showPlatform,
        isCurrent = isCurrent,
        isPlaying = isPlaying,
    ) {
        FavoriteToggle(favorite = favorite, onToggle = { onFavorite(track) })
        PlaylistButton { onAddToPlaylist(track) }
    }
}

@Composable
fun PlaylistButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            MusicIcons.PlaylistAdd,
            modifier = Modifier.size(22.dp),
            contentDescription = stringResource(R.string.track_add_to_playlist),
            tint = LocalAppPalette.current.textSecondary,
        )
    }
}

@Composable
fun FavoriteToggle(favorite: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    val color by animateColorAsState(if (favorite) palette.accent else palette.textSecondary, label = "favorite")
    IconButton(onClick = onToggle, modifier = modifier) {
        Icon(
            modifier = Modifier.size(21.dp),
            imageVector = if (favorite) Icons.Default.Favorite else MusicIcons.Heart,
            contentDescription = stringResource(if (favorite) R.string.track_favorite_remove else R.string.track_favorite_add),
            tint = color,
        )
    }
}

@Composable
fun CompactTrackRow(
    track: Track,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    downloadState: DownloadState? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    showPlatform: Boolean = false,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val palette = LocalAppPalette.current
    Row(
        modifier = modifier.fillMaxWidth()
            .testTag("track-${track.id}")
            .clickable(
                onClickLabel = stringResource(if (isCurrent && isPlaying) R.string.player_pause else R.string.player_play),
                onClick = onPlay,
            )
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isCurrent && isPlaying) {
            TrackGlyph(track, 48.dp, true)
        } else {
            ArtworkCover(track, 48.dp, 9.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                track.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium,
                color = if (isCurrent) palette.accent else MaterialTheme.colorScheme.onSurface,
            )
            val source = when {
                track.isLocal -> stringResource(R.string.player_source_local)
                downloadState?.isPlayableOffline == true -> stringResource(R.string.player_source_downloaded)
                downloadState?.status == DownloadStatus.RUNNING -> stringResource(
                    R.string.download_in_progress,
                    downloadState.progressPercent,
                )
                showPlatform && track.platform != null -> track.platform
                else -> track.durationMs.toDurationText()
            }
            Text(
                "${track.artist}  ·  $source",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = palette.textSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        trailingAction?.invoke()
    }
}

@Composable
fun DeleteIconButton(contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(Icons.Default.Delete, contentDescription = contentDescription, tint = LocalAppPalette.current.textSecondary)
    }
}
