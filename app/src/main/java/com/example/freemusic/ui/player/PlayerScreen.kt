package com.example.freemusic.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.freemusic.R
import com.example.freemusic.domain.DownloadPolicy
import com.example.freemusic.domain.model.Alternate
import com.example.freemusic.domain.model.DownloadState
import com.example.freemusic.domain.model.DownloadStatus
import com.example.freemusic.domain.model.PlayerState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.alternate
import com.example.freemusic.player.PlaybackTimer
import com.example.freemusic.player.PlaybackTraffic
import com.example.freemusic.player.PlaybackUsage
import com.example.freemusic.player.dataSize
import com.example.freemusic.ui.components.FavoriteToggle
import com.example.freemusic.ui.components.MusicIcons
import com.example.freemusic.ui.components.PlaybackProgress
import com.example.freemusic.ui.components.PlaylistButton
import com.example.freemusic.ui.components.RepeatButton
import com.example.freemusic.ui.components.ShuffleButton
import com.example.freemusic.ui.components.TransportControls
import com.example.freemusic.ui.theme.DarkColors
import com.example.freemusic.ui.theme.LocalAppPalette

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
    onAdd: (Track) -> Unit,
    onCancel: (Track) -> Unit,
    onRemove: (Int) -> Unit,
    onDeleteDownload: (Track) -> Unit,
    onQueueItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    positionMs: () -> Long = { playerState.positionMs },
    onCollapse: () -> Unit = {},
    onDiscover: () -> Unit = {},
    lyrics: LyricsState = LyricsState(),
    onLyrics: (Track, Boolean) -> Unit = { _, _ -> },
    onPickLyrics: (Track) -> Unit = {},
    onSeekLine: (Long) -> Unit = {},
    onAlternate: (Alternate) -> Unit = {},
    traffic: PlaybackTraffic? = null,
    timer: PlaybackTimer? = null,
) {
    val track = playerState.currentTrack
    if (track == null) {
        Column(
            modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(MusicIcons.Disc, null, Modifier.size(84.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.player_empty_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.player_empty_body), color = LocalAppPalette.current.textSecondary)
            Button(onClick = onDiscover) { Text(stringResource(R.string.player_browse)) }
        }
        return
    }
    var words by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(track.id, words) {
        if (words) onLyrics(track, false)
    }
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf(false) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    if (queueOpen) PlaybackQueueSheet(playerState, onQueueItemSelected, onRemove, onPlayPause) { queueOpen = false }
    if (details) SongDetails(track, downloadState, onAlternate, traffic) { details = false }
    if (deletingId == track.id) {
        AlertDialog(
            onDismissRequest = { deletingId = null },
            title = { Text(stringResource(R.string.player_download_delete_title)) },
            text = { Text(stringResource(R.string.player_download_delete_hint)) },
            confirmButton = {
                TextButton(onClick = {
                    deletingId = null
                    onDeleteDownload(track)
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deletingId = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    // 唱片页使用深色底，底部面板沿用用户选择的全局主题。
    MaterialTheme(colorScheme = DarkColors) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides DarkColors.onSurface,
        ) {
            BoxWithConstraints(modifier.fillMaxSize().background(playerBackground(track))) {
                val narrow = maxWidth < 350.dp
                val wide = maxWidth >= 560.dp && maxWidth > maxHeight
                val available = if (wide) maxWidth * 0.42f else maxWidth * 0.79f
                val recovery = playerState.recoveryHeight
                val discHeight = if (wide) maxHeight * 0.89f else maxHeight - 284.dp - recovery
                val diameter = minOf(available, discHeight / 1.2f, 390.dp).coerceAtLeast(134.dp)
                val freeSpace = maxHeight - 260.dp - recovery - if (wide) 0.dp else diameter * 1.2f
                val gap = (freeSpace / 5f).coerceIn(5.dp, 44.dp)
                val disc = Modifier.testTag("player-disc").clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.home_art_hint),
                ) { details = true }
                val artwork: @Composable () -> Unit = {
                    if (words) {
                        key(track.id) {
                            LyricsPane(
                                diameter * 1.2f,
                                lyrics.forTrack(track.id),
                                positionMs,
                                onSeekLine,
                                { onPickLyrics(track) },
                                { onLyrics(track, true) },
                            )
                        }
                    } else {
                        Turntable(track, playerState.isPlaying, diameter, disc)
                    }
                }
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    if (wide) {
                        Box(Modifier.widthIn(max = available), contentAlignment = Alignment.Center) { artwork() }
                    }
                    LazyColumn(
                        modifier = Modifier.widthIn(max = 530.dp).fillMaxSize().testTag("player-list"),
                        contentPadding = PaddingValues(horizontal = if (narrow) 12.dp else 20.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically),
                    ) {
                        item("heading") { SongHeader(track, onCollapse, timer) { details = true } }
                        if (!wide) {
                            item("art") { artwork() }
                        }
                        if (playerState.failure != null) {
                            item("recovery") {
                                RecoveryActions(track, onPlayPause, onAlternate)
                            }
                        }
                        item("queue") {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                                FavoriteToggle(isFavorite, { onToggleFavorite(track) })
                                TextButton(onClick = { words = !words }, modifier = Modifier.testTag("lyrics-toggle")) {
                                    Text(
                                        stringResource(if (words) R.string.lyrics_hide else R.string.lyrics_show),
                                        color = DarkColors.onSurface,
                                    )
                                }
                                DownloadAction(
                                    track,
                                    downloadState,
                                    { onDownload(track) },
                                    { onCancel(track) },
                                    { deletingId = track.id },
                                    { details = true },
                                )
                                PlaylistButton { onAdd(track) }
                                if (playerState.queue.isNotEmpty()) {
                                    val count = stringResource(R.string.player_queue_count, playerState.queue.size)
                                    Row(
                                        Modifier.clickable(role = Role.Button) { queueOpen = true }
                                            .semantics { stateDescription = count }.heightIn(min = 48.dp),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(MusicIcons.QueueMusic, null)
                                        Text(stringResource(R.string.player_queue_title), style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                        item("progress-${track.id}") {
                            PlaybackProgress(positionMs(), playerState.durationMs, onSeekToFraction)
                        }
                        item("controls") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ShuffleButton(playerState.shuffleEnabled, onToggleShuffle)
                                TransportControls(
                                    playing = playerState.isPlaying,
                                    hasPrevious = playerState.hasPrevious,
                                    hasNext = playerState.hasNext,
                                    onPrevious = onPrevious,
                                    onPlayPause = onPlayPause,
                                    onNext = onNext,
                                    modifier = Modifier.weight(1f),
                                    buttonSize = if (narrow) 56.dp else 64.dp,
                                )
                                RepeatButton(playerState.repeatMode, onCycleRepeat)
                            }
                        }
                    }
                }
                if (playerState.isBuffering) {
                    CircularProgressIndicator(
                        Modifier.align(Alignment.BottomCenter).size(19.dp),
                        color = DarkColors.onSurface,
                        strokeWidth = 2.dp,
                    )
                }
            }
        }
    }
}

private val PlayerState.recoveryHeight get() = if (failure != null) 52.dp else 0.dp

@Composable
private fun SongHeader(track: Track, collapse: () -> Unit, timer: PlaybackTimer?, details: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = collapse) {
            Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.player_minimize), Modifier.size(30.dp))
        }
        Column(
            Modifier.weight(1f).clickable(onClick = details).padding(horizontal = 4.dp).centerTitle(timer != null),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                track.title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                track.artist,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = DarkColors.onSurface.copy(alpha = 0.8f),
            )
        }
        if (timer != null) SleepButton(timer, track.id)
        IconButton(onClick = details) { Icon(Icons.Default.MoreVert, stringResource(R.string.player_details)) }
    }
}

