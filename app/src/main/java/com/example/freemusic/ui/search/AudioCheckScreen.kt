package com.example.freemusic.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.toDurationText
import com.example.freemusic.ui.components.ArtworkCover
import com.example.freemusic.ui.components.MusicIcons
import com.example.freemusic.ui.components.ResponsiveLazyColumn
import com.example.freemusic.ui.labelRes
import com.example.freemusic.ui.theme.LocalAppPalette
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private const val GROUP_SIZE = 6

/** 交错排列各来源，避免单一来源占满首组。每个曲目最多测一次，除非主动重新检测。 */
internal fun SearchUiState.checkCandidates(picks: List<Track>, remote: BiliSearchState?, results: SearchState): List<Track> {
    if (query.isBlank() || source == SearchSource.LOCAL) return emptyList()
    val online = (results as? SearchState.Results)?.tracks.orEmpty().filterNot { it.isLocal }
    if (source == SearchSource.NETEASE) return online.filter { it.isNetease }.distinctBy { it.id }
    if (source.onlyBili(query.trim())) return (picks + remote?.tracks.orEmpty()).filter { it.isBiliAudio }.distinctBy { it.id }
    val groups = listOf(picks, online.filter { it.isNetease }, remote?.tracks.orEmpty()) +
        online.filterNot { it.isNetease }.groupBy { it.platform }.values
    return buildList {
        repeat(groups.maxOf { it.size }) { i -> groups.forEach { group -> group.getOrNull(i)?.let { add(it) } } }
    }.filter { !it.isLocal && it.platform != null }.distinctBy { it.id }
}

internal suspend fun inspectGroup(tracks: List<Track>, inspect: suspend (Track) -> AudioStatus, update: (Track, AudioStatus) -> Unit) =
    coroutineScope {
        val limit = Semaphore(2)
        tracks.take(GROUP_SIZE).forEach { track ->
            launch {
                limit.withPermit {
                    ensureActive()
                    val status = inspect(track)
                    ensureActive()
                    update(track, status)
                }
            }
        }
    }

@Composable
internal fun SearchTitle(candidates: List<Track>, start: (List<Track>) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.search_title), Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
        if (candidates.isNotEmpty()) {
            TextButton({ start(candidates) }, modifier = Modifier.testTag("inspect-results")) {
                Icon(MusicIcons.Wave, null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.audio_check), modifier = Modifier.padding(start = 5.dp))
            }
        }
    }
}

@Composable
internal fun AudioCheckScreen(
    candidates: List<Track>,
    inspect: suspend (Track) -> AudioStatus,
    play: (Track, List<Track>) -> Unit,
    close: () -> Unit,
    modifier: Modifier = Modifier,
    save: ((List<Track>) -> Unit)? = null,
) {
    BackHandler(onBack = close)
    val palette = LocalAppPalette.current
    var start by remember { mutableIntStateOf(0) }
    var retry by remember { mutableIntStateOf(0) }
    val page = candidates.drop(start).take(GROUP_SIZE)
    val statuses = remember { mutableStateMapOf<String, AudioStatus>() }
    val queue = page.filter { statuses[it.id] == AudioStatus.RESPONDED }
    val done = page.count { it.id in statuses }
    val list = rememberLazyListState()
    LaunchedEffect(start, retry) {
        list.scrollToItem(0)
        inspectGroup(page.filterNot { it.id in statuses }, inspect) { track, state -> statuses[track.id] = state }
    }
    ResponsiveLazyColumn(
        listState = list,
        gradient = Brush.verticalGradient(listOf(palette.backgroundGlow, MaterialTheme.colorScheme.background)),
        modifier = modifier,
        contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item("check-heading") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                Text(stringResource(R.string.audio_check), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(
                    onClick = {
                        page.forEach { statuses.remove(it.id) }
                        retry++
                    },
                    enabled = done == page.size,
                ) { Text(stringResource(R.string.sources_again)) }
            }
        }
        item("check-summary") {
            val header = if (done < page.size) {
                stringResource(R.string.check_progress, done, page.size)
            } else {
                stringResource(R.string.check_summary, queue.size, page.size)
            }
            Text(header, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 10.dp))
            Text(
                stringResource(R.string.check_note),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
            )
        }
        val ready = candidates.filter { statuses[it.id] == AudioStatus.RESPONDED }
        if (save != null && ready.isNotEmpty()) {
            item("save-checked") {
                TextButton({ save(ready) }, modifier = Modifier.testTag("save-checked").fillMaxWidth()) {
                    Text(stringResource(R.string.collection_ready, ready.size))
                }
            }
        }
        items(page, key = { it.id }) { track ->
            AudioCheckRow(track, statuses[track.id]) {
                play(track, queue)
                close()
            }
        }
        if (candidates.size > GROUP_SIZE) {
            item("check-pages") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton({ start -= GROUP_SIZE }, enabled = start > 0) {
                        Text(stringResource(R.string.check_previous))
                    }
                    Text(stringResource(R.string.check_range, start + 1, start + page.size, candidates.size))
                    TextButton({ start += GROUP_SIZE }, enabled = start + page.size < candidates.size) {
                        Text(stringResource(R.string.check_next))
                    }
                }
            }
        }
    }
}

@Composable
internal fun AudioCheckRow(track: Track, status: AudioStatus?, replace: Boolean = false, play: () -> Unit) {
    val palette = LocalAppPalette.current
    val label = when (status) {
        null -> if (track.isLocal) R.string.version_action else R.string.sources_running
        AudioStatus.RESPONDED -> if (replace) R.string.version_action else R.string.player_play
        else -> status.labelRes()
    }
    val responded = status == AudioStatus.RESPONDED || track.isLocal
    val platform = track.platform ?: stringResource(if (track.isLocal) R.string.player_source_local else R.string.player_source_online)
    val color = if (responded) palette.accent else palette.textSecondary
    Row(
        Modifier.fillMaxWidth().testTag("check-${track.id}").clickable(enabled = responded, onClick = play)
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ArtworkCover(track, 46.dp, 9.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Text(
                "$platform · ${track.durationMs.toDurationText()} · ${track.artist}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
        }
        if (responded) Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp), tint = color)
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = color)
    }
}
