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
import androidx.compose.material3.Button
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.freemusic.R
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.alternate
import com.example.freemusic.domain.model.toDurationText
import com.example.freemusic.ui.components.ArtworkCover
import com.example.freemusic.ui.components.CopyCheckReport
import com.example.freemusic.ui.components.MusicIcons
import com.example.freemusic.ui.components.ResponsiveLazyColumn
import com.example.freemusic.ui.labelRes
import com.example.freemusic.ui.player.VersionSheet
import com.example.freemusic.ui.theme.LocalAppPalette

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

@Composable
internal fun SearchTitle(candidates: List<Track>, bookmark: @Composable () -> Unit, start: (List<Track>) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.search_title), Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
        bookmark()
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
    findVersions: FindOnlineVersions? = null,
    save: ((List<Track>) -> Unit)? = null,
) {
    BackHandler(onBack = close)
    val palette = LocalAppPalette.current
    val review = remember(candidates) { AudioReview(candidates) }
    val ready = review.ready
    val list = rememberLazyListState()
    var repairing by remember(review) { mutableStateOf<Track?>(null) }
    var onlyReady by remember(review) { mutableStateOf(false) }
    val request = review.request
    val focus = repairing
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { review.stop() }
    LaunchedEffect(review, request) { if (request != null) review.run(request, inspect) }
    LaunchedEffect(review.start, onlyReady) { list.scrollToItem(0) }
    if (focus != null && findVersions != null) {
        VersionSheet(
            track = focus,
            excluded = review.excluded,
            find = { findVersions(focus, it) },
            choose = { review.replace(focus, it) },
            search = null,
            dismiss = { repairing = null },
        )
    }
    fun listen(track: Track) {
        play(track, ready)
        close()
    }
    ResponsiveLazyColumn(
        listState = list,
        listModifier = Modifier.testTag("check-list"),
        gradient = Brush.verticalGradient(listOf(palette.backgroundGlow, MaterialTheme.colorScheme.background)),
        modifier = modifier,
        contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item("check-heading") {
            CheckHeading(review, onlyReady, close) { onlyReady = !onlyReady }
        }
        if (ready.isNotEmpty()) {
            item("save-checked") {
                ReadyActions(ready, { listen(ready.first()) }, save)
            }
        }
        if (onlyReady) {
            items(ready, key = { it.id }) { track ->
                AudioCheckRow(track, AudioStatus.RESPONDED) { listen(track) }
            }
        } else {
            items(review.page, key = { it.id }) { source ->
                val selected = review.replacement(source)
                val status = if (selected == null) review.status(source) else AudioStatus.RESPONDED
                val canRepair = findVersions != null && source.alternate() != null && status != null && status != AudioStatus.RESPONDED
                AudioCheckRow(selected ?: source, status, repair = canRepair, pending = request != null) {
                    if (canRepair) {
                        review.stop()
                        repairing = source
                    } else {
                        listen(selected ?: source)
                    }
                }
                if (selected != null) {
                    ChangedVersion(source) { review.undo(source) }
                }
            }
            item("check-pages") { ReviewPages(review) }
        }
        if (request == null && review.checked > 0) {
            item("check-report") { ReviewReport(review) }
        }
    }
}

@Composable
private fun ReviewReport(review: AudioReview) {
    val rows = review.summary().map { (platform, counts) ->
        val entries = counts.map { (status, count) -> "${stringResource(status.labelRes())} $count" }
        "$platform · " + entries.joinToString("，")
    }
    CopyCheckReport(stringResource(R.string.check_report_title), rows, R.string.check_copy)
}

