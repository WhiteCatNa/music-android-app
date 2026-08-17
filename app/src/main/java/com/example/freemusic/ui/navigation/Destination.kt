package com.example.freemusic.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.freemusic.R

/**
 * 路由用枚举而不是裸字符串，避免拼写错误只能在运行时被发现。
 */
enum class Destination(val route: String, @StringRes val labelRes: Int, val icon: ImageVector, val inBottomBar: Boolean = true) {
    HOME("home", R.string.nav_home, Icons.Default.Home),
    SEARCH("search", R.string.nav_search, Icons.Default.Search),
    LIBRARY("library", R.string.nav_library, Icons.Default.LibraryMusic),
    PLAYER("player", R.string.nav_player, Icons.Default.MusicNote),

    /** 设置是低频入口，放首页标题栏而不是占用底栏位置。 */
    SETTINGS("settings", R.string.settings_title, Icons.Default.Settings, inBottomBar = false),
    ;

    companion object {
        val bottomBarItems: List<Destination> = entries.filter { it.inBottomBar }

        fun fromRoute(route: String?): Destination? = entries.firstOrNull { it.route == route }
    }
}
