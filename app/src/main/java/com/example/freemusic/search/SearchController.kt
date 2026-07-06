package com.example.freemusic.search

import com.example.freemusic.data.LocalMusicRepository
import com.example.freemusic.domain.MusicRepository
import com.example.freemusic.domain.SearchState
import com.example.freemusic.domain.Track

enum class SearchSource {
    ALL,
    ONLINE,
    LOCAL
}

class SearchController(
    private val repository: MusicRepository,
    private val localSearch: suspend (String) -> List<Track> = { emptyList() }
) {
    constructor(
        repository: MusicRepository,
        localMusicRepository: LocalMusicRepository
    ) : this(repository, { query -> localMusicRepository.searchTracks(query) })

    suspend fun search(query: String, source: SearchSource, localEnabled: Boolean): SearchState {
        val trimmed = query.trim()
        val results = when (source) {
            SearchSource.ALL -> {
                val online = repository.searchTracks(trimmed)
                val local = if (localEnabled) localSearch(trimmed) else emptyList()
                online + local
            }

            SearchSource.ONLINE -> repository.searchTracks(trimmed)
            SearchSource.LOCAL -> if (localEnabled) {
                localSearch(trimmed)
            } else {
                emptyList()
            }
        }
        return if (results.isEmpty()) {
            SearchState.Empty(trimmed)
        } else {
            SearchState.Results(results)
        }
    }

    suspend fun search(query: String): SearchState =
        search(query = query, source = SearchSource.ONLINE, localEnabled = false)
}