// 右侧比左侧多一个 48 dp 的定时按钮。标题短时仍对齐唱片中心，标题长时可以使用左侧余量。
private fun Modifier.centerTitle(timer: Boolean): Modifier = if (!timer) {
    this
} else {
    layout { child, bounds ->
        val title = child.measure(bounds.copy(minWidth = 0))
        val width = maxOf(bounds.minWidth, title.width)
        val extra = width - title.width
        layout(width, title.height) {
            title.placeRelative(minOf(extra, extra / 2 + 24.dp.roundToPx()), 0)
        }
    }
}

@Composable
private fun DownloadAction(
    track: Track,
    state: DownloadState?,
    download: () -> Unit,
    cancel: () -> Unit,
    delete: () -> Unit,
    info: () -> Unit,
) {
    val status = state?.status ?: DownloadStatus.NOT_DOWNLOADED
    when {
        track.isLocal -> {
            IconButton(onClick = info) {
                val label = R.string.download_local_no_need
                Icon(MusicIcons.Disc, stringResource(label))
            }
        }
        status == DownloadStatus.COMPLETED -> {
            IconButton(onClick = delete) {
                Icon(MusicIcons.Download, stringResource(R.string.download_delete), tint = DarkColors.primary)
            }
        }
        status == DownloadStatus.QUEUED || status == DownloadStatus.RUNNING -> {
            val text = if (status == DownloadStatus.QUEUED) {
                stringResource(R.string.queue_waiting)
            } else {
                stringResource(R.string.download_in_progress, state?.progressPercent ?: 0)
            }
            val label = stringResource(R.string.download_cancel)
            IconButton(onClick = cancel, modifier = Modifier.semantics { contentDescription = "$text · $label" }) {
                if (status == DownloadStatus.QUEUED) {
                    CircularProgressIndicator(Modifier.size(25.dp), strokeWidth = 2.dp)
                } else {
                    CircularProgressIndicator({ (state?.progressPercent ?: 0) / 100f }, Modifier.size(25.dp), strokeWidth = 2.dp)
                }
                Box(Modifier.size(9.dp).background(DarkColors.onSurface))
            }
        }
        DownloadPolicy.canDownload(track) -> {
            IconButton(onClick = download) {
                val label = if (status == DownloadStatus.FAILED) R.string.download_failed else R.string.download_allowed
                Icon(MusicIcons.Download, stringResource(label))
            }
        }
        else -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SongDetails(
    track: Track,
    state: DownloadState?,
    onAlternate: (Alternate) -> Unit,
    traffic: PlaybackTraffic?,
    dismiss: () -> Unit,
) {
    val source = when {
        track.isLocal -> stringResource(R.string.player_source_local)
        state?.isPlayableOffline == true -> stringResource(R.string.player_source_downloaded)
        else -> track.platform ?: stringResource(R.string.player_source_online)
    }
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(track.title, style = MaterialTheme.typography.titleLarge)
            Text(track.artist, color = LocalAppPalette.current.textSecondary)
            if (track.album.isNotBlank()) DetailRow(R.string.player_album, track.album)
            DetailRow(R.string.player_source, source)
            if (!track.isLocal && traffic != null) {
                val usage by remember(track.id, traffic) { traffic.observe(track.id) }.collectAsStateWithLifecycle(PlaybackUsage())
                DetailRow(R.string.traffic_track, usage.song.dataSize())
            }
            if (!track.isLocal) {
                val download = if (DownloadPolicy.canDownload(track)) R.string.download_allowed else R.string.download_not_allowed
                DetailRow(R.string.player_download, stringResource(download))
            }
            DetailRow(
                R.string.license_section_title,
                if (track.isLocal) stringResource(R.string.license_local_track) else track.licenseName,
            )
            track.alternate()?.let { request ->
                TextButton(onClick = {
                    dismiss()
                    onAlternate(request)
                }) { Text(stringResource(R.string.find_version)) }
            }
            val uri = track.licenseUrl.toUri()
            if (uri.scheme == "https" || uri.scheme == "http") {
                SelectionContainer { DetailRow(R.string.license_source, track.licenseUrl) }
            }
        }
    }
}

@Composable
private fun DetailRow(label: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Text(stringResource(label), Modifier.widthIn(min = 70.dp), color = LocalAppPalette.current.textSecondary)
        Text(value, Modifier.weight(1f), fontWeight = FontWeight.Medium)
    }
}
