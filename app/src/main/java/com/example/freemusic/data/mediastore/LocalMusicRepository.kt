package com.example.freemusic.data.mediastore

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.TrackSource
import com.example.freemusic.domain.repository.LocalMusicSource
import com.example.freemusic.domain.repository.LocalPage
import com.example.freemusic.domain.repository.LocalPageKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalMusicRepository
@Inject
constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val dispatcher: CoroutineDispatcher,
) : LocalMusicSource {
    override suspend fun getRecentTracks(limit: Int): List<Track> = queryTracks(query = null, limit = limit).tracks

    override suspend fun searchTracks(query: String, limit: Int): List<Track> = queryTracks(query = query.trim(), limit = limit).tracks

    override suspend fun getById(id: String): Track? {
        val mediaId = id.removePrefix(LOCAL_ID_PREFIX).toLongOrNull() ?: return null
        if (id != "$LOCAL_ID_PREFIX$mediaId" || mediaId < 0) return null
        return queryTracks(null, 1, mediaId).tracks.firstOrNull()
    }

    override suspend fun loadPage(query: String, after: LocalPageKey?, limit: Int): LocalPage =
        queryTracks(query.trim(), limit, after = after)

    override suspend fun countTracks(): Int = withContext(dispatcher) {
        context.contentResolver.query(
            COLLECTION_URI,
            arrayOf(MediaStore.Audio.Media._ID),
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            null,
        )?.use { it.count } ?: 0
    }

    /** 媒体库变化时发射一次，供 UI 主动刷新本地曲库。 */
    override fun observeMediaStoreChanges(): Flow<Unit> = callbackFlow {
        val observer =
            object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean) {
                    trySend(Unit)
                }
            }
        context.contentResolver.registerContentObserver(COLLECTION_URI, true, observer)
        trySend(Unit)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    private suspend fun queryTracks(query: String?, limit: Int, mediaId: Long? = null, after: LocalPageKey? = null): LocalPage =
        withContext(dispatcher) {
            require(limit in 1 until Int.MAX_VALUE)
            val selectionParts = mutableListOf("${MediaStore.Audio.Media.IS_MUSIC} != 0")
            val selectionArgs = mutableListOf<String>()

            if (mediaId != null) {
                selectionParts += "${MediaStore.Audio.Media._ID} = ?"
                selectionArgs += mediaId.toString()
            }

            if (after != null) {
                val added = MediaStore.Audio.Media.DATE_ADDED
                val id = MediaStore.Audio.Media._ID
                selectionParts += "($added < ? OR ($added = ? AND $id < ?))"
                selectionArgs += listOf(after.addedAt.toString(), after.addedAt.toString(), after.mediaId.toString())
            }

            if (!query.isNullOrBlank()) {
                BiliCatalog.terms(query).forEach { aliases ->
                    selectionParts += textClause(aliases, selectionArgs)
                }
            }

            val selection = selectionParts.joinToString(" AND ")
            // 让 SQLite 直接 LIMIT，而不是查出全部结果再由 Kotlin 侧截断。
            val cursor =
                context.contentResolver.query(
                    COLLECTION_URI,
                    PROJECTION,
                    Bundle().apply {
                        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                        putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs.toTypedArray())
                        putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, SORT_ORDER)
                        putInt(ContentResolver.QUERY_ARG_LIMIT, limit + 1)
                    },
                    null,
                )

            cursor?.use { it.readPage(limit) } ?: LocalPage(emptyList(), null)
        }

    private fun textClause(terms: List<String>, args: MutableList<String>): String {
        val fields = listOf(MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM)
        val matches = terms.flatMap { term ->
            fields.map { field ->
                args += "%${term.escapeForLike()}%"
                "$field LIKE ? ESCAPE '\\'"
            }
        }
        return matches.joinToString(" OR ", "(", ")")
    }

    private fun Cursor.readPage(limit: Int): LocalPage {
        val idIndex = getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val titleIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artistIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val albumIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
        val albumIdIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
        val durationIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

        val dateIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
        val songs = buildList {
            while (size < limit && moveToNext()) {
                val id = getLong(idIndex)
                add(
                    Track(
                        id = "$LOCAL_ID_PREFIX$id",
                        title = getString(titleIndex).orEmpty().ifBlank { "未命名音频" },
                        artist = getString(artistIndex).orEmpty().ifBlank { "未知艺人" },
                        album = getString(albumIndex).orEmpty().ifBlank { "本地音乐" },
                        durationMs = getLong(durationIndex),
                        streamUrl = ContentUris.withAppendedId(COLLECTION_URI, id).toString(),
                        artworkUrl = albumArtUri(getLong(albumIdIndex)),
                        licenseName = "本地音乐",
                        licenseUrl = "",
                        downloadAllowed = false,
                        downloadUrl = null,
                        source = TrackSource.LOCAL,
                    ),
                )
            }
        }
        val next = if (songs.size == limit && !isLast) LocalPageKey(getLong(dateIndex), getLong(idIndex)) else null
        return LocalPage(songs, next)
    }

    private fun albumArtUri(albumId: Long): String =
        if (albumId <= 0L) "" else ContentUris.withAppendedId(ALBUM_ART_URI, albumId).toString()

    /** LIKE 里的 % 和 _ 是通配符，用户输入这些字符时需要转义成字面量。 */
    private fun String.escapeForLike(): String = replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    companion object {
        const val LOCAL_ID_PREFIX = "local-"
        private const val SORT_ORDER = "${MediaStore.Audio.Media.DATE_ADDED} DESC, ${MediaStore.Audio.Media._ID} DESC"

        private val COLLECTION_URI: Uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        private val ALBUM_ART_URI: Uri = Uri.parse("content://media/external/audio/albumart")

        private val PROJECTION =
            arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION,
            )
    }
}
