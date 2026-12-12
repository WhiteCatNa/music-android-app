package com.example.freemusic.data.repository

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import com.example.freemusic.data.remote.LyricsApi
import com.example.freemusic.data.remote.readBytesUpTo
import com.example.freemusic.data.remote.readMetadata
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.Lyrics
import com.example.freemusic.domain.model.NeteaseRef
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.parseLyrics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import okio.ByteString.Companion.encodeUtf8
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

class LyricsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: LyricsApi,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private fun local(id: String) = AtomicFile(File(context.filesDir, "lyrics/${id.encodeUtf8().sha256().hex()}.lrc"))

    suspend fun find(track: Track): Outcome<Lyrics?> = catalogRequest(io) {
        val saved = local(track.id)
        when {
            saved.baseFile.isFile -> parseLyrics(String(saved.readFully(), Charsets.UTF_8), LOCAL)
            track.isLocal -> null
            track.isNetease -> platformLyrics(track)
            track.artist.startsWith("UP 主 ·") -> null
            else -> {
                val data = api.search(track.title, track.artist).use {
                    val bytes = it.byteStream().readBytesUpTo(1_048_577)
                    if (bytes.size > 1_048_576) throw IOException("Lyrics response too large")
                    JSONArray(String(bytes, Charsets.UTF_8))
                }
                data.matchLyrics(track)
            }
        }
    }

    private suspend fun platformLyrics(track: Track): Lyrics? {
        val id = NeteaseRef.restore(track.id, track.streamUrl)?.number ?: return null
        val data = api.netease(id).readMetadata()
        if (data.optInt("code") != 200) throw IOException("Lyrics unavailable")
        val text = data.optJSONObject("lrc")?.optString("lyric").orEmpty()
        return parseLyrics(text, "网易云音乐")
    }

    suspend fun importFile(id: String, uri: Uri): Outcome<Lyrics> = catalogRequest(io) {
        if (uri.scheme != "content") throw IOException("Choose a document")
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytesUpTo(LIMIT + 1) }
            ?: throw IOException("Missing document")
        if (bytes.size > LIMIT) throw IOException("Lyrics file too large")
        val utf = String(bytes, Charsets.UTF_8)
        val text = if (utf.contains('\uFFFD')) String(bytes, charset("GB18030")) else utf
        val lyrics = parseLyrics(text, LOCAL) ?: throw IOException("Empty lyrics file")
        coroutineContext.ensureActive()
        val target = local(id)
        val stream = target.startWrite()
        try {
            stream.write(text.toByteArray(Charsets.UTF_8))
            target.finishWrite(stream)
        } catch (error: IOException) {
            target.failWrite(stream)
            throw error
        }
        lyrics
    }

    private companion object {
        const val LOCAL = "本地导入"
        const val LIMIT = 256 * 1024
    }
}

private fun String.key() = lowercase().filter { it.isLetterOrDigit() }

private fun JSONObject.matchesSong(track: Track): Boolean {
    val match = optString("trackName").key() == track.title.key() && optString("artistName").key() == track.artist.key()
    val diff = abs(optDouble("duration", 0.0) * 1000 - track.durationMs)
    return match && !optBoolean("instrumental") && diff <= 4000 && track.durationMs > 0
}

internal fun JSONArray.matchLyrics(track: Track): Lyrics? {
    val matches = (0 until length()).mapNotNull { optJSONObject(it) }.filter { it.matchesSong(track) }
        .sortedBy { abs(it.optDouble("duration") * 1000 - track.durationMs) }
    for (key in listOf("syncedLyrics", "plainLyrics")) {
        val lyrics = matches.firstNotNullOfOrNull { match ->
            if (match.isNull(key)) null else parseLyrics(match.optString(key), "LRCLIB")
        }
        if (lyrics != null) return lyrics
    }
    return null
}
