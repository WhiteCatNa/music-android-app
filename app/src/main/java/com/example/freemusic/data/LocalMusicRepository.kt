package com.example.freemusic.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.example.freemusic.domain.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LocalMusicRepository(
    private val context: Context
) {
    suspend fun getRecentTracks(limit: Int = 24): List<Track> = queryTracks(limit = limit)

    suspend fun searchTracks(query: String, limit: Int = 60): List<Track> = queryTracks(
        query = query.trim(),
        limit = limit
    )

    private suspend fun queryTracks(query: String? = null, limit: Int): List<Track> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION
        )
        val conditions = mutableListOf("${MediaStore.Audio.Media.IS_MUSIC} != 0")
        val args = mutableListOf<String>()
        if (!query.isNullOrBlank()) {
            conditions += """
                (
                    ${MediaStore.Audio.Media.TITLE} LIKE ? OR
                    ${MediaStore.Audio.Media.ARTIST} LIKE ? OR
                    ${MediaStore.Audio.Media.ALBUM} LIKE ?
                )
            """.trimIndent()
            repeat(3) { args += "%$query%" }
        }

        val cursor = context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            conditions.joinToString(" AND "),
            args.toTypedArray(),
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )

        cursor?.use {
            val idIndex = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleIndex = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistIndex = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumIndex = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationIndex = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            buildList {
                while (it.moveToNext() && size < limit) {
                    val id = it.getLong(idIndex)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    add(
                        Track(
                            id = "local-$id",
                            title = it.getString(titleIndex).orEmpty().ifBlank { "未命名音频" },
                            artist = it.getString(artistIndex).orEmpty().ifBlank { "未知艺人" },
                            album = it.getString(albumIndex).orEmpty().ifBlank { "本地音乐" },
                            durationText = formatDuration(it.getLong(durationIndex)),
                            streamUrl = contentUri.toString(),
                            artworkUrl = "",
                            licenseName = "本地音乐",
                            licenseUrl = "",
                            downloadAllowed = false,
                            downloadUrl = null
                        )
                    )
                }
            }
        } ?: emptyList()
    }

    private fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000).coerceAtLeast(0)
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%d:%02d".format(minutes, seconds)
    }
}
