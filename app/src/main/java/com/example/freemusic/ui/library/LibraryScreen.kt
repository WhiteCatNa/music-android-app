package com.example.freemusic.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.Playlist
import com.example.freemusic.domain.model.Track
import com.example.freemusic.ui.components.CatalogTabs
import com.example.freemusic.ui.components.CompactTrackRow
import com.example.freemusic.ui.components.DeleteIconButton
import com.example.freemusic.ui.components.EmptyStateCard
import com.example.freemusic.ui.components.MusicIcons
import com.example.freemusic.ui.components.PlaylistButton
import com.example.freemusic.ui.components.ResponsiveLazyColumn
import com.example.freemusic.ui.components.albumLandscape
import com.example.freemusic.ui.search.AudioCheckScreen
import com.example.freemusic.ui.search.FindOnlineVersions
import com.example.freemusic.ui.search.onlineCandidates
import com.example.freemusic.ui.theme.LocalAppPalette

@Composable
internal fun LibraryScreen(
    state: LibraryUiState,
    localCount: Int?,
    onPlay: (Track, List<Track>) -> Unit,
    onLocal: () -> Unit,
    onSelect: (Long?) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onDeleteDownload: (Track) -> Unit,
    onAdd: (Track) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Track) -> Unit,
    tab: LibraryTab = LibraryTab.PLAYLISTS,
    onTabChange: (LibraryTab) -> Unit = {},
    currentId: String? = null,
    playing: Boolean = false,
    onToggle: () -> Unit = {},
    onClearFinished: () -> Unit = {},
    inspect: (suspend (Track) -> AudioStatus)? = null,
    findVersions: FindOnlineVersions? = null,
    onSaveCollection: (String, List<Track>) -> Unit = { _, _ -> },
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Playlist?>(null) }
    val selected = state.selected
    BackHandler(enabled = selected != null) { onSelect(null) }
    val tracks = state.tracksFor(tab)
    val scheme = MaterialTheme.colorScheme
    val list = androidx.compose.runtime.key(selected?.id, tab) { rememberLazyListState() }
    val online = remember(tracks, tab, selected?.id) { state.reviewCandidates(tab) }
    var checking by remember(selected?.id, tab) { mutableStateOf(emptyList<Track>()) }
    if (checking.isNotEmpty() && inspect != null) {
        val name = stringResource(R.string.check_save_as, selected?.name ?: stringResource(tab.title))
        AudioCheckScreen(checking, inspect, onPlay, { checking = emptyList() }, findVersions = findVersions) {
            onSaveCollection(name, it)
        }
        return
    }
    androidx.compose.runtime.key(selected?.id, tab) {
        ResponsiveLazyColumn(
            listState = list,
            gradient = Brush.verticalGradient(listOf(LocalAppPalette.current.backgroundGlow, scheme.background)),
            contentPadding = PaddingValues(vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item("heading") {
                LibraryHeading(selected, localCount, onSelect, onLocal) { deleting = it }
            }
            if (selected == null) {
                item("tabs") {
                    CatalogTabs(
                        LibraryTab.entries.map { stringResource(it.title) },
                        tab.ordinal,
                        { onTabChange(LibraryTab.entries[it]) },
                    )
                }
            }
            if (selected == null && tab == LibraryTab.PLAYLISTS) {
                item("create") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.home_lists), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        TextButton(onClick = { creating = true }) {
                            Icon(Icons.Default.Add, null, Modifier.size(19.dp))
                            Text(stringResource(R.string.library_create_playlist))
                        }
                    }
                }
                if (state.playlists.isEmpty()) {
                    item { EmptyStateCard(stringResource(R.string.library_no_lists), stringResource(R.string.library_list_hint)) }
                }
                items(state.playlists, key = { it.id }) { playlist ->
                    PlaylistItem(playlist, { onSelect(playlist.id) }) {
                        DeleteIconButton(stringResource(R.string.library_playlist_delete), { deleting = playlist })
                    }
                }
            } else if (tracks.isEmpty()) {
                item {
                    LibraryEmpty(selected != null, tab)
                }
            } else {
                if (selected == null && tab == LibraryTab.FINISHED) {
                    item("finished-notice") { FinishedNotice(onClearFinished) }
                }
                item("play-all") {
                    LibraryActions(tracks, onPlay, online.isNotEmpty() && inspect != null) { checking = online }
                }
                itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                    CompactTrackRow(
                        track,
                        { if (currentId == track.id) onToggle() else onPlay(track, tracks) },
                        isCurrent = currentId == track.id,
                        isPlaying = playing,
                    ) {
                        when {
                            selected != null -> TrackMenu(index, tracks.size, onMove) { onRemove(track) }
                            tab == LibraryTab.OFFLINE -> DeleteIconButton(stringResource(R.string.download_delete), {
                                onDeleteDownload(track)
                            })
                            else -> PlaylistButton { onAdd(track) }
                        }
                    }
                }
            }
        }
    }
    if (creating) {
        PlaylistDialog(emptyList(), { creating = false }, onCreatePlaylist)
    }
    deleting?.let { playlist ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.library_playlist_delete)) },
            text = { Text(stringResource(R.string.confirm_playlist_delete, playlist.name)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    onDeletePlaylist(playlist)
                }) {
                    Text(stringResource(R.string.delete), color = scheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun LibraryUiState.reviewCandidates(tab: LibraryTab): List<Track> =
    if (tab == LibraryTab.OFFLINE && selected == null) emptyList() else tracksFor(tab).onlineCandidates()

@Composable
private fun LibraryActions(tracks: List<Track>, onPlay: (Track, List<Track>) -> Unit, canCheck: Boolean, check: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Button(onClick = { onPlay(tracks.first(), tracks) }) {
            Icon(Icons.Default.PlayArrow, null)
            Text(stringResource(R.string.play_all, tracks.size))
        }
        if (canCheck) {
            TextButton(check, modifier = Modifier.testTag("inspect-library")) {
                Icon(MusicIcons.Wave, null, Modifier.size(18.dp))
                Text(stringResource(R.string.audio_check), Modifier.padding(start = 5.dp))
            }
        }
    }
}

@Composable
private fun LibraryEmpty(playlist: Boolean, tab: LibraryTab) {
    val (title, subtitle) = when {
        playlist -> R.string.library_no_tracks to R.string.library_list_hint
        tab == LibraryTab.FINISHED -> R.string.finished_empty to R.string.finished_empty_hint
        tab == LibraryTab.OFFLINE -> R.string.library_downloads_empty_title to R.string.library_downloads_empty_body
        else -> R.string.library_favorites_empty_title to R.string.library_favorites_empty_body
    }
    EmptyStateCard(stringResource(title), stringResource(subtitle))
}

@Composable
private fun FinishedNotice(clear: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.finished_hint),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = LocalAppPalette.current.textSecondary,
        )
        TextButton({ confirming = true }) { Text(stringResource(R.string.search_history_clear)) }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.finished_clear_title)) },
            text = { Text(stringResource(R.string.finished_clear_note)) },
            confirmButton = {
                TextButton({
                    confirming = false
                    clear()
                }) {
                    Text(stringResource(R.string.search_history_clear), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton({ confirming = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun TrackMenu(index: Int, count: Int, onMove: (Int, Int) -> Unit, onRemove: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.track_options)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.move_up)) },
                enabled = index > 0,
                onClick = {
                    open = false
                    onMove(index, index - 1)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.move_down)) },
                enabled = index < count - 1,
                onClick = {
                    open = false
                    onMove(index, index + 1)
                },
            )
            DropdownMenuItem(text = { Text(stringResource(R.string.remove_from_playlist)) }, onClick = {
                open = false
                onRemove()
            })
        }
    }
}

