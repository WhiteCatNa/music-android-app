package com.example.freemusic.data

import android.app.Application
import com.example.freemusic.domain.model.SearchBookmark
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.settings.SearchHistoryStore
import com.example.freemusic.settings.bookmarks
import com.example.freemusic.settings.serialize
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class SearchBookmarkTest {
    private val all = SearchSource.ALL
    private val bili = SearchSource.BILIBILI

    private fun store() = SearchHistoryStore(RuntimeEnvironment.getApplication())

    @Test
    fun clipsTrackingParametersAndBindsSharedListsToTheirOriginalProvider() {
        val raw = "https://space.bilibili.com/123/channel/seriesdetail?sid=818&spm=private"
        val bookmark = requireNotNull(SearchBookmark.from(raw, all, "晚风音乐会"))
        assertEquals("https://space.bilibili.com/123/lists/818?type=series", bookmark.query)
        assertEquals("晚风音乐会", bookmark.name)
        assertEquals(bili, bookmark.source)
        assertEquals(bookmark.key, SearchBookmark.from(bookmark.query, bili)?.key)
        val cloud = requireNotNull(SearchBookmark.from("https://music.163.com/playlist?id=55&user=private", all))
        assertEquals(SearchSource.NETEASE, cloud.source)
        assertEquals("网易云歌单 55", cloud.name)
        val items = listOf(bookmark, cloud)
        assertFalse(items.serialize().contains("private"))
        assertEquals(items, items.serialize().bookmarks())
    }

    @Test
    fun ignoresLocalAndUnsupportedTargetsIncludingStaleOrInvalidStoredValues() {
        assertNull(SearchBookmark.from("本地目录", SearchSource.LOCAL))
        assertNull(SearchBookmark.from("BV1abcDE1234", SearchSource.NETEASE))
        assertNull(SearchBookmark.from("https://music.163.com/song?id=32", bili))
        listOf(
            " ", "b23.tv/12345", "https://163cn.tv/1234", "content://media/123", "https://example.org/file",
            "www.example.org", "UID0", "搜索\n本地", "私人?token=1", "x".repeat(101),
        ).forEach { assertNull(it, SearchBookmark.from(it, all)) }
        assertTrue("invalid".bookmarks().isEmpty())
        assertTrue("""[{"source":"LOCAL","query":"hidden","name":"hidden"},{"source":"unknown"},null]""".bookmarks().isEmpty())
        val item = requireNotNull(SearchBookmark.from("  林俊杰   江南  ", all))
        assertEquals("林俊杰 江南", item.query)
        assertNotEquals(item.key, SearchBookmark.from(item.query, bili)?.key)
        assertNull(item.rename(" "))
        assertNull(item.rename("x".repeat(SearchBookmark.MAX_NAME + 1)))
        assertEquals(listOf(item), listOf(item, item).serialize().bookmarks())
    }

    @Test
    fun savesRenamesAndRemovesSeparatelyFromHistoryWithoutEvictingAtCapacity() = runBlocking {
        val storage = store()
        val items = List(SearchBookmark.LIMIT) { requireNotNull(SearchBookmark.from("乐队 $it", all)) }
        storage.record("历史")
        items.forEach { assertTrue(storage.updateBookmark(it, false)) }
        assertFalse(storage.updateBookmark(requireNotNull(SearchBookmark.from("超过上限", all)), false))
        assertEquals(items.reversed(), store().bookmarks.first())
        val renamed = requireNotNull(items.first().rename("自选乐队"))
        assertTrue(storage.updateBookmark(renamed, false))
        assertEquals(SearchBookmark.LIMIT, store().bookmarks.first().size)
        assertEquals(listOf("历史"), store().history.first())
        storage.clear()
        assertTrue(store().history.first().isEmpty())
        assertEquals(renamed, store().bookmarks.first().first())
        assertTrue(storage.updateBookmark(renamed, true))
        assertEquals(items.drop(1).reversed(), store().bookmarks.first())
    }
}
