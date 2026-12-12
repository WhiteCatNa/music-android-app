package com.example.freemusic.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.freemusic.domain.model.Track
import com.example.freemusic.ui.components.AlbumImage

private val backdrops = listOf(0xFF763547, 0xFF284959, 0xFF513C60, 0xFF34534A, 0xFF455078, 0xFF764732)

internal fun playerBackground(track: Track?): Brush {
    val seed = (track?.id.hashCode() and Int.MAX_VALUE) % backdrops.size
    return Brush.verticalGradient(listOf(Color(backdrops[seed]), Color(0xFF1B191F)))
}

/** 唱片和封面同轴，反光与唱臂固定在上层。旋转时只更新图层，不重新布局。 */
@Composable
internal fun Turntable(track: Track, playing: Boolean, diameter: Dp, modifier: Modifier = Modifier) {
    val angle = animateFloatAsState(if (playing) 0f else -23f, tween(480), label = "arm")
    Box(modifier.width(diameter * 1.12f).height(diameter * 1.2f), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.size(diameter).vinyl(), contentAlignment = Alignment.Center) {
            RecordCover(track, playing, diameter * 0.635f)
        }
        Canvas(Modifier.matchParentSize()) {
            val d = diameter.toPx()
            val pivot = Offset(size.width * 0.5f, d * 0.052f)
            val bend = pivot + Offset(d * 0.116f, d * 0.188f)
            val end = pivot + Offset(d * 0.255f, d * 0.261f)
            val arm = Path().apply {
                moveTo(pivot.x, pivot.y)
                lineTo(bend.x, bend.y)
                lineTo(end.x, end.y)
            }
            rotate(angle.value, pivot) {
                fun armStroke(width: Float) = Stroke(
                    width = width * d,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = PathEffect.cornerPathEffect(d * 0.02f),
                )
                drawPath(arm, Color(0x99000000), style = armStroke(0.027f))
                drawPath(arm, Color(0xFFBDB9B9), style = armStroke(0.02f))
                drawPath(arm, Color(0xFFFFF9EB), style = armStroke(0.006f))
                val head = end - Offset(d * 0.053f, d * 0.028f)
                drawLine(Color(0xFF4A484B), head, end, d * 0.049f)
                drawLine(Color(0xFFE1DEE0), head, end, d * 0.037f)
            }
            drawCircle(Color(0x77000000), d * 0.049f, pivot)
            drawCircle(Color(0xFFF0EEEE), d * 0.036f, pivot)
            drawCircle(Color(0xFFA4A1A1), d * 0.023f, pivot)
            drawCircle(Color(0xFF666369), d * 0.009f, pivot)
        }
    }
}

@Composable
internal fun RecordCover(track: Track, playing: Boolean, size: Dp) {
    var rotation by remember(track.id) { mutableFloatStateOf(0f) }
    LaunchedEffect(playing, track.id) {
        if (!playing) return@LaunchedEffect
        var last = withInfiniteAnimationFrameNanos { it }
        while (true) {
            withInfiniteAnimationFrameNanos { now ->
                val seconds = (now - last).coerceAtMost(100_000_000L) / 1_000_000_000f
                rotation = (rotation + seconds * 15f) % 360f
                last = now
            }
        }
    }
    AlbumImage(track, Modifier.size(size).graphicsLayer { rotationZ = rotation }.clip(CircleShape))
}

private fun Modifier.vinyl() = drawWithCache {
    val radius = size.width * 0.5f
    val shadow = Color(0xFF101012)
    val sheen = Color(0xFF36363A)
    val gloss = Brush.sweepGradient(
        0f to shadow,
        0.06f to shadow,
        0.13f to sheen,
        0.2f to shadow,
        0.47f to shadow,
        0.62f to sheen,
        0.69f to shadow,
        1f to shadow,
    )
    val groove = Stroke(0.5.dp.toPx())
    onDrawBehind {
        drawCircle(Color.White.copy(0.09f), radius * 1.055f)
        drawCircle(Color(0xFF09090A))
        drawCircle(gloss, radius * 0.975f)
        repeat(29) { drawCircle(Color.White.copy(0.085f), radius * (0.69f + it * 0.01f), style = groove) }
        drawCircle(Color(0xFF26262A), radius * 0.67f)
        drawCircle(Color(0xFF0C0C0E), radius * 0.655f)
    }
}
