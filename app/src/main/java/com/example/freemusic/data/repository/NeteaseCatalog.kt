package com.example.freemusic.data.repository

import com.example.freemusic.data.remote.NeteaseApi
import com.example.freemusic.data.remote.readMetadata
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.BiliAudioRef
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.NeteaseLink
import com.example.freemusic.domain.model.NeteaseRef
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.getOrNull
import com.example.freemusic.domain.model.preferRecordings
import kotlinx.coroutines.CoroutineDispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NeteaseCatalog @Inject constructor(private val api: NeteaseApi, @IoDispatcher private val io: CoroutineDispatcher) {
    suspend fun search(query: String): Outcome<List<Track>> = catalogRequest(io) {
        val text = query.trim()
        val link = NeteaseLink.parse(text)
        if (link != null) {
            return@catalogRequest if (link.playlist) {
                playlist(link.number, 50)
            } else {
                api.details("[${link.number}]").readMetadata().eligibleSongs().filter { it.id == "netease-${link.number}" }.take(1)
            }
        }
        if (text.length !in 1..100 ||
            BiliAudioRef.looksLikeLink(text) ||
            BiliAudioRef.extractId(text) != null
        ) {
            return@catalogRequest emptyList()
        }
        val root = api.search(BiliCatalog.lookup(text)).readMetadata().checked()
        val data = root.optJSONObject("result") ?: throw IOException("Missing result")
        if (data.optInt("songCount", -1) == 0) return@catalogRequest emptyList()
        val songs = data.optJSONArray("songs") ?: throw IOException("Missing songs")
        val ids = songs.objects().filter { it.permitsStream(requireFee = false) }.map { it.optLong("id") }
            .filter { it > 0 }.distinct().take(30)
        if (ids.isEmpty()) return@catalogRequest emptyList()
        val details = api.details(ids.joinToString(",", "[", "]")).readMetadata().eligibleSongs().associateBy { it.id }
        ids.mapNotNull { details["netease-$it"] }.preferRecordings(text)
    }

    suspend fun featured(): Outcome<List<Track>> = catalogRequest(io) {
        playlist(3778678L, 30).take(20)
    }

    private suspend fun playlist(number: Long, limit: Int): List<Track> {
        val root = api.playlist(number, limit).readMetadata().checked()
        val chart = root.optJSONObject("result") ?: root.optJSONObject("playlist")
        if (chart == null || chart.optLong("id") != number || chart.optInt("privacy", -1) != 0) {
            throw IOException("Expected a public playlist")
        }
        val songs = chart.optJSONArray("tracks") ?: throw IOException("Missing tracks")
        return root.eligibleTracks(songs).distinctBy { it.id }.take(limit)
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

private fun JSONObject.eligibleTracks(songs: JSONArray): List<Track> {
    val rights = optJSONArray("privileges")?.objects()?.associateBy { it.optLong("id") }
    return songs.objects().mapNotNull { song ->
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
