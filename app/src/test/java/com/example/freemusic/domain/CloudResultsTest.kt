package com.example.freemusic.domain

import com.example.freemusic.domain.model.AppError
import com.example.freemusic.domain.model.CloudPage
import com.example.freemusic.domain.model.CloudProgress
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.repository.MusicRepository
import com.example.freemusic.domain.usecase.cloudResults
import com.example.freemusic.onlineTrack
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudResultsTest {
    private val catalog = mockk<MusicRepository>()
    private val first = onlineTrack("netease-1")
    private val second = onlineTrack("netease-2")
    private val third = onlineTrack("netease-3")

    @Test
    fun appendsKeywordPagesOnceAndRetriesTheSamePageAfterFailure() = runTest {
        val query = "晴天"
        val request = CloudProgress(query, 1)
        coEvery { catalog.cloudPage(query, 1) } returns Outcome.Success(CloudPage(listOf(first), true))
        coEvery { catalog.cloudPage(query, 2) } returns Outcome.Failure(AppError.Timeout) andThen
            Outcome.Success(CloudPage(listOf(first, second), true))
        val clicks = flowOf(request.copy(query = "旧歌名"), request, request, request.copy(failed = true), request)
        val states = catalog.cloudResults(query, clicks).toList().filterIsInstance<SearchState.Results>()
        assertEquals(5, states.size)
        assertEquals(listOf(false, true, false, true, false), states.map { it.cloud?.loading })
        assertTrue(states[2].cloud?.failed == true)
        assertEquals(listOf(first), states[2].tracks)
        assertEquals(listOf(first, second), states.last().tracks)
        assertEquals(2, states.last().cloud?.page)
        coVerify(exactly = 2) { catalog.cloudPage(query, 2) }
        coVerify(exactly = 0) { catalog.cloudPage(query, 3) }
    }

    @Test
    fun refreshesPlaylistOrderAndDropsNoLongerEligibleSongs() = runTest {
        val query = "https://music.163.com/playlist?id=99"
        coEvery { catalog.cloudPage(query, 1) } returns Outcome.Success(CloudPage(listOf(first, second), true, "旅行"))
        coEvery { catalog.cloudPage(query, 2) } returns Outcome.Success(CloudPage(listOf(third, first), false, "旅行新歌"))
        val clicks = flowOf(CloudProgress(query, 1, "旅行"), CloudProgress(query, 2, "旅行新歌"))
        val results = catalog.cloudResults(query, clicks).toList().last() as SearchState.Results
        assertEquals(99L, results.playlist)
        assertEquals("旅行新歌", results.cloud?.name)
        assertEquals(listOf(third, first), results.tracks)
        assertFalse(results.hasMore)
        coVerify(exactly = 0) { catalog.cloudPage(query, 3) }
    }

    @Test
    fun emptyFirstBatchStillAllowsLoadingLaterEligibleSongs() = runTest {
        val query = "星野"
        coEvery { catalog.cloudPage(query, 1) } returns Outcome.Success(CloudPage(emptyList(), true))
        coEvery { catalog.cloudPage(query, 2) } returns Outcome.Success(CloudPage(listOf(second)))
        val results = catalog.cloudResults(query, flowOf(CloudProgress(query, 1))).toList()
        assertTrue((results.first() as SearchState.Results).hasMore)
        assertEquals(listOf(second), (results.last() as SearchState.Results).tracks)
    }
}
