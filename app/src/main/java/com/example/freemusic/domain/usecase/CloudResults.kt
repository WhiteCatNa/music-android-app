package com.example.freemusic.domain.usecase

import com.example.freemusic.domain.model.CloudProgress
import com.example.freemusic.domain.model.NeteaseLink
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.repository.MusicRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** 在同一次检索内按需翻页。失败保留原列表，重复点击旧页的按钮不会跳到后续页。 */
internal fun MusicRepository.cloudResults(query: String, requests: Flow<CloudProgress>): Flow<SearchState> = flow {
    val playlist = NeteaseLink.parse(query)?.takeIf { it.playlist }?.number
    var current: SearchState.Results? = null

    suspend fun load(page: Int): SearchState {
        val before = current
        val progress = CloudProgress(query, page, before?.cloud?.name)
        return when (val result = cloudPage(query, page)) {
            is Outcome.Failure -> {
                if (before == null) {
                    SearchState.Error(result.error, query)
                } else {
                    before.copy(cloud = before.cloud?.copy(failed = true))
                }
            }
            is Outcome.Success -> {
                val batch = result.data
                val tracks = if (playlist != null) batch.tracks else before?.tracks.orEmpty() + batch.tracks
                if (tracks.isEmpty() && !batch.hasMore) {
                    SearchState.Empty(query)
                } else {
                    SearchState.Results(
                        tracks.distinctBy { it.id },
                        batch.hasMore,
                        playlist,
                        progress.copy(name = batch.name ?: progress.name),
                    )
                }
            }
        }
    }

    val first = load(1)
    emit(first)
    current = first as? SearchState.Results
    if (current?.hasMore == true) {
        requests.collect { request ->
            val before = current ?: return@collect
            if (!before.hasMore || before.cloud != request) return@collect
            emit(before.copy(cloud = request.copy(loading = true, failed = false)))
            val next = load(request.page + 1)
            current = next as? SearchState.Results
            emit(next)
        }
    }
}
