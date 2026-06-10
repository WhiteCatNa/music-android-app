package com.example.freemusic.domain

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Results(val tracks: List<Track>) : SearchState
    data class Empty(val query: String) : SearchState
}
