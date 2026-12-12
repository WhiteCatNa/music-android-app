package com.example.freemusic.data.remote

import java.nio.ByteBuffer

/** 从已读取的初始化段核实可见的轨道和编码。只识别普通的单轨 AAC，不扫描媒体正文。 */
internal class Mp4Header(private val prefix: ByteArray) {
    private val data = ByteBuffer.wrap(prefix)
    private data class Box(val type: String, val body: Int, val end: Int)

    private val top = boxes(0, prefix.size)
    private val movie = top.singleOrNull { it.type == "moov" }
    private val media = movie?.only("trak")?.only("mdia")
    val fileHeader get() = top.firstOrNull()?.type == "ftyp"

    /** 常规 M4A 可能把 moov 放在 mdat 之后。只按明确的块长跳转一次。 */
    fun afterMedia(): Int? {
        if (!fileHeader || movie != null) return null
        val block = top.singleOrNull { it.type == "mdat" } ?: return null
        val start = block.body - 8
        return (start + data.getInt(start)).takeIf { it >= prefix.size }
    }

    fun matchesDuration(seconds: Int): Boolean {
        val clip = movie?.only("mvhd")?.durationMs() ?: return false
        val audio = media?.only("mdhd")?.durationMs() ?: return false
        val expected = (seconds - 3) * 1000L..(seconds + 3) * 1000L
        return clip in expected && audio in expected && singleAac()
    }

    private fun Box.durationMs(): Long? {
        if (body >= end) return null
        val version = data.get(body).toInt()
        val scaleAt = body + if (version == 1) 20 else 12
        val timeAt = scaleAt + 4
        val limit = timeAt + if (version == 1) 8 else 4
        if (version !in 0..1 || limit > end) return null
        val scale = data.getInt(scaleAt)
        val duration = if (version == 1) data.getLong(timeAt) else data.getInt(timeAt).toLong() and 0xffffffffL
        if (duration !in 1..Long.MAX_VALUE / 1000 || scale <= 0) return null
        return duration * 1000 / scale
    }

    fun isAudio() = fileHeader && singleAac()

    private fun singleAac(): Boolean {
        val media = media ?: return false
        if (!media.hasAudioHandler()) return false
        val format = media.only("minf")?.only("stbl")?.only("stsd") ?: return false
        val single = format.body + 8 <= format.end && data.getInt(format.body + 4) == 1
        return single && boxes(format.body + 8, format.end).singleOrNull()?.type == "mp4a"
    }

    private fun Box.hasAudioHandler(): Boolean {
        val handler = only("hdlr") ?: return false
        return handler.body + 12 <= handler.end && name(handler.body + 8) == "soun"
    }

    private fun Box.only(type: String) = boxes(body, end).singleOrNull { it.type == type }

    private fun name(offset: Int) = String(prefix, offset, 4, Charsets.US_ASCII)

    private fun boxes(from: Int, to: Int): List<Box> = buildList {
        var start = from
        while (start + 8 <= to) {
            val length = data.getInt(start)
            if (length !in 8..64_000_000) break
            add(Box(name(start + 4), start + 8, minOf(to, start + length)))
            start += length
        }
    }
}
