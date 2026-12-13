package com.example.freemusic.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.freemusic.data.remote.ShortLinkResolver
import com.example.freemusic.domain.model.AppError
import com.example.freemusic.domain.model.BiliAudioRef
import com.example.freemusic.domain.model.BiliLink
import com.example.freemusic.domain.model.CloudProgress
import com.example.freemusic.domain.model.MusicShare
import com.example.freemusic.domain.model.NeteaseLink
import com.example.freemusic.domain.model.SearchBookmark
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.model.ShortMusicLink
import com.example.freemusic.domain.repository.AudioInspector
import com.example.freemusic.domain.repository.LocalMusicSource
import com.example.freemusic.domain.usecase.SearchTracksUseCase
import com.example.freemusic.settings.SearchHistoryStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val source: SearchSource = SearchSource.ALL,
    val localPermissionGranted: Boolean = false,
    val history: List<String> = emptyList(),
    val bookmarks: List<SearchBookmark> = emptyList(),
)

internal fun SearchSource.onlyBili(text: String): Boolean = when (this) {
    SearchSource.BILIBILI -> true
    SearchSource.LOCAL, SearchSource.NETEASE -> false
    SearchSource.ALL, SearchSource.ONLINE -> NeteaseLink.parse(text) == null &&
        (BiliAudioRef.looksLikeLink(text) || BiliLink.parse(text) != null)
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel
@Inject
constructor(
    private val searchTracks: SearchTracksUseCase,
    private val searchHistoryStore: SearchHistoryStore,
    private val savedStateHandle: SavedStateHandle,
    val audioInspector: AudioInspector,
    private val shortLinks: ShortLinkResolver,
) : ViewModel() {
    internal val versions = searchTracks.versionFinder(audioInspector)
    private val query = MutableStateFlow(savedStateHandle[KEY_QUERY] ?: "")
    private val source =
        MutableStateFlow(
            savedStateHandle.get<String>(KEY_SOURCE)?.let { runCatching { SearchSource.valueOf(it) }.getOrNull() }
                ?: SearchSource.ALL,
        )
    private val refresh = MutableStateFlow(0)
    private var searchRevision = 0L
    private val cloudRequests = MutableSharedFlow<CloudProgress>(extraBufferCapacity = 1)
    private val biliRequests = MutableSharedFlow<String>(extraBufferCapacity = 1)
    private val localLimit = MutableStateFlow(LocalMusicSource.DEFAULT_SEARCH_LIMIT)
    private val localPermissionGranted = MutableStateFlow(false)

    private val mutableHistory = MutableStateFlow<List<String>>(emptyList())
    private val bookmarks = MutableStateFlow<List<SearchBookmark>>(emptyList())

    val uiState: StateFlow<SearchUiState> =
        combine(
            query,
            source,
            localPermissionGranted,
            mutableHistory,
            bookmarks,
        ) { currentQuery, currentSource, granted, history, saved ->
            SearchUiState(currentQuery, currentSource, granted, history, saved)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SearchUiState())

    val biliState: StateFlow<BiliSearchState> = combine(query, source) { raw, mode ->
        val allow = mode.includesBili && (!mode.aggregate || NeteaseLink.parse(raw) == null)
        if (allow && ShortMusicLink.parse(raw) == null) raw.trim() else ""
    }.distinctUntilChanged().flatMapLatest { text ->
        if (text.isBlank()) {
            flowOf(BiliSearchState())
        } else {
            searchTracks.biliPages(text, biliRequests).catch { emit(BiliSearchState(query = text, failed = true).withPublisherFallback()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), BiliSearchState())

    fun loadMoreBili() {
        val state = biliState.value
        if (!state.loading && state.query == query.value.trim()) biliRequests.tryEmit(state.query)
    }

    /**
     * 输入防抖 300ms。早期实现每敲一个字符就打一次 MediaStore 查询和一次网络请求。
     */
    val searchState: StateFlow<SearchState> =
        combine(
            query,
            source,
            localPermissionGranted,
            refresh,
        ) { currentQuery, currentSource, granted, _ -> Triple(currentQuery.trim(), currentSource, granted) }
            .flatMapLatest { (text, filter, granted) ->
                val results = when {
                    filter == SearchSource.LOCAL && !granted -> return@flatMapLatest flowOf(SearchState.Idle)
                    filter == SearchSource.LOCAL -> {
                        localLimit.value = LocalMusicSource.DEFAULT_SEARCH_LIMIT
                        searchTracks.localResults(text, localLimit)
                    }
                    filter.onlyBili(text) || ShortMusicLink.parse(text) != null ->
                        return@flatMapLatest flowOf(SearchState.Idle)
                    text.isEmpty() -> return@flatMapLatest flowOf(SearchState.Idle)
                    else -> searchTracks.results(text, filter, granted, cloudRequests)
                }
                results.onStart {
                    emit(SearchState.Loading)
                    if (text.isNotEmpty()) delay(DEBOUNCE_MS)
                }.catch { error -> emit(SearchState.Error(AppError.Unknown(error), text)) }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SearchState.Idle)

    init {
        viewModelScope.launch {
            searchHistoryStore.history.collect { history -> mutableHistory.value = history }
        }
        viewModelScope.launch {
            searchHistoryStore.bookmarks.collect { bookmarks.value = it }
        }
    }

    suspend fun updateBookmark(bookmark: SearchBookmark, remove: Boolean): Boolean = try {
        searchHistoryStore.updateBookmark(bookmark, remove)
    } catch (_: IOException) {
        false
    }

    fun openBookmark(bookmark: SearchBookmark) {
        onSourceChange(bookmark.source)
        onQueryChange(bookmark.query)
    }

    fun loadMore() {
        if (source.value == SearchSource.LOCAL) {
            localLimit.update { it + LocalMusicSource.DEFAULT_SEARCH_LIMIT }
            return
        }
        val results = searchState.value as? SearchState.Results ?: return
        val request = results.cloud ?: return
        if (results.hasMore && !request.loading && request.query == query.value.trim()) cloudRequests.tryEmit(request)
    }

    fun retry() = refresh.update { it + 1 }

    fun onQueryChange(value: String) {
        val text = if (source.value == SearchSource.LOCAL || value.startsWith("UID", true)) {
            value
        } else {
            MusicShare.canonical(value) ?: value.take(4096)
        }
        if (query.value != text) searchRevision++
        query.value = text
        savedStateHandle[KEY_QUERY] = text
    }

    suspend fun resolveShortLink(text: String): Boolean {
        val link = ShortMusicLink.parse(text) ?: return false
        if (source.value == SearchSource.LOCAL || query.value != text) return false
        val revision = searchRevision
        val destination = shortLinks.resolve(link) ?: return false
        if (searchRevision != revision) return false
        onSourceChange(if (NeteaseLink.parse(destination) != null) SearchSource.NETEASE else SearchSource.BILIBILI)
        onQueryChange(destination)
        return true
    }

    fun onSourceChange(value: SearchSource) {
        if (source.value != value) searchRevision++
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
        val entry = NeteaseLink.parse(current)?.canonical ?: BiliLink.parse(current)?.canonical ?: current
        viewModelScope.launch { searchHistoryStore.record(entry) }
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
