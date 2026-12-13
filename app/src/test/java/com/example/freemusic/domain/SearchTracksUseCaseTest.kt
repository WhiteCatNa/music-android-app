package com.example.freemusic.domain

import com.example.freemusic.domain.model.AppError
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.BiliLink
import com.example.freemusic.domain.model.BiliPage
import com.example.freemusic.domain.model.BiliPlaylist
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.LocalMusicSource
import com.example.freemusic.domain.repository.LocalPage
import com.example.freemusic.domain.repository.LocalPageKey
import com.example.freemusic.domain.repository.MusicRepository
import com.example.freemusic.domain.usecase.SearchTracksUseCase
import com.example.freemusic.localTrack
import com.example.freemusic.onlineTrack
import com.example.freemusic.ui.search.BiliSearchState
import com.example.freemusic.ui.search.biliPages
import com.example.freemusic.ui.search.withPublisherFallback
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTracksUseCaseTest {
    private val online = listOf(onlineTrack("o1"), onlineTrack("o2"))
    private val local = listOf(localTrack("1"))

    private fun useCase(
        onlineResult: Outcome<List<Track>> = Outcome.Success(online),
        localResult: List<Track> = local,
    ): SearchTracksUseCase {
        val musicRepository = mockk<MusicRepository>()
        val localSource = mockk<LocalMusicSource>()
        every { musicRepository.searchSources(any()) } returns flowOf(onlineResult)
        coEvery { localSource.searchTracks(any(), any()) } returns localResult
        return SearchTracksUseCase(musicRepository, localSource)
    }

    @Test
    fun loadingMoreBiliMusicRetriesTheSamePageAndDropsDuplicatesAndStaleClicks() = runTest {
        val songs = mockk<MusicRepository>()
        coEvery { songs.searchBili("演唱", 1) } returns Outcome.Success(BiliPage(online.take(1), true))
        coEvery { songs.searchBili("演唱", 2) } returnsMany listOf(
            Outcome.Failure(AppError.Timeout),
            Outcome.Success(BiliPage(online, false)),
        )
        val actions = flowOf("上次输入", "演唱", "演唱", "演唱")
        val pages = SearchTracksUseCase(songs, mockk()).biliPages("演唱", actions).toList().filterNot { it.loading }
        assertEquals(3, pages.size)
        assertTrue(pages[1].failed && pages[1].hasMore)
        assertEquals(online.take(1), pages[1].tracks)
        assertEquals(online, pages.last().tracks)
        assertEquals(false, pages.last().hasMore)
        coVerify(exactly = 1) { songs.searchBili("演唱", 1) }
        coVerify(exactly = 2) { songs.searchBili("演唱", 2) }
    }

    @Test
    fun publisherListsSurviveAPageFailureAndUseSourceAndIdToMerge() = runTest {
        val repo = mockk<MusicRepository>()
        val query = BiliLink.Lists(55).canonical
        val season = BiliPlaylist(BiliLink.Collection(55, 87), "第一辑", 10)
        val series = BiliPlaylist(season.link.copy(series = true), "第一辑", 4)
        coEvery { repo.searchBili(query, 1) } returns Outcome.Success(BiliPage(emptyList(), true, lists = listOf(season)))
        coEvery { repo.searchBili(query, 2) } returnsMany listOf(
            Outcome.Failure(AppError.Timeout),
            Outcome.Success(BiliPage(emptyList(), false, lists = listOf(season, series))),
        )
        val clicks = flowOf(query, query, query)
        val pages = SearchTracksUseCase(repo, mockk()).biliPages(query, clicks).toList().filterNot { it.loading }
        assertTrue(pages[1].failed && pages[1].hasMore)
        assertEquals(listOf(season), pages[1].lists)
        assertEquals(listOf(season, series), pages.last().lists)
        assertTrue(pages.last().tracks.isEmpty())
        coVerify(exactly = 2) { repo.searchBili(query, 2) }
    }

    @Test
    fun failedPublisherLookupOffersOnlyItsOwnCatalogUntilRetrySucceeds() = runTest {
        val repo = mockk<MusicRepository>()
        val query = "UID1745584728"
        val live = listOf(BiliCatalog.songs[1].track)
        coEvery { repo.searchBili(query, 1) } returnsMany listOf(
            Outcome.Failure(AppError.Timeout),
            Outcome.Success(BiliPage(live, false, "在线投稿")),
        )
        val pages = SearchTracksUseCase(repo, mockk()).biliPages(query, flowOf(query)).toList().filterNot { it.loading }
        val cached = pages.first()
        assertTrue(cached.failed && cached.hasMore && cached.fromCatalog)
        assertEquals("本机精选 · 杰威尔音乐", cached.collection)
        assertEquals(BiliCatalog.songs.filter { it.publisherId == 1745584728L }.map { it.track }, cached.tracks)
        assertEquals(BiliSearchState(query, live, collection = "在线投稿"), pages.last())
        coVerify(exactly = 2) { repo.searchBili(query, 1) }
    }

    @Test
    fun localPublisherMatchesAcceptUrlsAndTraditionalNamesAndRequireTheSameAccount() {
        fun cached(query: String) = BiliSearchState(query, failed = true).withPublisherFallback()
        assertEquals(20, cached("https://space.bilibili.com/1745584728").tracks.size)
        assertEquals("说好不哭", cached("UID1745584728 周董 說好不哭").tracks.single().title)
        assertTrue(cached("UID1745584728 平行世界").tracks.isEmpty())
        assertTrue(cached("UID1745584728/au").tracks.isEmpty())
        assertTrue(cached("https://space.bilibili.com/1745584728/upload/audio").tracks.isEmpty())
        assertTrue(cached("UID1 最伟大的作品").tracks.isEmpty())
        assertTrue(cached("ml1745584728").tracks.isEmpty())
    }

    @Test
    fun publisherFallbackDoesNotReplaceAnEmptyServerResultOrAnAlreadyLoadedPage() {
        val state = BiliSearchState("UID1745584728")
        assertEquals(state, state.withPublisherFallback())
        val nextPageFailed = state.copy(tracks = online, failed = true, hasMore = true)
        assertEquals(nextPageFailed, nextPageFailed.withPublisherFallback())
    }

    @Test
    fun resultsFromEachPlatformAppendOnceAndSurviveTimeout() = runTest {
        val songs = mockk<MusicRepository>()
        every { songs.searchSources("夜") } returns flowOf(
            Outcome.Success(online.take(1)),
            Outcome.Success(online),
            Outcome.Failure(AppError.Timeout),
        )
        val states = SearchTracksUseCase(songs, mockk()).results(" 夜 ", SearchSource.ALL, false).toList()
        assertEquals(listOf(SearchState.Results(online.take(1)), SearchState.Results(online)), states)
    }

    @Test
    fun localFilterDoesNotSendTheSearchToAnyPlatform() = runTest {
        val songs = mockk<MusicRepository>()
        val device = mockk<LocalMusicSource>()
        coEvery { device.searchTracks("本地", any()) } returns local
        assertEquals(SearchState.Results(local), SearchTracksUseCase(songs, device)("本地", SearchSource.LOCAL, true))
        io.mockk.verify(exactly = 0) { songs.searchSources(any()) }
    }

    @Test
    fun `本地分页可到达第六十一首且整页时不显示多余按钮`() = runTest {
        val device = mockk<LocalMusicSource>()
        val songs = List(61) { localTrack(it.toString()) }
        every { device.observeMediaStoreChanges() } returns flowOf(Unit)
        val key = LocalPageKey(100L, 59L)
        coEvery { device.loadPage("", null, 60) } returns LocalPage(songs.take(60), key)
        coEvery { device.loadPage("", key, 60) } returns LocalPage(songs.drop(60), null)
        val useCase = SearchTracksUseCase(mockk(), device)
        val states = useCase.localResults("", flowOf(60, 120, 180)).toList()
        assertEquals(listOf(SearchState.Results(songs.take(60), hasMore = true), SearchState.Results(songs)), states)
        coVerify(exactly = 1) { device.loadPage("", null, 60) }
        coVerify(exactly = 1) { device.loadPage("", key, 60) }
    }

    @Test
    fun `媒体库变化时已展开页会刷新`() = runTest {
        val device = mockk<LocalMusicSource>()
        val songs = List(120) { localTrack(it.toString()) }
        every { device.observeMediaStoreChanges() } returns flowOf(Unit, Unit)
        coEvery { device.loadPage("", null, 120) } returnsMany listOf(LocalPage(songs, null), LocalPage(songs.drop(1), null))
        val states = SearchTracksUseCase(mockk(), device).localResults("", flowOf(120)).toList()
        assertEquals(listOf(SearchState.Results(songs), SearchState.Results(songs.drop(1))), states)
    }

    @Test
    fun `ALL 先展示本地歌曲再追加在线歌曲`() = runTest {
        val states = useCase().results(" 夜 ", SearchSource.ALL, localEnabled = true).toList()
        assertEquals(listOf(SearchState.Results(local), SearchState.Results(local + online)), states)
    }

    @Test
    fun `ALL 同时返回在线和本地结果`() = runTest {
        val state = useCase().invoke("夜", SearchSource.ALL, localEnabled = true)
        assertEquals(SearchState.Results(local + online), state)
    }

    @Test
    fun `没有本地权限时 ALL 只返回在线结果`() = runTest {
        val state = useCase().invoke("夜", SearchSource.ALL, localEnabled = false)
        assertEquals(SearchState.Results(online), state)
    }

    @Test
    fun `ONLINE 不查询本地 即便有权限`() = runTest {
        val state = useCase().invoke("夜", SearchSource.ONLINE, localEnabled = true)
        assertEquals(SearchState.Results(online), state)
    }

    @Test
    fun `LOCAL 无结果时返回 Empty 而不去请求在线曲库`() = runTest {
        val state = useCase(localResult = emptyList()).invoke("夜", SearchSource.LOCAL, localEnabled = true)
        assertEquals(SearchState.Empty("夜"), state)
    }

    @Test
    fun `在线失败但本地有结果时降级展示本地内容`() = runTest {
        val state =
            useCase(onlineResult = Outcome.Failure(AppError.Network))
                .invoke("夜", SearchSource.ALL, localEnabled = true)
        assertEquals(SearchState.Results(local), state)
    }

    @Test
    fun `在线失败且本地为空时才暴露错误`() = runTest {
        val state =
            useCase(onlineResult = Outcome.Failure(AppError.Network), localResult = emptyList())
                .invoke("夜", SearchSource.ALL, localEnabled = true)
        assertTrue(state is SearchState.Error)
        assertEquals(AppError.Network, (state as SearchState.Error).error)
    }

    @Test
    fun `两边都没有结果时返回 Empty`() = runTest {
        val state =
            useCase(onlineResult = Outcome.Success(emptyList()), localResult = emptyList())
                .invoke("不存在", SearchSource.ALL, localEnabled = true)
        assertEquals(SearchState.Empty("不存在"), state)
    }

    @Test
    fun `查询串前后空白会被裁剪后再传给曲库`() = runTest {
        val state =
            useCase(onlineResult = Outcome.Success(emptyList()), localResult = emptyList())
                .invoke("  夜  ", SearchSource.ALL, localEnabled = true)
        assertEquals(SearchState.Empty("夜"), state)
    }
}
