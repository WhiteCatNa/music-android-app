package com.example.freemusic.domain.usecase

import com.example.freemusic.domain.model.NeteaseLink
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.repository.AudioInspector
import com.example.freemusic.domain.repository.LocalMusicSource
import com.example.freemusic.domain.repository.LocalPage
import com.example.freemusic.domain.repository.MusicRepository
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.produceIn
import javax.inject.Inject

class SearchTracksUseCase
@Inject
constructor(
    private val musicRepository: MusicRepository,
    private val localMusicSource: LocalMusicSource,
) {
    suspend operator fun invoke(query: String, source: SearchSource, localEnabled: Boolean): SearchState =
        results(query, source, localEnabled).last()

    internal fun versionFinder(inspector: AudioInspector) = FindVersions(musicRepository, localMusicSource, inspector)

    suspend fun searchBili(query: String, page: Int) = musicRepository.searchBili(query, page)

    /** 翻页时仅加载增量。媒体库发生变化时，从第一首重新读取已经展开的范围。 */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun localResults(query: String, limits: Flow<Int>): Flow<SearchState> = localMusicSource.observeMediaStoreChanges().flatMapLatest {
        var current = LocalPage(emptyList(), null)
        limits.distinctUntilChanged().map { limit ->
            val previous = current.tracks
            current = when {
                previous.isEmpty() || limit < previous.size -> localMusicSource.loadPage(query, null, limit)
                current.next == null || limit == previous.size -> current
                else -> {
                    val page = localMusicSource.loadPage(query, current.next, limit - previous.size)
                    LocalPage(previous + page.tracks, page.next)
                }
            }
            if (current.tracks.isEmpty()) SearchState.Empty(query) else SearchState.Results(current.tracks, current.next != null)
        }.distinctUntilChanged()
    }

    private suspend fun dedicated(query: String, source: SearchSource): SearchState {
        if (source == SearchSource.NETEASE) {
            return when (val result = musicRepository.searchNetease(query)) {
                is Outcome.Failure -> SearchState.Error(result.error, query)
                is Outcome.Success -> {
                    val playlist = NeteaseLink.parse(query)?.takeIf { it.playlist }?.number
                    if (result.data.isEmpty()) SearchState.Empty(query) else SearchState.Results(result.data, playlist = playlist)
                }
            }
        }
        return when (val result = musicRepository.searchBili(query, 1)) {
            is Outcome.Failure -> SearchState.Error(result.error, query)
            is Outcome.Success -> SearchState.Results(result.data.tracks, result.data.hasMore)
        }
    }

    /** 各音源并行请求。优先展示本机结果，随后只追加新歌曲。 */
    fun results(query: String, source: SearchSource, localEnabled: Boolean): Flow<SearchState> = flow {
        coroutineScope {
            val trimmed = query.trim()
            val mode = if (source.aggregate && NeteaseLink.parse(trimmed) != null) SearchSource.NETEASE else source
            if (mode == SearchSource.NETEASE || mode == SearchSource.BILIBILI) {
                emit(dedicated(trimmed, mode))
                return@coroutineScope
            }
            val remote = if (source == SearchSource.LOCAL) null else musicRepository.searchSources(trimmed).produceIn(this)
            val local = if (localEnabled && source != SearchSource.ONLINE) {
                try {
                    localMusicSource.searchTracks(trimmed)
                } catch (_: SecurityException) {
                    emptyList()
                }
            } else {
                emptyList()
            }
            var tracks = local
            var failure: Outcome.Failure? = null
            if (tracks.isNotEmpty()) emit(SearchState.Results(tracks))
            if (remote != null) {
                for (result in remote) {
                    when (result) {
                        is Outcome.Failure -> failure = result
                        is Outcome.Success -> {
                            val merged = (tracks + result.data).distinctBy { it.id }
                            if (merged.size > tracks.size) {
                                tracks = merged
                                emit(SearchState.Results(tracks))
                            }
                        }
                    }
                }
            }
            if (tracks.isEmpty()) {
                emit(failure?.let { SearchState.Error(it.error, trimmed) } ?: SearchState.Empty(trimmed))
            }
        }
    }
}
