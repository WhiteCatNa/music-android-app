package com.example.freemusic

import com.example.freemusic.data.SampleMusicRepository
import com.example.freemusic.domain.SearchState
import com.example.freemusic.domain.Track
import com.example.freemusic.search.SearchController
import com.example.freemusic.search.SearchSource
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

    @Test
    fun allSourceIncludesLocalResultsWhenEnabled() = runTest {
        val localTrack = Track(
            id = "local-1",
            title = "本地夏夜循环",
            artist = "未知艺人",
            album = "Downloads Mix",
            durationText = "4:12",
            streamUrl = "content://media/external/audio/media/1",
            artworkUrl = "",
            licenseName = "本地音乐",
            licenseUrl = "",
            downloadAllowed = false
        )
        val mixedController = SearchController(SampleMusicRepository()) { listOf(localTrack) }

        val state = mixedController.search("本地", SearchSource.ALL, localEnabled = true)

        assertTrue(state is SearchState.Results)
        assertTrue((state as SearchState.Results).tracks.any { it.id == "local-1" })
    }

    @Test
    fun localSourceRequiresPermissionFlag() = runTest {
        val mixedController = SearchController(SampleMusicRepository()) {
            listOf(
                Track(
                    id = "local-1",
                    title = "本地夏夜循环",
                    artist = "未知艺人",
                    album = "Downloads Mix",
                    durationText = "4:12",
                    streamUrl = "content://media/external/audio/media/1",
                    artworkUrl = "",
                    licenseName = "本地音乐",
                    licenseUrl = "",
                    downloadAllowed = false
                )
            )
        }

        val state = mixedController.search("本地", SearchSource.LOCAL, localEnabled = false)

        assertTrue(state is SearchState.Empty)
    }
}
