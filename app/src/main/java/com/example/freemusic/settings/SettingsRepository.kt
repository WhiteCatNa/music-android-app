package com.example.freemusic.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.freemusic.domain.model.SearchBookmark
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT,
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val downloadOnWifiOnly: Boolean = true,
)

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

// 常用搜索可能包含个人关键词，独立存放在系统备份和设备迁移的白名单之外。
private val Context.bookmarkDataStore: DataStore<Preferences> by preferencesDataStore(name = "search_bookmarks")

@Singleton
class SettingsRepository
@Inject
constructor(@ApplicationContext private val context: Context) {
    val settings: Flow<AppSettings> =
        context.settingsDataStore.data
            .catch { error ->
                // 读取损坏时退回默认值，不让设置读失败拖垮整个界面。
                if (error is IOException) emit(emptyPreferences()) else throw error
            }.map { preferences ->
                AppSettings(
                    themeMode =
                    preferences[KEY_THEME_MODE]
                        ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                        ?: ThemeMode.SYSTEM,
                    dynamicColor = preferences[KEY_DYNAMIC_COLOR] ?: false,
                    downloadOnWifiOnly = preferences[KEY_WIFI_ONLY] ?: true,
                )
            }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setDownloadOnWifiOnly(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_WIFI_ONLY] = enabled }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val KEY_WIFI_ONLY = booleanPreferencesKey("download_wifi_only")
    }
}

@Singleton
class SearchHistoryStore
@Inject
constructor(@ApplicationContext private val context: Context) {
    val bookmarks: Flow<List<SearchBookmark>> =
        context.bookmarkDataStore.data
            .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
            .map { it[KEY_BOOKMARKS].bookmarks() }

    // 在同一次 edit 内去重和写入，达到上限时保留已有内容。
    suspend fun updateBookmark(item: SearchBookmark, remove: Boolean): Boolean {
        var changed = false
        context.bookmarkDataStore.edit { preferences ->
            val others = preferences[KEY_BOOKMARKS].bookmarks().filterNot { it.key == item.key }
            val result = if (remove) others else listOf(item) + others
            if (result.size <= SearchBookmark.LIMIT) {
                preferences[KEY_BOOKMARKS] = result.serialize()
                changed = true
            }
        }
        return changed
    }

    val history: Flow<List<String>> =
        context.settingsDataStore.data
            .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
            .map { preferences ->
                preferences[KEY_HISTORY]
                    ?.split(SEPARATOR)
                    ?.filter { it.isNotBlank() }
                    .orEmpty()
            }

    suspend fun record(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || trimmed.contains(SEPARATOR)) return
        context.settingsDataStore.edit { preferences ->
            val current = preferences[KEY_HISTORY]?.split(SEPARATOR)?.filter { it.isNotBlank() }.orEmpty()
            val updated =
                (listOf(trimmed) + current.filterNot { it.equals(trimmed, ignoreCase = true) })
                    .take(MAX_ENTRIES)
            preferences[KEY_HISTORY] = updated.joinToString(SEPARATOR)
        }
    }

    suspend fun clear() {
        context.settingsDataStore.edit { it.remove(KEY_HISTORY) }
    }

    private companion object {
        val KEY_BOOKMARKS = stringPreferencesKey("search_bookmarks")
        val KEY_HISTORY = stringPreferencesKey("search_history")

        /** 用记录分隔符而不是 JSON，含此字符的查询直接不入历史，避免解析歧义。 */
        const val SEPARATOR = "\u001F"
        const val MAX_ENTRIES = 10
    }
}
