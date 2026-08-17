package com.example.freemusic.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
@ReadOnlyComposable
fun screenWidthDp(): Int = LocalConfiguration.current.screenWidthDp

@Composable
@ReadOnlyComposable
fun screenHorizontalPadding(): Dp = when (val width = screenWidthDp()) {
    in 0 until 360 -> 14.dp
    in 360 until 600 -> 20.dp
    in 600 until 840 -> 28.dp
    else -> if (width > 0) 32.dp else 20.dp
}

@Composable
@ReadOnlyComposable
fun screenContentMaxWidth(): Dp = when (val width = screenWidthDp()) {
    in 0 until 600 -> width.dp
    in 600 until 900 -> 760.dp
    else -> 880.dp
}

@Composable
@ReadOnlyComposable
fun responsiveCoverSize(): Dp {
    val configuration = LocalConfiguration.current
    val widthTarget =
        when (configuration.screenWidthDp) {
            in 0 until 360 -> 220.dp
            in 360 until 420 -> 260.dp
            in 420 until 600 -> 300.dp
            else -> 360.dp
        }
    val heightLimit = (configuration.screenHeightDp * COVER_HEIGHT_RATIO).dp.coerceAtLeast(180.dp)
    return minOf(widthTarget, heightLimit)
}

@Composable
@ReadOnlyComposable
fun isCompactWidth(threshold: Int = 420): Boolean = screenWidthDp() < threshold

private const val COVER_HEIGHT_RATIO = 0.44f
