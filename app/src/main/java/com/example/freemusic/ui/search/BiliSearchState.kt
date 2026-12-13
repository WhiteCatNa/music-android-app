package com.example.freemusic.ui.search

import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.BiliLink
import com.example.freemusic.domain.model.BiliPlaylist
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.usecase.SearchTracksUseCase
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart

data class BiliSearchState(
    val query: String = "",
    val tracks: List<Track> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
    val hasMore: Boolean = false,
    val collection: String? = null,
    val fromCatalog: Boolean = false,
    val lists: List<BiliPlaylist> = emptyList(),
)

/** 只在投稿请求失败且没有已加载结果时展示本机目录。重试和翻页仍使用原始在线状态。 */
internal fun BiliSearchState.withPublisherFallback(): BiliSearchState {
    if (!failed || tracks.isNotEmpty()) return this
    val link = BiliLink.parse(query) as? BiliLink.Publisher ?: return this
    if (link.audio) return this
    val candidates = if (link.keyword.isBlank()) BiliCatalog.songs else BiliCatalog.matches(link.keyword)
    val picks = candidates.filter { it.publisherId == link.mid }
    if (picks.isEmpty()) return this
    return copy(tracks = picks.map { it.track }, collection = "本机精选 · ${picks.first().publisher}", fromCatalog = true)
}

/** 分页只响应用户操作。更换搜索词会取消整个流，失败保留已有结果并重试原页。 */
internal fun SearchTracksUseCase.biliPages(text: String, requests: Flow<String>): Flow<BiliSearchState> = flow {
    var state = BiliSearchState(query = text, hasMore = true)
    var page = 1
    requests.filter { it == text }.onStart { emit(text) }.collect {
        if (!state.hasMore) return@collect
        emit(state.copy(loading = true, failed = false))
        if (page == 1 && !state.failed) delay(400L)
        state = when (val result = searchBili(text, page)) {
            is Outcome.Success -> {
                page++
                state.copy(
                    tracks = (state.tracks + result.data.tracks).distinctBy { it.id },
                    hasMore = result.data.hasMore,
                    lists = (state.lists + result.data.lists).distinctBy { it.link },
                    collection = state.collection?.takeIf { state.tracks.isNotEmpty() } ?: result.data.collection,
                    failed = false,
                )
            }
            is Outcome.Failure -> state.copy(failed = true)
        }
        emit(state.withPublisherFallback())
    }
}
