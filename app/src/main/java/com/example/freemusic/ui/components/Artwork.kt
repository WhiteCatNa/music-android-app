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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.freemusic.domain.model.Track
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun ArtworkCover(track: Track?, size: Dp, cornerRadius: Dp, modifier: Modifier = Modifier) {
    AlbumImage(track, modifier.size(size).clip(RoundedCornerShape(cornerRadius)))
}

@Composable
internal fun AlbumImage(track: Track?, modifier: Modifier) {
    val seed = track?.id.hashCode() and Int.MAX_VALUE
    Box(modifier.albumLandscape(seed)) {
        val artworkUrl = track?.artworkUrl
        if (!artworkUrl.isNullOrBlank()) {
            val context = LocalContext.current
            AsyncImage(
                model = remember(context, artworkUrl) {
                    ImageRequest.Builder(context).data(artworkUrl).crossfade(CROSSFADE_MILLIS).build()
                },
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

private data class Landscape(val sky: Color, val horizon: Color, val sun: Color, val hills: Color)

private val landscapes = listOf(
    Landscape(Color(0xFF932C56), Color(0xFFFFA476), Color(0xFFFFF1C1), Color(0xFF341C40)),
    Landscape(Color(0xFF142958), Color(0xFF77D8DA), Color(0xFFF7F6E7), Color(0xFF10244C)),
    Landscape(Color(0xFF603880), Color(0xFFFFADB8), Color(0xFFFFEDD1), Color(0xFF43255D)),
    Landscape(Color(0xFF2A696A), Color(0xFFD1E9B4), Color(0xFFFFF0C0), Color(0xFF173D45)),
    Landscape(Color(0xFF34417F), Color(0xFFFFCE89), Color(0xFFFFF9CD), Color(0xFF242144)),
    Landscape(Color(0xFF7C3643), Color(0xFFE8C39D), Color(0xFFFFE9CD), Color(0xFF432534)),
)

// 横幅保留左侧的文字空间。没有封面时用曲目 ID 决定景色，列表和唱片沿用同一配色。
internal fun Modifier.albumLandscape(seed: Int) = drawWithCache {
    val scene = landscapes[seed % landscapes.size]
    val w = size.width
    val h = size.height
    val wide = w > h * 1.25f
    val horizon = h * 0.71f
    val sunX = if (wide) w * 0.765f else w * (0.3f + seed % 7 * 0.064f)
    val sun = Offset(sunX, h * (0.39f + seed % 4 * 0.03f))
    val sky = Brush.verticalGradient(listOf(scene.sky, scene.horizon), endY = horizon)
    val glow = Brush.radialGradient(listOf(scene.sun.copy(alpha = 0.47f), Color.Transparent), sun, h * 0.56f)
    val water = Brush.verticalGradient(listOf(scene.horizon, scene.hills), startY = horizon)
    val random = Random(seed)
    val stars = List(if (wide) 70 else 17) { Offset(random.nextFloat() * w, random.nextFloat() * h * 0.42f) }
    val ridges = List(4) { layer ->
        Path().apply {
            moveTo(0f, horizon)
            val steps = if (wide) 86 else 29
            for (i in 0..steps) {
                val x = w * i / steps
                val distance = kotlin.math.abs(x - sunX) / h
                val wave = sin(x / h * 9.4f + layer * 2f + seed % 13)
                val detail = sin(i * 0.86f + layer)
                val depth = 0.53f + layer * 0.066f - distance.coerceAtMost(0.8f) * 0.26f
                val y = depth + wave * 0.049f + detail * 0.017f + random.nextFloat() * 0.02f
                lineTo(x, (h * y).coerceAtMost(horizon))
            }
            lineTo(w, horizon)
            close()
        }
    }
    val ripples = List(if (wide) 80 else 17) {
        val t = random.nextFloat()
        val offset = h * (random.nextFloat() - 0.5f) * (0.23f + t * 0.25f)
        val start = Offset(sunX + offset, horizon + h * t * 0.29f)
        start to Offset(start.x + h * (0.01f + random.nextFloat() * 0.084f), start.y)
    }
    val boat = Path().apply {
        val x = sunX - h * 0.13f
        val y = h * 0.83f
        moveTo(x - h * 0.057f, y)
        lineTo(x + h * 0.056f, y)
        lineTo(x + h * 0.036f, y + h * 0.014f)
        lineTo(x - h * 0.044f, y + h * 0.014f)
        close()
        moveTo(x, y - h * 0.008f)
        lineTo(x, y - h * 0.134f)
        lineTo(x - h * 0.047f, y - h * 0.008f)
        close()
        moveTo(x + h * 0.005f, y - h * 0.008f)
        lineTo(x + h * 0.005f, y - h * 0.112f)
        lineTo(x + h * 0.046f, y - h * 0.008f)
        close()
    }
    onDrawBehind {
        drawRect(sky)
        drawRect(glow)
        stars.forEachIndexed { i, star ->
            drawCircle(Color.White.copy(alpha = 0.64f), h * (if (i % 4 == 0) 0.004f else 0.002f), star)
        }
        drawCircle(scene.sun, h * 0.176f, sun)
        ridges.forEachIndexed { i, path -> drawPath(path, scene.hills.copy(alpha = 0.32f + i * 0.22f)) }
        drawRect(water, Offset(0f, horizon), Size(w, h - horizon))
        ripples.forEach { (a, b) -> drawLine(scene.sun.copy(alpha = 0.48f), a, b, h * 0.004f) }
        if (wide || seed % 2 == 0) drawPath(boat, scene.hills)
    }
}

@Composable
fun TrackGlyph(track: Track, size: Dp, isAnimating: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(RoundedCornerShape(9.dp)).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        AlbumImage(track, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.54f)))
        EqualizerGlyph(isAnimating)
    }
}

@Composable
private fun EqualizerGlyph(isAnimating: Boolean) {
    val color = Color.White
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
                )
        } else {
            null
        }

    Canvas(modifier = Modifier.size(23.dp)) {
        val barWidth = 3.dp.toPx()
        val gap = 3.dp.toPx()
        val maxHeight = size.height * 0.88f
        val minHeight = size.height * 0.28f
        val totalWidth = barWidth * 4 + gap * 3
        val startX = (size.width - totalWidth) / 2f

        repeat(4) { index ->
            val wave =
                if (phase != null) {
                    (sin(phase.value + index * 1.15f) + 1f) / 2f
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

private const val CROSSFADE_MILLIS = 220
