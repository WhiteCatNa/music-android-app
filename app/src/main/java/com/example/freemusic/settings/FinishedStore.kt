package com.example.freemusic.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.LibraryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import okio.ByteString.Companion.encodeUtf8
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

// 单独文件，不在 backup_rules 和 data_extraction_rules 的备份及迁移清单内。
private val Context.finishedStore by preferencesDataStore(name = "finished")

/** 只保留编号和版本摘要。歌名等信息沿用本机播放历史，不保存媒体地址、时间或完整播放日志。 */
@Singleton
class FinishedStore @Inject constructor(@ApplicationContext context: Context, private val library: LibraryRepository) {
    private val store = context.finishedStore
    private val key = stringPreferencesKey("finished_tracks")

    val songs = store.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }.map { parse(it[key]) }.distinctUntilChanged().map { records ->
        if (records.isEmpty()) return@map emptyList<Track>()
        val ids = records.map { it.substringBefore(':') }
        val versions = records.toSet()
        library.getTracks(ids).filter { it.version() in versions }
    }

    suspend fun record(id: String, uri: String, endMs: Long) {
        if (!VALID_ID.matches(id)) return
        val track = library.getTrack(id) ?: return
        if (track.platform == null || track.streamUrl != uri || track.durationMs < 60_000L) return
        if (endMs !in track.durationMs - 3000L..track.durationMs + 3000L) return
        store.edit { preferences ->
            val prior = parse(preferences[key]).filterNot { it.substringBefore(':') == id }
            preferences[key] = (listOf(track.version()) + prior).take(LIMIT).joinToString("\n")
        }
    }

    suspend fun clear() {
        store.edit { it.remove(key) }
    }

    private fun Track.version() = id + ":" + "$durationMs|$streamUrl".encodeUtf8().sha256().hex()

    private fun parse(value: String?) = value.orEmpty().lineSequence().filter { it.isNotEmpty() }.take(LIMIT).toList()

    private companion object {
        val VALID_ID = Regex("[a-zA-Z0-9_-]{1,128}")
        const val LIMIT = 100
    }
}
