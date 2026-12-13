package com.example.freemusic.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** 统一的 24 dp 音乐控件，避免在未压缩的安装包中携带整套扩展图标。 */
internal object MusicIcons {
    val Disc by lazy { line("Disc", "M12 2.5A9.5 9.5 0 1 1 11.99 2.5 M12 9A3 3 0 1 1 11.99 9 M5.8 12Q6 8 10 6.2") }
    val Collection by lazy { line("Collection", "M4 4V20 M10 4V20 M15.5 4L20 19.5") }
    val Wave by lazy { line("Wave", "M3 10V14 M7.5 6V18 M12 3V21 M16.5 7V17 M21 10V14") }
    val Compass by lazy {
        line("Compass", "M12 2.5A9.5 9.5 0 1 1 11.99 2.5 M16.4 7.6L13.65 13.65L7.6 16.4L10.35 10.35Z")
    }
    val Heart by lazy {
        line("Heart", "M12 20.5C9 18 2 13 2 8.3C2 2.8 9 1.5 12 6.3C15 1.5 22 2.8 22 8.3C22 13 15 18 12 20.5Z")
    }
    val Pause by lazy { filled("Pause", "M5.5 4H10V20H5.5Z M14 4H18.5V20H14Z") }
    val SkipPrevious by lazy { filled("SkipPrevious", "M5 5H7.5V19H5Z M19 5L8 12L19 19Z") }
    val SkipNext by lazy { filled("SkipNext", "M16.5 5H19V19H16.5Z M5 5L16 12L5 19Z") }
    val MusicNote by lazy {
        filled("MusicNote", "M11 3H20V8H13.5V16.5C13.5 22.5 4 22.5 4 17C4 13.6 8 12 11 13.4Z")
    }
    val LibraryMusic by lazy {
        filled(
            "LibraryMusic",
            "M2 6H4V20H18V22H4Q2 22 2 20Z M8 2H20Q22 2 22 4V16Q22 18 20 18H8Q6 18 6 16V4Q6 2 8 2Z " +
                "M14 5V10.4C11 9.3 9 11 9 13C9 16.5 16 16.5 16 12.5V8H19V5Z",
        )
    }
    private const val BOOKMARK = "M5 5Q5 3 7 3H17Q19 3 19 5V21L12 16L5 21Z"
    val Bookmark by lazy { line("Bookmark", BOOKMARK) }
    val Bookmarked by lazy { filled("Bookmarked", BOOKMARK) }
    val PlaylistAdd by lazy { line("PlaylistAdd", "M3 6H16 M3 11H12 M3 16H10 M17.5 11.5V20.5 M13 16H22", mirrored = true) }
    val QueueMusic by lazy {
        line(
            "QueueMusic",
            "M3 5H15 M3 10H12 M3 15H8 M17 17V8L21 9 M17 17C17 13 10.5 13 10.5 17S17 21 17 17Z",
            mirrored = true,
        )
    }
    val Headphones by lazy {
        line("Headphones", "M3 14V12C3 0 21 0 21 12V14 M3 13H8V20H6Q3 20 3 17Z M21 13H16V20H18Q21 20 21 17Z")
    }
    val Download by lazy { line("Download", "M12 3V15 M6.5 10L12 15.5L17.5 10 M4 16V20H20V16") }
    val History by lazy {
        line("History", "M4 10C6 -1 22 1 21 13C20 22 8 24 4.5 16 M2 6.5L3.5 11L8 9.5 M12 7.5V12L15.5 14")
    }
    val MyLocation by lazy {
        line("MyLocation", "M12 2V5 M22 12H19 M12 19V22 M2 12H5 M12 5A7 7 0 1 1 11.99 5 M12 10A2 2 0 1 1 11.99 10")
    }
    val Timer by lazy {
        line("Timer", "M12 5A8 8 0 1 1 11.99 5 M12 9V13L15 15 M10 2H14 M18 7L20 5")
    }
    val Shuffle by lazy {
        line("Shuffle", "M3 6C11 6 12 18 20.5 18 M18 15L21 18L18 21 M3 18Q7 18 10 14.5 M14 9.5Q17 6 21 6 M18 3L21 6L18 9")
    }
    private const val LOOP = "M4 11V9Q4 6 7 6H20 M17 3L20 6L17 9 M20 13V15Q20 18 17 18H4 M7 15L4 18L7 21"
    val Repeat by lazy { line("Repeat", LOOP) }
    val RepeatOne by lazy { line("RepeatOne", "$LOOP M10.5 11L12.5 9.5V14.5") }

    private val ink = SolidColor(Color.Black)

    private fun filled(name: String, data: String) = vector(name, data, filled = true, mirrored = false)

    private fun line(name: String, data: String, mirrored: Boolean = false) = vector(name, data, filled = false, mirrored = mirrored)

    private fun vector(name: String, data: String, filled: Boolean, mirrored: Boolean) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirrored)
            .addPath(
                pathData = PathParser().parsePathString(data).toNodes(),
                fill = if (filled) ink else null,
                stroke = if (filled) null else ink,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ).build()
}
