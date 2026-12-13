package com.example.freemusic

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.core.net.toUri
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.lifecycle.Lifecycle
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.freemusic.data.SampleMusicRepository
import com.example.freemusic.data.local.FreeMusicDatabase
import com.example.freemusic.data.local.entity.DownloadEntity
import com.example.freemusic.data.local.toEntity
import com.example.freemusic.data.repository.RoomLibraryRepository
import com.example.freemusic.di.ApplicationScope
import com.example.freemusic.domain.model.DownloadStatus
import com.example.freemusic.domain.model.SearchBookmark
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.TrackSource
import com.example.freemusic.player.PlaybackService
import com.example.freemusic.player.PlaybackStore
import com.example.freemusic.player.PlaybackTimer
import com.example.freemusic.player.PlayerConnection
import com.example.freemusic.player.SleepPlan
import com.example.freemusic.settings.SearchHistoryStore
import com.example.freemusic.settings.SettingsRepository
import com.example.freemusic.settings.ThemeMode
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject

@HiltAndroidTest
class AppLaunchTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    // Hilt 为不同用例建立各自的应用作用域。关闭 Activity 后要释放旧控制器，避免并发写同一个历史库。
    @get:Rule(order = 1)
    val playbackLifecycle: ExternalResource = object : ExternalResource() {
        override fun after() = releasePlayback()
    }

    @get:Rule(order = 2)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    @ApplicationScope
    lateinit var appScope: CoroutineScope

    private fun releasePlayback() {
        if (!::appScope.isInitialized) return
        val runner = InstrumentationRegistry.getInstrumentation()
        val context = runner.targetContext
        runner.runOnMainSync { if (player.state.value.isPlaying) player.pause() }
        runBlocking { withTimeout(WAIT_TIMEOUT_MS) { appScope.coroutineContext.job.cancelAndJoin() } }
        context.stopService(android.content.Intent(context, PlaybackService::class.java))
        runner.waitForIdleSync()
        database.close()
    }

    @Inject lateinit var player: PlayerConnection

    @Inject lateinit var savedPlayback: PlaybackStore

    @Inject lateinit var timer: PlaybackTimer

    @Inject lateinit var database: FreeMusicDatabase

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var searches: SearchHistoryStore

    @Before
    fun setUp() = hiltRule.inject()

    @Test
    fun homeScreenShowsNavigationAndPrimaryAction() {
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            composeRule.onAllNodes(hasTestTag("home-play")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home-play").assertIsDisplayed()
        composeRule.onNodeWithText("首页").assertIsDisplayed()
        composeRule.onNodeWithText("搜索").assertIsDisplayed()
        composeRule.onNodeWithText("资料库").assertIsDisplayed()
        composeRule.onNodeWithText("播放").assertIsDisplayed()
    }

    @Test
    fun biliCatalogOpensWithoutStartingPlayback() {
        composeRule.onNodeWithTag("bili-collection").performClick()
        composeRule.onNodeWithTag("bili-library").assertIsDisplayed()
        composeRule.onNodeWithTag("bili-artist-周杰伦").performClick()
        composeRule.onNodeWithText("说好不哭").assertIsDisplayed()
        composeRule.onNodeWithTag("bili-artist-邓紫棋").performClick()
        composeRule.onNodeWithText("平行世界").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("关闭曲目列表").performClick()
        composeRule.onNodeWithTag("bili-collection").assertIsDisplayed()
    }

    @Test
    fun homeShortcutGoesStraightToFavorites() {
        composeRule.onNodeWithText("我喜欢").performClick()
        composeRule.onNodeWithText("收藏").assertIsSelected()
    }

    @Test
    fun tappingTrackShowsMiniPlayer() {
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            composeRule.onAllNodes(hasTestTag("home-play")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home-play").performClick()
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            composeRule.onAllNodes(hasTestTag("mini-player")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("mini-player").assertIsDisplayed()
    }

    @Test
    fun repeatedPlayUsesDeviceSqliteAndKeepsOneHistoryRow() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(composeRule.activity.applicationContext, FreeMusicDatabase::class.java).build()
        try {
            val library = RoomLibraryRepository(db, Dispatchers.IO)
            val track = requireNotNull(SampleMusicRepository().getTrack("mozart-violin-3"))
            repeat(2) { library.recordPlayback(track) }
            assertEquals(2, db.playHistoryDao().find(track.id)?.playCount)
            assertEquals(listOf(track.id), db.playHistoryDao().observeRecent(10).first().map { it.id })
        } finally {
            db.close()
        }
    }

    @Test
    fun rapidSelectionsPlayLastRequestedTrack() {
        val audio = File.createTempFile("selection", ".wav", composeRule.activity.cacheDir)
        writeSilence(audio)
        val tracks = listOf("A", "B", "C").map { name ->
            Track(
                id = "${audio.name}-$name",
                title = name,
                artist = "设备测试",
                album = "队列",
                durationMs = 10_000,
                streamUrl = audio.toUri().toString(),
                artworkUrl = "",
                licenseName = "测试音频",
                licenseUrl = "",
                downloadAllowed = false,
                source = TrackSource.LOCAL,
            )
        }
        try {
            // 等首页完成首次布局后再连续点播，三个请求仍在同一帧发出。
            composeRule.runOnIdle { tracks.forEach { player.play(it, tracks) } }
            val playing = runBlocking {
                withTimeout(WAIT_TIMEOUT_MS) {
                    player.state.first { it.currentTrack in tracks && it.isPlaying && !it.isBuffering && it.positionMs > 0L }
                }
            }
            assertEquals(tracks.last(), playing.currentTrack)
            assertEquals(2, playing.currentIndex)
        } finally {
            composeRule.runOnUiThread { player.pause() }
            audio.delete()
        }
    }

    @Test
    fun downloadedAudioPlaysOfflineAndAppendingDoesNotInterruptIt() = runBlocking {
        val file = File.createTempFile("download", ".wav", composeRule.activity.cacheDir)
        writeSilence(file)
        val track = requireNotNull(SampleMusicRepository().getTrack("mozart-violin-3")).copy(
            id = file.name,
            streamUrl = "https://example.invalid/${file.name}",
            artworkUrl = "",
            durationMs = 10_000,
        )
        val next = track.copy(id = "${file.name}-next", streamUrl = file.toUri().toString(), source = TrackSource.LOCAL)
        val bytes = file.length()
        try {
            database.trackDao().upsert(track.toEntity())
            database.downloadDao().upsert(DownloadEntity(track.id, DownloadStatus.COMPLETED, 100, file.absolutePath, bytes, bytes, 1))
            composeRule.runOnIdle { player.play(track, listOf(track)) }
            withTimeout(WAIT_TIMEOUT_MS) {
                val initial = player.state.first {
                    it.currentTrack == track && it.isPlaying && !it.isBuffering && it.positionMs > 0
                }
                assertEquals(true, append(next))
                assertEquals(false, append(next))
                val updated = player.state.first { it.queue.size == 2 && it.positionMs > initial.positionMs }
                assertEquals(listOf(track, next), updated.queue)
                assertEquals(track, updated.currentTrack)
            }
        } finally {
            composeRule.runOnUiThread { player.pause() }
            database.downloadDao().delete(track.id)
            file.delete()
        }
        Unit
    }

    @Test
    fun replaceAFailedTrackLeavesItsNeighboursIntactAndIgnoresAStaleChoice() = runBlocking {
        val audio = File.createTempFile("replacement", ".wav", composeRule.activity.cacheDir)
        writeSilence(audio, seconds = 30)
        val version = requireNotNull(SampleMusicRepository().getTrack("mozart-violin-3")).copy(
            id = audio.name,
            streamUrl = audio.toUri().toString(),
            source = TrackSource.LOCAL,
            artworkUrl = "",
            durationMs = 30_000,
        )
        val missing = version.copy(id = "missing-${audio.name}", streamUrl = File(audio.path + ".missing").toUri().toString())
        val before = version.copy(id = "before-${audio.name}")
        val after = version.copy(id = "after-${audio.name}")
        try {
            composeRule.runOnIdle { player.play(missing, listOf(before, missing, after)) }
            withTimeout(WAIT_TIMEOUT_MS) { player.state.first { it.currentTrack == missing && it.failure != null } }
            composeRule.runOnUiThread { player.replaceCurrent(missing.id, version) }
            val fixed = withTimeout(WAIT_TIMEOUT_MS) {
                player.state.first { it.currentTrack == version && it.positionMs > 0 && it.isPlaying && !it.isBuffering }
            }
            assertEquals(null, fixed.failure)
            assertEquals(1, fixed.currentIndex)
            assertEquals(listOf(before, version, after), fixed.queue)
            composeRule.runOnUiThread {
                player.replaceCurrent(missing.id, version.copy(id = "stale"))
                player.replaceCurrent(version.id, before)
                player.skipNext()
            }
            val next = withTimeout(WAIT_TIMEOUT_MS) {
                player.state.first { it.currentTrack == after && it.isPlaying && it.positionMs > 0 }
            }
            assertEquals(listOf(before, version, after), next.queue)
            withTimeout(WAIT_TIMEOUT_MS) {
                database.playHistoryDao().observeRecent(10).first { list -> list.any { it.id == after.id } }
            }
            assertEquals(1, database.playHistoryDao().find(version.id)?.playCount)
            assertEquals(1, database.playHistoryDao().find(after.id)?.playCount)
            assertEquals(null, database.playHistoryDao().find(missing.id))
        } finally {
            composeRule.runOnUiThread { player.pause() }
            audio.delete()
        }
        Unit
    }

    @Test
    fun missingSourceCanBeSkippedAndNextTrackContinuesInBackground() = runBlocking {
        val audio = File.createTempFile("recovery", ".wav", composeRule.activity.cacheDir)
        writeSilence(audio, seconds = 30)
        val next = requireNotNull(SampleMusicRepository().getTrack("mozart-violin-3")).copy(
            id = audio.name,
            streamUrl = audio.toUri().toString(),
            source = TrackSource.LOCAL,
            artworkUrl = "",
            durationMs = 30_000,
        )
        val missing = next.copy(id = "missing-${audio.name}", streamUrl = File(audio.path + ".missing").toUri().toString())
        val scenario = composeRule.activityRule.scenario
        try {
            composeRule.waitUntil(timeoutMillis = 30_000) {
                composeRule.onAllNodes(hasTestTag("home-play")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.runOnUiThread { player.play(missing, listOf(missing, next)) }
            val unavailable = hasText(composeRule.activity.getString(R.string.error_playback_source_unavailable))
            val failure = hasText(composeRule.activity.getString(R.string.error_playback))
            composeRule.waitUntil(timeoutMillis = 30_000) {
                composeRule.onAllNodes(unavailable or failure).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.runOnUiThread { player.skipNext() }
            withTimeout(WAIT_TIMEOUT_MS) {
                player.state.first { it.currentTrack == next && it.positionMs > 0 && it.isPlaying }
            }
            scenario.moveToState(Lifecycle.State.CREATED)
            val stoppedAt = player.state.value.positionMs
            withTimeout(WAIT_TIMEOUT_MS) {
                player.state.first { it.currentTrack == next && it.positionMs >= stoppedAt + 1_000 && it.isPlaying }
            }
        } finally {
            scenario.moveToState(Lifecycle.State.RESUMED)
            composeRule.runOnUiThread { player.pause() }
            audio.delete()
        }
        Unit
    }

    @Test
    fun afterTrackTimerStopsBackgroundPlaybackBeforeTheNextSongAndCanResume() = runBlocking {
        val file = File.createTempFile("sleep", ".wav", composeRule.activity.cacheDir)
        writeSilence(file, seconds = 24)
        val first = requireNotNull(SampleMusicRepository().getTrack("mozart-violin-3")).copy(
            id = file.name,
            streamUrl = file.toUri().toString(),
            source = TrackSource.LOCAL,
            artworkUrl = "",
            durationMs = 24_000,
        )
        val second = first.copy(id = "second-${file.name}", title = "下一首")
        val queue = listOf(first, second)
        val scenario = composeRule.activityRule.scenario
        try {
            composeRule.runOnIdle { player.play(first, queue) }
            withTimeout(30_000L) { player.state.first { it.isPlaying && it.currentTrack == first && it.positionMs > 0 } }
            composeRule.runOnUiThread {
                assertEquals(true, timer.start(20))
                assertEquals(true, timer.afterTrack(first.id))
                player.seekTo(16_000L)
            }
            scenario.moveToState(Lifecycle.State.CREATED)
            withTimeout(30_000L) {
                timer.plan.first { it == SleepPlan.Off }
                val stopped = player.state.first { !it.isPlaying || it.currentTrack == second }
                assertEquals(false, stopped.isPlaying)
                assertEquals(queue, stopped.queue)
                assertEquals(null, stopped.failure)
            }
            composeRule.runOnUiThread { player.togglePlayPause() }
            withTimeout(20_000L) { player.state.first { it.isPlaying && it.currentTrack == second && it.positionMs > 0 } }
        } finally {
            scenario.moveToState(Lifecycle.State.RESUMED)
            composeRule.runOnUiThread {
                timer.cancel()
                player.pause()
            }
            file.delete()
        }
        Unit
    }

    private suspend fun append(track: Track): Boolean {
        val result = CompletableDeferred<Boolean>()
        composeRule.runOnUiThread { player.append(track) { result.complete(it) } }
        return result.await()
    }

    // 单声道 16 位 PCM。由 Media3 解码并推进时钟，无需联网或读取设备曲库。
    private fun writeSilence(file: File, seconds: Int = 10) {
        val sampleRate = 22_050
        val size = sampleRate * 2 * seconds
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + size)
            put("WAVEfmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(size)
        }
        file.outputStream().use {
            it.write(header.array())
            it.write(ByteArray(size))
        }
    }

    @Test
    fun searchScreenShowsSourceTabs() {
        composeRule.onNodeWithText("搜索").performClick()
        composeRule.onNodeWithTag("source-tabs").assertIsDisplayed()
        composeRule.onNodeWithText("全部").assertIsDisplayed()
        composeRule.onNodeWithText("在线").assertIsDisplayed()
        composeRule.onNodeWithText("B 站").assertIsDisplayed()
        composeRule.onNodeWithText("网易云").assertIsDisplayed()
        composeRule.onNodeWithText("本地").assertIsDisplayed()
    }

    @Test
    fun searchOutsideBiliCollection() {
        composeRule.onNodeWithText("搜索").performClick()
        composeRule.onNodeWithText("B 站").performClick()
        composeRule.onNodeWithTag("search-input").performTextInput("Ocean")
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            composeRule.onAllNodesWithText("Ocean Studio", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Ocean Studio", substring = true).assertIsDisplayed()
    }

    /** 防抖生效时，输入过程中不应该每敲一个字就刷新一次结果列表。 */
    @Test
    fun searchDebouncesInputBeforeShowingResults() {
        composeRule.onNodeWithText("搜索").performClick()
        composeRule.onNodeWithTag("search-input").performTextInput("Mozart")

        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            composeRule.onAllNodesWithText("Wolfgang Amadeus Mozart", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun selectingCloudMusicDoesNotShowBiliResults() {
        composeRule.onNodeWithText("搜索").performClick()
        composeRule.onNodeWithText("网易云").performClick()
        composeRule.onNodeWithTag("search-input").performTextInput("Ocean")
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            composeRule.onAllNodesWithText("Ocean Song", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Ocean Song", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Ocean Studio", substring = true).assertDoesNotExist()
    }

    @Test
    fun receivingSharedTextOpensOnlyTheRequestedSongAndLeavesPlaybackAlone() = runBlocking {
        val activity = composeRule.activity
        val audio = File.createTempFile("share", ".wav", activity.cacheDir)
        writeSilence(audio, seconds = 60)
        val current = requireNotNull(SampleMusicRepository().getTrack("mozart-violin-3")).copy(
            id = audio.name,
            streamUrl = audio.toUri().toString(),
            source = TrackSource.LOCAL,
            artworkUrl = "",
            durationMs = 60_000,
        )
        val queue = listOf(current, current.copy(id = "after-${current.id}"))
        val intent = android.content.Intent(activity, MainActivity::class.java).apply {
            action = android.content.Intent.ACTION_SEND
            type = "text/plain"
            addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val shared = android.text.SpannableString("分享歌曲 https://music.163.com/#/song?id=123&userid=88 （来自网易云音乐）")
            putExtra(android.content.Intent.EXTRA_TEXT, shared as CharSequence)
        }
        try {
            composeRule.runOnIdle { player.play(current, queue) }
            val before = withTimeout(WAIT_TIMEOUT_MS) {
                player.state.first { it.currentTrack == current && it.isPlaying && !it.isBuffering && it.positionMs > 0L }
            }
            composeRule.runOnUiThread { activity.startActivity(intent) }
            composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
                composeRule.onAllNodesWithText("Ocean Song").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("https://music.163.com/song?id=123").assertExists()
            val after = withTimeout(WAIT_TIMEOUT_MS) { player.state.first { it.positionMs > before.positionMs && it.isPlaying } }
            assertEquals(current, after.currentTrack)
            assertEquals(queue, after.queue)
        } finally {
            composeRule.runOnUiThread { player.pause() }
            audio.delete()
        }
        Unit
    }

    @Test
    fun sharedSongCanBeCheckedInPlaceAndClosedWithoutChangingPlayback() {
        composeRule.onNodeWithText("搜索").performClick()
        composeRule.onNodeWithTag("search-input").performTextInput("https://music.163.com/#/song?id=123&userid=88")
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            composeRule.onAllNodesWithText("Ocean Song").fetchSemanticsNodes().isNotEmpty()
        }
        val queue = restoredQueue()
        composeRule.onNodeWithTag("inspect-results").performClick()
        composeRule.onNodeWithText("1 / 1 首音频已响应").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithText("Ocean Song").assertIsDisplayed()
        assertEquals(queue, player.state.value.queue)
    }

    // 覆盖更新和连续跑用例时，控制器可能正在异步恢复上一次的队列。等到恢复结束后再比较。
    private fun restoredQueue(): List<Track> = runBlocking {
        val expected = savedPlayback.restore()?.queue.orEmpty()
        withTimeout(30_000L) { player.state.first { it.queue == expected } }
        expected
    }

    private fun waitForText(value: String) {
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            composeRule.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun artistCheckUsesOnlySelectedSongsAndCanReturnWithoutPlayback() {
        val queue = restoredQueue()
        composeRule.onNodeWithTag("bili-collection").performClick()
        composeRule.onNodeWithTag("bili-artist-周杰伦").performClick()
        composeRule.onNodeWithTag("inspect-catalog").performClick()
        waitForText("1 / 6 首音频已响应")
        composeRule.onNodeWithTag("check-filter").performClick()
        composeRule.onNodeWithText("最伟大的作品").assertIsDisplayed()
        composeRule.onNodeWithText("说好不哭").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithText("说好不哭").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("关闭曲目列表").performClick()
        assertEquals(queue, player.state.value.queue)
    }

    @Test
    fun cloudPlaylistExpandsAndChecksAcrossGroupsOnDevice() {
        val queue = restoredQueue()
        composeRule.onNodeWithText("搜索").performClick()
        composeRule.onNodeWithTag("search-input").performTextInput("https://music.163.com/playlist?id=8877")
        waitForText("周末音乐测试")
        composeRule.onNodeWithTag("load-more-results").performClick()
        waitForText("已载入 7 首候选，仅保存当前列表")
        composeRule.onNodeWithTag("inspect-results").performClick()
        waitForText("1 / 6 首音频已响应")
        composeRule.onNodeWithTag("check-list").performScrollToKey("check-pages")
        composeRule.onNodeWithTag("check-next").performClick()
        waitForText("2 / 7 首音频已响应")
        composeRule.onNodeWithTag("check-filter").performClick()
        composeRule.onNodeWithText("Ocean 123").assertIsDisplayed()
        composeRule.onNodeWithText("Ocean 129").assertIsDisplayed()
        assertEquals(queue, player.state.value.queue)
    }

    @Test
    fun publisherSeriesCanBeOpenedFromSavedSearchWithoutStartingPlayback() {
        val item = requireNotNull(SearchBookmark.from("https://space.bilibili.com/103/lists/88?type=series", SearchSource.ALL))
        val saved = runBlocking { searches.bookmarks.first().find { it.key == item.key } }
        val queue = restoredQueue()
        try {
            composeRule.onNodeWithText("搜索").performClick()
            composeRule.onNodeWithTag("search-input").performTextInput("UID103")
            composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
                composeRule.onAllNodes(hasTestTag("publisher-lists")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("publisher-lists").performClick()
            waitForText("乐队现场测试")
            composeRule.onNodeWithText("乐队现场测试").performClick()
            waitForText("Ocean Studio")
            composeRule.onNodeWithTag("bookmark-search").performClick()
            val settingsBefore = settingsBytes()
            composeRule.onNodeWithTag("bookmark-save").assertIsDisplayed().assertIsEnabled().performClick()
            // 保存操作在 Compose 作用域运行。先让测试时钟推进到对话框关闭、书签图标更新，再读磁盘。
            composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
                composeRule.onAllNodes(hasTestTag("bookmark-save")).fetchSemanticsNodes().isEmpty() &&
                    composeRule.onAllNodes(hasTestTag("bookmark-search") and hasContentDescription("编辑常用搜索"))
                        .fetchSemanticsNodes().isNotEmpty()
            }
            val result = runBlocking { searches.bookmarks.first().singleOrNull { it.key == item.key } }
            assertEquals(item.rename("乐队现场测试"), result)
            assertBookmarkStorageIsSeparate(settingsBefore)
            composeRule.onNodeWithContentDescription("清除输入").performClick()
            waitForText("乐队现场测试")
            composeRule.onNodeWithText("乐队现场测试").performClick()
            waitForText("Ocean Studio")
            composeRule.onNodeWithText("B 站").assertIsSelected()
            composeRule.onNodeWithTag("back-lists").performClick()
            waitForText("公开合集与系列")
            assertEquals(queue, player.state.value.queue)
        } finally {
            runBlocking { searches.updateBookmark(saved ?: item, remove = saved == null) }
        }
    }

    // 不要求模拟器预先清空数据。无论是否已有设置，保存常用搜索都不应改动备份白名单中的文件。
    private fun settingsBytes() = composeRule.activity.applicationContext
        .preferencesDataStoreFile("settings").takeIf { it.isFile }?.readBytes()

    private fun assertBookmarkStorageIsSeparate(settingsBefore: ByteArray?) {
        val context = composeRule.activity.applicationContext
        val saved = context.preferencesDataStoreFile("search_bookmarks").readText()
        assertTrue(saved.contains("乐队现场测试"))
        assertFalse(saved.contains("search_history"))
        assertArrayEquals(settingsBefore, settingsBytes())
    }

    @Test
    fun localSearchExplainsAudioPermission() {
        composeRule.onNodeWithText("搜索").performClick()
        composeRule.onNodeWithText("本地").performClick()
        composeRule.onNodeWithText("允许读取音频").assertIsDisplayed()
    }

    @Test
    fun settingsScreenTogglesThemeMode() {
        composeRule.onNodeWithContentDescription("打开设置").performClick()
        composeRule.onNodeWithTag("settings-list").assertIsDisplayed()

        val initial = runBlocking { settings.settings.first().themeMode }
        val target = if (initial == ThemeMode.LIGHT) ThemeMode.DARK else ThemeMode.LIGHT
        val label = if (target == ThemeMode.LIGHT) "浅色" else "深色"
        try {
            composeRule.onNodeWithText(label).performClick()
            runBlocking { withTimeout(WAIT_TIMEOUT_MS) { settings.settings.first { it.themeMode == target } } }
            composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
                composeRule.onAllNodes(hasText(label) and isSelected()).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText(label).assertIsSelected()
        } finally {
            runBlocking { settings.setThemeMode(initial) }
        }
    }

    private companion object {
        const val WAIT_TIMEOUT_MS = 10_000L
    }
}
