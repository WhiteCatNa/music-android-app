package com.example.freemusic.data.remote

import com.example.freemusic.domain.model.BiliAudioRef
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.BiliLink
import com.example.freemusic.domain.model.BiliPage
import com.example.freemusic.domain.model.BiliPlaylist
import com.example.freemusic.domain.model.Track
import org.json.JSONObject
import java.io.IOException
import kotlin.math.abs

private val groupHint = Regex("""音乐|音樂|歌曲|单曲|單曲|专辑|專輯|演唱会|演唱會|\b(?:MV|live|album|song)s?\b""", RegexOption.IGNORE_CASE)
private val musicTitle = Regex("""MV|原唱|演唱|新歌|现场版|主题曲|《.+》\s*$|\blive\b|official (?:music video|audio)""", RegexOption.IGNORE_CASE)

/** 合集概览中的少量预览和封面不是完整曲单。只保留账号、编号、名称和投稿总数。 */
internal fun JSONObject.listsPage(mid: Long, page: Int): BiliPage {
    val data = successData().optJSONObject("items_lists") ?: throw IOException("No public lists")
    val paging = data.listPage(page)
    val lists = listOf(false, true).flatMap { series ->
        val rows = data.optJSONArray(if (series) "series_list" else "seasons_list")
        (0 until minOf(paging.size, rows?.length() ?: 0)).mapNotNull { index ->
            rows?.optJSONObject(index)?.playlist(mid, series)?.takeIf { it.count > 0 }
        }
    }.distinctBy { it.link }
    return BiliPage(emptyList(), paging.more, lists = lists)
}

private fun JSONObject.playlist(mid: Long, series: Boolean): BiliPlaylist? {
    val info = optJSONObject("meta") ?: return null
    val id = info.optString(if (series) "series_id" else "season_id").toLongOrNull() ?: return null
    if (info.optString("mid").toLongOrNull() != mid || id !in 1..999_999_999_999_999_999L) return null
    val normal = if (series) info.optString("state") == "2" else !info.has("state") || info.optString("state") == "0"
    if (!normal || info.restricted() || restricted()) return null
    val name = info.optString("name", "").plain().take(80)
    val total = info.optInt("total", -1)
    return BiliPlaylist(BiliLink.Collection(mid, id, series), name, total).takeIf { name.isNotBlank() && total >= 0 }
}

/** 系列的分页响应不含账号或系列编号，必须先向独立的详情接口确认归属。 */
internal suspend fun BiliSearchApi.collectionPage(link: BiliLink.Collection, page: Int): BiliPage {
    val info = if (link.series) seriesInfo(link.id) else season(link.mid, link.id, page)
    val data = info.readMetadata().successData()
    val list = data.playlist(link.mid, link.series)?.takeIf { it.link == link } ?: throw IOException("No matching public list")
    val body = if (link.series) series(link.mid, link.id, page).readMetadata().successData() else data
    val paging = body.listPage(page, link.series)
    val rows = body.optJSONArray("archives")
    if (rows == null && list.count > 0) throw IOException("Missing archives")
    val songs = (0 until minOf(paging.size, rows?.length() ?: 0)).mapNotNull { index ->
        rows?.optJSONObject(index)?.listSong(list)
    }.distinctBy { it.id }
    return BiliPage(songs, paging.more, list.name)
}

private data class Pagination(val size: Int, val more: Boolean)

private fun JSONObject.listPage(page: Int, series: Boolean = false): Pagination {
    val info = optJSONObject("page") ?: throw IOException("Missing page")
    val actual = info.optInt(if (series) "num" else "page_num")
    val size = info.optInt(if (series) "size" else "page_size")
    val total = info.optInt("total", -1)
    if (actual != page || size !in 1..30 || total < 0) throw IOException("Invalid page")
    return Pagination(size, page < 50 && page * size < total)
}

// 摘要通常没有分区和 UP 主信息。这里只筛选候选曲目，检测或播放会逐首核对详情中的分区、发布者、时长和权限。
private fun JSONObject.listSong(list: BiliPlaylist): Track? {
    val mid = list.link.mid
    val ref = BiliAudioRef(optString("bvid"), mid, optInt("duration"))
    val title = optString("title", "").plain()
    if (!ref.valid || !title.songTitle() || !normalArchive(mid)) return null
    val known = BiliCatalog.byId[ref.id]
    if (known != null) return known.track.takeIf { known.publisherId == mid && abs(known.seconds - ref.seconds) <= 3 }
    val eligible = if (has("tid") || has("typeid")) {
        isMusicVideo()
    } else {
        groupHint.containsMatchIn(list.name) || musicTitle.containsMatchIn(title)
    }
    val publisher = BiliCatalog.songs.firstOrNull { it.publisherId == mid }?.publisher ?: "UID$mid"
    return if (eligible) ref.onlineTrack(title, publisher, list.name) else null
}

private fun JSONObject.normalArchive(mid: Long): Boolean {
    if (optString("state") != "0" || optInt("videos", 1) != 1 || restricted()) return false
    if (has("mid") && optLong("mid") != mid) return false
    return !has("owner") || optJSONObject("owner")?.optLong("mid") == mid
}
