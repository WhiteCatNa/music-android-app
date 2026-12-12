package com.example.freemusic.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliAudioRef
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.BiliLink
import com.example.freemusic.domain.model.DownloadState
import com.example.freemusic.domain.model.NeteaseLink
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.model.ShortMusicLink
import com.example.freemusic.domain.model.Track
import com.example.freemusic.ui.components.CatalogTabs
import com.example.freemusic.ui.components.EmptyStateCard
import com.example.freemusic.ui.components.MetaChip
import com.example.freemusic.ui.components.MusicIcons
import com.example.freemusic.ui.components.PermissionCard
import com.example.freemusic.ui.components.ResponsiveLazyColumn
import com.example.freemusic.ui.components.SearchField
import com.example.freemusic.ui.components.TrackRow
import com.example.freemusic.ui.theme.LocalAppPalette
import com.example.freemusic.ui.toMessageRes
import kotlinx.coroutines.launch

private val SearchUiState.shortLink get() = if (source == SearchSource.LOCAL) null else ShortMusicLink.parse(query)

private fun SearchUiState.picks(): List<Track> {
    if (!source.includesBili || NeteaseLink.parse(query) != null) return emptyList()
    return BiliCatalog.matches(query).map { it.track }
}

@Composable
fun SearchScreen(
    state: SearchUiState,
    searchState: SearchState,
    downloadStates: Map<String, DownloadState>,
    favorites: Set<String>,
    recommendations: List<Track>,
    onFavorite: (Track) -> Unit,
    onAdd: (Track) -> Unit,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onSourceChange: (SearchSource) -> Unit,
    onRequestLocalPermission: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onHistorySelected: (String) -> Unit,
    onClearHistory: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    inspect: suspend (Track) -> AudioStatus,
    modifier: Modifier = Modifier,
    requestFocus: Boolean = false,
    onFocusHandled: () -> Unit = {},
    currentId: String? = null,
    playing: Boolean = false,
    onBiliCatalog: () -> Unit = {},
    bili: BiliSearchState = BiliSearchState(),
    onBiliPage: () -> Unit = {},
    onSaveCollection: (String, List<Track>) -> Unit = { _, _ -> },
    onPlayChecked: (Track, List<Track>) -> Unit = onPlay,
    resolveShort: suspend (String) -> Boolean = { false },
) {
    val palette = LocalAppPalette.current

    val biliTracks = remember(state.query, state.source) { state.picks() }
    val query = state.query.trim()
    val dedicated = state.source == SearchSource.BILIBILI
    val onlyBili = state.source.onlyBili(query)
    val remote = bili.visibleFor(query, state.source)
    val available = biliTracks.isNotEmpty() || !remote?.tracks.isNullOrEmpty()
    val showStatus = !available && remote?.hasMore != true
    val list = rememberLazyListState()
    val candidates = remember(query, state.source, biliTracks, remote, searchState) {
        state.checkCandidates(biliTracks, remote, searchState)
    }
    var selection by remember(query, state.source) { mutableStateOf(emptyList<Track>()) }
    if (selection.isNotEmpty()) {
        AudioCheckScreen(selection, inspect, onPlayChecked, { selection = emptyList() }, modifier) { tracks ->
            onSaveCollection(query, tracks)
        }
        return
    }
    LaunchedEffect(requestFocus, state.source, query) { list.scrollToItem(0) }
    ResponsiveLazyColumn(
        listState = list,
        gradient = Brush.verticalGradient(listOf(palette.backgroundGlow, MaterialTheme.colorScheme.background)),
        modifier = modifier,
        contentPadding = PaddingValues(top = 14.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        item("search-heading") {
            SearchTitle(candidates) { selection = it }
        }
        item("search-field") {
            MusicSearchField(state.query, onQueryChange, onClearQuery, requestFocus, onFocusHandled, dedicated)
        }
        item("tabs") {
            CatalogTabs(
                SearchSource.entries.map { stringResource(it.labelRes()) },
                state.source.ordinal,
                { onSourceChange(SearchSource.entries[it]) },
                Modifier.testTag("source-tabs"),
            )
        }

        if (state.shortLink != null) {
            item("short-link") { ShortLinkCard(state, resolveShort) }
            return@ResponsiveLazyColumn
        }
        searchHints(state, searchState, recommendations, onHistorySelected, onClearHistory, onRequestLocalPermission)
        artistSuggestions(state, onQueryChange)

        curatedResults(biliTracks, currentId, playing, favorites, onBiliCatalog, onPlay, onFavorite, onAdd)
        if (remote != null) {
            val link = BiliLink.parse(remote.query)
            biliLinkHeader(link, onQueryChange)
            val matches = remote.tracks.filterNot { hit -> biliTracks.any { it.id == hit.id } }
            biliOnline(
                remote,
                link,
                matches,
                onlyBili,
                biliTracks.isNotEmpty(),
                onBiliPage,
                { onSourceChange(SearchSource.BILIBILI) },
                onSaveCollection,
            ) { track ->
                TrackRow(
                    track,
                    track.id in favorites,
                    { onPlay(track, matches) },
                    onFavorite,
                    onAdd,
                    isCurrent = currentId == track.id,
                    isPlaying = playing,
                )
            }
        }
        if (onlyBili) return@ResponsiveLazyColumn
        when (searchState) {
            SearchState.Idle -> if (state.query.isBlank() && state.source.aggregate && recommendations.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.search_suggested),
                        Modifier.padding(top = 12.dp),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                items(recommendations, key = { it.id }) { track ->
                    TrackRow(
                        track,
                        track.id in favorites,
                        { onPlay(track, recommendations) },
                        onFavorite,
                        onAdd,
                        isCurrent = currentId == track.id,
                        isPlaying = playing,
                        downloadState = downloadStates[track.id],
                    )
                }
            }

            SearchState.Loading -> if (showStatus) {
                item {
                    EmptyStateCard(
                        title = stringResource(R.string.search_loading_title),
                        subtitle = stringResource(R.string.search_loading_body),
                        showSpinner = true,
                    )
                }
            }

            is SearchState.Empty -> if (showStatus) {
                item {
                    EmptyStateCard(
                        title = stringResource(R.string.search_empty_title),
                        subtitle = stringResource(R.string.search_empty_body),
                    )
                }
            }

            is SearchState.Error -> if (showStatus) {
                item {
                    EmptyStateCard(
                        title = stringResource(searchState.error.toMessageRes()),
                        subtitle = stringResource(R.string.search_retry_hint),
                    )
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.error_retry)) }
                }
            }

            is SearchState.Results -> {
                val queue = searchState.tracks
                item("results-heading") {
                    ResultsHeading(searchState, query, available, onSaveCollection)
                }
                items(queue, key = { it.id }) { track ->
                    TrackRow(
                        track = track,
                        showPlatform = true,
                        favorite = track.id in favorites,
                        onFavorite = onFavorite,
                        onAddToPlaylist = onAdd,
                        isCurrent = currentId == track.id,
                        isPlaying = playing,
                        downloadState = downloadStates[track.id],
                        onPlay = { onPlay(track, queue) },
                    )
                }
                if (searchState.hasMore) {
                    item("load-more") {
                        TextButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.load_more)) }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.curatedResults(
    biliTracks: List<Track>,
    currentId: String?,
    playing: Boolean,
    favorites: Set<String>,
    onBiliCatalog: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onFavorite: (Track) -> Unit,
    onAdd: (Track) -> Unit,
) {
    if (biliTracks.isNotEmpty()) {
        item("bili-matches") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.bili_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onBiliCatalog) {
                    Text(stringResource(R.string.bili_all, biliTracks.size))
                }
            }
        }
        items(biliTracks.take(3), key = { it.id }) { track ->
            TrackRow(
                track,
                track.id in favorites,
                { onPlay(track, biliTracks) },
                onFavorite,
                onAdd,
                isCurrent = track.id == currentId,
                isPlaying = playing,
                showPlatform = true,
            )
        }
    }
}

