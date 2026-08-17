package com.example.freemusic.ui.search

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.DownloadState
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.ui.components.CompactTrackRow
import com.example.freemusic.ui.components.EmptyStateCard
import com.example.freemusic.ui.components.MetaChip
import com.example.freemusic.ui.components.PermissionCard
import com.example.freemusic.ui.components.ResponsiveLazyColumn
import com.example.freemusic.ui.components.SearchField
import com.example.freemusic.ui.components.SectionTitle
import com.example.freemusic.ui.theme.LocalNeonPalette
import com.example.freemusic.ui.toMessageRes

@Composable
fun SearchScreen(
    state: SearchUiState,
    searchState: SearchState,
    downloadStates: Map<String, DownloadState>,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onSourceChange: (SearchSource) -> Unit,
    onRequestLocalPermission: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onHistorySelected: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalNeonPalette.current

    ResponsiveLazyColumn(
        gradient =
        Brush.verticalGradient(
            listOf(Color(0xFF12172D), palette.backgroundGlow, MaterialTheme.colorScheme.background),
        ),
        modifier = modifier,
        contentPadding = PaddingValues(top = 24.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionTitle(stringResource(R.string.search_title), stringResource(R.string.search_subtitle))
        }
        item {
            SearchField(
                query = state.query,
                onValueChange = onQueryChange,
                placeholder = stringResource(R.string.search_placeholder),
                trailing = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = onClearQuery) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.search_clear_query),
                            )
                        }
                    }
                },
            )
        }
        item { SourceSelector(selected = state.source, onSelect = onSourceChange) }

        if (state.query.isBlank() && state.history.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.search_history_title),
                        fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(onClick = onClearHistory) {
                        Text(stringResource(R.string.search_history_clear), color = palette.accentPink)
                    }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.history, key = { it }) { entry ->
                        MetaChip(
                            text = entry,
                            icon = Icons.Default.History,
                            modifier = Modifier.clickable { onHistorySelected(entry) },
                        )
                    }
                }
            }
        }

        if (state.source != SearchSource.ONLINE && !state.localPermissionGranted) {
            item {
                PermissionCard(
                    title = stringResource(R.string.permission_search_title),
                    body = stringResource(R.string.permission_search_body),
                    buttonText = stringResource(R.string.permission_search_action),
                    onClick = onRequestLocalPermission,
                )
            }
        }

        when (searchState) {
            SearchState.Idle -> Unit

            SearchState.Loading ->
                item {
                    EmptyStateCard(
                        title = stringResource(R.string.search_loading_title),
                        subtitle = stringResource(R.string.search_loading_body),
                        showSpinner = true,
                    )
                }

            is SearchState.Empty ->
                item {
                    EmptyStateCard(
                        title = stringResource(R.string.search_empty_title),
                        subtitle = stringResource(R.string.search_empty_body),
                    )
                }

            is SearchState.Error ->
                item {
                    EmptyStateCard(
                        title = stringResource(searchState.error.toMessageRes()),
                        subtitle = stringResource(R.string.search_empty_body),
                    )
                }

            is SearchState.Results -> {
                val queue = searchState.tracks
                items(queue, key = { it.id }) { track ->
                    CompactTrackRow(
                        track = track,
                        downloadState = downloadStates[track.id],
                        onPlay = { onPlay(track, queue) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceSelector(selected: SearchSource, onSelect: (SearchSource) -> Unit) {
    val palette = LocalNeonPalette.current
    val sources = SearchSource.entries
    val selectedIndex = sources.indexOf(selected).coerceAtLeast(0)

    BoxWithConstraints(
        modifier =
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, palette.outline, RoundedCornerShape(999.dp))
            .padding(4.dp)
            .testTag("source-tabs"),
    ) {
        val tabWidth = maxWidth / sources.size
        val indicatorOffset by animateDpAsState(
            targetValue = tabWidth * selectedIndex,
            animationSpec = tween(durationMillis = 280),
            label = "sourceIndicator",
        )

        Box(
            modifier =
            Modifier
                .offset(x = indicatorOffset)
                .size(width = tabWidth, height = 44.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Brush.horizontalGradient(listOf(palette.accentMint, palette.accentPink))),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            sources.forEach { source ->
                val active = source == selected
                val textColor by animateColorAsState(
                    targetValue = if (active) Color.Black else MaterialTheme.colorScheme.onSurface,
                    animationSpec = tween(durationMillis = 220),
                    label = "sourceTextColor",
                )
                Box(
                    modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onSelect(source) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(source.labelRes()), color = textColor, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun SearchSource.labelRes(): Int = when (this) {
    SearchSource.ALL -> R.string.search_source_all
    SearchSource.ONLINE -> R.string.search_source_online
    SearchSource.LOCAL -> R.string.search_source_local
}
