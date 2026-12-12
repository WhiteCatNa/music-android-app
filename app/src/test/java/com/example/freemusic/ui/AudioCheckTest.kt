package com.example.freemusic.ui

import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.localTrack
import com.example.freemusic.onlineTrack
import com.example.freemusic.ui.search.BiliSearchState
import com.example.freemusic.ui.search.SearchUiState
import com.example.freemusic.ui.search.checkCandidates
import com.example.freemusic.ui.search.inspectGroup
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AudioCheckTest {
    private val songs = BiliCatalog.tracks.take(12)

    @Test
    fun alternatesSourcesWithoutDuplicatesOrLocalContentAndRespectsTheSelectedTab() {
        val picks = songs.take(2)
        val remote = BiliSearchState("test", songs.drop(1))
        val cloud = onlineTrack("netease-2").copy(streamUrl = "cloudmusic://song/2/175000")
        val results = SearchState.Results(listOf(localTrack("private"), cloud, cloud))
        val state = SearchUiState("test")
        val rows = state.checkCandidates(picks, remote, results)
        assertEquals(songs.size + 1, rows.size)
        assertEquals(listOf(songs[0], cloud, songs[1]), rows.take(3))
        assertEquals(listOf(cloud), state.copy(source = SearchSource.NETEASE).checkCandidates(picks, remote, results))
        assertEquals(songs, state.copy(source = SearchSource.BILIBILI).checkCandidates(picks, remote, results))
        assertTrue(state.copy(source = SearchSource.LOCAL).checkCandidates(picks, remote, results).isEmpty())
        assertTrue(state.copy(query = "").checkCandidates(picks, remote, results).isEmpty())
    }

    @Test
    fun limitsEachGroupToSixAndAtMostTwoAtOnce() = runTest {
        val checked = mutableListOf<Track>()
        var running = 0
        var high = 0
        inspectGroup(songs, {
            running++
            high = maxOf(high, running)
            delay(100)
            running--
            AudioStatus.RESPONDED
        }) { track, _ -> checked += track }
        assertEquals(2, high)
        assertEquals(songs.take(6), checked)
    }

    @Test
    fun cancellingStopsPendingChecksWithoutPublishingStaleResults() = runTest {
        val started = mutableListOf<Track>()
        val job = launch {
            inspectGroup(songs, {
                started += it
                awaitCancellation()
            }) { _, _ -> error("No stale responses") }
        }
        runCurrent()
        job.cancelAndJoin()
        assertEquals(songs.take(2), started)
    }
}
