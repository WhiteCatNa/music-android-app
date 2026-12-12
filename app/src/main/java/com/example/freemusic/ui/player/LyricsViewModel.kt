package com.example.freemusic.ui.player

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.freemusic.data.repository.LyricsRepository
import com.example.freemusic.domain.model.Lyrics
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.getOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LyricsState(val id: String = "", val lyrics: Lyrics? = null, val loading: Boolean = false, val failed: Boolean = false)

@HiltViewModel
class LyricsViewModel @Inject constructor(private val repository: LyricsRepository) : ViewModel() {
    private val state = MutableStateFlow(LyricsState())
    val lyrics = state.asStateFlow()
    private var task: Job? = null

    fun show(track: Track, refresh: Boolean = false) {
        if (!refresh && state.value.id == track.id) return
        task?.cancel()
        task = viewModelScope.launch {
            state.value = LyricsState(track.id, loading = true)
            val result = repository.find(track)
            state.value = LyricsState(track.id, result.getOrNull(), failed = result is Outcome.Failure)
        }
    }

    fun importFile(track: Track, uri: Uri) {
        task?.cancel()
        task = viewModelScope.launch {
            val previous = state.value.lyrics.takeIf { state.value.id == track.id }
            val result = repository.importFile(track.id, uri)
            state.value = LyricsState(track.id, result.getOrNull() ?: previous, failed = result is Outcome.Failure)
        }
    }
}

internal fun LyricsState.forTrack(trackId: String) = if (id == trackId) this else LyricsState(loading = true)
