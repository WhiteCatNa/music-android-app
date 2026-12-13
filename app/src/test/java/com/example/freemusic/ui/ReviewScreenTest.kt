package com.example.freemusic.ui

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.BiliLink
import com.example.freemusic.domain.model.BiliPlaylist
import com.example.freemusic.domain.model.CloudProgress
import com.example.freemusic.domain.model.Playlist
import com.example.freemusic.domain.model.SearchBookmark
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.SearchState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.usecase.VersionEvent
import com.example.freemusic.localTrack
import com.example.freemusic.ui.components.BiliCollection
import com.example.freemusic.ui.components.CatalogChecks
import com.example.freemusic.ui.library.LibraryScreen
import com.example.freemusic.ui.library.LibraryUiState
import com.example.freemusic.ui.navigation.Destination
import com.example.freemusic.ui.search.AudioCheckScreen
import com.example.freemusic.ui.search.BiliSearchState
import com.example.freemusic.ui.search.BookmarkActions
import com.example.freemusic.ui.search.SearchScreen
import com.example.freemusic.ui.search.SearchUiState
import com.example.freemusic.ui.theme.FreeMusicTheme
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "zh-rCN-w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReviewScreenTest : MusicScreenFixture() {
    private val songs = tracks.mapIndexed { i, track ->
        track.copy(id = "netease-${i + 1}", streamUrl = "cloudmusic://song/${i + 1}/180000", downloadAllowed = false)
    }

    @Test
    fun checksOnlineSongsAndReplacesOnlyAnExplicitlyChosenVersion() {
        val library = listOf(songs[0], localTrack("private"), songs[1], songs[2], songs[3])
        val playlist = Playlist(75L, "周末随听", library.size, 1L)
        val selected = songs[1]
        val other = selected.copy(id = "bilibili-replacement", streamUrl = "biliaudio://replacement", album = "公开投稿")
        val checked = mutableListOf<Track>()
        var played = emptyList<Track>()
        var saved = emptyList<Track>()
        var name = ""
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.LIBRARY) {
                    LibraryScreen(
                        state = LibraryUiState(selected = playlist, tracks = library),
                        localCount = null,
                        onPlay = { _, queue -> played = queue },
                        onLocal = {}, onSelect = {}, onCreatePlaylist = {}, onDeletePlaylist = {}, onDeleteDownload = {},
                        onAdd = {}, onMove = { _, _ -> }, onRemove = {},
                        inspect = {
                            checked += it
                            if (it == selected) AudioStatus.UNAVAILABLE else AudioStatus.RESPONDED
                        },
                        findVersions = { track, blocked ->
                            assertEquals(selected, track)
                            assertTrue(songs.first().id in blocked)
                            assertFalse(library[1].id in blocked)
                            flowOf(VersionEvent.Candidate(other, AudioStatus.RESPONDED))
                        },
                        onSaveCollection = { title, list ->
                            name = title
                            saved = list
                        },
                    )
                }
            }
        }
        compose.onNodeWithTag("inspect-library").assertIsDisplayed()
        capture("review-library")
        assertTrue(checked.isEmpty())
        compose.onNodeWithTag("inspect-library").performClick()
        compose.onNodeWithText("3 / 4 首音频已响应").assertIsDisplayed()
        assertEquals(songs.take(4), checked)
        capture("review-check")
        compose.onNodeWithTag("check-list").performScrollToKey("check-report")
        compose.onNodeWithTag("copy-checks").performClick()
        val clipboard = compose.activity.getSystemService(android.content.ClipboardManager::class.java)
        val report = requireNotNull(clipboard?.primaryClip).getItemAt(0).text.toString()
        assertTrue(report.contains("网易云音乐 · 音频已响应 3，未取到音频 1"))
        assertFalse(report.contains("周末随听"))
        assertFalse(library.any { it.title in report || it.streamUrl in report || it.id in report })
        compose.onNodeWithTag("check-list").performScrollToKey("check-heading")
        compose.onNodeWithTag("check-${selected.id}").performClick()
        compose.onNodeWithText("手动搜索").assertDoesNotExist()
        compose.onNodeWithTag("check-${other.id}").performClick()
        compose.onNodeWithText("4 / 4 首音频已响应").assertIsDisplayed()
        capture("review-replaced")
        compose.onNodeWithTag("save-checked").performClick()
        assertEquals("已响应 · 周末随听", name)
        assertEquals(listOf(songs[0], other, songs[2], songs[3]), saved)
        assertTrue(played.isEmpty())
        compose.onNodeWithText("撤销").performClick()
        compose.onNodeWithText("3 / 4 首音频已响应").assertIsDisplayed()
        compose.onNodeWithTag("play-checked").performClick()
        assertEquals(listOf(songs[0], songs[2], songs[3]), played)
        compose.onNodeWithText("周末随听").assertIsDisplayed()
        assertEquals(selected, library[2])
    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h640dp-xhdpi")
    fun switchesBetweenUploadsAndPublicMusicListsWithoutStartingPlayback() {
        val publisher = BiliLink.Publisher(103, keyword = "现场", audio = true)
        val link = BiliLink.Collection(103, 88)
        val source = listOf(
            BiliPlaylist(link, "晚风音乐会", 7),
            BiliPlaylist(link.copy(series = true), "新歌现场", 12),
            BiliPlaylist(link.copy(id = 89), "第一张专辑", 10),
        )
        val input = mutableStateOf(publisher.canonical)
        var saved = ""
        val music = songs.take(3).map { it.copy(id = "bilibili-${it.id}") }
        compose.setContent {
            val query = input.value
            val results = when (BiliLink.parse(query)) {
                is BiliLink.Lists -> BiliSearchState(query, lists = source)
                is BiliLink.Collection -> BiliSearchState(query, music, collection = source.first { it.link.canonical == query }.name)
                else -> BiliSearchState(query, music, collection = "音乐投稿")
            }
            FreeMusicTheme {
                WithNavigation(Destination.SEARCH) {
                    SearchScreen(
                        state = SearchUiState(query, SearchSource.ALL),
                        searchState = SearchState.Idle, bili = results,
                        downloadStates = emptyMap(), favorites = emptySet(), recommendations = emptyList(),
                        onFavorite = {}, onAdd = {}, onQueryChange = { input.value = it }, onClearQuery = {}, onSourceChange = {},
                        onRequestLocalPermission = {}, onPlay = { _, _ -> error("unexpected playback") }, onHistorySelected = {},
                        onClearHistory = {}, onLoadMore = {}, onRetry = {},
                        onSaveCollection = { title, list ->
                            assertEquals(music, list)
                            saved = title
                        },
                        inspect = { AudioStatus.RESPONDED },
                    )
                }
            }
        }
        compose.onNodeWithTag("publisher-lists").performClick()
        compose.onNodeWithText("公开合集与系列").assertIsDisplayed()
        compose.onNodeWithText("系列 · 12 个投稿").assertIsDisplayed()
        compose.onNodeWithTag("save-collection").assertDoesNotExist()
        capture("public-lists")
        compose.onNodeWithText("新歌现场").performClick()
        compose.onNodeWithTag("save-collection").performClick()
        assertEquals("新歌现场", saved)
        assertEquals(link.copy(series = true).canonical, input.value)
        capture("public-series")
        compose.onNodeWithTag("back-lists").performClick()
        compose.onNodeWithTag("back-uploads").performClick()
        compose.onNodeWithTag("publisher-switch").assertIsDisplayed()
        assertEquals(publisher.canonical, input.value)
        compose.onNodeWithTag("publisher-lists").performClick()
        compose.onNodeWithText("晚风音乐会").performClick()
        compose.onNodeWithTag("back-lists").assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        assertEquals(BiliLink.Lists(publisher.mid).canonical, input.value)
        compose.onNodeWithTag("back-uploads").assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("publisher-switch").assertIsDisplayed()
        assertEquals(publisher.canonical, input.value)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h640dp-xhdpi")
    fun savesAndRenamesSearchesAndCanRemoveThemWithoutTriggeringANewSearch() {
        val first = "周杰伦 最伟大的作品"
        val initial = requireNotNull(SearchBookmark.from("https://music.163.com/playlist?id=55", SearchSource.ALL, "晚风里的歌"))
        val state = mutableStateOf(SearchUiState(first, SearchSource.BILIBILI, bookmarks = listOf(initial)))
        val opens = mutableListOf<SearchBookmark>()
        val actions = BookmarkActions(
            open = {
                opens += it
                state.value = state.value.copy(query = it.query, source = it.source)
            },
            update = { item, remove ->
                val rest = state.value.bookmarks.filterNot { it.key == item.key }
                state.value = state.value.copy(bookmarks = if (remove) rest else listOf(item) + rest)
                true
            },
        )
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.SEARCH) {
                    SearchScreen(
                        state = state.value, searchState = SearchState.Idle, bookmarkActions = actions,
                        downloadStates = emptyMap(), favorites = emptySet(), recommendations = emptyList(),
                        onFavorite = {}, onAdd = {}, onQueryChange = {}, onClearQuery = {}, onSourceChange = {},
                        onRequestLocalPermission = {}, onPlay = { _, _ -> error("unexpected playback") },
                        onHistorySelected = {}, onClearHistory = {}, onLoadMore = {}, onRetry = {},
                        inspect = { AudioStatus.RESPONDED },
                    )
                }
            }
        }
        compose.onNodeWithTag("inspect-results").assertIsDisplayed()
        compose.onNodeWithTag("bookmark-search").performClick()
        compose.onNodeWithTag("bookmark-name").performTextReplacement("周杰伦新歌")
        compose.onNodeWithTag("bookmark-save").performClick()
        compose.runOnIdle { state.value = state.value.copy(query = "", source = SearchSource.ALL) }
        compose.onNodeWithText("周杰伦新歌").assertIsDisplayed()
        capture("bookmarks")
        compose.onNodeWithTag("manage-bookmarks").performClick()
        compose.onNodeWithText("周杰伦新歌").performClick()
        compose.onNodeWithTag("bookmark-name").performTextReplacement("周董的歌")
        compose.onNodeWithTag("bookmark-save").performClick()
        compose.onNodeWithText("周董的歌").assertIsDisplayed()
        compose.onNodeWithText(initial.name).performClick()
        compose.onNodeWithTag("bookmark-remove").performClick()
        compose.onNodeWithText(initial.name).assertDoesNotExist()
        assertTrue(opens.isEmpty())
        compose.onNodeWithTag("manage-bookmarks").performClick()
        compose.onNodeWithText("周董的歌").performClick()
        compose.onNodeWithContentDescription("编辑常用搜索").assertIsDisplayed()
        assertEquals(first, opens.single().query)
        assertEquals(SearchSource.BILIBILI, state.value.source)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h640dp-xhdpi")
    fun checkingFromTheArtistSheetRetainsTheFilterAndUsesNoOtherArtists() {
        val selected = BiliCatalog.matches("周杰伦").map { it.track }
        val checks = mutableListOf<Track>()
        var saved = ""
        val callbacks = CatalogChecks(
            inspect = {
                checks.add(it)
                AudioStatus.FAILED
            },
            findVersions = { _, _ -> flowOf() },
            save = { name, _ -> saved = name },
        )
        compose.setContent {
            FreeMusicTheme {
                BiliCollection(
                    null,
                    false,
                    emptySet(),
                    {},
                    {},
                    { _, _ -> error("unexpected playback") },
                    {},
                    checks = callbacks,
                )
            }
        }
        compose.onNodeWithTag("bili-artist-周杰伦").performClick()
        compose.onNodeWithTag("inspect-catalog").assertIsDisplayed()
        assertTrue(checks.isEmpty())
        capture("artist-review")
        compose.onNodeWithTag("inspect-catalog").performClick()
        compose.onNodeWithText("0 / 6 首音频已响应").assertIsDisplayed()
        compose.onNodeWithTag("save-checked").assertDoesNotExist()
        assertEquals(selected.take(6), checks)
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("说好不哭").assertIsDisplayed()
        assertTrue(saved.isEmpty())
    }

    @Test
    fun expandedCloudPlaylistPreservesNameAndShowsRetryWithoutLosingRows() {
        val query = "https://music.163.com/playlist?id=57"
        val cloud = CloudProgress(query, 1, "晚风里的歌", failed = true)
        var clicked = 0
        var saved = ""
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.SEARCH) {
                    SearchScreen(
                        state = SearchUiState(query, SearchSource.NETEASE),
                        searchState = SearchState.Results(songs.take(3), true, 57L, cloud),
                        downloadStates = emptyMap(), favorites = emptySet(), recommendations = emptyList(),
                        onFavorite = {}, onAdd = {}, onQueryChange = {}, onClearQuery = {}, onSourceChange = {},
                        onRequestLocalPermission = {}, onPlay = { _, _ -> }, onHistorySelected = {},
                        onClearHistory = {}, onLoadMore = { clicked++ }, onRetry = {},
                        onSaveCollection = { title, _ -> saved = title },
                        inspect = { AudioStatus.RESPONDED },
                    )
                }
            }
        }
        compose.onNodeWithText(songs[0].title).assertIsDisplayed()
        compose.onNodeWithText("晚风里的歌").assertIsDisplayed()
        compose.onNodeWithTag("save-collection").performClick()
        assertEquals(cloud.name, saved)
        compose.onNodeWithText("加载失败，点此重试").performClick()
        assertEquals(1, clicked)
        capture("cloud-retry")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h568dp-xhdpi")
    fun smallPhoneCanPlayCheckedSongsAcrossGroups() {
        val all = (songs + songs.map { it.copy(id = it.id + "0") } + songs.map { it.copy(id = it.id + "1") }).distinctBy { it.id }
        var played = emptyList<Track>()
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.LIBRARY) {
                    AudioCheckScreen(
                        all,
                        inspect = { if (it == all[0] || it == all[6]) AudioStatus.RESPONDED else AudioStatus.UNAVAILABLE },
                        play = { _, queue -> played = queue },
                        close = {},
                        save = {},
                    )
                }
            }
        }
        compose.onNodeWithText("1 / 6 首音频已响应").assertIsDisplayed()
        capture("review-small")
        compose.onNodeWithTag("check-list").performScrollToKey("check-pages")
        compose.onNodeWithTag("check-batch").performClick()
        compose.onNodeWithText("2 / ${all.size} 首音频已响应").assertIsDisplayed()
        compose.onNodeWithTag("check-filter").performClick()
        compose.onNodeWithText("返回分组").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").assertIsDisplayed()
        capture("review-small-filtered")
        compose.onNodeWithTag("play-checked").performClick()
        assertEquals(listOf(all[0], all[6]), played)
    }
}
