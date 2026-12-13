package com.example.freemusic.data.repository

import com.example.freemusic.data.remote.NeteaseApi
import com.example.freemusic.data.remote.readMetadata
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.BiliAudioRef
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.CloudPage
import com.example.freemusic.domain.model.NeteaseLink
import com.example.freemusic.domain.model.NeteaseRef
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.getOrNull
import com.example.freemusic.domain.model.map
import com.example.freemusic.domain.model.preferRecordings
import kotlinx.coroutines.CoroutineDispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val SEARCH_SIZE = 30
private const val PLAYLIST_SIZE = 50
private const val MAX_TRACKS = 300

@Singleton
class NeteaseCatalog @Inject constructor(private val api: NeteaseApi, @IoDispatcher private val io: CoroutineDispatcher) {
    suspend fun search(query: String): Outcome<List<Track>> = page(query, 1).map { it.tracks }

    suspend fun page(query: String, page: Int): Outcome<CloudPage> = catalogRequest(io) {
        val text = query.trim()
        val link = NeteaseLink.parse(text)
        val empty = CloudPage(emptyList())
        when {
            page !in 1..(MAX_TRACKS / SEARCH_SIZE) -> empty
            link?.playlist == true && page <= MAX_TRACKS / PLAYLIST_SIZE -> playlist(link.number, PLAYLIST_SIZE * page)
            link?.playlist == true -> empty
            link != null && page == 1 -> {
                val songs = api.details("[${link.number}]").readMetadata().eligibleSongs()
                CloudPage(songs.filter { it.id == "netease-${link.number}" }.take(1))
            }
            link != null || text.length !in 1..100 || BiliAudioRef.looksLikeLink(text) || BiliAudioRef.extractId(text) != null -> empty
            else -> keyword(text, (page - 1) * SEARCH_SIZE)
        }
    }

    private suspend fun keyword(text: String, offset: Int): CloudPage {
        val root = api.search(BiliCatalog.lookup(text), offset, SEARCH_SIZE).readMetadata().checked()
        val data = root.optJSONObject("result") ?: throw IOException("Missing result")
        val count = data.optInt("songCount", -1)
        if (count == 0) return CloudPage(emptyList())
        val songs = data.optJSONArray("songs") ?: throw IOException("Missing songs")
        // 在过滤之前计算下一页。即使一页全是受限歌曲，访客仍然可以继续找后面的公开录音。
        val next = offset + SEARCH_SIZE
        val more = next < MAX_TRACKS &&
            songs.length() > 0 &&
            if (count >= 0) count > next else data.optBoolean("hasMore", songs.length() >= SEARCH_SIZE)
        val ids = songs.objects().take(SEARCH_SIZE).filter { it.permitsStream(requireFee = false) }.map { it.optLong("id") }
            .filter { it > 0 }.distinct()
        if (ids.isEmpty()) return CloudPage(emptyList(), more)
        val details = api.details(ids.joinToString(",", "[", "]")).readMetadata().eligibleSongs().associateBy { it.id }
        return CloudPage(ids.mapNotNull { details["netease-$it"] }.preferRecordings(text), more)
    }

    suspend fun featured(): Outcome<List<Track>> = catalogRequest(io) {
        playlist(3778678L, 30).tracks.take(20)
    }

    // 公开歌单接口返回从头开始的 n 首。每次用最新快照替换旧列表，避免改序和权限变化造成重复或残留。
    private suspend fun playlist(number: Long, limit: Int): CloudPage {
        val root = api.playlist(number, limit).readMetadata().checked()
        val chart = root.optJSONObject("result") ?: root.optJSONObject("playlist")
        if (chart == null || chart.optLong("id") != number || chart.optInt("privacy", -1) != 0) {
            throw IOException("Expected a public playlist")
        }
        val songs = chart.optJSONArray("tracks") ?: throw IOException("Missing tracks")
        val total = chart.optInt("trackCount", -1)
        val more = limit < MAX_TRACKS && songs.length() >= limit && (total < 0 || total > limit)
        val title = chart.optString("name", "").trim().take(80).takeIf { it.isNotEmpty() }
        return CloudPage(root.eligibleTracks(songs, limit).distinctBy { it.id }, more, title)
    }

