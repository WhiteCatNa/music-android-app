package com.example.freemusic.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.freemusic.domain.model.AppError
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.LibraryRepository
import com.example.freemusic.domain.repository.LocalMusicSource
import com.example.freemusic.domain.repository.MusicRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val featuredTracks: List<Track> = emptyList(),
    val localTracks: List<Track> = emptyList(),
    val recentTracks: List<Track> = emptyList(),
    val localTrackCount: Int? = null,
    val localPermissionGranted: Boolean = false,
    val isLoadingFeatured: Boolean = true,
    val error: AppError? = null,
)

@HiltViewModel
class HomeViewModel
@Inject
constructor(
    private val musicRepository: MusicRepository,
    private val localMusicSource: LocalMusicSource,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState())
    val uiState = mutableState.asStateFlow()
    private var mediaUpdates: Job? = null
    private var featuredRequest: Job? = null

    init {
        refreshFeatured()
        viewModelScope.launch {
            libraryRepository.observeRecentlyPlayed(6).collect { tracks ->
                mutableState.update { it.copy(recentTracks = tracks) }
            }
        }
    }

    fun refreshFeatured() {
        if (featuredRequest?.isActive == true) return
        featuredRequest = viewModelScope.launch {
            mutableState.update { it.copy(isLoadingFeatured = true) }
            when (val outcome = musicRepository.getFeaturedTracks()) {
                is Outcome.Success -> mutableState.update {
                    it.copy(featuredTracks = outcome.data.distinctBy { t -> t.id }, error = null, isLoadingFeatured = false)
                }
                is Outcome.Failure -> mutableState.update {
                    it.copy(error = outcome.error, isLoadingFeatured = false)
                }
            }
        }
    }

    fun onLocalPermissionChanged(granted: Boolean) {
        if (granted && mediaUpdates?.isActive == true) return
        mediaUpdates?.cancel()
        if (!granted) {
            clearLocal()
            return
        }
        mutableState.update { it.copy(localPermissionGranted = true) }
        mediaUpdates = viewModelScope.launch {
            try {
                localMusicSource.observeMediaStoreChanges().collectLatest {
                    val tracks = localMusicSource.getRecentTracks()
                    val count = localMusicSource.countTracks()
                    mutableState.update { it.copy(localTrackCount = count, localTracks = tracks) }
                }
            } catch (_: SecurityException) {
                clearLocal()
            }
        }
    }

    private fun clearLocal() {
        mutableState.update { it.copy(localPermissionGranted = false, localTrackCount = null, localTracks = emptyList()) }
    }
}