private fun BiliSearchState.visibleFor(text: String, source: SearchSource) =
    takeIf { source.includesBili && text.isNotBlank() && query == text && (!source.aggregate || NeteaseLink.parse(text) == null) }

private fun searchHeading(query: String, hasBiliTracks: Boolean) = when {
    query.isBlank() -> R.string.search_device_tracks
    hasBiliTracks -> R.string.search_audio
    else -> R.string.search_matches
}

private fun LazyListScope.searchHints(
    state: SearchUiState,
    searchState: SearchState,
    recommendations: List<Track>,
    onHistorySelected: (String) -> Unit,
    onClearHistory: () -> Unit,
    onRequestLocalPermission: () -> Unit,
) {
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
                    Text(stringResource(R.string.search_history_clear), color = LocalAppPalette.current.accent)
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.history, key = { it }) { entry ->
                    MetaChip(
                        text = entry,
                        icon = MusicIcons.History,
                        modifier = Modifier.clickable { onHistorySelected(entry) },
                    )
                }
            }
        }
    }

    val waiting = state.query.isBlank() && searchState == SearchState.Idle
    val noSuggestions = recommendations.isEmpty() && state.history.isEmpty()
    if (state.source == SearchSource.NETEASE && state.query.isBlank()) {
        item("netease-hint") {
            EmptyStateCard(stringResource(R.string.netease_hint), stringResource(R.string.netease_note))
        }
    } else if (state.source == SearchSource.BILIBILI && state.query.isBlank()) {
        item("bili-hint") {
            EmptyStateCard(stringResource(R.string.bili_search_hint), stringResource(R.string.bili_stream_hint))
        }
    } else if (waiting && state.source != SearchSource.LOCAL && noSuggestions) {
        item("search-hint") {
            EmptyStateCard(stringResource(R.string.search_hint_title), stringResource(R.string.search_subtitle))
        }
    }
    if (state.source == SearchSource.LOCAL && !state.localPermissionGranted) {
        item {
            PermissionCard(
                title = stringResource(R.string.permission_search_title),
                body = stringResource(R.string.permission_search_body),
                buttonText = stringResource(R.string.permission_search_action),
                onClick = onRequestLocalPermission,
            )
        }
    }
}

