package com.example.freemusic.domain

import com.example.freemusic.domain.model.AppError
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.LocalMusicSource
import com.example.freemusic.domain.repository.MusicRepository
import com.example.freemusic.domain.usecase.SearchTracksUseCase
import com.example.freemusic.localTrack
import com.example.freemusic.onlineTrack
import io.mockk.coEvery
import io.mockk.mockk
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
        coEvery { musicRepository.searchTracks(any()) } returns onlineResult
        coEvery { localSource.searchTracks(any(), any()) } returns localResult
        return SearchTracksUseCase(musicRepository, localSource)
    }

    @Test
    fun `ALL 同时返回在线和本地结果`() = runTest {
        val state = useCase().invoke("夜", SearchSource.ALL, localEnabled = true)
        assertEquals(SearchState.Results(online + local), state)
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
