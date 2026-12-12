package com.example.freemusic.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable

/** 所有自定义组件都从当前 Material 主题取色，动态取色与深浅模式共享同一套映射。 */
@JvmInline
value class AppPalette(private val scheme: ColorScheme) {
    val accent get() = scheme.primary
    val surfaceElevated get() = scheme.surfaceContainerHigh
    val surfaceMuted get() = scheme.surfaceContainer
    val textSecondary get() = scheme.onSurfaceVariant
    val outline get() = scheme.outlineVariant
    val backgroundGlow get() = scheme.surfaceContainerLow
}

object LocalAppPalette {
    val current: AppPalette
        @Composable @ReadOnlyComposable
        get() = AppPalette(MaterialTheme.colorScheme)
}
