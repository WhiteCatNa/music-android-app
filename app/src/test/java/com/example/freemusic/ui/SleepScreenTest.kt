package com.example.freemusic.ui

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.example.freemusic.domain.model.PlayerState
import com.example.freemusic.player.PlaybackTimer
import com.example.freemusic.player.SleepPlan
import com.example.freemusic.ui.navigation.Destination
import com.example.freemusic.ui.player.PlayerScreen
import com.example.freemusic.ui.player.TimerOptions
import com.example.freemusic.ui.theme.FreeMusicTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "zh-rCN-w320dp-h568dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SleepScreenTest : MusicScreenFixture() {
    @Test
    fun compactPlayerCanSwitchFromMinutesToSongEndAndCancelWithoutTouchingPlayback() {
        val state = PlayerState(currentTrack = tracks.first(), queue = tracks, currentIndex = 0, durationMs = 180_000)
        val timer = mockk<PlaybackTimer>()
        val plan = MutableStateFlow<SleepPlan>(SleepPlan.Off)
        every { timer.plan } returns plan
        every { timer.start(30) } answers {
            plan.value = SleepPlan.Timed(SystemClock.elapsedRealtime() + 1_800_000)
            true
        }
        every { timer.afterTrack(tracks.first().id) } answers {
            plan.value = SleepPlan.AfterTrack(tracks.first().id)
            true
        }
        every { timer.cancel() } answers { plan.value = SleepPlan.Off }
        compose.setContent {
            FreeMusicTheme {
                WithNavigation(Destination.PLAYER) {
                    PlayerScreen(
                        playerState = state, downloadState = null, isFavorite = false,
                        onPlayPause = { error("unexpected pause") }, onNext = {}, onPrevious = {}, onSeekToFraction = {},
                        onToggleShuffle = {}, onCycleRepeat = {}, onToggleFavorite = {}, onDownload = {},
                        onAdd = {}, onCancel = {}, onRemove = {}, onDeleteDownload = {}, onQueueItemSelected = {},
                        timer = timer,
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("定时暂停").assertIsDisplayed().performClick()
        compose.onNodeWithTag("timer-30").performClick()
        compose.onNodeWithTag("sleep-timer").assertIsDisplayed()
        capture("timer-player")
        compose.onNodeWithTag("sleep-timer").performClick()
        compose.onNodeWithTag("timer-track").performScrollTo().performClick()
        compose.onNodeWithText("曲终").assertIsDisplayed()
        compose.onNodeWithTag("sleep-timer").performClick()
        compose.onNodeWithTag("timer-cancel").performScrollTo().performClick()
        compose.onNodeWithContentDescription("定时暂停").assertIsDisplayed()
        assertEquals(SleepPlan.Off, plan.value)
        verify(exactly = 1) { timer.start(30) }
        verify(exactly = 1) { timer.afterTrack(tracks.first().id) }
        verify(exactly = 1) { timer.cancel() }
    }

    @Test
    fun timerControlsRemainScrollableWithLargeText() {
        var selected: Int? = 0
        compose.setContent {
            FreeMusicTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.4f)) {
                    TimerOptions("还剩 19:55", active = true, failed = false) { selected = it }
                }
            }
        }
        compose.onNodeWithText("定时暂停").assertIsDisplayed()
        compose.onNodeWithText("10 分钟").performClick()
        assertEquals(10, selected)
        compose.onNodeWithText("60 分钟").performClick()
        assertEquals(60, selected)
        compose.onNodeWithText("播完这首").performScrollTo().performClick()
        assertEquals(0, selected)
        compose.onNodeWithTag("timer-cancel").performScrollTo().performClick()
        assertEquals(null, selected)
        capture("timer-options")
    }
}
