package com.example.freemusic.data.local

import android.content.Context
import android.net.Uri
import android.util.Log
import android.util.Xml
import androidx.room.withTransaction
import com.example.freemusic.data.local.entity.FavoriteEntity
import com.example.freemusic.data.local.entity.PlaylistEntity
import com.example.freemusic.data.local.entity.PlaylistTrackCrossRef
import com.example.freemusic.di.FallbackCatalog
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.repository.LocalMusicSource
import com.example.freemusic.domain.repository.MusicRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/** 1.0 只有示例曲库和 MediaStore ID。离线解析，避免在 Room 事务内访问外部服务。 */
@Singleton
class LegacyPreferencesMigration
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val database: FreeMusicDatabase,
    @FallbackCatalog private val catalog: MusicRepository,
    private val local: LocalMusicSource,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val lock = Mutex()
    private val prefs by lazy { context.getSharedPreferences("library", Context.MODE_PRIVATE) }

    suspend fun migrateIfNeeded() {
        try {
            withContext(io) {
                lock.withLock { if (prefs.all.isNotEmpty()) migrate() }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("LegacyMigration", "保留待迁移的歌曲，下次重试", error)
        }
    }

    /** 旧包 ID 不同时，只读取用户通过系统文件选择器明确选中的 library.xml。 */
    suspend fun importBackup(uri: Uri): Int = withContext(io) {
        require(uri.scheme == "content")
        val data = requireNotNull(context.contentResolver.openInputStream(uri)).use(::readLegacyBackup)
        lock.withLock {
            val editor = prefs.edit()
            data.forEach { (key, values) -> editor.putStringSet(key, read(key) + values) }
            check(editor.commit())
            migrate()
        }
    }

    private fun read(key: String) = prefs.getStringSet(key, emptySet()).orEmpty()

    private suspend fun migrate(): Int {
        val favorites = read("favorites")
        val names = read("playlists") + setOf("我的歌单").filter { prefs.contains(playlistKey(it)) }
        val playlists = names.associateWith { read(playlistKey(it)) }
        val ids = favorites + playlists.values.flatten()
        val tracks = ids.mapNotNull { id ->
            if (id.startsWith("local-")) {
                try {
                    local.getById(id)
                } catch (_: SecurityException) {
                    null
                }
            } else {
                catalog.getTrack(id)
            }
        }.associateBy { it.id }

        database.withTransaction {
            val now = System.currentTimeMillis()
            database.trackDao().upsert(tracks.values.map { it.toEntity(now) })
            val dao = database.favoriteDao()
            favorites.intersect(tracks.keys).forEach { id ->
                if (!dao.isFavorite(id)) dao.insert(FavoriteEntity(id, now))
            }
            playlists.forEach { (name, members) ->
                val playlist = database.playlistDao()
                val playlistId = playlist.findByName(name)?.id ?: playlist.insert(PlaylistEntity(name = name, createdAt = now))
                var position = playlist.nextPosition(playlistId)
                members.intersect(tracks.keys).sorted().forEach { id ->
                    val added = playlist.insertCrossRef(PlaylistTrackCrossRef(playlistId, id, position))
                    if (added != -1L) position++
                }
            }
        }

        // 仅在事务成功后移走已解析的关系。缺权限时保留原 ID，授权后可以继续。
        val pending = playlists.filterValues { (it - tracks.keys).isNotEmpty() }
        val editor = prefs.edit().remove("favorites").remove("playlists")
        names.forEach { editor.remove(playlistKey(it)) }
        if ((favorites - tracks.keys).isNotEmpty()) editor.putStringSet("favorites", favorites - tracks.keys)
        if (pending.isNotEmpty()) editor.putStringSet("playlists", pending.keys)
        pending.forEach { (name, members) -> editor.putStringSet(playlistKey(name), members - tracks.keys) }
        check(editor.commit())
        return (ids - tracks.keys).size
    }
}

private fun playlistKey(name: String) = "playlist:${name.lowercase().replace(" ", "-")}"

private const val MAX_BACKUP_BYTES = 1024 * 1024

internal fun readLegacyBackup(input: InputStream): Map<String, Set<String>> {
    val bytes = input.buffered().use { stream ->
        val buffer = ByteArray(MAX_BACKUP_BYTES + 1)
        var size = 0
        while (size < buffer.size) {
            val read = stream.read(buffer, size, buffer.size - size)
            if (read == -1) break
            size += read
        }
        require(size in 1..MAX_BACKUP_BYTES)
        buffer.decodeToString(0, size)
    }
    require(!bytes.contains("<!DOCTYPE", ignoreCase = true))
    val xml = Xml.newPullParser().apply { setInput(bytes.reader()) }
    xml.nextTag()
    xml.require(XmlPullParser.START_TAG, null, "map")
    val values = mutableMapOf<String, Set<String>>()
    while (xml.nextTag() == XmlPullParser.START_TAG) {
        xml.require(XmlPullParser.START_TAG, null, "set")
        val key = requireNotNull(xml.getAttributeValue(null, "name"))
        val entries = mutableSetOf<String>()
        while (xml.nextTag() == XmlPullParser.START_TAG) {
            xml.require(XmlPullParser.START_TAG, null, "string")
            val value = xml.nextText()
            require(value.isNotBlank() && value.length <= 256)
            entries += value
        }
        require(key !in values)
        values[key] = entries
    }
    xml.require(XmlPullParser.END_TAG, null, "map")
    require(xml.next() == XmlPullParser.END_DOCUMENT)
    val names = values["playlists"].orEmpty() + "我的歌单"
    val allowed = names.map(::playlistKey).toSet() + setOf("favorites", "playlists")
    require(values.isNotEmpty() && values.keys.all { it in allowed })
    return values
}