    suspend fun getTrack(id: String): Track? {
        val number = id.removePrefix("netease-").toLongOrNull()?.takeIf { it > 0 } ?: return null
        return catalogRequest(io) {
            api.details("[$number]").readMetadata().eligibleSongs().firstOrNull { it.id == id }
        }.getOrNull()
    }
}

private fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONObject.checked(): JSONObject {
    if (optInt("code", -1) != 200) throw IOException("Cloud music unavailable")
    return this
}

// fee=8 允许免费听标准音质，下载和更高音质另受限制。缺少可核实的整曲权限时放弃。
private fun JSONObject.permitsStream(requireFee: Boolean): Boolean {
    val fee = optInt("fee", -1)
    if ((requireFee || has("fee")) && fee !in setOf(0, 8)) return false
    if (optInt("status") < 0 || optInt("st") < 0 || !isNull("noCopyrightRcmd")) return false
    if (!isNull("freeTrialInfo") || optBoolean("noCopyright") || optInt("copyright") < 0) return false
    return optJSONObject("privilege")?.allowsPlayback() != false
}

private fun JSONObject.allowsPlayback() = optInt("st") >= 0 && optInt("pl", 1) > 0 && optInt("fee", 0) in setOf(0, 8)

internal fun JSONObject.restrictsSong(id: Long): Boolean {
    val song = optJSONArray("songs")?.objects()?.firstOrNull { it.optLong("id") == id }
    val rights = optJSONArray("privileges")?.objects()?.firstOrNull { it.optLong("id") == id }
    return song?.permitsStream(requireFee = false) == false || rights?.allowsPlayback() == false
}

internal fun JSONObject.eligibleSongs(): List<Track> {
    val songs = checked().optJSONArray("songs") ?: throw IOException("Missing song details")
    return eligibleTracks(songs)
}

private fun JSONObject.eligibleTracks(songs: JSONArray, limit: Int = songs.length()): List<Track> {
    val rights = optJSONArray("privileges")?.objects()?.associateBy { it.optLong("id") }
    return songs.objects().take(limit).mapNotNull { song ->
        val id = song.optLong("id")
        val access = rights?.get(id)
        if (access?.allowsPlayback() == false || !song.permitsStream(true)) null else song.track()
    }
}

private fun JSONObject.track(): Track? {
    val ref = NeteaseRef(optLong("id"), optLong("duration", optLong("dt")))
    val title = optString("name").trim()
    val artists = (optJSONArray("artists") ?: optJSONArray("ar"))?.objects().orEmpty()
        .map { it.optString("name").trim() }.filter { it.isNotBlank() }.distinct().joinToString("、")
    if (!ref.valid || title.isEmpty() || artists.isEmpty()) return null
    if (Regex("试听|付费片段|预告版|剪辑版").containsMatchIn(title)) return null
    val album = optJSONObject("album") ?: optJSONObject("al")
    val cover = album?.optString("picUrl")?.toHttpUrlOrNull()?.takeIf {
        it.host.endsWith(".music.126.net") && it.username.isEmpty() && it.password.isEmpty()
    }?.newBuilder()?.scheme("https")?.port(443)?.setQueryParameter("param", "180y180")?.build()
    return Track(
        id = ref.id,
        title = title,
        artist = artists,
        album = album?.optString("name").orEmpty(),
        durationMs = ref.durationMs,
        streamUrl = ref.uri,
        artworkUrl = cover?.toString().orEmpty(),
        licenseName = "网易云音乐 · 仅在线收听",
        licenseUrl = ref.page,
        downloadAllowed = false,
    )
}
