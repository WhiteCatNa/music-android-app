package com.example.freemusic.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.usecase.SearchTracksUseCase
import com.example.freemusic.settings.SearchHistoryStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val source: SearchSource = SearchSource.ALL,
    val localPermissionGranted: Boolean = false,
    val history: List<String> = emptyList(),
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel
@Inject
constructor(
    private val searchTracks: SearchTracksUseCase,
    private val searchHistoryStore: SearchHistoryStore,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val query = MutableStateFlow(savedStateHandle[KEY_QUERY] ?: "")
    private val source =
        MutableStateFlow(
            savedStateHandle.get<String>(KEY_SOURCE)?.let { runCatching { SearchSource.valueOf(it) }.getOrNull() }
                ?: SearchSource.ALL,
        )
    private val localPermissionGranted = MutableStateFlow(false)

    private val mutableHistory = MutableStateFlow<List<String>>(emptyList())

    val uiState: StateFlow<SearchUiState> =
        combine(
            query,
            source,
            localPermissionGranted,
            mutableHistory,
        ) { currentQuery, currentSource, granted, history ->
            SearchUiState(currentQuery, currentSource, granted, history)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SearchUiState())

    /**
     * 输入防抖 300ms。早期实现每敲一个字符就打一次 MediaStore 查询和一次网络请求。
     */
    val searchState: StateFlow<SearchState> =
        combine(
            query.debounce { if (it.isBlank()) 0L else DEBOUNCE_MS }.distinctUntilChanged(),
            source,
            localPermissionGranted,
        ) { currentQuery, currentSource, granted -> Triple(currentQuery, currentSource, granted) }
            .flatMapLatest { (currentQuery, currentSource, granted) ->
                flow {
                    emit(SearchState.Loading)
                    emit(searchTracks(currentQuery, currentSource, granted))
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SearchState.Idle)

    private val mutableQueueSnapshot = MutableStateFlow<List<Track>>(emptyList())
    val queueSnapshot: StateFlow<List<Track>> = mutableQueueSnapshot.asStateFlow()

    init {
        viewModelScope.launch {
            searchHistoryStore.history.collect { history -> mutableHistory.value = history }
        }
        viewModelScope.launch {
            searchState.collect { state ->
                if (state is SearchState.Results) mutableQueueSnapshot.value = state.tracks
            }
        }
    }

    fun onQueryChange(value: String) {
        query.value = value
        savedStateHandle[KEY_QUERY] = value
    }

    fun onSourceChange(value: SearchSource) {
        source.value = value
        savedStateHandle[KEY_SOURCE] = value.name
    }

    fun onLocalPermissionChanged(granted: Boolean) {
        localPermissionGranted.value = granted
    }

    /** 只在用户实际播放了某个搜索结果时记历史，避免把中间输入过程全部记下来。 */
    fun onResultPlayed() {
        val current = query.value.trim()
        if (current.isEmpty()) return
        viewModelScope.launch { searchHistoryStore.record(current) }
    }

    fun clearHistory() {
        viewModelScope.launch { searchHistoryStore.clear() }
    }

    fun clearQuery() = onQueryChange("")

    private companion object {
        const val DEBOUNCE_MS = 300L
        const val STOP_TIMEOUT_MS = 5_000L
        const val KEY_QUERY = "search_query"
        const val KEY_SOURCE = "search_source"
    }
}
