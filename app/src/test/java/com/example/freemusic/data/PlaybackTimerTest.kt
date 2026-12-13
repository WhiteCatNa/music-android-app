package com.example.freemusic.data

import android.app.Application
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.freemusic.player.PlaybackTimer
import com.example.freemusic.player.SleepPlan
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class PlaybackTimerTest {
    private val first = MediaItem.Builder().setMediaId("first").build()
    private val listener = slot<Player.Listener>()
    private val player = mockk<ExoPlayer>(relaxed = true).also {
        every { it.currentMediaItem } returns first
        every { it.addListener(capture(listener)) } returns Unit
        every { it.mediaItemCount } returns 2
        every { it.playbackState } returns Player.STATE_READY
        every { it.playWhenReady } returns true
    }

    @Test
    fun changingTheAlarmInvalidatesThePreviousDeadlineAndPausesOnlyOnce() = runTest {
        val timer = PlaybackTimer(this) { testScheduler.currentTime }
        assertFalse(timer.start(10))
        timer.connect(player)
        assertFalse(timer.start(0))
        assertFalse(timer.start(181))
        assertTrue(timer.start(1))
        advanceTimeBy(15_000L)
        assertTrue(timer.start(2))
        advanceTimeBy(119_999L)
        verify(exactly = 0) { player.pause() }
        assertEquals(1, (timer.plan.value as SleepPlan.Timed).remaining(testScheduler.currentTime))
        advanceTimeBy(1)
        runCurrent()
        assertEquals(SleepPlan.Off, timer.plan.value)
        advanceTimeBy(120_000)
        verify(exactly = 1) { player.pause() }
        verify(exactly = 0) { player.play() }
    }

    @Test
    fun manualPauseKeepsAfterTrackButManualSwitchOrNaturalEndCancelsIt() = runTest {
        val timer = PlaybackTimer(this) { testScheduler.currentTime }
        timer.connect(player)
        assertFalse(timer.afterTrack("stale"))
        assertTrue(timer.afterTrack("first"))
        listener.captured.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        assertEquals(SleepPlan.AfterTrack("first"), timer.plan.value)
        val second = MediaItem.Builder().setMediaId("second").build()
        listener.captured.onMediaItemTransition(second, Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
        assertEquals(SleepPlan.Off, timer.plan.value)
        assertTrue(timer.afterTrack("first"))
        listener.captured.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM)
        assertEquals(SleepPlan.Off, timer.plan.value)
        verify(exactly = 2) { player.pauseAtEndOfMediaItems = true }
        verify(exactly = 2) { player.pauseAtEndOfMediaItems = false }
        verify(exactly = 0) { player.pause() }
    }

    @Test
    fun cancellationAndServiceShutdownClearOnlyThePreviousPlayer() = runTest {
        val timer = PlaybackTimer(this) { testScheduler.currentTime }
        timer.connect(player)
        assertTrue(timer.afterTrack("first"))
        assertTrue(timer.start(1))
        verify(exactly = 1) { player.pauseAtEndOfMediaItems = false }
        timer.cancel()
        advanceTimeBy(80_000L)
        assertTrue(timer.start(2))
        runCurrent()
        timer.disconnect()
        assertFalse(timer.afterTrack("first"))
        advanceTimeBy(180_000L)
        assertEquals(SleepPlan.Off, timer.plan.value)
        verify(exactly = 1) { player.removeListener(listener.captured) }
        verify(exactly = 0) { player.pause() }
    }

    @Test
    fun elapsedDeadlineIsRecheckedAfterSleepAndAnEmptyQueueClearsIt() = runTest {
        var elapsed = 0L
        val timer = PlaybackTimer(this) { elapsed }
        timer.connect(player)
        assertTrue(timer.start(30))
        runCurrent()
        elapsed = 2_000_000L
        listener.captured.onEvents(player, mockk())
        assertEquals(SleepPlan.Off, timer.plan.value)
        verify(exactly = 1) { player.pause() }
        assertTrue(timer.start(15))
        every { player.mediaItemCount } returns 0
        listener.captured.onEvents(player, mockk())
        assertEquals(SleepPlan.Off, timer.plan.value)
        every { player.playbackState } returns Player.STATE_ENDED
        assertFalse(timer.afterTrack("first"))
        assertFalse(timer.start(15))
    }
}
