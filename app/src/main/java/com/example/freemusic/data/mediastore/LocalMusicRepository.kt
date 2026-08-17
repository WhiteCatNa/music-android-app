package com.example.freemusic.data.mediastore

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.TrackSource
import com.example.freemusic.domain.repository.LocalMusicSource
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
    override suspend fun getRecentTracks(limit: Int): List<Track> = queryTracks(query = null, limit = limit)

    override suspend fun searchTracks(query: String, limit: Int): List<Track> = queryTracks(query = query.trim(), limit = limit)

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

    private suspend fun queryTracks(query: String?, limit: Int): List<Track> = withContext(dispatcher) {
        val selectionParts = mutableListOf("${MediaStore.Audio.Media.IS_MUSIC} != 0")
        val selectionArgs = mutableListOf<String>()

        if (!query.isNullOrBlank()) {
            selectionParts += "(${MediaStore.Audio.Media.TITLE} LIKE ? ESCAPE '\\' OR " +
                "${MediaStore.Audio.Media.ARTIST} LIKE ? ESCAPE '\\' OR " +
                "${MediaStore.Audio.Media.ALBUM} LIKE ? ESCAPE '\\')"
            val pattern = "%${query.escapeForLike()}%"
            repeat(3) { selectionArgs += pattern }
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
                    putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
                },
                null,
            )

        cursor?.use {
            val idIndex = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleIndex = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistIndex = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumIndex = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdIndex = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationIndex = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

            buildList(it.count.coerceAtMost(limit)) {
                while (it.moveToNext() && size < limit) {
                    val id = it.getLong(idIndex)
                    add(
                        Track(
                            id = "$LOCAL_ID_PREFIX$id",
                            title = it.getString(titleIndex).orEmpty().ifBlank { "未命名音频" },
                            artist = it.getString(artistIndex).orEmpty().ifBlank { "未知艺人" },
                            album = it.getString(albumIndex).orEmpty().ifBlank { "本地音乐" },
                            durationMs = it.getLong(durationIndex),
                            streamUrl = ContentUris.withAppendedId(COLLECTION_URI, id).toString(),
                            artworkUrl = albumArtUri(it.getLong(albumIdIndex)),
                            licenseName = "本地音乐",
                            licenseUrl = "",
                            downloadAllowed = false,
                            downloadUrl = null,
                            source = TrackSource.LOCAL,
                        ),
                    )
                }
            }
        } ?: emptyList()
    }

    private fun albumArtUri(albumId: Long): String =
        if (albumId <= 0L) "" else ContentUris.withAppendedId(ALBUM_ART_URI, albumId).toString()

    /** LIKE 里的 % 和 _ 是通配符，用户输入这些字符时需要转义成字面量。 */
    private fun String.escapeForLike(): String = replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    companion object {
        const val LOCAL_ID_PREFIX = "local-"
        private const val SORT_ORDER = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        private val COLLECTION_URI: Uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        private val ALBUM_ART_URI: Uri = Uri.parse("content://media/external/audio/albumart")

        private val PROJECTION =
            arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION,
            )
    }
}