private fun LazyListScope.artistSuggestions(state: SearchUiState, onQueryChange: (String) -> Unit) {
    if (state.source == SearchSource.LOCAL || state.query.isNotBlank()) return
    item("browse-singers") {
        Text(stringResource(R.string.search_artists), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
    }
    item("singer-suggestions") {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(BiliCatalog.artists, key = { it }) { name ->
                Text(
                    name,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                        .background(LocalAppPalette.current.surfaceMuted)
                        .clickable { onQueryChange(name) }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                )
            }
        }
    }
}

private fun SearchSource.labelRes(): Int = when (this) {
    SearchSource.ALL -> R.string.search_source_all
    SearchSource.ONLINE -> R.string.search_source_online
    SearchSource.BILIBILI -> R.string.search_source_bili
    SearchSource.NETEASE -> R.string.search_source_netease
    SearchSource.LOCAL -> R.string.search_source_local
}

@Composable
private fun MusicSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    requestFocus: Boolean,
    onFocusHandled: () -> Unit,
    dedicated: Boolean,
) {
    val focus = remember { FocusRequester() }
    SearchField(
        modifier = Modifier.testTag("search-input").focusRequester(focus),
        query = query,
        onValueChange = onQueryChange,
        placeholder = stringResource(if (dedicated) R.string.bili_placeholder else R.string.search_placeholder),
        trailing = {
            if (query.isNotEmpty()) {
                IconButton(onClick = onClearQuery) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.search_clear_query))
                }
            }
        },
    )
    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            focus.requestFocus()
            onFocusHandled()
        }
    }
}

@Composable
private fun ResultsHeading(results: SearchState.Results, query: String, hasBili: Boolean, save: (String, List<Track>) -> Unit) {
    val playlist = results.playlist?.takeIf { it == NeteaseLink.parse(query)?.number }
    if (playlist != null) {
        val name = stringResource(R.string.collection_cloud, playlist)
        CollectionHeading(name) { save(name, results.tracks) }
    } else {
        Text(
            stringResource(searchHeading(query, hasBili)),
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.titleLarge,
        )
    }
}

private fun LazyListScope.biliLinkHeader(link: BiliLink?, search: (String) -> Unit) {
    if (link is BiliLink.Publisher) {
        item("publisher-section") { PublisherSection(link, search) }
    }
    if (link is BiliLink.Audio) {
        item("native-audio-usage") {
            Text(
                stringResource(R.string.bili_native_rate),
                style = MaterialTheme.typography.bodySmall,
                color = LocalAppPalette.current.textSecondary,
            )
        }
    }
}

