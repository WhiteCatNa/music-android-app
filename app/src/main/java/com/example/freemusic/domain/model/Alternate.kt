package com.example.freemusic.domain.model

data class Alternate(val query: String, val source: SearchSource, val originalId: String)

fun Track.alternate(): Alternate? {
    if (isLocal) return null
    val lookup = when {
        isNetease -> SearchSource.BILIBILI
        isBiliAudio -> SearchSource.NETEASE
        else -> SearchSource.ALL
    }
    val singer = artist.substringBefore("、").trim()
    val song = title.substringBefore("（").substringBefore(" (").trim()
    val words = when {
        artist.startsWith("UP 主 ·") -> Regex("《([^》]+)》").find(title)?.groupValues?.get(1) ?: title
        singer.isEmpty() || song.startsWith(singer, ignoreCase = true) -> song
        else -> "$singer $song"
    }
    return words.take(100).takeIf { it.isNotBlank() && !BiliAudioRef.looksLikeLink(it) }?.let { Alternate(it, lookup, id) }
}
