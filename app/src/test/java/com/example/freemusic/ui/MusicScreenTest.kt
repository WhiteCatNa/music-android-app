package com.example.freemusic.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.core.view.drawToBitmap
import com.example.freemusic.data.repository.MusicSite
import com.example.freemusic.data.repository.SourceCheck
import com.example.freemusic.domain.model.AppError
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.PlaybackError
import com.example.freemusic.domain.model.PlayerState
import com.example.freemusic.domain.model.Playlist
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.parseLyrics
import com.example.freemusic.domain.usecase.VersionEvent
import com.example.freemusic.localTrack
import com.example.freemusic.onlineTrack
import com.example.freemusic.settings.AppSettings
import com.example.freemusic.settings.ThemeMode
import com.example.freemusic.ui.components.BiliCollection
import com.example.freemusic.ui.home.HomeScreen
import com.example.freemusic.ui.home.HomeUiState
import com.example.freemusic.ui.library.LibraryScreen
import com.example.freemusic.ui.library.LibraryTab
import com.example.freemusic.ui.library.LibraryUiState
import com.example.freemusic.ui.library.PlaylistDialog
import com.example.freemusic.ui.navigation.Destination
import com.example.freemusic.ui.player.LyricsState
import com.example.freemusic.ui.player.MiniPlayer
import com.example.freemusic.ui.player.PlayerScreen
import com.example.freemusic.ui.player.QueueContent
import com.example.freemusic.ui.player.VersionList
import com.example.freemusic.ui.search.AudioCheckScreen
import com.example.freemusic.ui.search.BiliSearchState
import com.example.freemusic.ui.search.SearchScreen
import com.example.freemusic.ui.search.SearchUiState
import com.example.freemusic.ui.search.withPublisherFallback
import com.example.freemusic.ui.settings.SettingsScreen
import com.example.freemusic.ui.theme.FreeMusicTheme
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

abstract class MusicScreenFixture {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun hideTestActivityBar() {
        compose.runOnUiThread { compose.activity.actionBar?.hide() }
    }

    protected val tracks = listOf("夜航星", "流星雨", "日落以后", "夏日来信", "City Lights", "漫长的告别").mapIndexed { index, title ->
        val artist = listOf("星野乐团", "City Pulse", "林川", "白舟", "Ocean Blue", "小岛")
        onlineTrack(index.toString(), title, artist[index], "月光电台").copy(artworkUrl = "")
    }

    @Composable
    protected fun WithNavigation(tab: Destination, player: PlayerState? = null, content: @Composable () -> Unit) {
        Scaffold(
            bottomBar = {
                Column {
                    if (player != null) MiniPlayer(player, {}, {}, {}, {}, {}, {})
                    if (tab != Destination.PLAYER) AppNavigationBar(tab) {}
                }
            },
        ) { insets -> Surface(Modifier.fillMaxSize().padding(insets), content = content) }
    }

    protected fun capture(name: String) {
        val image = compose.runOnIdle { compose.activity.window.decorView.drawToBitmap() }
        val dir = File("build/reports/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "zh-rCN-w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MusicScreenTest : MusicScreenFixture() {
    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h568dp-xhdpi")
    fun homeCanOpenLocalMusicBeforeAndAfterACatalogTimeout() {
        val state = mutableStateOf(HomeUiState())
        var opens = 0
        var retries = 0
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.HOME) {
                    HomeScreen(
                        state = state.value, player = PlayerState(), favorites = emptySet(), offline = emptyList(),
                        onPlay = { _, _ -> }, onToggle = {}, onFavorite = {}, onAddToPlaylist = {}, onOpenSearch = {},
                        onOpenSettings = {}, onRetry = { retries++ }, onOpenLocal = { opens++ },
                    )
                }
            }
        }
        compose.onNodeWithText("开启本地曲库").assertIsDisplayed().performClick()
        compose.onNodeWithText("重试").assertDoesNotExist()
        compose.runOnIdle { state.value = HomeUiState(isLoadingFeatured = false, error = AppError.Timeout) }
        compose.onNodeWithText("在线曲库响应超时").assertIsDisplayed()
        capture("offline")
        compose.onNodeWithText("开启本地曲库").assertIsDisplayed().performClick()
        compose.onNodeWithText("重试").assertIsDisplayed().performClick()
        assertEquals(2, opens)
        assertEquals(1, retries)
    }

