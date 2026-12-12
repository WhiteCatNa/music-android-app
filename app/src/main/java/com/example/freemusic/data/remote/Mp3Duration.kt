package com.example.freemusic.data.remote

import kotlin.math.abs

/** 用头部帧和文件总长度排除片段。只支持 Layer III，遇到无法确认时长的流按不可用处理。 */
internal object Mp3Duration {
    private val rates = intArrayOf(44100, 48000, 32000)
    private val high = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0)
    private val low = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0)

    const val MAX_BYTES = 100_000_000L
    private const val MAX_TAG_BYTES = 4 * 1024 * 1024

    /** 按 ID3v2 的同步安全整数定位音频帧。大封面只读标签长度，不下载图片。 */
    fun audioOffset(bytes: ByteArray): Int? {
        if (!bytes.marker(0, "ID3")) return 0
        if (bytes.size < 10 || bytes[4].toInt() == -1 || (6..9).any { bytes[it] < 0 }) return null
        val flags = bytes[5].toInt() and 255
        val reserved = when (bytes[3].toInt()) {
            2 -> 63
            3 -> 31
            4 -> 15
            else -> return null
        }
        if (flags and reserved != 0) return null
        val header = if (flags and 16 != 0) 20 else 10
        val length = (6..9).fold(0) { result, i -> (result shl 7) or bytes[i].toInt() }
        return (header + length).takeIf { it <= MAX_TAG_BYTES }
    }

    fun matches(bytes: ByteArray, size: Long, duration: Long): Boolean {
        if (size !in bytes.size.toLong()..MAX_BYTES || bytes.size < 12) return false
        val start = audioOffset(bytes) ?: return false
        val offset = (start..minOf(start + 512, bytes.size - 8)).firstOrNull { bytes.frame(it) != null } ?: return false
        val time = bytes.duration(offset, size) ?: return false
        return abs(time - duration) <= maxOf(3000L, duration / 50L)
    }

    private fun ByteArray.duration(offset: Int, size: Long): Long? {
        val frame = frame(offset) ?: return null
        val next = frame(offset + frame.length) ?: return null
        if (frame.rate != next.rate || frame.samples != next.samples) return null
        val count = frameCount(offset, frame)
        val estimate = when {
            count > 0 -> count * 1000L * frame.samples / frame.rate
            frame.kbps == next.kbps -> (size - offset) * 8 / frame.kbps
            else -> return null
        }
        // 头部中的帧数可能来自未截断的原文件，必须与实际长度相符。
        val declaredSize = declaredSize(offset, frame)
        return estimate.takeIf { declaredSize == 0 || abs(declaredSize - (size - offset)) < 2048 }
    }

    private data class Frame(val kbps: Int, val rate: Int, val samples: Int, val length: Int, val mono: Boolean)

    private fun ByteArray.frame(pos: Int): Frame? {
        val value = word(pos)
        val version = value ushr 19 and 3
        if (value ushr 21 != 2047 || value ushr 17 and 3 != 1 || version == 1) return null
        val table = if (version == 3) high else low
        val kbps = table[value ushr 12 and 15]
        val hz = rates.getOrNull(value ushr 10 and 3) ?: return null
        if (kbps == 0) return null
        val rate = hz shr (
            if (version == 3) {
                0
            } else if (version == 2) {
                1
            } else {
                2
            }
            )
        val samples = if (version == 3) 1152 else 576
        val length = samples * 125 * kbps / rate + (value ushr 9 and 1)
        return Frame(kbps, rate, samples, length, value ushr 6 and 3 == 3)
    }

    private fun Frame.xing(start: Int): Int {
        val sideInfo = when {
            samples == 1152 -> if (mono) 17 else 32
            mono -> 9
            else -> 17
        }
        return start + 4 + sideInfo
    }

    private fun ByteArray.declaredSize(start: Int, frame: Frame): Int {
        val at = frame.xing(start)
        val flags = word(at + 4)
        return when {
            (marker(at, "Xing") || marker(at, "Info")) && flags and 2 == 2 ->
                word(at + if (flags and 1 == 1) 12 else 8)
            marker(start + 36, "VBRI") -> word(start + 46)
            else -> 0
        }
    }

    private fun ByteArray.frameCount(start: Int, frame: Frame): Long {
        val at = frame.xing(start)
        return when {
            (marker(at, "Xing") || marker(at, "Info")) && word(at + 4) and 1 == 1 -> word(at + 8).toLong()
            marker(start + 36, "VBRI") -> word(start + 50).toLong()
            else -> 0L
        }
    }

    private fun ByteArray.marker(offset: Int, value: String): Boolean =
        value.indices.all { getOrNull(offset + it)?.toInt() == value[it].code }

    private fun ByteArray.word(offset: Int): Int {
        if (offset !in 0..size - 4) return 0
        return (offset..offset + 3).fold(0) { value, i -> (value shl 8) or (this[i].toInt() and 255) }
    }
}
