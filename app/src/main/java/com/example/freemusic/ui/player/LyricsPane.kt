package com.example.freemusic.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.freemusic.R
import com.example.freemusic.domain.model.Lyrics

@Composable
internal fun LyricsPane(height: Dp, state: LyricsState, position: () -> Long, seek: (Long) -> Unit, pick: () -> Unit, retry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().height(height).testTag("lyrics-pane"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val lyrics = state.lyrics
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            if (lyrics == null) {
                val hint = when {
                    state.loading -> R.string.lyrics_loading
                    state.failed -> R.string.lyrics_error
                    else -> R.string.lyrics_empty
                }
                Text(stringResource(hint), color = Color.White.copy(alpha = 0.74f), textAlign = TextAlign.Center)
            } else {
                LyricsList(lyrics, position, seek)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val label = if (state.failed && lyrics != null) stringResource(R.string.lyrics_import_failed) else lyrics?.source.orEmpty()
            if (label.isNotEmpty()) Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.62f))
            if (!state.loading && lyrics == null) {
                TextButton(onClick = retry) { Text(stringResource(R.string.error_retry), color = Color.White) }
            }
            TextButton(onClick = pick) { Text(stringResource(R.string.lyrics_import), color = Color.White) }
        }
    }
}

@Composable
private fun LyricsList(lyrics: Lyrics, position: () -> Long, seek: (Long) -> Unit) {
    val time by rememberUpdatedState(position)
    val index by remember(lyrics) { derivedStateOf { lyrics.activeLine(time()) } }
    val scroll = rememberLazyListState()
    LaunchedEffect(lyrics, index) {
        if (index >= 0 && !scroll.isScrollInProgress) scroll.animateScrollToItem(index)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val inset = if (lyrics.synced) (maxHeight / 2 - 22.dp).coerceAtLeast(0.dp) else 0.dp
        LazyColumn(
            state = scroll,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = inset),
        ) {
            itemsIndexed(lyrics.lines) { i, line ->
                val active = i == index
                val modifier = if (line.timeMs == null) Modifier else Modifier.clickable { seek(line.timeMs) }
                Text(
                    line.text,
                    modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp).testTag("lyric-$i"),
                    textAlign = TextAlign.Center,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = Color.White.copy(alpha = if (active || !lyrics.synced) 1f else 0.60f),
                    fontSize = if (active) 19.sp else 16.sp,
                    lineHeight = 25.sp,
                )
            }
        }
    }
}
