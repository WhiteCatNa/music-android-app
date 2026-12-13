package com.example.freemusic.data

import android.app.Application
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.example.freemusic.player.PlaybackCompletion
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@androidx.annotation.OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class PlaybackCompletionTest {
    private val finished = mutableListOf<String>()
    private var time = 0L
    private val listener = PlaybackCompletion({ time }) { id, _, _ -> finished += id }
    private val player = mockk<Player>(relaxed = true)
    private val events = mockk<Player.Events>()
    private val first = item("1")
    private val next = item("2")

    private fun item(id: String) = MediaItem.Builder().setMediaId(id).setUri("cloudmusic://song/$id/100000").build()

    private fun at(item: MediaItem, ms: Long) = Player.PositionInfo(null, 0, item, null, 0, ms, ms, C.INDEX_UNSET, C.INDEX_UNSET)

    private fun update(song: MediaItem, ms: Long, play: Boolean = true, end: Boolean = false) {
        every { player.currentMediaItem } returns song
        every { player.currentPosition } returns ms
        every { player.duration } returns 100_000L
        every { player.isPlaying } returns (play && !end)
        every { player.playerError } returns null
        every { player.playbackState } returns if (end) Player.STATE_ENDED else Player.STATE_READY
        listener.onEvents(player, events)
    }

    @Test
    fun automaticTransitionAndNaturalEndEachRecordOnceEvenWithPauses() {
        update(first, 0)
        time = 40_000
        update(first, time, play = false)
        time += 60_000
        update(first, 40_000)
        time += 60_000
        listener.onPositionDiscontinuity(at(first, 100_000), at(next, 0), Player.DISCONTINUITY_REASON_AUTO_TRANSITION)
        update(next, 0)
        time += 100_000
        update(next, 100_000, end = true)
        update(next, 100_000, end = true)
        assertEquals(listOf("1", "2"), finished)
    }

    @Test
    fun seekingToEndAndResumingMidTrackNeverCountAsFullPlay() {
        update(first, 0)
        time = 20_000
        listener.onPositionDiscontinuity(at(first, time), at(first, 90_000), Player.DISCONTINUITY_REASON_SEEK)
        update(first, 90_000)
        time += 100_000
        update(first, 100_000, end = true)
        listener.onPositionDiscontinuity(at(first, 100_000), at(next, 20_000), Player.DISCONTINUITY_REASON_SEEK)
        update(next, 20_000)
        time += 100_000
        update(next, 100_000, end = true)
        assertEquals(emptyList<String>(), finished)
    }

    @Test
    fun timerAtNaturalBoundaryCountsButTimedPauseBeforeTheEndDoesNot() {
        update(first, 0)
        time = 40_000
        listener.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        update(first, time, play = false)
        assertEquals(emptyList<String>(), finished)
        update(first, time)
        time += 60_000
        listener.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM)
        update(first, 100_000, play = false)
        listener.onPositionDiscontinuity(at(first, 100_000), at(next, 0), Player.DISCONTINUITY_REASON_AUTO_TRANSITION)
        assertEquals(listOf("1"), finished)
    }

    @Test
    fun earlyEndTimeSpentBufferingAndLocalFilesDoNotCount() {
        update(first, 0)
        time = 20_000
        update(first, 20_000, play = false)
        time += 100_000
        update(first, 100_000, end = true)
        listener.onPositionDiscontinuity(at(first, 100_000), at(next, 0), Player.DISCONTINUITY_REASON_SEEK)
        update(next, 0)
        time += 100_000
        update(next, 30_000, end = true)
        val local = first.buildUpon().setUri("content://media/audio/1").build()
        listener.onPositionDiscontinuity(at(next, 30_000), at(local, 0), Player.DISCONTINUITY_REASON_SEEK)
        update(local, 0)
        time += 100_000
        update(local, 100_000, end = true)
        assertEquals(emptyList<String>(), finished)
    }
}
