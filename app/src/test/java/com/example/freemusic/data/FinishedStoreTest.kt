package com.example.freemusic.data

import android.app.Application
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.repository.LibraryRepository
import com.example.freemusic.localTrack
import com.example.freemusic.settings.FinishedStore
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class FinishedStoreTest {
    private val library = mockk<LibraryRepository>()
    private val first = BiliCatalog.tracks.first()
    private val next = BiliCatalog.tracks[1]
    private val local = localTrack("11")
    private val songs = mutableMapOf(first.id to first, next.id to next, local.id to local)

    private fun store(): FinishedStore {
        coEvery { library.getTrack(any()) } answers { songs[firstArg<String>()] }
        coEvery { library.getTracks(any()) } answers { firstArg<List<String>>().mapNotNull { songs[it] } }
        return FinishedStore(RuntimeEnvironment.getApplication(), library)
    }

    @Test
    fun fullListensPersistByVersionCanBeClearedAndDoNotDuplicate() = runBlocking {
        val history = store()
        for (song in listOf(first, next, first)) history.record(song.id, song.streamUrl, song.durationMs)
        assertEquals(listOf(first, next), store().songs.first())
        songs[first.id] = first.copy(streamUrl = "https://example.org/changed")
        assertEquals(listOf(next), history.songs.first())
        history.clear()
        assertTrue(store().songs.first().isEmpty())
    }

    @Test
    fun rejectsTruncatedWrongOrLocalTracks() = runBlocking {
        val history = store()
        history.record(first.id, first.streamUrl, 30_000L)
        history.record(first.id, next.streamUrl, first.durationMs)
        history.record(local.id, local.streamUrl, local.durationMs)
        assertTrue(history.songs.first().isEmpty())
    }
}
