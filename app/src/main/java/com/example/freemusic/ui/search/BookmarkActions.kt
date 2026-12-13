package com.example.freemusic.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.SearchBookmark
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.ui.components.MusicIcons
import com.example.freemusic.ui.theme.LocalAppPalette
import kotlinx.coroutines.launch

internal class BookmarkActions(val open: (SearchBookmark) -> Unit, val update: suspend (SearchBookmark, Boolean) -> Boolean)

@Composable
internal fun BookmarkButton(state: SearchUiState, results: SearchState, remote: BiliSearchState?, actions: BookmarkActions?) {
    if (actions == null) return
    val title = remote?.collection ?: (results as? SearchState.Results)?.cloud?.takeIf { it.query == state.query.trim() }?.name
    val target = remember(state.query, state.source, title) { SearchBookmark.from(state.query, state.source, title) } ?: return
    val saved = state.bookmarks.firstOrNull { it.key == target.key }
    var editing by remember(target.key) { mutableStateOf<SearchBookmark?>(null) }
    val palette = LocalAppPalette.current
    IconButton(onClick = { editing = saved ?: target }, modifier = Modifier.testTag("bookmark-search")) {
        Icon(
            if (saved == null) MusicIcons.Bookmark else MusicIcons.Bookmarked,
            contentDescription = stringResource(if (saved == null) R.string.bookmark_add else R.string.bookmark_edit),
            tint = if (saved == null) palette.textSecondary else palette.accent,
        )
    }
    editing?.let { BookmarkEditor(it, state.bookmarks, actions) { editing = null } }
}

internal fun LazyListScope.bookmarks(state: SearchUiState, actions: BookmarkActions?) {
    if (state.source == SearchSource.LOCAL || state.query.isNotBlank()) return
    if (actions == null || state.bookmarks.isEmpty()) return
    item("bookmarks") {
        var manage by remember { mutableStateOf(false) }
        var editing by remember { mutableStateOf<SearchBookmark?>(null) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.bookmark_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { manage = !manage }, modifier = Modifier.testTag("manage-bookmarks")) {
                Text(stringResource(if (manage) R.string.bookmark_done else R.string.bookmark_manage))
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("bookmarks")) {
            items(state.bookmarks, key = { it.key }) { item ->
                BookmarkCard(item, manage) {
                    if (manage) editing = item else actions.open(item)
                }
            }
        }
        editing?.let { BookmarkEditor(it, state.bookmarks, actions) { editing = null } }
    }
}

@Composable
private fun BookmarkCard(item: SearchBookmark, manage: Boolean, click: () -> Unit) {
    val palette = LocalAppPalette.current
    Row(
        Modifier.widthIn(max = 220.dp).heightIn(min = 54.dp).clip(MaterialTheme.shapes.medium)
            .background(palette.surfaceMuted).clickable(onClick = click).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MusicIcons.Bookmarked, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.accent)
        Column {
            Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(if (manage) R.string.bookmark_change else item.source.labelRes()),
                style = MaterialTheme.typography.labelSmall,
                color = if (manage) palette.accent else palette.textSecondary,
            )
        }
    }
}

@Composable
private fun BookmarkEditor(item: SearchBookmark, saved: List<SearchBookmark>, actions: BookmarkActions, close: () -> Unit) {
    val exists = saved.any { it.key == item.key }
    val full = !exists && saved.size >= SearchBookmark.LIMIT
    var name by remember(item) { mutableStateOf(item.name) }
    var error by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun submit(remove: Boolean) {
        if (busy) return
        val candidate = if (remove) item else item.rename(name) ?: return
        busy = true
        scope.launch {
            if (actions.update(candidate, remove)) {
                close()
            } else {
                error = true
                busy = false
            }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text(stringResource(if (exists) R.string.bookmark_edit else R.string.bookmark_add)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.bookmark_target, stringResource(item.source.labelRes()), item.query),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAppPalette.current.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= SearchBookmark.MAX_NAME) name = it },
                    modifier = Modifier.fillMaxWidth().testTag("bookmark-name"),
                    label = { Text(stringResource(R.string.bookmark_name)) },
                    singleLine = true,
                    enabled = !full && !busy,
                )
                if (exists) {
                    TextButton({ submit(true) }, enabled = !busy, modifier = Modifier.testTag("bookmark-remove")) {
                        Text(stringResource(R.string.bookmark_remove))
                    }
                }
                if (full) Text(stringResource(R.string.bookmark_full, SearchBookmark.LIMIT))
                if (error) Text(stringResource(R.string.bookmark_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(
                { submit(false) },
                enabled = !full && !busy && item.rename(name) != null,
                modifier = Modifier.testTag("bookmark-save"),
            ) { Text(stringResource(R.string.bookmark_save)) }
        },
        dismissButton = {
            TextButton(close, enabled = !busy) { Text(stringResource(R.string.cancel)) }
        },
    )
}
