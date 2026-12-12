package com.example.freemusic.data.repository

import com.example.freemusic.data.remote.OpenverseApi
import com.example.freemusic.data.remote.dto.OpenverseAudio
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.getOrNull
import kotlinx.coroutines.CoroutineDispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** 只使用 Openverse 索引里署名清楚、指向 Jamendo 的正式音乐文件。 */
@Singleton
class JamendoCatalog
@Inject
constructor(private val api: OpenverseApi, @IoDispatcher private val io: CoroutineDispatcher) {
    suspend fun search(query: String): Outcome<List<Track>> = catalogRequest(io) {
        api.search(query).results.orEmpty().mapNotNull { it.toTrack() }.distinctBy { it.id }
    }

    suspend fun getTrack(trackId: String): Track? {
        val id = trackId.removePrefix(PREFIX)
        if (!identifier.matches(id)) return null
        return catalogRequest(io) { api.byId(id).toTrack()?.takeIf { it.id == trackId } }.getOrNull()
    }

    companion object {
        const val PREFIX = "jamendo-"
    }
}

private val identifier = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
private val licenses = setOf("by", "by-sa", "by-nd", "by-nc", "by-nc-sa", "by-nc-nd", "cc0")
private const val MIN_DURATION_MS = 60_000L

internal fun String?.jamendoUrl(): String? = this?.toHttpUrlOrNull()?.takeIf {
    it.isHttps &&
        (it.host == "jamendo.com" || it.host.endsWith(".jamendo.com")) &&
        it.username.isEmpty() &&
        it.password.isEmpty() &&
        it.port == 443
}?.toString()

private fun OpenverseAudio.isMusic(): Boolean {
    if (source != "jamendo" || category != "music" || mature == true) return false
    if (license !in licenses || filetype !in setOf("mp3", "mp32")) return false
    return identifier.matches(id.orEmpty())
}

private fun OpenverseAudio.toTrack(): Track? {
    if (!isMusic() || title.isNullOrBlank() || creator.isNullOrBlank()) return null
    val length = duration?.takeIf { it >= MIN_DURATION_MS } ?: return null
    val stream = url.jamendoUrl() ?: return null
    val origin = page.jamendoUrl() ?: return null
    val licenseLabel = if (license == "cc0") "CC0" else "CC ${license?.uppercase()}"
    return Track(
        id = JamendoCatalog.PREFIX + id,
        title = title.trim(),
        artist = creator.trim(),
        album = album?.title.orEmpty(),
        durationMs = length,
        streamUrl = stream,
        artworkUrl = album?.url.jamendoUrl().orEmpty(),
        licenseUrl = origin,
        licenseName = "Jamendo · $licenseLabel ${version.orEmpty()}".trimEnd(),
        downloadAllowed = false,
    )
}
