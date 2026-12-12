package com.example.freemusic.data.remote

import com.example.freemusic.domain.model.BiliLink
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
    if (menu.optLong("sid", number) != number) throw IOException("Invalid music menu")
    return menu.musicPage(page, "B 站音频歌单 · am$number") { it.nativeTrack() }
}

/** 原生音频投稿不支持服务端关键词。只筛选本页标题，不额外请求其他页或发送关键词。 */
internal fun JSONObject.audioPublications(link: BiliLink.Publisher, page: Int): BiliPage {
    val terms = link.keyword.split(Regex("""\s+""")).filter { it.isNotEmpty() }
    val result = successData().musicPage(page, "UID${link.mid} · 音频投稿") { row ->
        if (row.optString("uid").toLongOrNull() != link.mid) return@musicPage null
        val track = row.nativeTrack(publication = true) ?: return@musicPage null
        track.takeIf { terms.all { word -> track.title.contains(word, ignoreCase = true) } }
    }
    val name = result.tracks.firstOrNull()?.artist?.removePrefix("UP 主 · ") ?: return result
    return result.copy(collection = "$name · 音频投稿")
}

private fun JSONObject.musicPage(page: Int, name: String, track: (JSONObject) -> Track?): BiliPage {
    val size = optInt("pageSize")
    val pages = optInt("pageCount", -1)
    if (optInt("curPage") != page || size !in 1..30 || pages < 0) throw IOException("Invalid music page")
    val rows = optJSONArray("data")
    if (rows == null && pages == 0 && optInt("totalSize", -1) == 0) return BiliPage(emptyList(), false, name)
    if (rows == null) throw IOException("Missing music entries")
    val tracks = (0 until minOf(rows.length(), size)).mapNotNull { rows.optJSONObject(it)?.let(track) }
    return BiliPage(tracks.distinctBy { it.id }, page < minOf(pages, 50), name)
}

internal fun JSONObject.nativeRef(): BiliMusicRef? {
    if (optString("limit") != "0" || optString("attr") != "0" || optString("limitdesc").isNotBlank()) return null
    return musicIdentity()
}

private fun JSONObject.musicIdentity(): BiliMusicRef? {
    val ref = BiliMusicRef(
        optString("id").toLongOrNull() ?: 0L,
        optString("uid").toLongOrNull() ?: 0L,
        optString("duration").toIntOrNull() ?: 0,
    )
    if (restricted() || !ref.valid) return null
    val stats = optJSONObject("statistic")
    if (stats?.has("sid") == true && stats.optString("sid").toLongOrNull() != ref.number) return null
    if (isNull("title") || !optString("title").plain().songTitle()) return null
    return ref
}

private fun JSONObject.nativeTrack(publication: Boolean = false): Track? {
    if (isNull("uname")) return null
    // 空间的音频列表会明确返回三个 null。只展示候选，检测和播放仍须从单曲详情核对权限。
    val deferred = publication && listOf("attr", "limit", "limitdesc").all { has(it) && isNull(it) }
    val ref = (if (deferred) musicIdentity() else nativeRef()) ?: return null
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
