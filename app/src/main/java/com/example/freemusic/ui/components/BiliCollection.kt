package com.example.freemusic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.BiliLink
import com.example.freemusic.domain.model.Track
import com.example.freemusic.ui.search.AudioCheckScreen
import com.example.freemusic.ui.search.FindOnlineVersions
import com.example.freemusic.ui.theme.LocalAppPalette

@Composable
internal fun BiliCollectionEntry(onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.padding(vertical = 5.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceContainer).testTag("bili-collection").clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(72.dp, 46.dp).clip(RoundedCornerShape(8.dp)).albumLandscape(1),
            contentAlignment = Alignment.Center,
        ) {
            Icon(MusicIcons.Headphones, null, Modifier.size(23.dp), tint = androidx.compose.ui.graphics.Color.White)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(R.string.bili_title), fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(R.string.bili_total, BiliCatalog.tracks.size),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
    }
}

internal class CatalogChecks(
    val inspect: suspend (Track) -> AudioStatus,
    val findVersions: FindOnlineVersions,
    val save: (String, List<Track>) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BiliCollectionSheet(
    initialQuery: String,
    onSearch: (String) -> Unit,
    currentId: String?,
    playing: Boolean,
    favorites: Set<String>,
    onFavorite: (Track) -> Unit,
    onAdd: (Track) -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    dismiss: () -> Unit,
    checks: CatalogChecks,
) {
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null,
    ) {
        BiliCollection(currentId, playing, favorites, onFavorite, onAdd, onPlay, dismiss, initialQuery, onSearch, checks)
    }
}

@Composable
internal fun BiliCollection(
    currentId: String?,
    playing: Boolean,
    favorites: Set<String>,
    onFavorite: (Track) -> Unit,
    onAdd: (Track) -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    dismiss: () -> Unit,
    initialQuery: String = "",
    onSearch: (String) -> Unit = {},
    checks: CatalogChecks? = null,
) {
    var filter by rememberSaveable(initialQuery) { mutableStateOf(initialQuery) }
    val tracks = remember(filter) {
        if (filter.isBlank()) BiliCatalog.tracks else BiliCatalog.matches(filter).map { it.track }
    }
    var checking by remember(filter) { mutableStateOf(false) }
    if (checking && checks != null) {
        val name = stringResource(R.string.check_save_as, filter.ifBlank { stringResource(R.string.bili_title) })
        AudioCheckScreen(
            tracks,
            checks.inspect,
            play = { song, queue ->
                dismiss()
                onPlay(song, queue)
            },
            close = { checking = false },
            modifier = Modifier.fillMaxHeight(0.92f),
            findVersions = checks.findVersions,
            save = { checks.save(name, it) },
        )
        return
    }
    Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).testTag("bili-library")) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.bili_title), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.bili_info, tracks.size),
                    color = LocalAppPalette.current.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TextButton(onClick = { onSearch(filter.trim()) }, modifier = Modifier.testTag("bili-lookup")) {
                Text(stringResource(R.string.bili_lookup))
            }
            IconButton(onClick = dismiss) { Icon(Icons.Default.Close, stringResource(R.string.bili_close)) }
        }
        ArtistFilter(filter) { filter = it }
        if (tracks.isEmpty()) {
            Text(stringResource(R.string.bili_empty), Modifier.padding(18.dp), color = LocalAppPalette.current.textSecondary)
        }
        key(filter) {
            LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("bili-list")) {
                if (tracks.isNotEmpty()) {
                    item("publishers") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            if (checks != null) {
                                TextButton(onClick = { checking = true }, modifier = Modifier.testTag("inspect-catalog")) {
                                    Icon(MusicIcons.Wave, null, modifier = Modifier.size(18.dp))
                                    Text(stringResource(R.string.audio_check), modifier = Modifier.padding(start = 5.dp))
                                }
                            }
                            if (filter.isNotBlank()) PublisherLinks(tracks, onSearch)
                        }
                    }
                }
                items(tracks, key = { it.id }) { track ->
                    TrackRow(
                        track,
                        track.id in favorites,
                        onPlay = {
                            dismiss()
                            onPlay(track, tracks)
                        },
                        onFavorite = onFavorite,
                        onAddToPlaylist = {
                            dismiss()
                            onAdd(it)
                        },
                        isCurrent = currentId == track.id,
                        isPlaying = playing,
                    )
                }
            }
        }
    }
}

@Composable
private fun PublisherLinks(tracks: List<Track>, onSearch: (String) -> Unit) {
    val publishers = remember(tracks) { tracks.mapNotNull { BiliCatalog.byId[it.id] }.distinctBy { it.publisherId } }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(publishers, key = { it.publisherId }) { song ->
            val account = BiliLink.Publisher(song.publisherId).canonical
            TextButton(
                onClick = { onSearch(account) },
                modifier = Modifier.testTag("bili-publisher-${song.publisherId}"),
            ) {
                Text(stringResource(R.string.bili_publisher, song.publisher))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ArtistFilter(filter: String, change: (String) -> Unit) {
    SearchField(
        filter,
        change,
        stringResource(R.string.bili_filter),
        Modifier.padding(horizontal = 16.dp).testTag("bili-filter"),
        trailing = {
            if (filter.isNotEmpty()) {
                IconButton(onClick = { change("") }) {
                    Icon(Icons.Default.Close, stringResource(R.string.bili_clear))
                }
            }
        },
    )
    val accent = LocalAppPalette.current.accent
    val colors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = accent.copy(alpha = 0.10f),
        selectedLabelColor = accent,
    )
    LazyRow(
        Modifier.fillMaxWidth().testTag("bili-artists"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item("all") {
            FilterChip(filter.isBlank(), { change("") }, { Text(stringResource(R.string.search_source_all)) }, colors = colors)
        }
        items(BiliCatalog.artists, key = { it }) { name ->
            FilterChip(
                colors = colors,
                selected = name == filter,
                onClick = { change(if (name == filter) "" else name) },
                label = { Text(name) },
                modifier = Modifier.testTag("bili-artist-$name"),
            )
        }
    }
}
