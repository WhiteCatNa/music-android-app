package com.example.freemusic.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.Playlist
import com.example.freemusic.domain.model.Track
import com.example.freemusic.ui.components.CompactTrackRow
import com.example.freemusic.ui.components.DeleteIconButton
import com.example.freemusic.ui.components.EmptyStateCard
import com.example.freemusic.ui.components.ResponsiveLazyColumn
import com.example.freemusic.ui.components.SearchField
import com.example.freemusic.ui.components.SectionTitle
import com.example.freemusic.ui.components.StatsRow
import com.example.freemusic.ui.theme.LocalNeonPalette
import com.example.freemusic.ui.util.isCompactWidth

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onPlay: (Track, List<Track>) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onDeleteDownload: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalNeonPalette.current
    var playlistName by rememberSaveable { mutableStateOf("") }

    ResponsiveLazyColumn(
        gradient =
        Brush.verticalGradient(
            listOf(Color(0xFF10172D), palette.backgroundGlow, MaterialTheme.colorScheme.background),
        ),
        modifier = modifier.imePadding(),
        contentPadding = PaddingValues(top = 24.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { SectionTitle(stringResource(R.string.library_title), stringResource(R.string.library_subtitle)) }
        item {
            StatsRow(
                firstLabel = stringResource(R.string.library_stat_favorites),
                firstValue = state.favorites.size.toString(),
                secondLabel = stringResource(R.string.library_stat_local),
                secondValue = state.localTrackCount.toString(),
                compact = isCompactWidth(threshold = 360),
            )
        }
        item {
            SearchField(
                query = playlistName,
                onValueChange = { playlistName = it },
                placeholder = stringResource(R.string.library_playlist_name_hint),
                leadingIcon = Icons.AutoMirrored.Filled.PlaylistAdd,
            )
        }
        item {
            Button(
                onClick = {
                    onCreatePlaylist(playlistName)
                    playlistName = ""
                },
                enabled = playlistName.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                colors =
                ButtonDefaults.buttonColors(
                    containerColor = palette.accentPink,
                    contentColor = Color.Black,
                ),
            ) {
                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.library_create_playlist))
            }
        }

        item {
            SectionTitle(
                stringResource(R.string.library_section_playlists),
                stringResource(R.string.library_section_playlists_subtitle),
            )
        }
        items(state.playlists, key = { it.id }) { playlist ->
            PlaylistRow(playlist = playlist, onDelete = { onDeletePlaylist(playlist) })
        }

        item {
            SectionTitle(
                stringResource(R.string.library_section_favorites),
                stringResource(R.string.library_section_favorites_subtitle),
            )
        }
        if (state.favorites.isEmpty()) {
            item {
                EmptyStateCard(
                    stringResource(R.string.library_favorites_empty_title),
                    stringResource(R.string.library_favorites_empty_body),
                )
            }
        } else {
            items(state.favorites, key = { "fav-${it.id}" }) { track ->
                CompactTrackRow(
                    track = track,
                    downloadState = state.downloadStates[track.id],
                    onPlay = { onPlay(track, state.favorites) },
                )
            }
        }

        item {
            SectionTitle(
                stringResource(R.string.library_section_downloads),
                stringResource(R.string.library_section_downloads_subtitle),
            )
        }
        if (state.downloadedTracks.isEmpty()) {
            item {
                EmptyStateCard(
                    stringResource(R.string.library_downloads_empty_title),
                    stringResource(R.string.library_downloads_empty_body),
                )
            }
        } else {
            items(state.downloadedTracks, key = { "dl-${it.id}" }) { track ->
                CompactTrackRow(
                    track = track,
                    downloadState = state.downloadStates[track.id],
                    onPlay = { onPlay(track, state.downloadedTracks) },
                    trailingAction = {
                        DeleteIconButton(
                            contentDescription = stringResource(R.string.download_delete),
                            onClick = { onDeleteDownload(track) },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun PlaylistRow(playlist: Playlist, onDelete: () -> Unit) {
    val palette = LocalNeonPalette.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, palette.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(palette.accentMint, palette.accentPink, palette.accentSky),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = Color.Black)
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(playlist.name, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.library_playlist_track_count, playlist.trackCount),
                    color = palette.textSecondary,
                )
            }
            DeleteIconButton(
                contentDescription = stringResource(R.string.library_playlist_delete),
                onClick = onDelete,
            )
        }
    }
}
