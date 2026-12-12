package com.example.freemusic.data.remote

import com.example.freemusic.domain.model.BiliMusicRef
import com.example.freemusic.domain.model.BiliPage
import com.example.freemusic.domain.model.Track
import org.json.JSONObject
import java.io.IOException

internal fun JSONObject.audioSong(number: Long): BiliPage {
    if (optInt("code") == 7201006) return BiliPage(emptyList(), false)
    val data = successData()
    val track = data.takeIf { it.optLong("id") == number }?.nativeTrack()
    return BiliPage(listOfNotNull(track), false)
}

internal fun JSONObject.audioMenu(number: Long, page: Int): BiliPage {
    val menu = successData()
    val size = menu.optInt("pageSize")
    val pages = menu.optInt("pageCount", -1)
    val valid = menu.optInt("curPage") == page && size in 1..30 && pages >= 0
    if (!valid || menu.optLong("sid", number) != number) throw IOException("Invalid music menu")
    val rows = menu.optJSONArray("data") ?: throw IOException("Missing music entries")
    val tracks = (0 until minOf(rows.length(), size)).mapNotNull { rows.optJSONObject(it)?.nativeTrack() }
    return BiliPage(tracks.distinctBy { it.id }, page < minOf(pages, 50), "B 站音频歌单 · am$number")
}

internal fun JSONObject.nativeRef(): BiliMusicRef? {
    val ref = BiliMusicRef(optLong("id"), optLong("uid"), optInt("duration"))
    val unrestricted = optInt("limit", -1) == 0 && optInt("attr", -1) == 0 && optString("limitdesc").isBlank()
    if (!unrestricted || restricted() || !ref.valid) return null
    if (optJSONObject("statistic")?.optLong("sid", ref.number)?.let { it != ref.number } == true) return null
    if (!optString("title").plain().songTitle()) return null
    return ref
}

private fun JSONObject.nativeTrack(): Track? {
    val ref = nativeRef() ?: return null
    val publisher = optString("uname").plain().takeIf { it.isNotBlank() } ?: return null
    return Track(
        id = ref.id,
        title = optString("title").plain(),
        artist = "UP 主 · $publisher",
        album = "哔哩哔哩 · 音频",
        durationMs = ref.seconds * 1000L,
        streamUrl = ref.searchUri,
        artworkUrl = "",
        licenseName = "哔哩哔哩 · 仅在线收听",
        licenseUrl = ref.page,
        downloadAllowed = false,
    )
}
