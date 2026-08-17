package com.example.freemusic.domain.usecase

import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.LocalMusicSource
import com.example.freemusic.domain.repository.MusicRepository
import javax.inject.Inject

class SearchTracksUseCase
@Inject
constructor(
    private val musicRepository: MusicRepository,
    private val localMusicSource: LocalMusicSource,
) {
    suspend operator fun invoke(query: String, source: SearchSource, localEnabled: Boolean): SearchState {
        val trimmed = query.trim()

        val local: List<Track> =
            if (localEnabled && source != SearchSource.ONLINE) {
                runCatching { localMusicSource.searchTracks(trimmed) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }

        if (source == SearchSource.LOCAL) {
            return if (local.isEmpty()) SearchState.Empty(trimmed) else SearchState.Results(local)
        }

        return when (val online = musicRepository.searchTracks(trimmed)) {
            is Outcome.Success -> {
                val combined = online.data + local
                if (combined.isEmpty()) SearchState.Empty(trimmed) else SearchState.Results(combined)
            }
            // 在线失败但本地有结果时仍然展示本地内容，只在两边都没有时才报错。
            is Outcome.Failure ->
                if (local.isNotEmpty()) SearchState.Results(local) else SearchState.Error(online.error, trimmed)
        }
    }
}
