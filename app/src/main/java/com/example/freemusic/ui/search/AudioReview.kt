package com.example.freemusic.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.usecase.VersionEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal const val GROUP_SIZE = 6
private const val MAX_GROUPS = 5
internal typealias FindOnlineVersions = (Track, Set<String>) -> Flow<VersionEvent>

internal fun List<Track>.onlineCandidates() = filter { !it.isLocal && it.platform != null }.distinctBy { it.id }

internal suspend fun inspectGroup(
    tracks: List<Track>,
    inspect: suspend (Track) -> AudioStatus,
    shouldStart: (Track) -> Boolean = { true },
    update: (Track, AudioStatus) -> Unit,
) = coroutineScope {
    val limit = Semaphore(2)
    tracks.take(GROUP_SIZE).forEach { track ->
        launch {
            limit.withPermit {
                ensureActive()
                if (!shouldStart(track)) return@withPermit
                val status = try {
                    inspect(track)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    AudioStatus.FAILED
                }
                ensureActive()
                update(track, status)
            }
        }
    }
}

/** 单次检测只持有列表快照。选择其他版本只改变此处的结果，不写入收藏、歌单或正在播放的队列。 */
internal class AudioReview(candidates: List<Track>) {
    val songs = candidates.onlineCandidates()
    private val statuses = mutableStateMapOf<String, AudioStatus>()
    private val choices = mutableStateMapOf<String, Track>()
    private val originalIds = songs.mapTo(mutableSetOf()) { it.id }
    val excluded get() = originalIds + choices.values.map { it.id }

    class Scan(val start: Int, val end: Int)

    var limited by mutableStateOf(false)
        private set
    var start by mutableIntStateOf(0)
        private set
    var request by mutableStateOf(if (songs.isEmpty()) null else Scan(0, minOf(GROUP_SIZE, songs.size)))
        private set
    val page get() = songs.subList(start, minOf(start + GROUP_SIZE, songs.size))
    val checked get() = statuses.size
    val connectionFailed get() = checked > 0 && statuses.values.all { it == AudioStatus.TIMED_OUT || it == AudioStatus.FAILED }
    val remaining get() = page.count { it.id !in statuses }
    val more get() = (songs.size - start - page.size).coerceIn(0, GROUP_SIZE * MAX_GROUPS)
    val ready get() = songs.mapNotNull { source -> readyVersion(source) }

    private fun readyVersion(song: Track) = choices[song.id] ?: song.takeIf { statuses[it.id] == AudioStatus.RESPONDED }

    // 只汇总原始检查。曲名、用户输入、链接和本机文件都不会写入报告。
    fun summary(): Map<String, Map<AudioStatus, Int>> = songs.mapNotNull { song ->
        val platform = song.platform ?: return@mapNotNull null
        statuses[song.id]?.let { platform to it }
    }.groupBy({ it.first }, { it.second }).mapValues { (_, results) -> results.groupingBy { it }.eachCount() }

    fun replacement(song: Track) = choices[song.id]

    fun status(song: Track) = statuses[song.id]

    fun replace(song: Track, version: Track) {
        val current = status(song) ?: return
        if (current == AudioStatus.RESPONDED || version.id in excluded) return
        if (!version.isLocal && version.platform != null) choices[song.id] = version
    }

    fun undo(song: Track) {
        choices.remove(song.id)
    }

    fun stop() {
        request = null
    }

    fun retry() {
        page.forEach { track ->
            if (track.id !in choices) statuses.remove(track.id)
        }
        visit(start)
    }

    fun visit(index: Int, continuous: Boolean = false) {
        if (index !in songs.indices || index % GROUP_SIZE != 0) return
        limited = false
        start = index
        val end = minOf(start + GROUP_SIZE * (if (continuous) MAX_GROUPS else 1), songs.size)
        request = if (songs.subList(start, end).any { it.id !in statuses }) Scan(start, end) else null
    }

    suspend fun run(scan: Scan, inspect: suspend (Track) -> AudioStatus) {
        for (index in scan.start until scan.end step GROUP_SIZE) {
            if (request !== scan) return
            start = index
            val pending = page.filterNot { it.id in statuses }
            val blocked = mutableSetOf<String?>()
            inspectGroup(pending, inspect, { request === scan && it.platform !in blocked }) { track, status ->
                if (request === scan) {
                    statuses[track.id] = status
                    if (status == AudioStatus.LIMITED) {
                        blocked += track.platform
                        limited = true
                    }
                }
            }
            // 当前平台限流后，不再发出该平台的排队请求，也不自动进入下一组。
            if (blocked.isNotEmpty()) break
        }
        if (request === scan) stop()
    }
}
