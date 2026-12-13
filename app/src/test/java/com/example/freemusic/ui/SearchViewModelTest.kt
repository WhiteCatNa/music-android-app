package com.example.freemusic.ui

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.freemusic.data.remote.ShortLinkResolver
import com.example.freemusic.domain.model.BiliPage
import com.example.freemusic.domain.model.CloudPage
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.SearchBookmark
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.repository.MusicRepository
import com.example.freemusic.domain.usecase.SearchTracksUseCase
import com.example.freemusic.settings.SearchHistoryStore
import com.example.freemusic.ui.search.SearchViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class SearchViewModelTest {
    @Test
    fun bookmarksStayOfflineUntilOpenedAndThenRestoreTheMatchingSource() = runTest {
        val songs = mockk<MusicRepository>()
        val store = mockk<SearchHistoryStore>(relaxed = true)
        val saved = SavedStateHandle()
        val item = requireNotNull(SearchBookmark.from("https://space.bilibili.com/123/lists/818", SearchSource.ALL))
        every { store.history } returns flowOf(emptyList())
        every { store.bookmarks } returns flowOf(listOf(item))
        coEvery { songs.searchBili(any(), any()) } returns Outcome.Success(BiliPage(emptyList(), false))
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = SearchViewModel(SearchTracksUseCase(songs, mockk()), store, saved, mockk(), mockk())
        try {
            vm.uiState.launchIn(backgroundScope)
            vm.biliState.launchIn(backgroundScope)
            vm.searchState.launchIn(backgroundScope)
            advanceTimeBy(1000)
            assertEquals(listOf(item), vm.uiState.value.bookmarks)
            coVerify(exactly = 0) { songs.searchBili(any(), any()) }
            vm.openBookmark(item)
            advanceTimeBy(1000)
            assertEquals("BILIBILI", saved.get<String>("search_source"))
            assertEquals(item.query, saved.get<String>("search_query"))
            coVerify(exactly = 1) { songs.searchBili(item.query, 1) }
            coVerify(exactly = 0) { songs.cloudPage(any(), any()) }
            coVerify(exactly = 0) { store.record(any()) }
            verify(exactly = 0) { songs.searchSources(any()) }
        } finally {
            vm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun shortLinksWaitForConfirmationThenLoadOnlyTheirOwnSite() = runTest {
        val songs = mockk<MusicRepository>()
        val store = mockk<SearchHistoryStore>(relaxed = true)
        every { store.history } returns flowOf(emptyList())
        every { store.bookmarks } returns flowOf(emptyList())
        coEvery { songs.searchBili(any(), any()) } returns Outcome.Success(BiliPage(emptyList(), false))
        val links = mockk<ShortLinkResolver>()
        coEvery { links.resolve(any()) } returns "BV1abcDE1234?p=2"
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val saved = SavedStateHandle()
        val vm = SearchViewModel(SearchTracksUseCase(songs, mockk()), store, saved, mockk(), links)
        try {
            vm.searchState.launchIn(backgroundScope)
            vm.biliState.launchIn(backgroundScope)
            val short = "https://b23.tv/abcdE"
            vm.onQueryChange("【音乐】 $short?from=private")
            advanceTimeBy(1000)
            coVerify(exactly = 0) { links.resolve(any()) }
            coVerify(exactly = 0) { songs.searchBili(any(), any()) }
            assertEquals(short, saved.get<String>("search_query"))
            assertTrue(vm.resolveShortLink(short))
            advanceTimeBy(1000)
            assertEquals("BILIBILI", saved.get<String>("search_source"))
            coVerify(exactly = 1) { links.resolve(any()) }
            coVerify(exactly = 1) { songs.searchBili("BV1abcDE1234?p=2", 1) }
            coVerify(exactly = 0) { songs.searchNetease(any()) }
            verify(exactly = 0) { songs.searchSources(any()) }
        } finally {
            vm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun localAndStaleShortLinksCannotReplaceTheNewSearch() = runTest {
        val store = mockk<SearchHistoryStore>(relaxed = true)
        every { store.history } returns flowOf(emptyList())
        every { store.bookmarks } returns flowOf(emptyList())
        val links = mockk<ShortLinkResolver>()
        val destination = CompletableDeferred<String>()
        coEvery { links.resolve(any()) } coAnswers { destination.await() }
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val saved = SavedStateHandle()
        val vm = SearchViewModel(SearchTracksUseCase(mockk(), mockk()), store, saved, mockk(), links)
        try {
            val short = "https://163cn.tv/12345"
            vm.onSourceChange(SearchSource.LOCAL)
            vm.onQueryChange(short)
            assertFalse(vm.resolveShortLink(short))
            coVerify(exactly = 0) { links.resolve(any()) }
            vm.onSourceChange(SearchSource.ALL)
            val result = async { vm.resolveShortLink(short) }
            runCurrent()
            vm.onSourceChange(SearchSource.BILIBILI)
            vm.onQueryChange("晴天")
            vm.onQueryChange(short)
            destination.complete("https://music.163.com/song?id=1")
            assertFalse(result.await())
            coVerify(exactly = 1) { links.resolve(any()) }
            assertEquals("BILIBILI", saved.get<String>("search_source"))
            assertEquals(short, saved.get<String>("search_query"))
        } finally {
            vm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun cloudShareOnlyReachesItsOwnCatalogAndKeepsNoTrackingId() = runTest {
        val songs = mockk<MusicRepository>()
        val store = mockk<SearchHistoryStore>(relaxed = true)
        every { store.history } returns flowOf(emptyList())
        every { store.bookmarks } returns flowOf(emptyList())
        coEvery { songs.cloudPage(any(), 1) } returns Outcome.Success(CloudPage(emptyList()))
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val saved = SavedStateHandle()
        val vm = SearchViewModel(SearchTracksUseCase(songs, mockk()), store, saved, mockk(), mockk())
        try {
            vm.searchState.launchIn(backgroundScope)
            vm.biliState.launchIn(backgroundScope)
            vm.onQueryChange("https://music.163.com/#/playlist?id=345&userid=987")
            advanceTimeBy(800L)
            vm.onResultPlayed()
            runCurrent()
            val clean = "https://music.163.com/playlist?id=345"
            assertEquals(clean, saved.get<String>("search_query"))
            coVerify(exactly = 1) { songs.cloudPage(clean, 1) }
            coVerify(exactly = 0) { songs.searchBili(any(), any()) }
            coVerify { store.record(clean) }
            verify(exactly = 0) { songs.searchSources(any()) }
        } finally {
            vm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun localStaysPrivateAndTypingDebouncesWhileSharedLinksKeepOnlyTheId() = runTest {
        val songs = mockk<MusicRepository>()
        val store = mockk<SearchHistoryStore>(relaxed = true)
        every { store.history } returns flowOf(emptyList())
        every { store.bookmarks } returns flowOf(emptyList())
        coEvery { songs.searchBili(any(), any()) } returns Outcome.Success(BiliPage(emptyList(), false))
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val saved = SavedStateHandle()
        val vm = SearchViewModel(SearchTracksUseCase(songs, mockk()), store, saved, mockk(), mockk())
        try {
            vm.uiState.launchIn(backgroundScope)
            vm.searchState.launchIn(backgroundScope)
            vm.biliState.launchIn(backgroundScope)
            vm.onSourceChange(SearchSource.LOCAL)
            vm.onQueryChange("本地内容")
            advanceTimeBy(1000L)
            coVerify(exactly = 0) { songs.searchBili(any(), any()) }
            vm.onSourceChange(SearchSource.BILIBILI)
            vm.onQueryChange("晴")
            advanceTimeBy(250L)
            vm.onQueryChange("晴天")
            advanceTimeBy(450L)
            coVerify(exactly = 1) { songs.searchBili("晴天", 1) }
            coVerify(exactly = 1) { songs.searchBili(any(), any()) }
            vm.onQueryChange("https://www.bilibili.com/video/BV1abcDE1234?share=123")
            vm.onSourceChange(SearchSource.ALL)
            advanceTimeBy(450L)
            vm.onResultPlayed()
            runCurrent()
            assertEquals("BV1abcDE1234", saved.get<String>("search_query"))
            coVerify(exactly = 1) { songs.searchBili("BV1abcDE1234", 1) }
            coVerify { store.record("BV1abcDE1234") }
            verify(exactly = 0) { songs.searchSources(any()) }
        } finally {
            vm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }
}
