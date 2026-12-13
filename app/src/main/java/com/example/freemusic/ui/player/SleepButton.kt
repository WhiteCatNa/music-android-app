package com.example.freemusic.ui.player

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.freemusic.R
import com.example.freemusic.domain.model.toDurationText
import com.example.freemusic.player.PlaybackTimer
import com.example.freemusic.player.SleepPlan
import com.example.freemusic.ui.components.MusicIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

@Composable
private fun SleepPlan.Timed.countdown(): String {
    fun current() = (remaining(SystemClock.elapsedRealtime()) + 999) / 1000
    val ticks = remember(this) {
        flow {
            do {
                val seconds = current()
                emit(seconds)
                if (seconds > 0) delay(1000)
            } while (seconds > 0)
        }
    }
    val seconds by ticks.collectAsStateWithLifecycle(current())
    return (seconds * 1000).toDurationText()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SleepButton(timer: PlaybackTimer, trackId: String) {
    var open by remember { mutableStateOf(false) }
    val plan by timer.plan.collectAsStateWithLifecycle()
    val current = plan
    val label = when (current) {
        is SleepPlan.Timed -> current.countdown()
        is SleepPlan.AfterTrack -> stringResource(R.string.timer_short)
        SleepPlan.Off -> ""
    }
    val subtitle = when (current) {
        is SleepPlan.Timed -> stringResource(R.string.timer_countdown, label)
        is SleepPlan.AfterTrack -> stringResource(R.string.timer_on_track)
        SleepPlan.Off -> stringResource(R.string.timer_desc)
    }
    val title = stringResource(R.string.timer_title)
    val action = if (label.isBlank()) title else "$title · $subtitle"
    IconButton(
        onClick = { open = true },
        modifier = Modifier.testTag("sleep-timer").semantics { contentDescription = action },
    ) {
        if (label.isBlank()) {
            Icon(MusicIcons.Timer, null)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(MusicIcons.Timer, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    if (!open) return
    ModalBottomSheet(
        onDismissRequest = { open = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        var failed by remember { mutableStateOf(false) }
        TimerOptions(subtitle, current != SleepPlan.Off, failed) { minutes ->
            val success = when (minutes) {
                null -> {
                    timer.cancel()
                    true
                }
                0 -> timer.afterTrack(trackId)
                else -> timer.start(minutes)
            }
            if (success) open = false else failed = true
        }
    }
}

@Composable
internal fun TimerOptions(subtitle: String, active: Boolean, failed: Boolean, choose: (Int?) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.timer_title), style = MaterialTheme.typography.titleLarge)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val colors = MaterialTheme.colorScheme
        for (row in listOf(10, 15, 20, 30, 45, 60).chunked(3)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (minutes in row) {
                    FilledTonalButton(
                        { choose(minutes) },
                        modifier = Modifier.weight(1f).testTag("timer-$minutes"),
                        colors = ButtonDefaults.filledTonalButtonColors(colors.surfaceContainerHighest, colors.onSurface),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                    ) { Text(stringResource(R.string.timer_minutes, minutes)) }
                }
            }
        }
        FilledTonalButton(
            { choose(0) },
            modifier = Modifier.fillMaxWidth().testTag("timer-track"),
            colors = ButtonDefaults.filledTonalButtonColors(colors.primaryContainer, colors.onPrimaryContainer),
        ) { Text(stringResource(R.string.timer_finish)) }
        Text(stringResource(R.string.timer_finish_hint), style = MaterialTheme.typography.bodySmall)
        if (failed) Text(stringResource(R.string.timer_error), color = MaterialTheme.colorScheme.error)
        if (active) {
            TextButton({ choose(null) }, modifier = Modifier.fillMaxWidth().testTag("timer-cancel")) {
                Text(stringResource(R.string.timer_off))
            }
        }
    }
}
