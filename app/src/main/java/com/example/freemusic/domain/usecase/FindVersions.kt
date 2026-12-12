package com.example.freemusic.domain.usecase

import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.alternate
import com.example.freemusic.domain.model.getOrNull
import com.example.freemusic.domain.model.preferRecordings
import com.example.freemusic.domain.repository.AudioInspector
import com.example.freemusic.domain.repository.LocalMusicSource
import com.example.freemusic.domain.repository.MusicRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/** 只有用户主动查找其他版本时才检测。网络请求的关键词来自当前在线曲目，绝不上传本地文件名。 */
internal sealed interface VersionEvent {
    data class Candidate(val track: Track, val status: AudioStatus? = null) : VersionEvent
    data object SearchFailed : VersionEvent
}

private const val PER_SOURCE = 2

internal class FindVersions(
    private val music: MusicRepository,
    private val local: LocalMusicSource,
    private val inspector: AudioInspector,
) {
    fun find(original: Track, queued: Set<String>, localAllowed: Boolean): Flow<VersionEvent> = channelFlow {
        val query = original.alternate()?.query ?: return@channelFlow
        val blocked = queued + original.id
        val slots = Semaphore(2)

        suspend fun lookup(limit: Int, source: suspend () -> List<Track>?) {
            val matches = try {
                withTimeoutOrNull(8_500L) { source() }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                null
            }
            if (matches == null) send(VersionEvent.SearchFailed)
            matches.orEmpty().filterNot { it.id in blocked }.distinctBy { it.id }
                .matchingVersions(original, query).take(limit).forEach { track ->
                    send(VersionEvent.Candidate(track))
                    if (!track.isLocal) {
                        launch {
                            val result = slots.withPermit { inspector.inspect(track) }
                            send(VersionEvent.Candidate(track, result))
                        }
                    }
                }
        }

        if (localAllowed) launch { lookup(PER_SOURCE) { local.searchTracks(original.recordingTitle()).filter { it.isLocal } } }
        launch { lookup(PER_SOURCE) { music.searchNetease(query).getOrNull()?.filter { it.isNetease } } }
        launch {
            val curated = BiliCatalog.matches(query).map { it.track }.filterNot { it.id in blocked }.matchingVersions(original, query)
                .take(PER_SOURCE)
            lookup(PER_SOURCE) { curated }
            if (curated.size < PER_SOURCE) {
                val known = curated.mapTo(mutableSetOf()) { it.id }
                lookup(PER_SOURCE - curated.size) {
                    music.searchBili(query, 1).getOrNull()?.tracks?.filter { it.isBiliAudio && it.id !in known }
                }
            }
        }
    }
}

private val bracketed = Regex("《([^》]+)》")
private val unrelated = Regex("伴奏|翻唱|纯音乐版|串烧|片段|试听|cover\\b|karaoke|remix", RegexOption.IGNORE_CASE)

private fun Track.recordingTitle(): String = bracketed.find(title)?.groupValues?.get(1)
    ?: title.substringBefore('（').substringBefore(" (").trim()

private fun String.key() = lowercase().filter(Char::isLetterOrDigit)

private fun List<Track>.matchingVersions(original: Track, query: String): List<Track> {
    val song = original.recordingTitle().key()
    if (song.isBlank()) return emptyList()
    val variants = BiliCatalog.byId[original.id]?.let { setOf(song, it.traditionalTitle.key()) } ?: setOf(song)
    return filter { track ->
        val candidate = track.recordingTitle().key()
        variants.any { name -> name == candidate || (track.isBiliAudio && name.length >= 2 && candidate.contains(name)) } &&
            !unrelated.containsMatchIn(track.title)
    }.preferRecordings(query)
}
