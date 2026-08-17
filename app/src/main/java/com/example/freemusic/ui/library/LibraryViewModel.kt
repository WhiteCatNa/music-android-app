package com.example.freemusic.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.freemusic.R
import com.example.freemusic.domain.model.DownloadState
import com.example.freemusic.domain.model.Playlist
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.DownloadRepository
import com.example.freemusic.domain.repository.LibraryRepository
import com.example.freemusic.ui.UiMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryUiState(
    val favorites: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val downloadedTracks: List<Track> = emptyList(),
    val downloadStates: Map<String, DownloadState> = emptyMap(),
    val localTrackCount: Int = 0,
    val message: UiMessage? = null,
)

@HiltViewModel
class LibraryViewModel
@Inject
constructor(
    private val libraryRepository: LibraryRepository,
    private val downloadRepository: DownloadRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            libraryRepository.observeFavorites().collect { tracks ->
                mutableState.update { it.copy(favorites = tracks) }
            }
        }
        viewModelScope.launch {
            libraryRepository.observePlaylists().collect { playlists ->
                mutableState.update { it.copy(playlists = playlists) }
            }
        }
        viewModelScope.launch {
            downloadRepository.observeDownloadedTracks().collect { tracks ->
                mutableState.update { it.copy(downloadedTracks = tracks) }
            }
        }
        viewModelScope.launch {
            downloadRepository.observeAll().collect { states ->
                mutableState.update { it.copy(downloadStates = states) }
            }
        }
    }

    fun setLocalTrackCount(count: Int) = mutableState.update { it.copy(localTrackCount = count) }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch { libraryRepository.createPlaylist(trimmed) }
    }

    /** 列表里的「加入歌单」走默认歌单，没有则按需创建，避免为一次快捷操作弹出选择框。 */
    fun addToDefaultPlaylist(track: Track) {
        viewModelScope.launch {
            val existing = mutableState.value.playlists.firstOrNull()
            val playlistId = existing?.id ?: libraryRepository.createPlaylist(DEFAULT_PLAYLIST_NAME)
            if (playlistId <= 0L) return@launch
            libraryRepository.addToPlaylist(playlistId, track)
            val name = existing?.name ?: DEFAULT_PLAYLIST_NAME
            mutableState.update {
                it.copy(message = UiMessage.of(R.string.track_added_to_playlist, listOf(name)))
            }
        }
    }

    fun deletePlaylist(playlist: Playlist) {
        viewModelScope.launch {
            libraryRepository.deletePlaylist(playlist.id)
            mutableState.update {
                it.copy(
                    message = UiMessage.of(R.string.library_playlist_deleted, listOf(playlist.name)),
                )
            }
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch { libraryRepository.toggleFavorite(track) }
    }

    fun deleteDownload(track: Track) {
        viewModelScope.launch {
            downloadRepository.delete(track.id)
            mutableState.update { it.copy(message = UiMessage.of(R.string.download_deleted)) }
        }
    }

    fun consumeMessage() = mutableState.update { it.copy(message = null) }

    private companion object {
        const val DEFAULT_PLAYLIST_NAME = "我的歌单"
    }
}
