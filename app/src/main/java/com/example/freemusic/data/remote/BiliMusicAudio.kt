package com.example.freemusic.data.remote

import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliMusicRef
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/** B 站音频区只走公开的 Web 接口。该接口 type=-1 是试听，type=1 是普通 192 kbps 音频。 */
internal class BiliMusicAudio(private val http: OkHttpClient, private val probe: AudioProbe? = null) {
    fun resolve(song: BiliMusicRef): BiliAudioStream {
        if (!song.valid) unavailable()
        val info = metadata("song/info", song)
        if (info.nativeRef() != song) unavailable(AudioStatus.RESTRICTED)
        val response = metadata("url", song)
        if (response.optLong("sid") != song.number) unavailable()
        val size = response.optLong("size")
        val valid = response.optInt("type", -1) == 1 && size in 1024..32_000_000L
        if (!valid || response.restricted()) unavailable(AudioStatus.INCOMPLETE)
        val urls = response.optJSONArray("cdns") ?: unavailable()
        val nodes = (0 until urls.length()).mapNotNull { urls.optString(it).trustedUrl() }.distinct()
        val primary = nodes.firstOrNull() ?: unavailable()
        val backup = nodes.drop(1).firstOrNull { it.encodedPath == primary.encodedPath }?.toString()
        val stream = BiliAudioStream(primary.toString(), backup, size)
        return verify(song, stream)
    }

    private fun verify(song: BiliMusicRef, stream: BiliAudioStream): BiliAudioStream = try {
        verifyFile(song, stream.primary, checkNotNull(stream.size))
        stream
    } catch (failure: ServerFailure) {
        verifyBackup(song, stream, failure)
    } catch (failure: IOException) {
        if (!failure.isConnectionFailure()) throw failure
        verifyBackup(song, stream, failure)
    }

    private fun verifyBackup(song: BiliMusicRef, stream: BiliAudioStream, failure: IOException): BiliAudioStream {
        val backup = stream.backup ?: throw failure
        verifyFile(song, backup, checkNotNull(stream.size))
        return stream.copy(primary = backup, backup = null)
    }

    private fun verifyFile(song: BiliMusicRef, url: String, size: Long) {
        val header = sample(song, url, 0, size)
        if (!header.fileHeader) unavailable()
        val position = header.afterMedia()
        val movie = if (position != null && position < size) sample(song, url, position, size) else header
        if (!movie.matchesDuration(song.seconds)) unavailable(AudioStatus.INCOMPLETE)
    }

    private fun sample(song: BiliMusicRef, url: String, start: Int, size: Long): Mp4Header {
        val end = minOf(size - 1, start + 4095L)
        val count = (end - start + 1).toInt()
        val request = Request.Builder().url(url).header("Referer", song.page)
            .header("Range", "bytes=$start-$end").header("Accept-Encoding", "identity").build()
        return http.newCall(request).executeFor(probe).use { response ->
            if (response.code in 500..599) throw ServerFailure()
            checkAudioResponse(response.code)
            val data = response.body ?: unavailable()
            val mime = data.contentType()?.let { "${it.type}/${it.subtype}" }
            if (mime !in AUDIO_TYPES || !response.header("Content-Encoding", "identity").equals("identity", true)) unavailable()
            val accurate = when (response.code) {
                200 -> start == 0 && data.contentLength() == size
                206 -> response.header("Content-Range") == "bytes $start-$end/$size"
                else -> false
            }
            if (!accurate) unavailable()
            val sample = data.byteStream().readBytesUpTo(count)
            if (sample.size != count) unavailable(AudioStatus.INCOMPLETE)
            Mp4Header(sample)
        }
    }

    private fun metadata(path: String, song: BiliMusicRef): JSONObject {
        val request = Request.Builder().url("https://www.bilibili.com/audio/music-service-c/web/$path?sid=${song.number}")
            .header("Referer", song.page).header("Accept", "application/json").build()
        return http.newCall(request).executeFor(probe).use { response ->
            checkAudioResponse(response.code)
            if (!response.isSuccessful) unavailable()
            val result = try {
                response.body?.readMetadata() ?: unavailable()
            } catch (_: JSONException) {
                unavailable()
            }
            when (result.optInt("code", -1)) {
                0 -> result.optJSONObject("data")?.takeIf { it.isNull("v_voucher") } ?: unavailable()
                -412, -352 -> unavailable(AudioStatus.LIMITED)
                -101, -403, 72010027, 72010002, 4511006 -> unavailable(AudioStatus.RESTRICTED)
                else -> unavailable()
            }
        }
    }

    private fun String.trustedUrl() = toHttpUrlOrNull()?.takeIf {
        val trusted = it.host.endsWith(".bilivideo.com") || it.host.endsWith(".bilivideo.cn")
        val clean = it.username.isEmpty() && it.password.isEmpty() && it.fragment == null
        val audio = it.isHttps && it.port == 443 && it.encodedPath.endsWith(".m4a")
        trusted && clean && audio
    }

    private fun unavailable(status: AudioStatus = AudioStatus.UNAVAILABLE): Nothing = throw AudioAccess(status)

    private class ServerFailure : IOException()

    private companion object {
        val AUDIO_TYPES = setOf("audio/mp4", "audio/x-m4a", "audio/m4a", "application/octet-stream")
    }
}
