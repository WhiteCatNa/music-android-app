package com.example.freemusic.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.freemusic.R
import com.example.freemusic.domain.model.Track
import com.example.freemusic.ui.theme.LocalNeonPalette
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun ArtworkCover(track: Track?, size: Dp, cornerRadius: Dp, modifier: Modifier = Modifier) {
    val palette = LocalNeonPalette.current
    val isLocal = track?.isLocal == true
    val fallbackIcon = if (isLocal) Icons.Default.FolderOpen else Icons.Default.MusicNote
    val fallbackTint = if (isLocal) palette.accentGold else palette.accentMint

    Box(
        modifier =
        modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(listOf(palette.accentMint, palette.accentPink, palette.accentSky)),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
            Modifier
                .size(size * 0.7f)
                .clip(CircleShape)
                .background(Color(0x660D111A)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                fallbackIcon,
                contentDescription = null,
                modifier = Modifier.size(size * 0.42f),
                tint = fallbackTint,
            )
        }

        val artworkUrl = track?.artworkUrl
        if (!artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model =
                ImageRequest
                    .Builder(LocalContext.current)
                    .data(artworkUrl)
                    // 淡入避免封面加载完成时从占位图生硬跳变。
                    .crossfade(CROSSFADE_MILLIS)
                    .build(),
                contentDescription = track?.let { stringResource(R.string.track_artwork, it.title) },
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
fun TrackGlyph(track: Track, size: Dp, isAnimating: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalNeonPalette.current
    Box(
        modifier =
        modifier
            .size(size)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(palette.accentMint, palette.accentPink)))
            .padding(3.dp)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(15.dp))
                .background(palette.surfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            EqualizerGlyph(isAnimating = isAnimating, local = track.isLocal)
        }
    }
}

@Composable
private fun EqualizerGlyph(isAnimating: Boolean, local: Boolean) {
    val palette = LocalNeonPalette.current
    val color = if (local) palette.accentGold else palette.accentMint
    val staticHeights = listOf(0.35f, 0.65f, 0.45f, 0.8f)

    // 只有正在播放时才启动无限动画，静态条目不占用重组与动画帧。
    val phase =
        if (isAnimating) {
            val transition = rememberInfiniteTransition(label = "equalizer")
            transition
                .animateFloat(
                    initialValue = 0f,
                    targetValue = (PI * 2).toFloat(),
                    animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 850, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "equalizerPhase",
                ).value
        } else {
            0f
        }

    Canvas(modifier = Modifier.size(36.dp)) {
        val barWidth = 5.dp.toPx()
        val gap = 5.dp.toPx()
        val maxHeight = size.height * 0.88f
        val minHeight = size.height * 0.28f
        val totalWidth = barWidth * 4 + gap * 3
        val startX = (size.width - totalWidth) / 2f

        repeat(4) { index ->
            val wave =
                if (isAnimating) {
                    (sin(phase + index * 1.15f) + 1f) / 2f
                } else {
                    staticHeights[index]
                }
            val height = minHeight + (maxHeight - minHeight) * wave
            drawRoundRect(
                color = color,
                topLeft = Offset(startX + index * (barWidth + gap), (size.height - height) / 2f),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            )
        }
    }
}

@Composable
fun Modifier.neonBreathingBorder(cornerRadius: Dp): Modifier {
    val palette = LocalNeonPalette.current
    val transition = rememberInfiniteTransition(label = "neonBorder")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec =
        infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "neonAlpha",
    )
    val strokeWidth by transition.animateFloat(
        initialValue = 1.5f,
        targetValue = 3.5f,
        animationSpec =
        infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "neonStroke",
    )

    return drawBehind {
        val radius = cornerRadius.toPx()
        val outerStroke = strokeWidth.dp.toPx()
        drawRoundRect(
            brush =
            Brush.linearGradient(
                listOf(
                    palette.accentMint.copy(alpha = alpha),
                    palette.accentPink.copy(alpha = alpha),
                    palette.accentMint.copy(alpha = alpha * 0.7f),
                ),
            ),
            topLeft = Offset(outerStroke / 2f, outerStroke / 2f),
            size = Size(size.width - outerStroke, size.height - outerStroke),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = outerStroke),
        )
        drawRoundRect(
            brush = Brush.linearGradient(listOf(palette.accentPink, palette.accentMint)),
            topLeft = Offset(8.dp.toPx(), 8.dp.toPx()),
            size = Size(size.width - 16.dp.toPx(), size.height - 16.dp.toPx()),
            cornerRadius = CornerRadius(radius * 0.82f, radius * 0.82f),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

private const val CROSSFADE_MILLIS = 220
