package com.example.freemusic.ui.player

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.example.freemusic.R
import com.example.freemusic.domain.DownloadPolicy
import com.example.freemusic.domain.model.DownloadState
import com.example.freemusic.domain.model.DownloadStatus
import com.example.freemusic.domain.model.PlayerState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.toDurationText
import com.example.freemusic.ui.UiMessage
import com.example.freemusic.ui.components.ArtworkCover
import com.example.freemusic.ui.components.EmptyStateCard
import com.example.freemusic.ui.components.FavoriteToggle
import com.example.freemusic.ui.components.MetaChip
import com.example.freemusic.ui.components.PlaybackProgress
import com.example.freemusic.ui.components.RepeatButton
import com.example.freemusic.ui.components.ShuffleButton
import com.example.freemusic.ui.components.TransportControls
import com.example.freemusic.ui.theme.LocalNeonPalette
import com.example.freemusic.ui.util.responsiveCoverSize
import com.example.freemusic.ui.util.screenContentMaxWidth
import com.example.freemusic.ui.util.screenHorizontalPadding

@Composable
fun PlayerScreen(
    playerState: PlayerState,
    downloadState: DownloadState?,
    isFavorite: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekToFraction: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onDownload: (Track) -> Unit,
    onDeleteDownload: (Track) -> Unit,
    onQueueItemSelected: (Int) -> Unit,
    onMessage: (UiMessage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalNeonPalette.current
    val track = playerState.currentTrack

    Box(
        modifier =
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF181D3A), Color(0xFF12152A), MaterialTheme.colorScheme.background),
                ),
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (track == null) {
            Column(modifier = Modifier.padding(horizontal = screenHorizontalPadding(), vertical = 32.dp)) {
                EmptyStateCard(
                    stringResource(R.string.player_empty_title),
                    stringResource(R.string.player_empty_body),
                )
            }
            return@Box
        }

        // 内容项数量固定，用普通可滚动 Column 比 LazyColumn 更省一层组合开销。
        Column(
            modifier =
            Modifier
                .widthIn(max = screenContentMaxWidth())
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = screenHorizontalPadding(), vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ArtworkCover(track = track, size = responsiveCoverSize(), cornerRadius = 30.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        track.title,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Start,
                    )
                    Text(track.artist, color = palette.textSecondary)
                }
                FavoriteToggle(
                    favorite = isFavorite,
                    onToggle = { onToggleFavorite(track) },
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    MetaChip(
                        text =
                        stringResource(
                            when {
                                track.isLocal -> R.string.player_source_local
                                downloadState?.status == DownloadStatus.COMPLETED -> R.string.player_source_downloaded
                                else -> R.string.player_source_online
                            },
                        ),
                        icon = Icons.Default.Headphones,
                    )
                }
                item { MetaChip(track.album, Icons.Default.LibraryMusic) }
                item { MetaChip(track.durationMs.toDurationText(), Icons.Default.GraphicEq) }
            }

            PlaybackProgress(
                positionMs = playerState.positionMs,
                durationMs = playerState.durationMs,
                onSeekToFraction = onSeekToFraction,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                ShuffleButton(enabled = playerState.shuffleEnabled, onClick = onToggleShuffle)
                TransportControls(
                    playing = playerState.isPlaying,
                    hasPrevious = playerState.hasPrevious,
                    hasNext = playerState.hasNext,
                    onPrevious = onPrevious,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    modifier = Modifier.weight(1f),
                )
                RepeatButton(mode = playerState.repeatMode, onClick = onCycleRepeat)
            }

            if (playerState.isBuffering) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = palette.accentMint,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.player_buffering),
                        color = palette.textSecondary,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            DownloadAction(
                track = track,
                downloadState = downloadState,
                onDownload = onDownload,
                onDeleteDownload = onDeleteDownload,
            )

            LicenseCard(track = track, onMessage = onMessage)

            if (playerState.queue.size > 1) {
                QueueSection(
                    playerState = playerState,
                    onQueueItemSelected = onQueueItemSelected,
                )
            }
        }
    }
}

@Composable
private fun DownloadAction(track: Track, downloadState: DownloadState?, onDownload: (Track) -> Unit, onDeleteDownload: (Track) -> Unit) {
    val status = downloadState?.status ?: DownloadStatus.NOT_DOWNLOADED

    when {
        track.isLocal ->
            ActionChip(
                label = stringResource(R.string.download_local_no_need),
                icon = Icons.Default.Download,
                enabled = false,
                onClick = {},
            )

        status == DownloadStatus.COMPLETED ->
            ActionChip(
                label = stringResource(R.string.download_delete),
                icon = Icons.Default.Download,
                enabled = true,
                onClick = { onDeleteDownload(track) },
            )

        status == DownloadStatus.RUNNING || status == DownloadStatus.QUEUED ->
            ActionChip(
                label = stringResource(R.string.download_in_progress, downloadState?.progressPercent ?: 0),
                icon = Icons.Default.Download,
                enabled = false,
                onClick = {},
            )

        DownloadPolicy.canDownload(track) ->
            ActionChip(
                label =
                stringResource(
                    if (status == DownloadStatus.FAILED) R.string.download_failed else R.string.download_allowed,
                ),
                icon = Icons.Default.Download,
                enabled = true,
                onClick = { onDownload(track) },
            )

        else ->
            ActionChip(
                label = stringResource(R.string.download_not_allowed),
                icon = Icons.Default.Download,
                enabled = false,
                onClick = {},
            )
    }
}

/**
 * 展示曲目的授权信息与来源页链接。曲库把许可证随曲目一起下发，
 * 但此前界面上从未呈现，既不满足署名要求也让用户无从查证来源。
 */
@Composable
private fun LicenseCard(track: Track, onMessage: (UiMessage) -> Unit) {
    val palette = LocalNeonPalette.current
    val context = LocalContext.current

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, palette.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.license_section_title),
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = if (track.isLocal) stringResource(R.string.license_local_track) else track.licenseName,
                color = palette.textSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
            if (track.licenseUrl.isNotBlank()) {
                Row(
                    modifier =
                    Modifier.clickable {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, track.licenseUrl.toUri()))
                        } catch (error: ActivityNotFoundException) {
                            onMessage(UiMessage.of(R.string.license_open_failed))
                        }
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = palette.accentMint,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.license_view_source),
                        color = palette.accentMint,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueSection(playerState: PlayerState, onQueueItemSelected: (Int) -> Unit) {
    val palette = LocalNeonPalette.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(R.string.player_queue_title), fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(R.string.player_queue_count, playerState.queue.size),
                color = palette.textSecondary,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        playerState.queue.forEachIndexed { index, queued ->
            val isCurrent = index == playerState.currentIndex
            Row(
                modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable { onQueueItemSelected(index) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${index + 1}",
                    color = if (isCurrent) palette.accentMint else palette.textSecondary,
                    modifier = Modifier.width(28.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        queued.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isCurrent) palette.accentMint else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        queued.artist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = palette.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(queued.durationMs.toDurationText(), color = palette.textSecondary)
            }
        }
    }
}

@Composable
private fun ActionChip(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    val palette = LocalNeonPalette.current
    val contentColor = if (enabled) Color.Black else MaterialTheme.colorScheme.onSurface

    Card(
        colors =
        CardDefaults.cardColors(
            containerColor = if (enabled) palette.accentMint else palette.surfaceMuted,
        ),
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = contentColor)
            Spacer(Modifier.width(8.dp))
            Text(label, color = contentColor)
        }
    }
}
