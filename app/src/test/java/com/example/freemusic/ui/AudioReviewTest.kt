package com.example.freemusic.ui

import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.Track
import com.example.freemusic.localTrack
import com.example.freemusic.onlineTrack
import com.example.freemusic.ui.search.AudioReview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AudioReviewTest {
    private val songs = BiliCatalog.tracks.take(41)
    private val other = onlineTrack("netease-1").copy(streamUrl = "cloudmusic://song/1/180000")

    @Test
    fun onlyKnownOnlineTracksAreCheckedOnceAndPlaybackKeepsOriginalOrder() = runTest {
        val review = AudioReview(listOf(localTrack("private"), onlineTrack("unknown")) + songs + songs)
        assertEquals(songs, review.songs)
        val calls = mutableListOf<Track>()
        suspend fun scan() = review.run(checkNotNull(review.request)) {
            calls.add(it)
            delay(if (it == songs[0]) 40 else 1)
            if (it == songs[1]) AudioStatus.UNAVAILABLE else AudioStatus.RESPONDED
        }
        scan()
        assertNull(review.request)
        assertEquals(6, calls.size)
        review.visit(6, continuous = true)
        scan()
        assertEquals(36, calls.size)
        assertEquals(36, review.checked)
        assertEquals(30, review.start)
        assertEquals(songs.take(36) - songs[1], review.ready)
        review.visit(0)
        assertNull(review.request)
        review.visit(36)
        scan()
        assertEquals(songs - songs[1], review.ready)
        assertEquals(songs.size, calls.toSet().size)
        assertEquals(songs.size, calls.size)
    }

    @Test
    fun choosingAndUndoingAlternativeIsLocalToReviewAndDoesNotDuplicateOtherSongs() = runTest {
        val start = songs.take(4)
        val review = AudioReview(start)
        review.run(checkNotNull(review.request)) {
            if (it == start[0] || it == start[2]) AudioStatus.RESPONDED else AudioStatus.FAILED
        }
        review.replace(start[0], other)
        review.replace(start[1], start[2])
        review.replace(start[1], localTrack("private"))
        assertEquals(listOf(start[0], start[2]), review.ready)
        review.replace(start[1], other)
        review.replace(start[3], other)
        assertEquals(listOf(start[0], other, start[2]), review.ready)
        assertTrue(other.id in review.excluded)
        assertEquals(start, review.songs)
        assertEquals(mapOf("哔哩哔哩" to mapOf(AudioStatus.RESPONDED to 2, AudioStatus.FAILED to 2)), review.summary())
        review.retry()
        review.run(checkNotNull(review.request)) { AudioStatus.RESPONDED }
        assertEquals(listOf(start[0], other, start[2], start[3]), review.ready)
        review.undo(start[1])
        assertEquals(AudioStatus.FAILED, review.status(start[1]))
        assertEquals(listOf(start[0], start[2], start[3]), review.ready)
        assertFalse(other.id in review.excluded)
    }

    @Test
    fun aLimitedPlatformPausesContinuousGroupsAndAThrownLookupDoesNotCancelTheList() = runTest {
        val review = AudioReview(songs.take(4) + other + songs.drop(4))
        review.visit(0, continuous = true)
        val called = mutableListOf<Track>()
        review.run(checkNotNull(review.request)) {
            called += it
            when (it) {
                songs[0] -> error("provider unavailable")
                songs[1] -> AudioStatus.LIMITED
                else -> AudioStatus.RESPONDED
            }
        }
        assertEquals(listOf(songs[0], songs[1], other), called)
        assertEquals(3, review.checked)
        assertTrue(review.limited)
        assertEquals(3, review.remaining)
        assertEquals(mapOf(AudioStatus.RESPONDED to 1), review.summary()["网易云音乐"])
        assertNull(review.request)
        assertEquals(AudioStatus.FAILED, review.status(songs[0]))
        assertEquals(AudioStatus.LIMITED, review.status(songs[1]))
        assertEquals(listOf(other), review.ready)
        review.visit(0)
        assertFalse(review.limited)
        review.run(checkNotNull(review.request)) { AudioStatus.RESPONDED }
        assertEquals(6, review.checked)
    }

    @Test
    fun resumeSkipsFinishedSlotsAndStaleRepliesCannotOverwriteNewResults() = runTest {
        val review = AudioReview(songs)
        val old = checkNotNull(review.request)
        val previous = mutableListOf<Track>()
        val scan = launch {
            review.run(old) {
                previous += it
                if (it != songs[0]) delay(1000)
                AudioStatus.UNAVAILABLE
            }
        }
        runCurrent()
        assertEquals(1, review.checked)
        review.stop()
        review.visit(0)
        val resumed = mutableListOf<Track>()
        review.run(checkNotNull(review.request)) {
            resumed += it
            AudioStatus.RESPONDED
        }
        scan.join()
        assertEquals(songs.take(3), previous)
        assertEquals(songs.subList(1, 6), resumed)
        assertEquals(resumed, review.ready)
        assertNull(review.request)
    }
}
