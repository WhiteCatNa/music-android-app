package com.example.freemusic.domain.model

enum class SearchSource {
    ALL,
    ONLINE,
    NETEASE,
    BILIBILI,
    LOCAL,
    ;

    val includesBili: Boolean get() = this != LOCAL && this != NETEASE
    val aggregate: Boolean get() = this == ALL || this == ONLINE
}

data class CloudPage(val tracks: List<Track>, val hasMore: Boolean = false, val name: String? = null)

data class CloudProgress(
    val query: String,
    val page: Int,
    val name: String? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
)

sealed interface SearchState {
    data object Idle : SearchState

    data object Loading : SearchState

    data class Results(
        val tracks: List<Track>,
        val hasMore: Boolean = false,
        val playlist: Long? = null,
        val cloud: CloudProgress? = null,
    ) : SearchState

    data class Empty(val query: String) : SearchState

    data class Error(val error: AppError, val query: String) : SearchState
}
