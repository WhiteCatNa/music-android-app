package com.example.freemusic.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.freemusic.R
import com.example.freemusic.domain.model.Playlist
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.DownloadRepository
import com.example.freemusic.domain.repository.LibraryRepository
import com.example.freemusic.settings.FinishedStore
import com.example.freemusic.ui.UiMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryUiState(
    val favorites: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val downloadedTracks: List<Track> = emptyList(),
    val selected: Playlist? = null,
    val tracks: List<Track> = emptyList(),
    val finished: List<Track> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel
@Inject
constructor(
    private val libraryRepository: LibraryRepository,
    downloadRepository: DownloadRepository,
    private val finished: FinishedStore,
) : ViewModel() {
    private val selection = MutableStateFlow<Long?>(null)
    val message = MutableStateFlow<UiMessage?>(null)
    val playlists = libraryRepository.observePlaylists().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val downloads = downloadRepository.observeDownloadedTracks().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val uiState = combine(
        libraryRepository.observeFavorites(),
        playlists,
        downloads,
        selection.flatMapLatest { id ->
            if (id == null) flowOf(null) else libraryRepository.observePlaylistTracks(id).map { id to it }
        },
        finished.songs,
    ) { favorites, lists, saved, detail, completed ->
        val selected = lists.find { it.id == detail?.first }
        LibraryUiState(favorites, lists, saved, selected, detail?.second.orEmpty(), completed)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryUiState())

    fun clearFinished() = change { finished.clear() }

    fun select(id: Long?) {
        selection.value = id
    }

    fun createPlaylist(name: String, track: Track? = null) = change {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return@change
        val id = libraryRepository.createPlaylist(trimmed)
        check(id > 0)
        if (track == null) select(id) else add(id, trimmed, track)
    }

    fun addToPlaylist(playlist: Playlist, track: Track) = change { add(playlist.id, playlist.name, track) }

    private suspend fun add(id: Long, name: String, track: Track) {
        val added = libraryRepository.addToPlaylist(id, track)
        message.value = UiMessage.of(if (added) R.string.track_added_to_playlist else R.string.track_already_added, listOf(name))
    }

    fun saveCollection(name: String, tracks: List<Track>, playlistId: Long? = null) = change {
        val count = libraryRepository.saveCollection(name, tracks, playlistId)
        message.value = if (count == 0) {
            UiMessage.of(R.string.collection_unchanged)
        } else {
            UiMessage.of(R.string.collection_saved, listOf(name, count))
        }
    }

    fun deletePlaylist(playlist: Playlist) = change {
        libraryRepository.deletePlaylist(playlist.id)
        select(null)
        message.value = UiMessage.of(R.string.library_playlist_deleted, listOf(playlist.name))
    }

    fun move(from: Int, to: Int) {
        val id = selection.value ?: return
        change { libraryRepository.movePlaylistTrack(id, from, to) }
    }

    fun remove(track: Track) {
        val id = selection.value ?: return
        change { libraryRepository.removeFromPlaylist(id, track.id) }
    }

    private fun change(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Library", "歌单更新失败", error)
                message.value = UiMessage.of(R.string.error_generic)
            }
        }
    }
}