@Composable
private fun PlaylistItem(playlist: Playlist, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).albumLandscape(playlist.id.hashCode() and Int.MAX_VALUE),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.22f)))
            Icon(MusicIcons.QueueMusic, null, tint = Color.White)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text(
                stringResource(R.string.library_playlist_track_count, playlist.trackCount),
                style = MaterialTheme.typography.bodySmall,
                color = LocalAppPalette.current.textSecondary,
            )
        }
        trailing?.invoke()
    }
}

@Composable
fun PlaylistDialog(
    playlists: List<Playlist>,
    dismiss: () -> Unit,
    create: (String) -> Unit,
    appendToQueue: (() -> Unit)? = null,
    initialName: String = "",
    collectionSize: Int = 0,
    choose: ((Playlist) -> Unit)? = null,
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName.take(80)) }
    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 16.dp),
        onDismissRequest = dismiss,
        title = {
            val title = when {
                collectionSize > 0 -> stringResource(R.string.collection_confirm, collectionSize)
                choose == null -> stringResource(R.string.library_create_playlist)
                else -> stringResource(R.string.add_to)
            }
            Text(title)
        },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (collectionSize > 0) {
                    Text(stringResource(R.string.collection_note), style = MaterialTheme.typography.bodySmall)
                }
                if (choose != null) {
                    LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 230.dp)) {
                        if (appendToQueue != null) {
                            item("queue") {
                                TextButton(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        appendToQueue()
                                        dismiss()
                                    },
                                ) {
                                    Icon(MusicIcons.QueueMusic, null)
                                    Text(stringResource(R.string.queue_append), modifier = Modifier.padding(start = 8.dp))
                                }
                            }
                        }
                        items(playlists, key = { it.id }) { playlist ->
                            PlaylistItem(playlist, {
                                choose(playlist)
                                dismiss()
                            })
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.library_playlist_name_hint)) },
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                create(name.trim())
                dismiss()
            }) {
                val action = when {
                    collectionSize > 0 -> R.string.collection_save
                    choose == null -> R.string.library_create_playlist
                    else -> R.string.create_and_add
                }
                Text(stringResource(action))
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun LibraryHeading(
    selected: Playlist?,
    localCount: Int?,
    onSelect: (Long?) -> Unit,
    onLocal: () -> Unit,
    onDelete: (Playlist) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (selected != null) {
            IconButton(onClick = { onSelect(null) }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
            }
        }
        Text(
            selected?.name ?: stringResource(R.string.library_title),
            style = MaterialTheme.typography.headlineLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected == null) {
            TextButton(onClick = onLocal) {
                val label = if (localCount == null) {
                    stringResource(R.string.home_section_local)
                } else {
                    stringResource(R.string.home_chip_local_count, localCount)
                }
                Text(label)
            }
        } else {
            DeleteIconButton(stringResource(R.string.library_playlist_delete), { onDelete(selected) })
        }
    }
}

private fun LibraryUiState.tracksFor(tab: LibraryTab): List<Track> = when {
    selected != null -> tracks
    tab == LibraryTab.FAVORITES -> favorites
    tab == LibraryTab.OFFLINE -> downloadedTracks
    tab == LibraryTab.FINISHED -> finished
    else -> emptyList()
}
