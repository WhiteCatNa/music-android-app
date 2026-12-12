package com.example.freemusic.ui.search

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
)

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
                    failed = false,
                )
            }
            is Outcome.Failure -> state.copy(failed = true)
        }
        emit(state)
    }
}
