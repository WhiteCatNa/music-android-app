package com.example.freemusic.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.Alternate
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.alternate
import com.example.freemusic.domain.usecase.VersionEvent
import com.example.freemusic.ui.search.AudioCheckRow
import com.example.freemusic.ui.theme.LocalAppPalette
import kotlinx.coroutines.flow.Flow

@Composable
internal fun RecoveryActions(track: Track, retry: () -> Unit, find: (Alternate) -> Unit) {
    Row(
        Modifier.fillMaxWidth().testTag("playback-recovery"),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.version_stopped), style = MaterialTheme.typography.bodyMedium)
        TextButton(retry) { Text(stringResource(R.string.error_retry)) }
        track.alternate()?.let { request ->
            TextButton({ find(request) }) { Text(stringResource(R.string.find_version)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VersionSheet(
    track: Track,
    excluded: Set<String>,
    find: (Set<String>) -> Flow<VersionEvent>,
    choose: (Track) -> Unit,
    search: (() -> Unit)?,
    dismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        VersionList(
            track,
            excluded,
            find,
            choose = { candidate ->
                choose(candidate)
                dismiss()
            },
            search = search?.let { open ->
                {
                    dismiss()
                    open()
                }
            },
        )
    }
}

@Composable
internal fun VersionList(
    track: Track,
    excluded: Set<String>,
    find: (Set<String>) -> Flow<VersionEvent>,
    choose: (Track) -> Unit,
    search: (() -> Unit)?,
) {
    var retry by remember { mutableIntStateOf(0) }
    val choices = remember(track.id, retry) { mutableStateListOf<VersionEvent.Candidate>() }
    var loading by remember(track.id, retry) { mutableStateOf(true) }
    var failed by remember(track.id, retry) { mutableStateOf(false) }
    val palette = LocalAppPalette.current
    LaunchedEffect(track.id, retry) {
        find(excluded).collect { event ->
            when (event) {
                VersionEvent.SearchFailed -> failed = true
                is VersionEvent.Candidate -> {
                    val index = choices.indexOfFirst { it.track.id == event.track.id }
                    if (index < 0) choices.add(event) else choices[index] = event
                }
            }
        }
        loading = false
    }
    val visible = choices.filterNot { it.track.id in excluded }
    LazyColumn(
        Modifier.fillMaxWidth().heightIn(max = 660.dp).testTag("version-list"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item("heading") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.version_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (search != null) TextButton(onClick = search) { Text(stringResource(R.string.version_manual)) }
            }
            Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    "${track.title} · ${track.artist}",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                val hint = if (search == null) R.string.check_version_hint else R.string.version_hint
                Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        }
        items(visible, key = { it.track.id }) { choice ->
            AudioCheckRow(choice.track, choice.status, replace = true) { choose(choice.track) }
        }
        item("status") {
            val label = when {
                loading -> R.string.version_loading
                failed -> R.string.version_failed
                visible.isEmpty() -> R.string.version_empty
                else -> null
            }
            if (label != null) Text(stringResource(label), color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium)
            if (!loading) {
                TextButton({ retry++ }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.sources_again)) }
            }
        }
    }
}
