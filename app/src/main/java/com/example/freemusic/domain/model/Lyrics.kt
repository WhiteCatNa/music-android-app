package com.example.freemusic.domain.model

data class LyricLine(val timeMs: Long?, val text: String)

data class Lyrics(val source: String, val lines: List<LyricLine>) {
    val synced: Boolean get() = lines.firstOrNull()?.timeMs != null

    fun activeLine(positionMs: Long): Int {
        if (!synced) return -1
        val found = lines.binarySearchBy(positionMs) { it.timeMs }
        return if (found >= 0) found else -found - 2
    }
}

private val tag = Regex("""\[(\d{1,3}):([0-5]?\d)(?:[.:](\d{1,3}))?]""")
private val offset = Regex("""\[offset:\s*([+-]?\d+)]""", RegexOption.IGNORE_CASE)
private val metadata = Regex("""^\[[a-zA-Z]+:.*]$""")
private val wordTiming = Regex("""<\d{1,3}:\d{1,2}(?:\.\d{1,3})?>""")

fun parseLyrics(raw: String, source: String): Lyrics? {
    if (raw.isBlank() || raw.length > 256 * 1024 || raw.contains('\u0000')) return null
    val adjustment = offset.find(raw)?.groupValues?.get(1)?.toLongOrNull()?.coerceIn(-60_000, 60_000) ?: 0L
    val timed = ArrayList<LyricLine>()
    val plain = ArrayList<LyricLine>()
    for (line in raw.removePrefix("\uFEFF").lineSequence().take(2500)) {
        val row = line.trim().take(512)
        val text = row.replace(tag, "").replace(wordTiming, "").trim()
        if (text.isBlank() || metadata.matches(text)) continue
        plain += LyricLine(null, text)
        tag.findAll(row).take(16).forEach { match ->
            val (min, sec, fraction) = match.destructured
            val ms = (min.toLong() * 60 + sec.toLong()) * 1000 + fraction.padEnd(3, '0').toLong()
            timed += LyricLine((ms + adjustment).coerceAtLeast(0), text)
        }
    }
    val lines = if (timed.isEmpty()) {
        plain
    } else {
        timed.groupBy { it.timeMs }.map { (time, entries) ->
            LyricLine(time, entries.map { it.text }.distinct().joinToString("\n"))
        }.sortedBy { it.timeMs }
    }
    return lines.takeIf { it.isNotEmpty() }?.let { Lyrics(source, it) }
}