    @Test
    fun homeStartsRecommendationInOneTap() {
        var played = ""
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.HOME) {
                    HomeScreen(
                        state = HomeUiState(featuredTracks = tracks, isLoadingFeatured = false),
                        player = PlayerState(),
                        favorites = setOf("1"),
                        offline = emptyList(),
                        onPlay = { track, _ -> played = track.id },
                        onToggle = {},
                        onFavorite = {},
                        onAddToPlaylist = {},
                        onOpenSearch = {},
                        onOpenSettings = {},
                        onRetry = {},
                    )
                }
            }
        }
        compose.onNodeWithText("立即播放").assertIsDisplayed()
        capture("home")
        compose.onNodeWithTag("home-play").performClick()
        assertEquals("0", played)
        compose.onNodeWithTag("featured-pager").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("home-play").performClick()
        assertEquals("1", played)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h568dp-xhdpi")
    fun smallScreenCanResumeWithoutStartingAnotherQueue() {
        var toggles = 0
        compose.setContent {
            FreeMusicTheme(themeMode = ThemeMode.LIGHT) {
                val player = PlayerState(currentTrack = tracks[3], positionMs = 90_000, durationMs = 180_000)
                WithNavigation(Destination.HOME, player) {
                    HomeScreen(
                        state = HomeUiState(featuredTracks = tracks, isLoadingFeatured = false),
                        player = player,
                        favorites = emptySet(),
                        offline = emptyList(),
                        onPlay = { _, _ -> error("不应重置队列") },
                        onToggle = { toggles++ },
                        onFavorite = {},
                        onAddToPlaylist = {},
                        onOpenSearch = {},
                        onOpenSettings = {},
                        onRetry = {},
                    )
                }
            }
        }
        capture("small")
        compose.onNodeWithText("继续听").assertIsDisplayed().performClick()
        assertEquals(1, toggles)
    }

    @Test
    fun customSearchResultsCanPlayRetryAndLoadMore() {
        val rows = tracks.take(4).mapIndexed { i, item ->
            val ref = com.example.freemusic.domain.model.BiliAudioRef("BV1abcDE123$i", 123, 180)
            item.copy(
                id = ref.id,
                streamUrl = ref.searchUri,
                artist = "UP 主 · 星野乐团",
                title = "星野乐团《" + item.title + "》",
            )
        }
        val query = "星野乐团"
        val state = mutableStateOf(SearchUiState(query = query, source = SearchSource.BILIBILI))
        val page = mutableStateOf(BiliSearchState(query, rows, hasMore = true))
        var selected = emptyList<Track>()
        var clicks = 0
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.SEARCH) {
                    SearchScreen(
                        inspect = { AudioStatus.UNAVAILABLE },
                        state = state.value, searchState = SearchState.Idle, bili = page.value,
                        downloadStates = emptyMap(), favorites = emptySet(), recommendations = emptyList(),
                        onFavorite = {}, onAdd = {}, onQueryChange = {}, onBiliPage = { clicks++ },
                        onClearQuery = {}, onSourceChange = {}, onRequestLocalPermission = {},
                        onPlay = { _, queue -> selected = queue },
                        onHistorySelected = {}, onClearHistory = {}, onLoadMore = {}, onRetry = {},
                    )
                }
            }
        }
        compose.onNodeWithText("B 站在线 · 纯音频").assertIsDisplayed()
        compose.onNodeWithTag("inspect-results").assertIsDisplayed()
        capture("bili-search")
        compose.onNodeWithText(rows.first().title).performClick()
        assertEquals(rows, selected)
        compose.onNodeWithTag("bili-more").performClick()
        compose.runOnIdle { page.value = page.value.copy(failed = true) }
        compose.onNodeWithTag("bili-retry").performClick()
        assertEquals(2, clicks)
        compose.runOnIdle { state.value = state.value.copy(source = SearchSource.LOCAL) }
        compose.onNodeWithText(rows.first().title).assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(source = SearchSource.ALL, query = "另一个词") }
        compose.onNodeWithText(rows.first().title).assertDoesNotExist()
        compose.runOnIdle {
            state.value = state.value.copy(query = "https://b23.tv/test")
            page.value = BiliSearchState(query = state.value.query)
        }
        compose.onNodeWithText("识别链接").assertIsDisplayed()
        compose.runOnIdle {
            state.value = state.value.copy(query = "ml1234")
            page.value = BiliSearchState(query = state.value.query)
        }
        compose.onNodeWithText("已识别链接，未找到符合条件的歌曲").assertIsDisplayed()
        compose.runOnIdle {
            state.value = state.value.copy(query = "https://b23.tv/!invalid")
            page.value = BiliSearchState(query = state.value.query)
        }
        compose.onNodeWithText("链接无法识别，请粘贴完整的 B 站作品链接").assertIsDisplayed()
    }

    @Test
    fun biliMatchesSurviveACatalogTimeoutAndDoNotAppearInLocalSearch() {
        val state = mutableStateOf(SearchUiState(query = "周杰伦"))
        var selected: Track? = null
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.SEARCH) {
                    SearchScreen(
                        inspect = { AudioStatus.UNAVAILABLE },
                        state = state.value,
                        searchState = SearchState.Error(AppError.Timeout, state.value.query),
                        downloadStates = emptyMap(), favorites = emptySet(), recommendations = emptyList(),
                        onFavorite = {}, onAdd = {}, onQueryChange = {},
                        onClearQuery = {}, onSourceChange = {}, onRequestLocalPermission = {},
                        onPlay = { track, _ -> selected = track },
                        onHistorySelected = {}, onClearHistory = {}, onLoadMore = {}, onRetry = {},
                    )
                }
            }
        }
        compose.onNodeWithText("全部 20 首").assertIsDisplayed()
        compose.onNodeWithText("在线曲库响应超时").assertDoesNotExist()
        capture("jay-search")
        compose.onNodeWithText("说好不哭").performClick()
        assertEquals("bilibili-BV1DB4y147p6", selected?.id)
        compose.runOnIdle { state.value = SearchUiState(query = "紅顏如霜", source = SearchSource.ONLINE) }
        compose.onNodeWithText("红颜如霜").performClick()
        assertEquals("bilibili-BV1SR4y1D7wV", selected?.id)
        compose.runOnIdle { state.value = SearchUiState(query = "周杰伦", source = SearchSource.LOCAL) }
        compose.onNodeWithText("歌手精选 · 纯音频").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h568dp-xhdpi")
    fun biliCollectionUsesRegularTracksAndTheAudioQueue() {
        var selected: Track? = null
        var closed = false
        compose.setContent {
            FreeMusicTheme {
                Surface(Modifier.fillMaxSize()) {
                    BiliCollection(
                        null,
                        false,
                        emptySet(),
                        {},
                        {},
                        onPlay = { track, queue ->
                            selected = track
                            assertEquals(BiliCatalog.tracks, queue)
                        },
                        dismiss = { closed = true },
                    )
                }
            }
        }
        assertEquals(null, selected)
        capture("jay-library")
        val last = BiliCatalog.tracks.last()
        compose.onNodeWithTag("bili-list").performScrollToKey(last.id)
        compose.onNodeWithTag("track-" + last.id).performClick()
        assertEquals(last, selected)
        assertEquals(true, closed)
    }

    @Test
    fun artistSelectionAndTypedSongNamesKeepThePlaybackQueueFiltered() {
        var result = emptyList<Track>()
        var lookup = ""
        compose.setContent {
            FreeMusicTheme {
                Surface(Modifier.fillMaxSize()) {
                    BiliCollection(null, false, emptySet(), {}, {}, { _, queue -> result = queue }, {}, onSearch = { lookup = it })
                }
            }
        }
        compose.onNodeWithTag("bili-artist-周杰伦").performClick()
        compose.onNodeWithTag("bili-publisher-1745584728").performClick()
        assertEquals("UID1745584728", lookup)
        capture("publisher")
        compose.onNodeWithTag("bili-artist-邓紫棋").performClick()
        compose.onNodeWithTag("bili-lookup").performClick()
        assertEquals("邓紫棋", lookup)
        compose.onNodeWithText("好想好想你").assertIsDisplayed()
        compose.onNodeWithText("最伟大的作品").assertDoesNotExist()
        compose.onNodeWithText("平行世界").performClick()
        assertEquals(listOf("平行世界", "好想好想你"), result.map { it.title })
        compose.onNodeWithContentDescription("清空筛选").performClick()
        compose.onNodeWithTag("bili-filter").performTextInput("JJ Lin")
        compose.onNodeWithText("无拘").assertIsDisplayed()
        compose.onNodeWithText("裹着心的光").performClick()
        assertEquals(2, result.size)
        assertEquals(setOf("林俊杰"), result.map { it.artist }.toSet())
    }

    @Test
    fun searchOffersFavoritesAndPlaylistSelection() {
        var selected = ""
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.SEARCH) {
                    SearchScreen(
                        inspect = { AudioStatus.UNAVAILABLE },
                        state = SearchUiState(query = "星野"),
                        searchState = SearchState.Results(listOf(tracks.first())),
                        downloadStates = emptyMap(), favorites = emptySet(), recommendations = emptyList(),
                        onFavorite = {}, onAdd = { selected = it.id }, onQueryChange = {},
                        onClearQuery = {}, onSourceChange = {}, onRequestLocalPermission = {},
                        onPlay = { _, _ -> }, onHistorySelected = {}, onClearHistory = {}, onLoadMore = {}, onRetry = {},
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("收藏").assertIsDisplayed()
        compose.onNodeWithContentDescription("加入歌单").performClick()
        assertEquals("0", selected)
    }

    @Test
    fun searchPlaysBothProvidersInOneQueue() {
        val matches = tracks.mapIndexed { index, track ->
            if (index % 2 == 0) {
                track.copy(id = "jamendo-$index", title = track.title + " · Live")
            } else {
                track.copy(streamUrl = "https://api.audius.co/v1/tracks/$index/stream", title = track.title + " · Live")
            }
        }
        var played = -1
        compose.setContent {
            FreeMusicTheme(themeMode = ThemeMode.DARK) {
                WithNavigation(Destination.SEARCH) {
                    SearchScreen(
                        inspect = { AudioStatus.UNAVAILABLE },
                        state = SearchUiState(query = "Live"),
                        searchState = SearchState.Results(matches),
                        downloadStates = emptyMap(), favorites = setOf("1"), recommendations = emptyList(),
                        onFavorite = {}, onAdd = {}, onQueryChange = {},
                        onClearQuery = {}, onSourceChange = {}, onRequestLocalPermission = {},
                        onPlay = { track, queue ->
                            assertEquals(matches, queue)
                            played = queue.indexOf(track)
                        },
                        onHistorySelected = {}, onClearHistory = {}, onLoadMore = {}, onRetry = {},
                    )
                }
            }
        }
        compose.onNodeWithText("星野乐团  ·  Jamendo").assertIsDisplayed()
        compose.onNodeWithText("City Pulse  ·  Audius").assertIsDisplayed()
        capture("search")
        compose.onNodeWithTag("track-jamendo-0").performClick()
        assertEquals(0, played)
        compose.onNodeWithTag("track-1").performClick()
        assertEquals(1, played)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "zh-rCN-w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LibraryPlayerScreenTest : MusicScreenFixture() {
    private val lists = listOf(Playlist(3, "夜间循环", 2, 0), Playlist(6, "在路上", 1, 1))

    @Test
    fun librarySwitchesFromPlaylistsToLikedSongs() {
        val tab = mutableStateOf(LibraryTab.PLAYLISTS)
        var played = ""
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.LIBRARY) {
                    LibraryScreen(
                        state = LibraryUiState(playlists = lists, favorites = tracks),
                        tab = tab.value, onTabChange = { tab.value = it },
                        localCount = 35,
                        onPlay = { track, _ -> played = track.id },
                        onLocal = {}, onSelect = {}, onCreatePlaylist = {}, onDeletePlaylist = {}, onDeleteDownload = {},
                        onAdd = {}, onMove = { _, _ -> }, onRemove = {},
                    )
                }
            }
        }
        compose.onNodeWithText("在路上").assertIsDisplayed()
        compose.onNodeWithText("收藏").performClick()
        compose.onNodeWithText("播放全部 · 6 首").assertIsDisplayed()
        capture("library")
        compose.onNodeWithText("夜航星").performClick()
        assertEquals("0", played)
    }

    @Test
    fun listeningHistoryReplaysOnlyCompletedVersionsAndRequiresClearConfirmation() {
        val finished = mutableStateOf(tracks.take(3))
        var queue = emptyList<Track>()
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.LIBRARY) {
                    LibraryScreen(
                        state = LibraryUiState(favorites = tracks, finished = finished.value),
                        tab = LibraryTab.FINISHED, localCount = 35,
                        onPlay = { _, next -> queue = next },
                        onLocal = {}, onSelect = {}, onCreatePlaylist = {}, onDeletePlaylist = {}, onDeleteDownload = {},
                        onAdd = {}, onMove = { _, _ -> }, onRemove = {},
                        onClearFinished = { finished.value = emptyList() },
                    )
                }
            }
        }
        compose.onNodeWithText("播放全部 · 3 首").performClick()
        assertEquals(finished.value, queue)
        capture("finished")
        compose.onNodeWithText("清空").performClick()
        compose.onNodeWithText("清空听完记录？").assertIsDisplayed()
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText("清空").performClick()
        compose.onAllNodesWithText("清空").onLast().performClick()
        compose.onNodeWithText("还没有从头播完的在线歌曲").assertIsDisplayed()
    }

    @Test
    fun queueActionDoesNotCreateOrEditAPlaylist() {
        var appended = 0
        var dismissed = false
        compose.setContent {
            FreeMusicTheme {
                PlaylistDialog(
                    playlists = lists,
                    dismiss = { dismissed = true },
                    create = { error("不应新建歌单") },
                    appendToQueue = { appended++ },
                    choose = { error("不应修改歌单") },
                )
            }
        }
        compose.onNodeWithText("加入播放队列").performClick()
        assertEquals(1, appended)
        assertEquals(true, dismissed)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h568dp-xhdpi")
    fun collectionDialogCanSaveToAnExistingPlaylistOnASmallPhone() {
        var addedTo = 0L
        compose.setContent {
            FreeMusicTheme {
                PlaylistDialog(
                    playlists = lists,
                    dismiss = {},
                    create = { error("unexpected create") },
                    initialName = "耳机里的夏天",
                    collectionSize = 5,
                    choose = { addedTo = it.id },
                )
            }
        }
        compose.onNodeWithText("保存这 5 首歌").assertIsDisplayed()
        compose.onNodeWithText("耳机里的夏天").assertIsDisplayed()
        compose.onNodeWithText("加入播放队列").assertDoesNotExist()
        compose.onNodeWithText("夜间循环").performClick()
        assertEquals(3L, addedTo)
    }

    @Test
    fun canChooseSecondPlaylist() {
        var addedTo = 0L
        compose.setContent {
            FreeMusicTheme {
                Box(Modifier.fillMaxSize()) { PlaylistDialog(lists, {}, {}) { addedTo = it.id } }
            }
        }
        compose.onNodeWithText("在路上").performClick()
        assertEquals(6L, addedTo)
    }

    @Test
    fun playlistPlaysInOrderAndOffersReorder() {
        var played = emptyList<String>()
        var moved = -1
        compose.setContent {
            FreeMusicTheme {
                LibraryScreen(
                    state = LibraryUiState(playlists = lists, selected = lists.first(), tracks = tracks.take(2)),
                    localCount = 0,
                    onPlay = { _, queue -> played = queue.map { it.id } },
                    onLocal = {}, onSelect = {}, onCreatePlaylist = {}, onDeletePlaylist = {}, onDeleteDownload = {}, onAdd = {},
                    onMove = { _, to -> moved = to }, onRemove = {},
                )
            }
        }
        compose.onNodeWithText("播放全部 · 2 首").performClick()
        assertEquals(listOf("0", "1"), played)
        compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("歌曲操作"))[0].performClick()
        compose.onNodeWithText("下移").performClick()
        assertEquals(1, moved)
    }

    @Test
    fun queueOpensAtPlayingSongEvenWhenItIsFarFromTheStart() {
        val previous = List(93) { tracks.last().copy(id = "before-$it", title = "前奏 $it") }
        val player = PlayerState(
            currentTrack = tracks.first(),
            currentIndex = previous.size,
            queue = previous + tracks,
            isPlaying = true,
        )
        compose.setContent {
            FreeMusicTheme {
                Surface(Modifier.fillMaxSize()) {
                    QueueContent(player, {}, {}, {})
                }
            }
        }
        compose.onNodeWithText("夜航星").assertIsDisplayed()
        compose.onNodeWithText("第 94 首 · 共 99 首").assertIsDisplayed()
    }

    @Test
    fun filteredQueueUsesOriginalPositionsForPlaybackAndRemoval() {
        var played = -1
        var removed = -1
        val songs = tracks + tracks[2].copy(id = "extra", title = "日落以后 · Live")
        val player = PlayerState(currentTrack = songs[3], currentIndex = 3, queue = songs)
        compose.setContent {
            FreeMusicTheme {
                Surface(Modifier.fillMaxSize()) {
                    QueueContent(player, { played = it }, { removed = it }, {})
                }
            }
        }
        capture("queue")
        compose.onNodeWithTag("queue-search").performTextInput("日落")
        compose.onNodeWithText("日落以后 · Live").performClick()
        assertEquals(6, played)
        compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("从队列移除"))[0].performClick()
        assertEquals(2, removed)
        compose.onNodeWithText("定位").performClick()
        compose.onNodeWithText("夏日来信").assertIsDisplayed()
    }

    @Test
    fun miniPlayerOpensQueueWithoutExpandingPlayer() {
        val player = PlayerState(currentTrack = tracks.first(), currentIndex = 0, queue = tracks)
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.HOME, player) { Text("正在浏览首页") }
            }
        }
        compose.onNodeWithContentDescription("展开播放队列").performClick()
        compose.onNodeWithTag("queue-list").assertIsDisplayed()
        compose.onNodeWithContentDescription("收起播放队列").performClick()
        compose.onNodeWithText("正在浏览首页").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h568dp-xhdpi")
    fun recordShowsSourceAndLicenseInPlaceOnSmallScreens() {
        val track = tracks.first().copy(
            id = "jamendo-example",
            licenseName = "CC BY 4.0",
            licenseUrl = "https://www.jamendo.com/track/123",
            downloadAllowed = false,
            downloadUrl = null,
        )
        val player = PlayerState(currentTrack = track, currentIndex = 0, queue = listOf(track))
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.PLAYER) {
                    PlayerScreen(
                        playerState = player, downloadState = null, isFavorite = false,
                        onPlayPause = {}, onNext = {}, onPrevious = {}, onSeekToFraction = {},
                        onToggleShuffle = {}, onCycleRepeat = {}, onToggleFavorite = {}, onDownload = {},
                        onAdd = {}, onCancel = {}, onRemove = {}, onDeleteDownload = {}, onQueueItemSelected = {},
                    )
                }
            }
        }
        compose.onNodeWithTag("player-disc").assertIsDisplayed()
        capture("player-small")
        compose.onNodeWithTag("player-disc").performClick()
        compose.onNodeWithText("Jamendo").assertExists()
        compose.onNodeWithText("CC BY 4.0").assertExists()
        compose.onNodeWithText(track.licenseUrl).assertExists()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h568dp-xhdpi")
    fun retryAndVersionPickerStayVisibleAfterErrorSnackbarIsConsumed() {
        val track = BiliCatalog.tracks.first()
        val state = PlayerState(
            currentTrack = track,
            currentIndex = 0,
            queue = listOf(track),
            durationMs = track.durationMs,
            failure = PlaybackError.SourceUnavailable,
        )
        var id = ""
        var retried = false
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.PLAYER) {
                    PlayerScreen(
                        playerState = state, downloadState = null, isFavorite = false,
                        onPlayPause = { retried = true }, onNext = {}, onPrevious = {}, onSeekToFraction = {},
                        onToggleShuffle = {}, onCycleRepeat = {}, onToggleFavorite = {}, onDownload = {},
                        onAdd = {}, onCancel = {}, onRemove = {}, onDeleteDownload = {}, onQueueItemSelected = {},
                        onAlternate = { id = it.originalId },
                    )
                }
            }
        }
        compose.onNodeWithTag("playback-recovery").assertIsDisplayed()
        capture("recovery")
        compose.onNodeWithText("重试").performClick()
        assertEquals(true, retried)
        compose.onNodeWithText("搜其他版本").performClick()
        assertEquals(track.id, id)
    }

    @Test
    fun lyricToggleFollowsPlaybackAndTappingALineSeeks() {
        val track = tracks.first().copy(downloadAllowed = false, downloadUrl = null)
        val player = PlayerState(
            currentTrack = track,
            currentIndex = 0,
            queue = listOf(track),
            isPlaying = true,
            positionMs = 30_000L,
            durationMs = 180_000L,
        )
        val sample = """
            [00:01.00]末班车驶过路口
            [00:10.20]窗外是深蓝的海
            [00:16.10]星光落在你的掌心
            [00:20.50]风把回声送来
            [00:28.40]跟着月亮慢慢走
            [00:32.10]让城市安静下来
            [00:37.80]我在天亮以前
            [00:42.90]把晚安写成一封信
            [00:51.60]寄给远方的你
        """.trimIndent()
        var seek = -1L
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.PLAYER) {
                    PlayerScreen(
                        playerState = player, downloadState = null, isFavorite = true,
                        onPlayPause = {}, onNext = {}, onPrevious = {}, onSeekToFraction = {},
                        onToggleShuffle = {}, onCycleRepeat = {}, onToggleFavorite = {}, onDownload = {},
                        onAdd = {}, onCancel = {}, onRemove = {}, onDeleteDownload = {}, onQueueItemSelected = {},
                        lyrics = LyricsState(track.id, parseLyrics(sample, "本地导入")),
                        onSeekLine = { seek = it },
                    )
                }
            }
        }
        compose.onNodeWithTag("lyrics-toggle").performClick()
        compose.onNodeWithText("跟着月亮慢慢走").assertIsDisplayed()
        capture("lyrics")
        compose.onNodeWithText("让城市安静下来").performClick()
        assertEquals(32100L, seek)
        compose.onNodeWithText("唱片").performClick()
        compose.onNodeWithTag("player-disc").assertIsDisplayed()
    }

    @Test
    fun playerShowsControlsAndCanJumpToLastOfFiveHundred() {
        var played = -1
        val queue = List(500) { tracks.first().copy(id = "id-$it", title = if (it == 0) "夜航星" else "曲目 $it") }
        val player = PlayerState(
            currentTrack = queue.first(),
            currentIndex = 0,
            isPlaying = true,
            positionMs = 73_000,
            durationMs = 180_000,
            hasNext = true,
            hasPrevious = true,
            queue = queue,
        )
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.PLAYER) {
                    PlayerScreen(
                        playerState = player, downloadState = null, isFavorite = true,
                        onPlayPause = {}, onNext = {}, onPrevious = {}, onSeekToFraction = {},
                        onToggleShuffle = {}, onCycleRepeat = {}, onToggleFavorite = {}, onDownload = {},
                        onAdd = {}, onCancel = {}, onRemove = {}, onDeleteDownload = {},
                        onQueueItemSelected = { played = it },
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("暂停").assertIsDisplayed()
        capture("player")
        compose.onNodeWithTag("player-list").performScrollToKey("queue")
        compose.onNodeWithText("播放队列").performClick()
        compose.onNodeWithTag("queue-list").performScrollToKey("queue-499-id-499")
        compose.onNodeWithText("曲目 499").performClick()
        assertEquals(499, played)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "zh-rCN-w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SourceScreenTest : MusicScreenFixture() {
    @Test
    fun trafficCardShowsActualAudioCountsAndResetsThem() {
        val traffic = com.example.freemusic.player.PlaybackTraffic()
        val spec = androidx.media3.datasource.DataSpec.Builder().setUri("https://example.org/test").setKey("bilibili-test").build()
        traffic.onBytesTransferred(androidx.media3.datasource.ByteArrayDataSource(byteArrayOf(1)), spec, true, 1_920_000)
        compose.setContent {
            FreeMusicTheme {
                Surface(Modifier.fillMaxSize()) {
                    SettingsScreen(AppSettings(), false, {}, {}, {}, {}, traffic = traffic)
                }
            }
        }
        compose.onNodeWithTag("settings-list").performScrollToKey("traffic")
        compose.onNodeWithText("共 1.92 MB，其中 B 站 1.92 MB").assertIsDisplayed()
        capture("traffic")
        compose.onNodeWithText("清零").performClick()
        compose.onNodeWithText("共 0 B，其中 B 站 0 B").assertIsDisplayed()
    }

    @Test
    fun sourceDiagnosticsShowsSampleResultsAndOnlyPlaysOnDemand() {
        var inspected = false
        var sample: Track? = null
        val results = MusicSite.entries.associateWith { site ->
            val status = if (site == MusicSite.NETEASE) AudioStatus.RESPONDED else AudioStatus.UNAVAILABLE
            SourceCheck(site, site != MusicSite.AUDIUS, tracks[site.ordinal], status)
        }
        compose.setContent {
            FreeMusicTheme {
                Surface(Modifier.fillMaxSize()) {
                    SettingsScreen(
                        AppSettings(), false, {}, {}, {}, {},
                        checks = results, onInspect = { inspected = true }, onPlaySample = { sample = it },
                    )
                }
            }
        }
        compose.onNodeWithTag("settings-list").performScrollToKey("source-diagnostic")
        compose.onNodeWithText("搜索正常 · 音频已响应").assertIsDisplayed()
        capture("sources")
        compose.onNodeWithTag("copy-checks").performClick()
        compose.onNodeWithText("已复制音源和状态").assertIsDisplayed()
        val clipboard = compose.activity.getSystemService(android.content.ClipboardManager::class.java)
        val report = requireNotNull(clipboard?.primaryClip).getItemAt(0).text.toString()
        assertEquals(true, report.contains("网易云音乐 · 搜索正常 · 音频已响应"))
        assertEquals(false, tracks.any { it.title in report || it.streamUrl in report })
        compose.onNodeWithTag("settings-list").performScrollToKey("source-diagnostic")
        assertEquals(null, sample)
        compose.onNodeWithText("播放").performClick()
        assertEquals(tracks[1], sample)
        compose.onNodeWithTag("inspect-sources").performClick()
        assertEquals(true, inspected)
    }

    @Test
    fun audioInspectionStartsOnDemandAndOnlyRespondingSongsEnterTheQueue() {
        val cloud = tracks.mapIndexed { i, item ->
            item.copy(id = "netease-${i + 1}", streamUrl = "cloudmusic://song/${i + 1}/180000", downloadAllowed = false)
        }
        val inspected = mutableListOf<Track>()
        var played: Track? = null
        var queue: List<Track>? = null
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.SEARCH) {
                    SearchScreen(
                        state = SearchUiState(query = "星野", source = SearchSource.NETEASE),
                        searchState = SearchState.Results(cloud),
                        downloadStates = emptyMap(), favorites = emptySet(), recommendations = emptyList(),
                        onFavorite = {}, onAdd = {}, onQueryChange = {}, onClearQuery = {},
                        onSourceChange = {}, onRequestLocalPermission = {},
                        onPlay = { item, songs ->
                            played = item
                            queue = songs
                        },
                        onHistorySelected = {}, onClearHistory = {}, onLoadMore = {}, onRetry = {},
                        inspect = { track ->
                            inspected += track
                            when (track) {
                                cloud[0], cloud[2], cloud[5] -> AudioStatus.RESPONDED
                                cloud[3] -> AudioStatus.FAILED
                                else -> AudioStatus.UNAVAILABLE
                            }
                        },
                    )
                }
            }
        }
        assertEquals(emptyList<Track>(), inspected)
        compose.onNodeWithTag("inspect-results").performClick()
        compose.onNodeWithText("3 / 6 首音频已响应").assertIsDisplayed()
        compose.onNodeWithText("连接失败").assertIsDisplayed()
        capture("audio-check")
        assertEquals(cloud, inspected)
        assertEquals(null, queue)
        compose.onNodeWithTag("check-netease-3").performClick()
        assertEquals(cloud[2], played)
        assertEquals(listOf(cloud[0], cloud[2], cloud[5]), queue)
        compose.onNodeWithTag("inspect-results").assertIsDisplayed()
    }

    @Test
    fun onlyRespondingVersionsAndLocalMatchesAreSelectable() {
        val original = tracks.first()
        val cloud = original.copy(id = "netease-1", streamUrl = "cloudmusic://song/1/180000")
        val upload = original.copy(id = "bilibili-demo", streamUrl = "biliaudio://example", artist = "UP 主 · 星野乐团")
        val local = localTrack("3", original.title).copy(artist = original.artist)
        var choice: Track? = null
        compose.setContent {
            FreeMusicTheme {
                Surface(Modifier.fillMaxSize()) {
                    VersionList(
                        track = original,
                        excluded = setOf(original.id),
                        find = {
                            flowOf(
                                VersionEvent.Candidate(original, AudioStatus.RESPONDED),
                                VersionEvent.Candidate(cloud),
                                VersionEvent.Candidate(local),
                                VersionEvent.Candidate(upload, AudioStatus.FAILED),
                                VersionEvent.Candidate(cloud, AudioStatus.RESPONDED),
                            )
                        },
                        choose = { choice = it },
                        search = {},
                    )
                }
            }
        }
        compose.onNodeWithTag("check-${original.id}").assertDoesNotExist()
        compose.onNodeWithTag("check-${upload.id}").performClick()
        assertEquals(null, choice)
        capture("versions")
        compose.onNodeWithTag("check-${cloud.id}").performClick()
        assertEquals(cloud, choice)
        compose.onNodeWithTag("check-${local.id}").performClick()
        assertEquals(local, choice)
    }

    @Test
    fun publisherFailureShowsCatalogSavingAndARetryWithoutProbingOrPlaying() {
        val query = "UID1745584728"
        val fallback = BiliSearchState(query = query, hasMore = true, failed = true).withPublisherFallback()
        var saved = emptyList<Track>()
        var retries = 0
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.SEARCH) {
                    SearchScreen(
                        inspect = { error("unexpected probe") },
                        state = SearchUiState(query = query, source = SearchSource.BILIBILI),
                        searchState = SearchState.Idle, bili = fallback,
                        downloadStates = emptyMap(), favorites = emptySet(), recommendations = emptyList(),
                        onFavorite = {}, onAdd = {}, onQueryChange = {}, onClearQuery = {},
                        onSourceChange = {}, onRequestLocalPermission = {}, onBiliPage = { retries++ },
                        onPlay = { _, _ -> error("unexpected playback") },
                        onHistorySelected = {}, onClearHistory = {}, onLoadMore = {}, onRetry = {},
                        onSaveCollection = { _, tracks -> saved = tracks },
                    )
                }
            }
        }
        compose.onNodeWithText("本机精选 · 杰威尔音乐").assertIsDisplayed()
        compose.onNodeWithText("最伟大的作品").assertIsDisplayed()
        compose.onNodeWithTag("inspect-results").assertIsDisplayed()
        capture("publisher-fallback")
        compose.onNodeWithTag("save-collection").performClick()
        assertEquals(20, saved.size)
        assertEquals(fallback.tracks, saved)
        compose.onNodeWithTag("bili-retry").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun switchingPublisherSectionsPreservesAccountAndKeywordsAndOnlySavesVisibleAudio() {
        val videoQuery = "UID789 海风"
        val audioQuery = "UID789/au 海风"
        val query = mutableStateOf(videoQuery)
        val songs = tracks.take(3).mapIndexed { i, song ->
            song.copy(
                id = "bilibili-au${101 + i}",
                title = listOf("海风", "海风吹来", "海风里的夏天")[i],
                artist = "UP 主 · 星野工作室",
                streamUrl = "biliaudio://au/${101 + i}/789/242",
                durationMs = 242000L,
                downloadAllowed = false,
            )
        }
        var saved = emptyList<Track>()
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.SEARCH) {
                    val bili = if (query.value == audioQuery) {
                        BiliSearchState(audioQuery, songs, collection = "星野工作室 · 音频投稿")
                    } else {
                        BiliSearchState(videoQuery, failed = true)
                    }
                    SearchScreen(
                        inspect = { error("unexpected probe") },
                        state = SearchUiState(query = query.value, source = SearchSource.BILIBILI),
                        searchState = SearchState.Idle, bili = bili,
                        downloadStates = emptyMap(), favorites = emptySet(), recommendations = emptyList(),
                        onFavorite = {}, onAdd = {}, onQueryChange = { query.value = it }, onClearQuery = {},
                        onSourceChange = {}, onRequestLocalPermission = {}, onBiliPage = {},
                        onPlay = { _, _ -> error("unexpected playback") },
                        onHistorySelected = {}, onClearHistory = {}, onLoadMore = {}, onRetry = {},
                        onSaveCollection = { _, tracks -> saved = tracks },
                    )
                }
            }
        }
        compose.onNodeWithText("看音频投稿").performClick()
        compose.onNodeWithText("星野工作室 · 音频投稿").assertIsDisplayed()
        assertEquals(audioQuery, query.value)
        capture("publisher-audio")
        compose.onNodeWithTag("save-collection").performClick()
        assertEquals(songs, saved)
        compose.onNodeWithText("看视频投稿").performClick()
        compose.onNodeWithText("看音频投稿").assertIsDisplayed()
        assertEquals(videoQuery, query.value)
    }

    @Test
    fun savesOnlyTheDisplayedCollectionWithoutStartingPlayback() {
        val songs = tracks.mapIndexed { index, track ->
            track.copy(
                id = "bilibili-BV1abcDE123$index",
                artist = "UP 主 · ${track.artist}",
                streamUrl = "biliaudio://search/BV1abcDE123$index/123/242",
                downloadAllowed = false,
                durationMs = 242000L,
            )
        }
        val query = "ml123456"
        val title = "耳机里的夏天"
        var saved = emptyList<Track>()
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.SEARCH) {
                    SearchScreen(
                        inspect = { error("unexpected probe") },
                        state = SearchUiState(query = query),
                        searchState = SearchState.Idle,
                        bili = BiliSearchState(query, songs, hasMore = true, collection = title),
                        downloadStates = emptyMap(), favorites = emptySet(), recommendations = emptyList(),
                        onFavorite = {}, onAdd = {}, onQueryChange = {}, onClearQuery = {},
                        onSourceChange = {}, onRequestLocalPermission = {},
                        onPlay = { _, _ -> error("unexpected playback") },
                        onHistorySelected = {}, onClearHistory = {}, onLoadMore = {}, onRetry = {},
                        onSaveCollection = { name, tracks ->
                            assertEquals(title, name)
                            saved = tracks
                        },
                    )
                }
            }
        }
        compose.onNodeWithText(title).assertIsDisplayed()
        capture("collection")
        compose.onNodeWithTag("save-collection").performClick()
        assertEquals(songs, saved)
    }

    @Test
    fun artistShortcutsAndDedicatedCloudTabLocateSongs() {
        val cloud = tracks.mapIndexed { i, item ->
            item.copy(id = "netease-${i + 1}", streamUrl = "cloudmusic://song/${i + 1}/180000", downloadAllowed = false)
        }
        val state = mutableStateOf(SearchUiState(source = SearchSource.NETEASE))
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.SEARCH) {
                    SearchScreen(
                        inspect = { AudioStatus.UNAVAILABLE },
                        state = state.value,
                        searchState = if (state.value.query.isBlank()) SearchState.Idle else SearchState.Results(cloud),
                        downloadStates = emptyMap(), favorites = emptySet(), recommendations = emptyList(),
                        onFavorite = {}, onAdd = {}, onQueryChange = { state.value = state.value.copy(query = it) },
                        onClearQuery = {}, onSourceChange = {}, onRequestLocalPermission = {},
                        onPlay = { _, _ -> }, onHistorySelected = {}, onClearHistory = {}, onLoadMore = {}, onRetry = {},
                    )
                }
            }
        }
        compose.onNodeWithText("周杰伦").assertIsDisplayed()
        capture("cloud-blank")
        compose.onNodeWithText("周杰伦").performClick()
        compose.onNodeWithText("夜航星").assertIsDisplayed()
        compose.onNodeWithText("歌手精选 · 纯音频").assertDoesNotExist()
    }

    @Test
    fun groupingChecksOnlyTheRequestedSongsAndKeepsPriorResults() {
        val inspected = mutableListOf<Track>()
        val songs = BiliCatalog.tracks.take(8)
        var saved = emptyList<Track>()
        compose.setContent {
            FreeMusicTheme {
                AudioCheckScreen(
                    candidates = songs,
                    inspect = {
                        inspected += it
                        AudioStatus.RESPONDED
                    },
                    play = { _, _ -> },
                    close = {},
                    save = { saved = it },
                )
            }
        }
        compose.onNodeWithText("6 / 6 首音频已响应").assertIsDisplayed()
        assertEquals(songs.take(6), inspected)
        compose.onNodeWithText("检测下一组").performClick()
        compose.onNodeWithText("2 / 2 首音频已响应").assertIsDisplayed()
        assertEquals(songs, inspected)
        compose.onNodeWithTag("save-checked").performClick()
        assertEquals(songs, saved)
        compose.onNodeWithText("上一组").performClick()
        compose.onNodeWithText("6 / 6 首音频已响应").assertIsDisplayed()
        assertEquals(songs, inspected)
        compose.onNodeWithText("重新检测").performClick()
        compose.onNodeWithText("6 / 6 首音频已响应").assertIsDisplayed()
        assertEquals(songs + songs.take(6), inspected)
    }
}
