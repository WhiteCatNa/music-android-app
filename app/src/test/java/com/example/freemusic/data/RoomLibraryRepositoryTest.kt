package com.example.freemusic.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.example.freemusic.data.local.FreeMusicDatabase
import com.example.freemusic.data.repository.RoomLibraryRepository
import com.example.freemusic.localTrack
import com.example.freemusic.onlineTrack
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class RoomLibraryRepositoryTest {
    private lateinit var database: FreeMusicDatabase
    private lateinit var repository: RoomLibraryRepository

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    FreeMusicDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        repository = RoomLibraryRepository(database, UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun `收藏后能读回完整曲目元数据 而不只是 id`() = runTest {
        val track = onlineTrack("t1", title = "夜航西飞")
        repository.toggleFavorite(track)

        val favorites = repository.observeFavorites().first()
        assertEquals(1, favorites.size)
        assertEquals("夜航西飞", favorites.first().title)
        assertEquals(track.licenseUrl, favorites.first().licenseUrl)
    }

    @Test
    fun `再次切换收藏会取消收藏`() = runTest {
        val track = onlineTrack("t1")
        assertTrue(repository.toggleFavorite(track))
        assertFalse(repository.toggleFavorite(track))
        assertTrue(repository.observeFavorites().first().isEmpty())
    }

    @Test
    fun `收藏列表按收藏时间倒序 最新的在最前`() = runTest {
        repository.toggleFavorite(onlineTrack("first"))
        Thread.sleep(SORT_GAP_MS)
        repository.toggleFavorite(onlineTrack("second"))

        val ids = repository.observeFavorites().first().map { it.id }
        assertEquals(listOf("second", "first"), ids)
    }

    @Test
    fun savingACollectionAppendsOnlyNewIdsAndPreservesUserOrder() = runTest {
        val a = onlineTrack("a")
        val b = onlineTrack("b")
        val c = onlineTrack("c")
        val d = onlineTrack("d")
        assertEquals(0, repository.saveCollection("empty", emptyList()))
        assertTrue(repository.observePlaylists().first().isEmpty())
        assertEquals(2, repository.saveCollection(" 夜风 ", listOf(a, a, b)))
        val list = repository.observePlaylists().first().single()
        repository.movePlaylistTrack(list.id, 1, 0)
        assertEquals(2, repository.saveCollection("夜风", listOf(a.copy(title = "changed"), c, d, b)))
        assertEquals(0, repository.saveCollection("unused", listOf(b, c), list.id))
        assertEquals(listOf(b, a, c, d), repository.observePlaylistTracks(list.id).first())
        assertEquals(4, repository.observePlaylists().first().single().trackCount)
        assertTrue(repository.observeRecentlyPlayed().first().isEmpty())
    }

    @Test
    fun savingToADeletedPlaylistRollsBackNewSnapshots() = runTest {
        val id = repository.createPlaylist("old")
        repository.deletePlaylist(id)
        val result = runCatching { repository.saveCollection("old", listOf(onlineTrack("new")), id) }
        assertTrue(result.isFailure)
        assertEquals(null, repository.getTrack("new"))
        assertTrue(repository.observePlaylists().first().isEmpty())
    }

    @Test
    fun `歌单曲目保持插入顺序`() = runTest {
        val playlistId = repository.createPlaylist("夜间循环")
        listOf("a", "b", "c").forEach { repository.addToPlaylist(playlistId, onlineTrack(it)) }

        assertEquals(
            listOf("a", "b", "c"),
            repository.observePlaylistTracks(playlistId).first().map { it.id },
        )
    }

    @Test
    fun `重排歌单后顺序稳定持久`() = runTest {
        val playlistId = repository.createPlaylist("夜间循环")
        listOf("a", "b", "c").forEach { repository.addToPlaylist(playlistId, onlineTrack(it)) }

        repository.movePlaylistTrack(playlistId, fromPosition = 0, toPosition = 2)

        assertEquals(
            listOf("b", "c", "a"),
            repository.observePlaylistTracks(playlistId).first().map { it.id },
        )
    }

    @Test
    fun `移除歌单曲目后 position 被压缩 后续重排不会错位`() = runTest {
        val playlistId = repository.createPlaylist("夜间循环")
        listOf("a", "b", "c").forEach { repository.addToPlaylist(playlistId, onlineTrack(it)) }

        repository.removeFromPlaylist(playlistId, "a")
        repository.movePlaylistTrack(playlistId, fromPosition = 1, toPosition = 0)

        assertEquals(
            listOf("c", "b"),
            repository.observePlaylistTracks(playlistId).first().map { it.id },
        )
    }

    @Test
    fun `同名歌单不会重复创建 而是复用已有的`() = runTest {
        val first = repository.createPlaylist("夜间循环")
        val second = repository.createPlaylist("夜间循环")

        assertEquals(first, second)
        assertEquals(1, repository.observePlaylists().first().size)
    }

    @Test
    fun `歌单名允许包含空格 且不再由名称推导 id`() = runTest {
        val withSpace = repository.createPlaylist("late night")
        val withDash = repository.createPlaylist("late-night")

        // 旧实现会把两者都映射成 "late-night" 这一个 id，导致歌单互相覆盖。
        assertTrue(withSpace != withDash)
        assertEquals(2, repository.observePlaylists().first().size)
    }

    @Test
    fun `删除歌单会级联清掉关联关系`() = runTest {
        val playlistId = repository.createPlaylist("夜间循环")
        repository.addToPlaylist(playlistId, onlineTrack("a"))
        repository.deletePlaylist(playlistId)

        assertTrue(repository.observePlaylists().first().isEmpty())
        assertTrue(repository.observePlaylistTracks(playlistId).first().isEmpty())
    }

    @Test
    fun `歌单统计的曲目数量随增删更新`() = runTest {
        val playlistId = repository.createPlaylist("夜间循环")
        repository.addToPlaylist(playlistId, onlineTrack("a"))
        repository.addToPlaylist(playlistId, onlineTrack("b"))
        assertEquals(
            2,
            repository
                .observePlaylists()
                .first()
                .first()
                .trackCount,
        )

        repository.removeFromPlaylist(playlistId, "a")
        assertEquals(
            1,
            repository
                .observePlaylists()
                .first()
                .first()
                .trackCount,
        )
    }

    @Test
    fun `重复播放同一首歌只保留一条历史 并刷新时间`() = runTest {
        val track = onlineTrack("t1")
        repository.recordPlayback(track)
        repository.recordPlayback(track)

        assertEquals(1, repository.observeRecentlyPlayed(10).first().size)
        assertEquals(2, database.playHistoryDao().find(track.id)?.playCount)
    }

    @Test
    fun `播放历史按最近播放排序`() = runTest {
        repository.recordPlayback(onlineTrack("a"))
        Thread.sleep(SORT_GAP_MS)
        repository.recordPlayback(onlineTrack("b"))

        assertEquals(listOf("b", "a"), repository.observeRecentlyPlayed(10).first().map { it.id })
    }

    @Test
    fun `本地曲目也能被收藏 元数据一并留存`() = runTest {
        repository.toggleFavorite(localTrack("42", title = "录音 42"))
        val favorite = repository.observeFavorites().first().single()

        assertEquals("local-42", favorite.id)
        assertTrue(favorite.isLocal)
        assertEquals("录音 42", favorite.title)
    }

    @Test
    fun `收藏 id 流随写入实时更新`() = runBlocking {
        // Room 在自己的后台线程上派发失效通知，用真实时间而不是 runTest 的虚拟时间来等待。
        repository.observeFavoriteIds().test {
            assertEquals(emptySet<String>(), awaitItem())
            repository.toggleFavorite(onlineTrack("t1"))
            assertEquals(setOf("t1"), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    private companion object {
        /** 收藏与历史都以毫秒时间戳排序，测试里需要拉开写入间隔才能稳定断言顺序。 */
        const val SORT_GAP_MS = 5L
    }
}
