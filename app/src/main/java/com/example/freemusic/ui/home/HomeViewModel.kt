package com.example.freemusic.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.freemusic.R
import com.example.freemusic.domain.model.AppError
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.LibraryRepository
import com.example.freemusic.domain.repository.LocalMusicSource
import com.example.freemusic.domain.repository.MusicRepository
import com.example.freemusic.ui.UiMessage
import com.example.freemusic.ui.toMessageRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val featuredTracks: List<Track> = emptyList(),
    val localTracks: List<Track> = emptyList(),
    val recentTracks: List<Track> = emptyList(),
    val favoriteIds: Set<String> = emptySet(),
    val localPermissionGranted: Boolean = false,
    val isLoadingFeatured: Boolean = true,
    val error: AppError? = null,
    val message: UiMessage? = null,
) {
    val favoriteCount: Int get() = favoriteIds.size
}

@HiltViewModel
class HomeViewModel
@Inject
constructor(
    private val musicRepository: MusicRepository,
    private val localMusicSource: LocalMusicSource,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = mutableState.asStateFlow()

    init {
        refreshFeatured()

        viewModelScope.launch {
            libraryRepository.observeFavoriteIds().collect { ids ->
                mutableState.update { it.copy(favoriteIds = ids) }
            }
        }
        viewModelScope.launch {
            libraryRepository.observeRecentlyPlayed(RECENT_LIMIT).collect { tracks ->
                mutableState.update { it.copy(recentTracks = tracks) }
            }
        }
    }

    fun refreshFeatured() {
        viewModelScope.launch {
            mutableState.update { it.copy(isLoadingFeatured = true) }
            when (val outcome = musicRepository.getFeaturedTracks()) {
                is Outcome.Success -> {
                    libraryRepository.cacheTracks(outcome.data)
                    mutableState.update {
                        it.copy(featuredTracks = outcome.data, error = null, isLoadingFeatured = false)
                    }
                }

                is Outcome.Failure ->
                    mutableState.update {
                        it.copy(
                            error = outcome.error,
                            isLoadingFeatured = false,
                            message =
                            UiMessage.of(
                                textRes = outcome.error.toMessageRes(),
                                actionRes = R.string.error_retry,
                                action = ::refreshFeatured,
                            ),
                        )
                    }
            }
        }
    }

    fun onLocalPermissionChanged(granted: Boolean) {
        if (mutableState.value.localPermissionGranted == granted && granted) return
        mutableState.update { it.copy(localPermissionGranted = granted) }
        viewModelScope.launch {
            val tracks = if (granted) localMusicSource.getRecentTracks() else emptyList()
            mutableState.update { it.copy(localTracks = tracks) }
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch { libraryRepository.toggleFavorite(track) }
    }

    fun consumeMessage() = mutableState.update { it.copy(message = null) }

    private companion object {
        const val RECENT_LIMIT = 6
    }
}
