package com.example.freemusic.data

import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.TrackSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleMusicRepositoryTest {
    private val repository = SampleMusicRepository()

    @Test
    fun `推荐列表非空且都是在线曲目`() = runTest {
        val tracks = (repository.getFeaturedTracks() as Outcome.Success).data

        assertTrue(tracks.isNotEmpty())
        assertTrue(tracks.all { it.source == TrackSource.ONLINE })
    }

    @Test
    fun `每首曲目都带有许可证信息 满足署名要求`() = runTest {
        val tracks = (repository.getFeaturedTracks() as Outcome.Success).data

        assertTrue(tracks.all { it.licenseName.isNotBlank() && it.licenseUrl.isNotBlank() })
    }

    @Test
    fun `按艺人搜索忽略大小写`() = runTest {
        val tracks = (repository.searchTracks("mozart") as Outcome.Success).data
        assertTrue(tracks.isNotEmpty())
    }

    @Test
    fun `空查询返回全部曲目`() = runTest {
        val all = (repository.getFeaturedTracks() as Outcome.Success).data
        val searched = (repository.searchTracks("") as Outcome.Success).data
        assertEquals(all, searched)
    }

    @Test
    fun `搜不到时返回空列表而不是报错`() = runTest {
        val tracks = (repository.searchTracks("不存在的关键词") as Outcome.Success).data
        assertTrue(tracks.isEmpty())
    }

    @Test
    fun `按 id 能取回曲目 取不到时返回 null`() = runTest {
        assertNotNull(repository.getTrack("mozart-serenata"))
        assertNull(repository.getTrack("nope"))
    }

    @Test
    fun `禁止下载的曲目不携带下载地址`() = runTest {
        val track = repository.getTrack("mozart-flute-2")
        assertNull(track?.downloadUrl)
    }
}
