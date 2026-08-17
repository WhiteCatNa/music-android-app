package com.example.freemusic.ui.theme

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * 霓虹配色里有一部分语义（渐变强调色、次级文字）不在 Material 的 ColorScheme 里，
 * 用 CompositionLocal 单独下发，避免各处再散落硬编码颜色。
 */
data class NeonPalette(
    val accentMint: Color,
    val accentPink: Color,
    val accentSky: Color,
    val accentGold: Color,
    val textSecondary: Color,
    val surfaceElevated: Color,
    val surfaceMuted: Color,
    val outline: Color,
    val backgroundGlow: Color,
)

val LocalNeonPalette: ProvidableCompositionLocal<NeonPalette> = staticCompositionLocalOf { DarkNeonPalette }

internal val DarkNeonPalette = NeonPalette(
    accentMint = AppColors.AccentMint,
    accentPink = AppColors.AccentPink,
    accentSky = AppColors.AccentSky,
    accentGold = AppColors.AccentGold,
    textSecondary = AppColors.TextSecondary,
    surfaceElevated = AppColors.SurfaceElevated,
    surfaceMuted = AppColors.SurfaceMuted,
    outline = AppColors.Outline,
    backgroundGlow = AppColors.BackgroundGlow,
)

internal val LightNeonPalette = NeonPalette(
    accentMint = AppColors.AccentMintDark,
    accentPink = AppColors.AccentPinkDark,
    accentSky = Color(0xFF2E7FA8),
    accentGold = Color(0xFFB07A12),
    textSecondary = AppColors.LightTextSecondary,
    surfaceElevated = AppColors.LightSurfaceElevated,
    surfaceMuted = Color(0xFFE2E6F0),
    outline = AppColors.LightOutline,
    backgroundGlow = Color(0xFFEAEEF8),
)
