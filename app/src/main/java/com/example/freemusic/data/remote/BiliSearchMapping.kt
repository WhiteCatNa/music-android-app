package com.example.freemusic.data.remote

import android.text.Html
import com.example.freemusic.domain.model.BiliAudioRef
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.BiliLink
import com.example.freemusic.domain.model.BiliPage
import com.example.freemusic.domain.model.Track
import org.json.JSONObject
import java.io.IOException

private val whitespace = Regex("""\s+""")
private val ignored = Regex(
    "翻唱|伴奏|串烧|歌单|合集|混剪|预告|片段|试听|剪辑|解说|教程|reaction|cover\\b|remix|trailer|teaser|翻跳|教学|纯享片段|演唱会全程",
    RegexOption.IGNORE_CASE,
)
private val ignoredTag = Regex("乐评|盘点|翻唱|伴奏|串烧|歌曲合集|音乐选集|解说|教学|reaction|remix", RegexOption.IGNORE_CASE)
private val songHint = Regex(
    """MV|单曲(?!循环)|主题曲|新歌|原唱|演唱|官方|official|现场版|\blive\b|《.+》\s*$""",
    RegexOption.IGNORE_CASE,
)

internal fun String.plain() = Html.fromHtml(take(512), Html.FROM_HTML_MODE_COMPACT)
    .toString().replace(whitespace, " ").trim()

private fun String.seconds(): Int {
    val pieces = split(':')
    if (pieces.size !in 1..3) return 0
    var total = 0
    for ((index, part) in pieces.withIndex()) {
        val number = part.toIntOrNull() ?: return 0
        val upper = if (index == 0) BiliAudioRef.MAX_SECONDS else 59
        if (number !in 0..upper) return 0
        total = total * 60 + number
    }
    return total
}

private fun JSONObject.flag(name: String) = optBoolean(name) || optInt(name) > 0

internal fun JSONObject.isMusicVideo(): Boolean {
    val title = optString("title").plain()
    if (title.isBlank() || ignored.containsMatchIn(title) || ignoredTag.containsMatchIn(optString("tag").take(1024))) return false
    return inMusicSection(title)
}

internal fun JSONObject.inMusicSection(title: String): Boolean {
    val section = optInt("tid", optInt("typeid"))
    val genre = optString("tname").ifBlank { optString("typename") }
    val music = section in setOf(28, 29, 193) || genre in setOf("原创音乐", "音乐现场", "MV", "音乐MV")
    val general = section in setOf(3, 130) || genre in setOf("音乐", "音乐综合", "音乐分享")
    return music || (general && songHint.containsMatchIn(title))
}

internal fun JSONObject.searchPage(page: Int): BiliPage {
    val data = successData()
    val count = data.optInt("numResults", -1)
    val results = data.optJSONArray("result")
    if (results == null && count != 0) throw IOException("Incomplete search results")
    val tracks = (0 until (results?.length() ?: 0)).mapNotNull { results?.optJSONObject(it)?.asTrack() }
    val pages = data.optInt("numPages").coerceIn(0, 50)
    return BiliPage(tracks.distinctBy { it.id }, page < pages)
}

internal fun JSONObject.viewPage(link: BiliLink.Video): BiliPage {
    val empty = BiliPage(emptyList(), false)
    if (optInt("code") == -404) return empty
    val video = successData()
    if (!video.permitsAudio(link.bvid)) return empty
    if (video.optInt("videos", 1) > 1) return video.albumPage(link.part)
    if ((link.part ?: 1) != 1) return empty
    return BiliPage(listOfNotNull(video.asTrack()), false)
}

internal fun JSONObject.successData(): JSONObject {
    val data = optJSONObject("data")
    if (optInt("code", -1) != 0 || data == null || !data.isNull("v_voucher")) throw IOException("Search unavailable")
    return data
}

internal fun JSONObject.restricted() = listOf(
    "pay",
    "ugc_pay",
    "arc_pay",
    "ugc_pay_preview",
    "no_background",
    "interactive_video",
    "is_preview",
    "is_drm",
    "is_try",
    "is_pay",
    "badgepay",
    "is_charge_video",
    "is_charging_arc",
    "is_upower_exclusive",
    "is_stein_gate",
    "is_steins_gate",
    "is_self_view",
    "is_private",
).any { flag(it) } ||
    optJSONObject("rights")?.allowsAudio() == false

internal fun JSONObject.permitsAudio(bvid: String) = optString("bvid") == bvid &&
    optInt("state", -1) == 0 &&
    optJSONObject("rights") != null &&
    !restricted()

internal fun String.songTitle() = isNotBlank() && !ignored.containsMatchIn(this)

internal fun String.hasSongHint() = songHint.containsMatchIn(this)

internal fun JSONObject.asTrack(): Track? {
    if (restricted()) return null
    val owner = optJSONObject("owner")
    val mid = owner?.optLong("mid") ?: optLong("mid")
    val duration = optString("duration").ifBlank { optString("length") }
    val ref = BiliAudioRef(optString("bvid"), mid, duration.seconds())
    val publisher = (owner?.optString("name") ?: optString("author")).plain()
    if (!ref.valid || publisher.isBlank() || optInt("videos", 1) != 1) return null
    val known = BiliCatalog.byId[ref.id]
    if (known != null) return known.track.takeIf { mid == known.publisherId }
    if (!isMusicVideo()) return null
    return ref.onlineTrack(optString("title").plain(), publisher, "哔哩哔哩 · 在线搜索")
}

internal fun BiliAudioRef.onlineTrack(title: String, publisher: String, album: String) = Track(
    id = id,
    title = title,
    artist = "UP 主 · $publisher",
    album = album,
    durationMs = seconds * 1000L,
    streamUrl = searchUri,
    artworkUrl = "",
    licenseName = "哔哩哔哩 · 仅在线收听",
    licenseUrl = page,
    downloadAllowed = false,
)

internal fun JSONObject.allowsAudio(): Boolean = optInt("pay", -1) == 0 && restrictedFlags.none { flag(it) }

private val restrictedFlags = listOf("ugc_pay", "arc_pay", "ugc_pay_preview", "no_background", "is_upower_exclusive", "is_stein_gate")
