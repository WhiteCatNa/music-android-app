package com.example.freemusic.domain.model

enum class SearchSource {
    ALL,
    ONLINE,
    LOCAL,
}

sealed interface SearchState {
    data object Idle : SearchState

    data object Loading : SearchState

    data class Results(val tracks: List<Track>) : SearchState

    data class Empty(val query: String) : SearchState

    data class Error(val error: AppError, val query: String) : SearchState
}
