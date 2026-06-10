package com.example.freemusic.search

import com.example.freemusic.domain.MusicRepository
import com.example.freemusic.domain.SearchState

class SearchController(
    private val repository: MusicRepository
) {
    suspend fun search(query: String): SearchState {
        val trimmed = query.trim()
        val results = repository.searchTracks(trimmed)
        return if (results.isEmpty()) {
            SearchState.Empty(trimmed)
        } else {
            SearchState.Results(results)
        }
    }
}
