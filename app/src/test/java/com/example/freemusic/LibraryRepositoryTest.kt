package com.example.freemusic

import com.example.freemusic.data.LibraryStorage
import com.example.freemusic.data.SampleMusicRepository
import com.example.freemusic.data.SharedPrefsLibraryRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryRepositoryTest {
    private val storage = InMemoryLibraryStorage()
    private val repository = SharedPrefsLibraryRepository(storage)

    @Test
    fun favoritesAndPlaylistsPersistInsideStorage() = runTest {
        val track = SampleMusicRepository().getTrack("mozart-violin-3")!!

        repository.toggleFavorite(track)
        val playlist = repository.createPlaylist("学习歌单")
        repository.addToPlaylist(playlist.id, track)

        val reloaded = SharedPrefsLibraryRepository(storage)
        assertTrue(reloaded.getFavoriteIds().contains(track.id))
        assertTrue(reloaded.getPlaylists().first { it.id == playlist.id }.trackIds.contains(track.id))
    }

    @Test
    fun togglingFavoriteTwiceRemovesIt() = runTest {
        val track = SampleMusicRepository().getTrack("mozart-serenata")!!

        repository.toggleFavorite(track)
        repository.toggleFavorite(track)

        assertEquals(emptySet<String>(), repository.getFavoriteIds())
    }
}

private class InMemoryLibraryStorage : LibraryStorage {
    private val values = mutableMapOf<String, Set<String>>()

    override fun getStringSet(key: String, default: Set<String>): Set<String> =
        values[key] ?: default

    override fun putStringSet(key: String, value: Set<String>) {
        values[key] = value.toSet()
    }
}