@Composable
private fun PublisherSection(link: BiliLink.Publisher, search: (String) -> Unit) {
    val hint = when {
        !link.audio -> R.string.bili_publisher_video_hint
        link.keyword.isNotBlank() -> R.string.bili_publisher_audio_filter
        else -> R.string.bili_publisher_audio_hint
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(hint),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = LocalAppPalette.current.textSecondary,
        )
        TextButton(
            onClick = { search(link.copy(audio = !link.audio).canonical) },
            modifier = Modifier.testTag("publisher-switch"),
        ) {
            Text(stringResource(if (link.audio) R.string.bili_show_music else R.string.bili_show_audio))
        }
    }
}

@Composable
private fun CollectionHeading(name: String, save: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            name,
            modifier = Modifier.weight(1f).padding(vertical = 10.dp),
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium,
        )
        TextButton(save, modifier = Modifier.testTag("save-collection")) {
            Text(stringResource(R.string.collection_save))
        }
    }
}

private fun LazyListScope.biliOnline(
    state: BiliSearchState,
    link: BiliLink?,
    tracks: List<Track>,
    dedicated: Boolean,
    hasPicks: Boolean,
    nextPage: () -> Unit,
    expand: () -> Unit,
    save: (String, List<Track>) -> Unit,
    row: @Composable (Track) -> Unit,
) {
    val more = tracks.size > 3 || state.hasMore
    if (state.fromCatalog) {
        item("publisher-fallback") { BiliRetry(R.string.bili_publisher_fallback, nextPage) }
    }
    if (tracks.isNotEmpty()) {
        item("bili-live-header") {
            if (state.collection != null) {
                CollectionHeading(state.collection) { save(state.collection, tracks) }
                return@item
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.bili_online),
                    modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (!dedicated && more) {
                    TextButton(onClick = expand) { Text(stringResource(R.string.bili_more)) }
                }
            }
        }
        items(if (dedicated) tracks else tracks.take(3), key = { it.id }) { row(it) }
    }
    if (state.fromCatalog) return
    item("bili-live-status") {
        when {
            state.loading -> Text(
                stringResource(R.string.bili_loading),
                style = MaterialTheme.typography.bodySmall,
                color = LocalAppPalette.current.textSecondary,
            )
            state.failed -> BiliRetry(R.string.bili_search_failed, nextPage)
            state.hasMore && (dedicated || tracks.isEmpty()) -> BiliLoadMore(tracks.isEmpty() && link != null, nextPage)
            dedicated && tracks.isEmpty() && !hasPicks -> EmptyBiliResults(state.query, link)
        }
    }
}

@Composable
private fun BiliLoadMore(noMatch: Boolean, nextPage: () -> Unit) {
    if (noMatch) {
        Text(stringResource(R.string.bili_page_no_match), style = MaterialTheme.typography.bodyMedium)
    }
    TextButton(onClick = nextPage, modifier = Modifier.fillMaxWidth().testTag("bili-more")) {
        Text(stringResource(R.string.bili_load_more))
    }
}

@Composable
private fun BiliRetry(message: Int, retry: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(message),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalAppPalette.current.textSecondary,
        )
        TextButton(onClick = retry, modifier = Modifier.testTag("bili-retry")) { Text(stringResource(R.string.error_retry)) }
    }
}

@Composable
private fun EmptyBiliResults(query: String, link: BiliLink?) {
    val title = when {
        link != null -> R.string.bili_link_empty
        BiliAudioRef.looksLikeLink(query) -> R.string.bili_link_help
        else -> R.string.bili_no_match
    }
    val hint = if (link == null) R.string.bili_search_hint else R.string.bili_link_empty_hint
    EmptyStateCard(stringResource(title), stringResource(hint))
}

@Composable
private fun ShortLinkCard(state: SearchUiState, resolve: suspend (String) -> Boolean) {
    val link = state.shortLink ?: return
    val scope = rememberCoroutineScope()
    var loading by remember(state.query) { mutableStateOf(false) }
    var failed by remember(state.query) { mutableStateOf(false) }
    EmptyStateCard(
        stringResource(R.string.short_title),
        if (failed) stringResource(R.string.short_failed) else stringResource(R.string.short_caption, link.host),
    )
    TextButton(
        onClick = {
            loading = true
            failed = false
            scope.launch {
                failed = !resolve(state.query)
                loading = false
            }
        },
        enabled = !loading,
        modifier = Modifier.fillMaxWidth().testTag("resolve-short"),
    ) {
        Text(stringResource(if (loading) R.string.short_loading else R.string.short_resolve))
    }
}
