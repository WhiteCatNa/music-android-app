package com.example.freemusic.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.freemusic.settings.ThemeMode

private val DarkColors: ColorScheme =
    darkColorScheme(
        primary = AppColors.AccentMint,
        onPrimary = Color.Black,
        secondary = AppColors.AccentPink,
        onSecondary = Color.Black,
        tertiary = AppColors.AccentSky,
        background = AppColors.Background,
        onBackground = Color.White,
        surface = AppColors.Surface,
        onSurface = Color.White,
        surfaceVariant = AppColors.SurfaceElevated,
        onSurfaceVariant = AppColors.TextSecondary,
        outline = AppColors.Outline,
        error = Color(0xFFFF8A8A),
        onError = Color.Black,
    )

private val LightColors: ColorScheme =
    lightColorScheme(
        primary = AppColors.AccentMintDark,
        onPrimary = Color.White,
        secondary = AppColors.AccentPinkDark,
        onSecondary = Color.White,
        tertiary = Color(0xFF2E7FA8),
        background = AppColors.LightBackground,
        onBackground = Color(0xFF11131C),
        surface = AppColors.LightSurface,
        onSurface = Color(0xFF11131C),
        surfaceVariant = AppColors.LightSurfaceElevated,
        onSurfaceVariant = AppColors.LightTextSecondary,
        outline = AppColors.LightOutline,
    )

@Composable
fun FreeMusicTheme(themeMode: ThemeMode = ThemeMode.DARK, dynamicColor: Boolean = false, content: @Composable () -> Unit) {
    val darkTheme =
        when (themeMode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
        }

    val context = LocalContext.current
    val colorScheme =
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

            darkTheme -> DarkColors
            else -> LightColors
        }

    CompositionLocalProvider(
        LocalNeonPalette provides if (darkTheme) DarkNeonPalette else LightNeonPalette,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FreeMusicTypography,
            content = content,
        )
    }
}
