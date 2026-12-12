package com.example.freemusic.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.PlayerState
import com.example.freemusic.ui.components.CompactTrackRow
import com.example.freemusic.ui.components.DeleteIconButton
import com.example.freemusic.ui.components.MusicIcons
import com.example.freemusic.ui.components.SearchField
import com.example.freemusic.ui.theme.LocalAppPalette
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaybackQueueSheet(
    player: PlayerState,
    onSelect: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onToggle: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        QueueContent(
            player = player,
            onSelect = { index ->
                if (index == player.currentIndex) onToggle() else onSelect(index)
                onDismiss()
            },
            onRemove = onRemove,
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun QueueContent(player: PlayerState, onSelect: (Int) -> Unit, onRemove: (Int) -> Unit, onDismiss: () -> Unit) {
    val queue = player.queue
    var query by rememberSaveable { mutableStateOf("") }
    val filter = query.trim()
    // 搜索结果只保存原始下标，点歌、移除都交给原队列处理，重复曲目也能准确定位。
    val matches = remember(queue, filter) {
        if (filter.isEmpty()) {
            null
        } else {
            queue.indices.filter { index ->
                val track = queue[index]
                track.title.contains(filter, ignoreCase = true) || track.artist.contains(filter, ignoreCase = true)
            }
        }
    }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = player.currentIndex.coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    LaunchedEffect(filter) {
        if (queue.isNotEmpty()) list.scrollToItem(if (filter.isBlank()) player.currentIndex.coerceAtLeast(0) else 0)
    }
    Column(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.player_queue_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.queue_position, player.currentIndex + 1, queue.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalAppPalette.current.textSecondary,
                )
            }
            TextButton(onClick = {
                if (filter.isNotEmpty()) query = "" else scope.launch { list.scrollToItem(player.currentIndex.coerceAtLeast(0)) }
            }) {
                Icon(MusicIcons.MyLocation, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.queue_locate))
            }
            IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, stringResource(R.string.queue_collapse)) }
        }
        SearchField(
            query = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.queue_search),
            modifier = Modifier.testTag("queue-search"),
            trailing = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, stringResource(R.string.search_clear_query)) }
                }
            },
        )
        if (matches?.isEmpty() == true) {
            Text(stringResource(R.string.queue_no_matches), color = LocalAppPalette.current.textSecondary)
        }
        LazyColumn(state = list, modifier = Modifier.weight(1f).testTag("queue-list")) {
            items(
                count = matches?.size ?: queue.size,
                key = { offset ->
                    val index = matches?.get(offset) ?: offset
                    "queue-$index-${queue[index].id}"
                },
            ) { offset ->
                val index = matches?.get(offset) ?: offset
                val active = index == player.currentIndex
                val highlight = if (active) {
                    Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                } else {
                    Modifier
                }
                CompactTrackRow(
                    track = queue[index],
                    onPlay = { onSelect(index) },
                    modifier = highlight.padding(start = 8.dp),
                    isCurrent = active,
                    isPlaying = player.isPlaying,
                ) {
                    if (queue.size > 1) DeleteIconButton(stringResource(R.string.remove_from_queue), { onRemove(index) })
                }
            }
        }
    }
}