@Composable
private fun CheckHeading(review: AudioReview, onlyReady: Boolean, close: () -> Unit, toggle: () -> Unit) {
    val palette = LocalAppPalette.current
    val working = review.request != null
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
        Text(stringResource(R.string.audio_check), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        when {
            working -> TextButton(review::stop, modifier = Modifier.testTag("check-stop")) { Text(stringResource(R.string.check_stop)) }
            !onlyReady && review.remaining > 0 -> TextButton({ review.visit(review.start) }) { Text(stringResource(R.string.check_resume)) }
            !onlyReady -> TextButton(review::retry) { Text(stringResource(R.string.check_retry_group)) }
        }
    }
    val ready = review.ready.size
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val message = when {
            working -> stringResource(R.string.check_progress, review.checked, review.songs.size)
            review.remaining > 0 -> stringResource(R.string.check_paused, review.checked, review.songs.size)
            else -> stringResource(R.string.check_summary, ready, review.checked)
        }
        Text(message, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(vertical = 7.dp))
        if (onlyReady || (ready > 0 && review.songs.size > GROUP_SIZE)) {
            TextButton(toggle, modifier = Modifier.testTag("check-filter")) {
                Text(stringResource(if (onlyReady) R.string.check_show_group else R.string.check_only_ready))
            }
        }
    }
    val caption = when {
        review.limited -> R.string.check_limited_pause
        working -> R.string.check_wait
        review.connectionFailed && ready == 0 -> R.string.check_no_network
        else -> R.string.check_note
    }
    Text(stringResource(caption), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
}

@Composable
private fun ReadyActions(ready: List<Track>, play: () -> Unit, save: ((List<Track>) -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(play, modifier = Modifier.testTag("play-checked")) {
            Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp))
            Text(stringResource(R.string.check_play, ready.size))
        }
        if (save != null) {
            TextButton({ save(ready) }, modifier = Modifier.testTag("save-checked").weight(1f)) {
                Text(stringResource(R.string.collection_ready, ready.size))
            }
        }
    }
}

@Composable
private fun ChangedVersion(source: Track, undo: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.check_changed, source.artist),
            style = MaterialTheme.typography.bodySmall,
            color = LocalAppPalette.current.textSecondary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TextButton(undo, modifier = Modifier.testTag("undo-${source.id}")) { Text(stringResource(R.string.check_undo)) }
    }
}

@Composable
private fun ReviewPages(review: AudioReview) {
    val start = review.start
    val end = start + review.page.size
    if (review.songs.size <= GROUP_SIZE) return
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton({ review.visit(start - GROUP_SIZE) }, enabled = start > 0) {
            Text(stringResource(R.string.check_previous))
        }
        Text(stringResource(R.string.check_range, start + 1, end, review.songs.size), style = MaterialTheme.typography.bodyMedium)
        TextButton({ review.visit(end) }, enabled = end < review.songs.size, modifier = Modifier.testTag("check-next")) {
            Text(stringResource(R.string.check_next))
        }
    }
    if (review.more > GROUP_SIZE && review.request == null) {
        TextButton({ review.visit(end, continuous = true) }, modifier = Modifier.fillMaxWidth().testTag("check-batch")) {
            Text(stringResource(R.string.check_batch, review.more))
        }
    }
}

@Composable
internal fun AudioCheckRow(
    track: Track,
    status: AudioStatus?,
    replace: Boolean = false,
    repair: Boolean = false,
    pending: Boolean = true,
    play: () -> Unit,
) {
    val palette = LocalAppPalette.current
    val label = when (status) {
        null -> when {
            track.isLocal -> R.string.version_action
            pending -> R.string.sources_running
            else -> R.string.check_waiting
        }
        AudioStatus.RESPONDED -> if (replace) R.string.version_action else R.string.player_play
        else -> status.labelRes()
    }
    val responded = status == AudioStatus.RESPONDED || track.isLocal
    val platform = track.platform ?: stringResource(if (track.isLocal) R.string.player_source_local else R.string.player_source_online)
    val color = if (responded) palette.accent else palette.textSecondary
    Row(
        Modifier.fillMaxWidth().testTag("check-${track.id}").clickable(enabled = responded || repair, onClick = play)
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
            if (repair) Text(stringResource(label), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
        if (responded) Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp), tint = color)
        Text(
            stringResource(if (repair) R.string.check_versions else label),
            style = MaterialTheme.typography.labelLarge,
            color = if (repair) palette.accent else color,
        )
    }
}
