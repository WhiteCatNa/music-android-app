package com.example.freemusic.data

import android.app.Application
import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import androidx.test.core.app.ApplicationProvider
import com.example.freemusic.data.mediastore.LocalMusicRepository
import com.example.freemusic.domain.repository.LocalPageKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class LocalPagingTest {
    @Test
    fun findsJayChouInAllThreeTagLanguages() = runTest {
        val provider = Robolectric.buildContentProvider(TestAudioProvider::class.java).create("media").get()
        val source = LocalMusicRepository(ApplicationProvider.getApplicationContext(), Dispatchers.IO)
        provider.db.use { db ->
            listOf("周杰倫", "周杰伦", "Jay Chou", "JayChou", "无关歌手").forEachIndexed { i, name ->
                db.execSQL("INSERT INTO audio VALUES (?, '歌曲', ?, '专辑', 0, 3000, 100, 1)", arrayOf(i + 1, name))
            }
            assertEquals(4, source.searchTracks("Jay Chou 歌曲").size)
            assertEquals(4, source.searchTracks("专辑 周董").size)
            assertEquals(0, source.searchTracks("周杰伦 不匹配的歌名").size)
            for (query in listOf("周杰伦", "周杰倫", "jay chou")) {
                assertEquals(4, source.searchTracks(query).size)
                assertEquals(4, source.loadPage(query, null, 10).tracks.size)
            }
        }
    }

    @Test
    fun sameSecondImportsAndLiteralWildcardsDoNotLoseOrRepeatSongs() = runTest {
        val provider = Robolectric.buildContentProvider(TestAudioProvider::class.java).create("media").get()
        val source = LocalMusicRepository(ApplicationProvider.getApplicationContext(), Dispatchers.IO)
        provider.db.use { db ->
            // 模拟同一秒内加入多首歌曲，以及标题中的 SQL 通配符。
            for (id in 1..6) {
                db.execSQL("INSERT INTO audio VALUES (?, '风_%', 'Test', 'Album', 0, 3000, 100, 1)", arrayOf(id))
            }
            db.execSQL("INSERT INTO audio VALUES (7, '风景', 'Test', 'Album', 0, 3000, 110, 1)")
            db.execSQL("INSERT INTO audio VALUES (8, '风_%', 'Test', 'Album', 0, 3000, 90, 1)")
            db.execSQL("INSERT INTO audio VALUES (9, '风_%', 'Test', 'Album', 0, 3000, 100, 0)")
            val first = source.loadPage("风_%", null, 3)
            assertEquals(LocalPageKey(100, 4), first.next)
            db.execSQL("INSERT INTO audio VALUES (10, '风_%', 'Test', 'Album', 0, 3000, 120, 1)")
            val second = source.loadPage("风_%", first.next, 3)
            val last = source.loadPage("风_%", second.next, 3)
            val ids = (first.tracks + second.tracks + last.tracks).map { it.id }
            assertEquals(listOf(6, 5, 4, 3, 2, 1, 8).map { "local-$it" }, ids)
            assertNull(last.next)
            assertEquals("local-10", source.loadPage("风_%", null, 3).tracks.first().id)
        }
    }
}

class TestAudioProvider : ContentProvider() {
    val db = SQLiteDatabase.create(null)

    override fun onCreate(): Boolean {
        db.execSQL(
            "CREATE TABLE audio (_id INTEGER PRIMARY KEY, title TEXT, artist TEXT, album TEXT, " +
                "album_id INTEGER, duration INTEGER, date_added INTEGER, is_music INTEGER)",
        )
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, args: Bundle?, signal: CancellationSignal?): Cursor {
        val params = requireNotNull(args)
        return db.query(
            "audio",
            projection,
            params.getString(ContentResolver.QUERY_ARG_SQL_SELECTION),
            params.getStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS),
            null,
            null,
            params.getString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER),
            params.getInt(ContentResolver.QUERY_ARG_LIMIT).toString(),
        )
    }

    override fun query(uri: Uri, columns: Array<out String>?, where: String?, args: Array<out String>?, order: String?): Cursor =
        db.query("audio", columns, where, args, null, null, order)

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, where: String?, args: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<out String>?): Int = 0
}
