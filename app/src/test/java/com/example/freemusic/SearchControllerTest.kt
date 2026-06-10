package com.example.freemusic

import com.example.freemusic.data.SampleMusicRepository
import com.example.freemusic.domain.SearchState
import com.example.freemusic.search.SearchController
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchControllerTest {
    private val controller = SearchController(SampleMusicRepository())

    @Test
    fun returnsResultsForMatchingQuery() = runTest {
        val state = controller.search("Mozart")

        assertTrue(state is SearchState.Results)
        assertTrue((state as SearchState.Results).tracks.isNotEmpty())
    }

    @Test
    fun returnsEmptyStateForMissingQuery() = runTest {
        val state = controller.search("不存在的曲目")

        assertTrue(state is SearchState.Empty)
        assertEquals("不存在的曲目", (state as SearchState.Empty).query)
    }
}
