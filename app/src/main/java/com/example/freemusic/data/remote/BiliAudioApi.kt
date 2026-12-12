package com.example.freemusic.data.remote

import com.example.freemusic.domain.model.BiliAudioRef
import com.example.freemusic.domain.model.BiliCatalog
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject
import java.io.FileNotFoundException
import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class BiliAudioStream(val primary: String, val backup: String?)

internal fun Throwable?.isConnectionFailure() = this is UnknownHostException || this is SocketException || this is SocketTimeoutException

/** 仅请求公开的曲目信息和播放清单，不接收登录凭据，也不保存临时播放地址。 */
@Singleton
class BiliAudioApi @Inject constructor(client: OkHttpClient) {
    private val http = client.newBuilder()
        .cache(null)
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()

    private var signingKey: String? = null
    private var keyExpires = 0L

    @Synchronized
    private fun webKey(song: BiliAudioRef): String {
        val now = System.nanoTime()
        signingKey?.takeIf { now < keyExpires }?.let { return it }
        val key = request("web-interface/nav", song).webKey()
        signingKey = key
        keyExpires = now + TimeUnit.MINUTES.toNanos(15)
        return key
    }

    // 在 Media3 的加载线程调用。播放清单可能含有视频地址，只有 dash.audio 可以交给播放器。
    @Throws(IOException::class)
    fun resolve(song: BiliAudioRef): BiliAudioStream {
        val curated = BiliCatalog.byId[song.id]
        if (!song.valid || (curated != null && curated.ref != song)) unavailable()
        val info = request("web-interface/view?bvid=${song.bvid}", song)
        val cid = info.optLong("cid")
        if (!info.isPublicSong(song) || cid <= 0L) unavailable()
        if (curated == null && !info.isMusicVideo()) unavailable()
        val fields = mapOf("bvid" to song.bvid, "cid" to cid.toString(), "fnval" to "16", "fnver" to "0")
        val key = webKey(song)
        val parameters = webParameters(fields, key, System.currentTimeMillis() / 1000)
        val query = parameters.entries.joinToString("&") { "${it.key}=${it.value}" }
        val data = request("player/wbi/playurl?$query", song)
        return audioOnly(data, maxOf(info.optInt("duration"), song.seconds))
    }

    private fun request(path: String, song: BiliAudioRef): JSONObject {
        val request = Request.Builder()
            .url("https://api.bilibili.com/x/$path")
            .header("Referer", song.page)
            .header("Accept", "application/json")
            .build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) unavailable()
            val source = response.body?.source() ?: unavailable()
            if (source.request(MAX_METADATA_BYTES + 1)) unavailable()
            val body = try {
                JSONObject(source.readUtf8())
            } catch (error: JSONException) {
                throw FileNotFoundException("Invalid audio metadata").apply { initCause(error) }
            }
            val code = body.optInt("code", -1)
            if (code != 0 && !(path == "web-interface/nav" && code == -101)) unavailable()
            body.optJSONObject("data") ?: unavailable()
        }
    }

    private fun JSONObject.isPublicSong(song: BiliAudioRef): Boolean {
        val rights = optJSONObject("rights") ?: return false
        return optString("bvid") == song.bvid &&
            optJSONObject("owner")?.optLong("mid") == song.publisherId &&
            optInt("state", -1) == 0 &&
            rights.allowsAudio() &&
            optInt("videos", 1) == 1 &&
            !enabled("is_upower_exclusive") &&
            !enabled("is_charging_arc") &&
            optInt("duration") in (song.seconds - TOLERANCE_SECONDS)..(song.seconds + TOLERANCE_SECONDS)
    }

    private fun audioOnly(data: JSONObject, duration: Int): BiliAudioStream {
        val dash = data.optJSONObject("dash") ?: unavailable()
        val minimum = duration - TOLERANCE_SECONDS
        if (data.enabled("is_preview") || data.enabled("is_drm") || !data.isNull("v_voucher")) unavailable()
        if (data.optLong("timelength") < minimum * 1000L || dash.optInt("duration") < minimum) unavailable()

        val audio = dash.optJSONArray("audio") ?: unavailable()
        return (0 until audio.length()).asSequence()
            .mapNotNull { audio.optJSONObject(it) }
            .mapNotNull { it.standardAudio() }
            .minByOrNull { it.first }?.second ?: unavailable()
    }

    private fun JSONObject.standardAudio(): Pair<Int, BiliAudioStream>? {
        val quality = optInt("id")
        val rate = AAC_RATES[quality] ?: return null
        val mime = optString("mimeType").ifBlank { optString("mime_type") }
        if (mime != "audio/mp4" || !optString("codecs").startsWith("mp4a.")) return null
        val primary = optString("baseUrl").ifBlank { optString("base_url") }.trustedAudio() ?: return null
        val others = optJSONArray("backupUrl") ?: optJSONArray("backup_url")
        val backup = (0 until (others?.length() ?: 0)).asSequence().mapNotNull { others?.optString(it)?.trustedAudio() }
            .firstOrNull { it != primary }
        return rate to BiliAudioStream(primary, backup)
    }

    private fun String.trustedAudio(): String? {
        val url = toHttpUrlOrNull() ?: return null
        val trusted = url.host.endsWith(".bilivideo.com") || url.host.endsWith(".bilivideo.cn")
        val direct = url.isHttps && url.username.isEmpty() && url.password.isEmpty()
        if (!trusted || !direct || !url.encodedPath.endsWith(".m4s")) return null
        return url.toString()
    }

    private fun JSONObject.enabled(key: String) = optBoolean(key) || optInt(key) != 0

    private fun unavailable(): Nothing = throw FileNotFoundException("No complete public audio track")

    private companion object {
        const val MAX_METADATA_BYTES = 1024L * 1024
        const val TOLERANCE_SECONDS = 3
        val AAC_RATES = mapOf(30216 to 64, 30232 to 132, 30280 to 192)
    }
}
