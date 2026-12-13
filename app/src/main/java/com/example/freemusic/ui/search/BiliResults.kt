package com.example.freemusic.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.BiliAudioRef
import com.example.freemusic.domain.model.BiliLink
import com.example.freemusic.domain.model.Track
import com.example.freemusic.ui.components.EmptyStateCard
import com.example.freemusic.ui.components.MusicIcons
import com.example.freemusic.ui.theme.LocalAppPalette

/** 只记录从页面点击进入的层级。直接粘贴链接不会劫持系统返回键。 */
@Composable
internal fun publisherNavigation(query: String, enabled: Boolean, change: (String) -> Unit): (String) -> Unit {
    var path by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val current = if (enabled) BiliLink.parse(query) else null
    val history = path.takeIf { current != null && it.lastOrNull() == current.canonical }?.dropLast(1).orEmpty()
    val previous = history.lastOrNull()
    LaunchedEffect(query, enabled) {
        if (current?.canonical != path.lastOrNull()) path = emptyList()
    }
    fun back() {
        if (previous != null) {
            path = history
            change(previous)
        }
    }
    BackHandler(enabled = previous != null) { back() }
    return { next ->
        val target = BiliLink.parse(next)
        when {
            previous != null && (next == previous || target is BiliLink.Publisher) -> back()
            current != null && (target is BiliLink.Lists || target is BiliLink.Collection) -> {
                path = (history + current.canonical + next).takeLast(3)
                change(next)
            }
            else -> change(next)
        }
    }
}

private fun LazyListScope.biliLinkHeader(link: BiliLink?, search: (String) -> Unit) {
    if (link is BiliLink.Publisher) {
        item("publisher-section") { PublisherSection(link, search) }
    }
    if (link is BiliLink.Collection) {
        item("collection-previous") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.bili_lists_music),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAppPalette.current.textSecondary,
                )
                TextButton({ search(BiliLink.Lists(link.mid).canonical) }, modifier = Modifier.testTag("back-lists")) {
                    Text(stringResource(R.string.bili_back_lists))
                }
            }
        }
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
        TextButton({ search(BiliLink.Lists(link.mid).canonical) }, modifier = Modifier.testTag("publisher-lists")) {
            Text(stringResource(R.string.bili_view_lists))
        }
        TextButton(
            onClick = { search(link.copy(audio = !link.audio).canonical) },
            modifier = Modifier.testTag("publisher-switch"),
        ) {
            Text(stringResource(if (link.audio) R.string.bili_show_music else R.string.bili_show_audio))
        }
    }
}

private fun LazyListScope.publisherLists(state: BiliSearchState, mid: Long, search: (String) -> Unit, next: () -> Unit) {
    item("public-lists") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.bili_lists_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton({ search(BiliLink.Publisher(mid).canonical) }, modifier = Modifier.testTag("back-uploads")) {
                Text(stringResource(R.string.bili_back_uploads))
            }
        }
    }
    items(state.lists, key = { it.link.canonical }) { entry ->
        Row(
            Modifier.fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable { search(entry.link.canonical) }
                .padding(vertical = 12.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(MusicIcons.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(
                    entry.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(if (entry.link.series) R.string.bili_series_size else R.string.bili_season_size, entry.count),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAppPalette.current.textSecondary,
                )
            }
        }
    }
    item("list-status") {
        when {
            state.loading -> Text(stringResource(R.string.bili_loading), style = MaterialTheme.typography.bodySmall)
            state.failed -> BiliRetry(R.string.bili_search_failed, next)
            state.hasMore -> BiliLoadMore(false, next)
            state.lists.isEmpty() -> EmptyStateCard(stringResource(R.string.bili_lists_empty), stringResource(R.string.bili_lists_hint))
        }
    }
}

@Composable
internal fun CollectionHeading(name: String, save: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            name,
            modifier = Modifier.weight(1f).padding(vertical = 10.dp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium,
        )
        TextButton(save, modifier = Modifier.testTag("save-collection")) {
            Text(stringResource(R.string.collection_save))
        }
    }
}

internal fun LazyListScope.biliOnline(
    state: BiliSearchState,
    search: (String) -> Unit,
    tracks: List<Track>,
    dedicated: Boolean,
    hasPicks: Boolean,
    nextPage: () -> Unit,
    expand: () -> Unit,
    save: (String, List<Track>) -> Unit,
    row: @Composable (Track) -> Unit,
) {
    val link = BiliLink.parse(state.query)
    if (link is BiliLink.Lists) {
        publisherLists(state, link.mid, search, nextPage)
        return
    }
    biliLinkHeader(link, search)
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
