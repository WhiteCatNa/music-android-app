package com.example.freemusic.data

import com.example.freemusic.domain.LibraryRepository
import com.example.freemusic.domain.Playlist
import com.example.freemusic.domain.Track

class SharedPrefsLibraryRepository(
    private val storage: LibraryStorage
) : LibraryRepository {

    override fun getFavoriteIds(): Set<String> =
        storage.getStringSet(KEY_FAVORITES, emptySet())

    override fun toggleFavorite(track: Track) {
        val next = getFavoriteIds().toMutableSet()
        if (!next.add(track.id)) next.remove(track.id)
        storage.putStringSet(KEY_FAVORITES, next)
    }

    override fun getPlaylists(): List<Playlist> {
        val names = storage.getStringSet(KEY_PLAYLISTS, setOf("我的歌单"))
        return names.map { name ->
            val id = name.lowercase().replace(" ", "-")
            Playlist(id = id, name = name, trackIds = storage.getStringSet("playlist:$id", emptySet()).toList())
        }
    }

    override fun createPlaylist(name: String): Playlist {
        val names = storage.getStringSet(KEY_PLAYLISTS, setOf("我的歌单")).toMutableSet()
        names.add(name)
        storage.putStringSet(KEY_PLAYLISTS, names)
        return getPlaylists().first { it.name == name }
    }

    override fun addToPlaylist(playlistId: String, track: Track) {
        val key = "playlist:$playlistId"
        val ids = storage.getStringSet(key, emptySet()).toMutableSet()
        ids.add(track.id)
        storage.putStringSet(key, ids)
    }

    companion object {
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_PLAYLISTS = "playlists"
    }
}
