package com.example.freemusic.data.remote

import com.example.freemusic.domain.model.BiliAudioRef
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.BiliLink
import com.example.freemusic.domain.model.BiliPage
import com.example.freemusic.domain.model.BiliPart
import com.example.freemusic.domain.model.Track
import org.json.JSONObject
import java.io.IOException
import kotlin.math.abs

private val albumHint = Regex("专辑|專輯|全碟|作品集|音乐合集|歌曲合集|MV合集|音乐选集|album|discography", RegexOption.IGNORE_CASE)
private val untitled = Regex("""(?i)(?:(?:part|track|p|第)\s*)?[0-9一二三四五六七八九十百]+[集首期段话]?|序幕|谢幕|花絮|幕后|开场|片尾""")

/** 只展示由目标账号上传的音乐投稿。账号是发布者，不据此推断演唱者。 */
internal fun JSONObject.publicationPage(mid: Long, page: Int): BiliPage {
    val data = successData()
    val paging = data.optJSONObject("page")
    val size = paging?.optInt("ps") ?: 0
    val total = paging?.optInt("count", -1) ?: -1
    if (paging?.optInt("pn") != page || size !in 1..30 || total < 0) throw IOException("Invalid publications page")
    val items = data.optJSONObject("list")?.optJSONArray("vlist") ?: throw IOException("Missing publications")
    val rows = (0 until minOf(items.length(), size)).mapNotNull { items.optJSONObject(it) }.filter { it.optLong("mid") == mid }
    val author = rows.firstOrNull()?.optString("author").orEmpty().plain().take(60)
    val name = author.ifBlank { "UID$mid" }
    val tracks = rows.mapNotNull { it.asTrack() }.distinctBy { it.id }
    return BiliPage(tracks, page < 50 && page * size < total, "$name · 音乐投稿")
}

/** 公开收藏夹只读取音乐分区。保留平台原有顺序，绝不请求收藏项中的自定义链接。 */
internal fun JSONObject.favoritesPage(id: Long, page: Int): BiliPage {
    val data = successData()
    val info = data.optJSONObject("info")?.takeIf {
        // 文件夹的 attr 是位标记，最低位表示私密。自建的公开收藏夹也可能为 22 或 54。
        val flags = it.optString("attr").toIntOrNull() ?: return@takeIf false
        val isPublic = flags >= 0 && (flags and 1) == 0
        isPublic && !it.restricted() && it.optString("id").toLongOrNull() == id && it.optString("state") == "0"
    } ?: throw IOException("No public folder")
    val title = info.optString("title").plain().take(80)
    val media = data.optJSONArray("medias")
    if (media == null && data.optBoolean("has_more")) throw IOException("Missing media list")
    val tracks = (0 until minOf(media?.length() ?: 0, 20)).mapNotNull { media?.optJSONObject(it)?.favorite() }
    return BiliPage(tracks.distinctBy { it.id }, page < 50 && data.optBoolean("has_more"), title.ifBlank { "ml$id" })
}

private fun JSONObject.favorite(): Track? {
    // 收藏项的 attr 单独描述稿件状态。仅接受状态正常、单分 P 的视频投稿。
    val single = optString("type") == "2" && optString("page") == "1" && optString("attr") == "0"
    if (!single || restricted()) return null
    val owner = optJSONObject("upper")
    val publisher = owner?.optString("name").orEmpty().plain()
    val bvid = optString("bvid").ifBlank { optString("bv_id") }
    val ref = BiliAudioRef(bvid, owner?.optLong("mid") ?: 0, optInt("duration"))
    val title = optString("title").plain()
    if (!ref.valid || publisher.isBlank() || !title.songTitle()) return null
    val known = BiliCatalog.byId[ref.id]
    if (known != null) return known.track.takeIf { ref.publisherId == known.publisherId && abs(ref.seconds - known.seconds) <= 3 }
    val music = if (has("tid") || has("typeid")) isMusicVideo() else title.hasSongHint()
    return if (music) ref.onlineTrack(title, publisher, "哔哩哔哩 · 公开收藏夹") else null
}

internal data class AlbumSong(val ref: BiliAudioRef, val name: String)

internal fun JSONObject.albumPage(part: Int?): BiliPage {
    val title = optString("title").plain().take(100)
    val publisher = optJSONObject("owner")?.optString("name").orEmpty().plain()
    val tracks = albumSongs().filter { part == null || it.ref.part?.number == part }
        .map { it.ref.onlineTrack(it.name, publisher, title) }
    return BiliPage(tracks, false, title)
}

/** 只识别音乐专辑中有曲名的独立分 P。拒绝顺序、音轨编号或分 P 数量自相矛盾的清单。 */
internal fun JSONObject.albumSongs(): List<AlbumSong> {
    val title = optString("title").plain()
    val bvid = optString("bvid")
    val owner = optJSONObject("owner")
    val mid = owner?.optLong("mid") ?: 0L
    val count = optInt("videos")
    val album = title.replace("合集", "").replace("音乐选集", "")
    val allowed = inMusicSection(title) && albumHint.containsMatchIn(title) && album.songTitle()
    if (!allowed || owner?.optString("name").isNullOrBlank() || count !in 2..BiliLink.MAX_PARTS) return emptyList()
    val parts = optJSONArray("pages") ?: return emptyList()
    if (parts.length() != count) return emptyList()
    val seen = mutableSetOf<Long>()
    val songs = mutableListOf<AlbumSong>()
    for (index in 0 until count) {
        val page = parts.optJSONObject(index)
        val cid = page?.optLong("cid") ?: 0
        if (page?.optInt("page") != index + 1 || cid <= 0 || !seen.add(cid)) return emptyList()
        val ref = BiliAudioRef(bvid, mid, page.optInt("duration"), BiliPart(index + 1, cid))
        val name = page.optString("part").plain()
        val named = name.songTitle() && name != title && !untitled.matches(name)
        if (ref.valid && named && !page.restricted()) songs += AlbumSong(ref, name)
    }
    return songs
}
