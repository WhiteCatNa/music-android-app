package com.example.freemusic.player

import android.content.Context
import android.util.Log
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.PlayerState
import com.example.freemusic.domain.model.RepeatMode
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.LibraryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.withContext
import org.json.JSONArray
import javax.inject.Inject

/** 队列元数据复用 Room 快照。只有队列变化时才重新写入歌曲，暂停或拖动会立即保存位置。 */
class PlaybackStore
@Inject
constructor(
    @ApplicationContext context: Context,
    private val library: LibraryRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    @Volatile private var cachedQueue: List<Track>? = null

    private val prefs by lazy { context.getSharedPreferences("playback", Context.MODE_PRIVATE) }

    /** 冷启动只在后台检查是否存在队列，浏览和搜索无需先启动播放服务。 */
    internal suspend fun hasQueue(): Boolean = withContext(io) {
        prefs.contains("ids") && prefs.contains("current")
    }

    suspend fun restore(): PlayerState? = withContext(io) {
        try {
            val json = JSONArray(prefs.getString("ids", "[]"))
            if (json.length() == 0) return@withContext null
            val tracks = library.getTracks(List(json.length()) { json.getString(it) })
            val currentId = prefs.getString("current", null)
            val savedIndex = prefs.getInt("index", -1)
            val index = savedIndex.takeIf { tracks.getOrNull(it)?.id == currentId && currentId != null }
                ?: tracks.indexOfFirst { it.id == currentId }
            if (index < 0) return@withContext null
            if (tracks.size == json.length()) cachedQueue = tracks
            PlayerState(
                queue = tracks,
                currentTrack = tracks[index],
                currentIndex = index,
                positionMs = prefs.getLong("position", 0).coerceAtLeast(0),
                shuffleEnabled = prefs.getBoolean("shuffle", false),
                repeatMode = RepeatMode.valueOf(prefs.getString("repeat", null) ?: RepeatMode.OFF.name),
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("PlaybackStore", "无法恢复上次播放", error)
            null
        }
    }

    suspend fun observe(state: StateFlow<PlayerState>) = withContext(io) {
        state.filter { it.currentTrack != null }
            .distinctUntilChanged(::sameCheckpoint)
            .collect { current ->
                try {
                    val editor = prefs.edit()
                    if (cachedQueue !== current.queue) {
                        library.cacheTracks(current.queue)
                        editor.putString("ids", JSONArray(current.queue.map { it.id }).toString())
                        cachedQueue = current.queue
                    }
                    editor.putString("current", current.currentTrack?.id)
                        .putInt("index", current.currentIndex)
                        .putLong("position", current.positionMs)
                        .putBoolean("shuffle", current.shuffleEnabled)
                        .putString("repeat", current.repeatMode.name)
                        .apply()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.w("PlaybackStore", "暂时无法保存播放位置", error)
                }
            }
    }
}

internal fun sameCheckpoint(a: PlayerState, b: PlayerState): Boolean {
    val interval = if (b.isPlaying) 5_000L else 1L
    return a.queue === b.queue &&
        a.currentIndex == b.currentIndex &&
        a.isPlaying == b.isPlaying &&
        a.shuffleEnabled == b.shuffleEnabled &&
        a.repeatMode == b.repeatMode &&
        a.positionMs / interval == b.positionMs / interval
}
