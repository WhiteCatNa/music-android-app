package com.example.freemusic.data.local

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.example.freemusic.data.local.entity.FavoriteEntity
import com.example.freemusic.data.local.entity.PlaylistEntity
import com.example.freemusic.data.local.entity.PlaylistTrackCrossRef
import com.example.freemusic.domain.repository.MusicRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 把 1.0 版本存在 SharedPreferences 里的收藏与歌单迁移到 Room。
 *
 * 旧格式只保存了 trackId，没有曲目元数据，因此只有能在曲库里重新解析出来的条目才能迁移；
 * 无法解析的（典型是已被撤销权限的 local-* 曲目）会被跳过并记录数量，
 * 这是旧设计"只存 id"带来的不可逆信息损失。
 */
@Singleton
class LegacyPreferencesMigration
@Inject
constructor(
    private val context: Context,
    private val database: FreeMusicDatabase,
    private val musicRepository: MusicRepository,
) {
    suspend fun migrateIfNeeded() {
        val marker = context.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
        if (marker.getBoolean(KEY_MIGRATED, false)) return

        val legacy = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
        if (legacy.all.isEmpty()) {
            marker.edit().putBoolean(KEY_MIGRATED, true).apply()
            return
        }

        var migrated = 0
        var skipped = 0
        runCatching {
            val favorites = legacy.getStringSet(KEY_FAVORITES, emptySet()).orEmpty()
            val playlistNames = legacy.getStringSet(KEY_PLAYLISTS, emptySet()).orEmpty()

            database.withTransaction {
                val trackDao = database.trackDao()
                val favoriteDao = database.favoriteDao()
                val playlistDao = database.playlistDao()
                val now = System.currentTimeMillis()

                favorites.forEach { trackId ->
                    val track = musicRepository.getTrack(trackId)
                    if (track == null) {
                        skipped++
                    } else {
                        trackDao.upsert(track.toEntity(now))
                        favoriteDao.insert(FavoriteEntity(trackId, now))
                        migrated++
                    }
                }

                playlistNames.forEach { name ->
                    val legacyId = name.lowercase().replace(" ", "-")
                    val trackIds = legacy.getStringSet("playlist:$legacyId", emptySet()).orEmpty()
                    val playlistId =
                        playlistDao
                            .insert(PlaylistEntity(name = name, createdAt = now))
                            .takeIf { it != -1L }
                            ?: playlistDao.findByName(name)?.id
                            ?: return@forEach

                    // 旧实现用无序的 StringSet 存曲目，这里只能按名称排序给出一个稳定顺序。
                    trackIds.sorted().forEachIndexed { index, trackId ->
                        val track = musicRepository.getTrack(trackId)
                        if (track == null) {
                            skipped++
                        } else {
                            trackDao.upsert(track.toEntity(now))
                            playlistDao.insertCrossRef(PlaylistTrackCrossRef(playlistId, trackId, index))
                            migrated++
                        }
                    }
                }
            }
        }.onFailure { error ->
            Log.e(TAG, "迁移失败，保留旧数据等待下次启动重试", error)
            return
        }

        Log.i(TAG, "迁移完成 migrated=$migrated skipped=$skipped")
        marker.edit().putBoolean(KEY_MIGRATED, true).apply()
        legacy.edit().clear().apply()
    }

    private companion object {
        const val TAG = "LegacyMigration"
        const val LEGACY_PREFS = "library"
        const val MIGRATION_PREFS = "settings"
        const val KEY_MIGRATED = "legacy_library_migrated"
        const val KEY_FAVORITES = "favorites"
        const val KEY_PLAYLISTS = "playlists"
    }
}
