package com.example.freemusic.domain

import com.example.freemusic.domain.model.AppError
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.BiliPage
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.AudioInspector
import com.example.freemusic.domain.repository.LocalMusicSource
import com.example.freemusic.domain.repository.MusicRepository
import com.example.freemusic.domain.usecase.FindVersions
import com.example.freemusic.domain.usecase.VersionEvent
import com.example.freemusic.localTrack
import com.example.freemusic.onlineTrack
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FindVersionsTest {
    private val music = mockk<MusicRepository>()
    private val local = mockk<LocalMusicSource>()
    private val inspected = mutableListOf<Track>()
    private val source = BiliCatalog.songs.first().track
    private val query = "周杰伦 最伟大的作品"
    private val cloud = onlineTrack("netease-1", source.title, source.artist).copy(streamUrl = "cloudmusic://song/1/307000")
    private val upload = source.copy(id = "other", title = "官方 MV《最偉大的作品》")
    private val finder = FindVersions(music, local) {
        inspected.add(it)
        AudioStatus.RESPONDED
    }

    @Test
    fun filtersDuplicatesCoversAndQueuedSongsAndNeverInspectsLocalFiles() = runTest {
        val phone = localTrack("77", source.title)
        val queued = cloud.copy(id = "queued")
        val related = listOf(queued, cloud, cloud, cloud.copy(id = "cover", title = source.title + "（翻唱）"))
        coEvery { music.searchNetease(query) } returns Outcome.Success(related)
        coEvery { music.searchBili(query, 1) } returns Outcome.Success(BiliPage(listOf(source, upload, upload), false))
        coEvery { local.searchTracks(source.title) } returns listOf(phone, localTrack("78"))
        val events = finder.find(source, setOf(queued.id), true).toList().filterIsInstance<VersionEvent.Candidate>()
        assertEquals(setOf(cloud, upload, phone), events.map { it.track }.toSet())
        assertEquals(setOf(cloud, upload), inspected.toSet())
        assertEquals(2, inspected.size)
        assertEquals(2, events.count { it.status == AudioStatus.RESPONDED })
        assertEquals(null, events.single { it.track.isLocal }.status)
    }

    @Test
    fun failedCatalogDoesNotPreventTryingACuratedTrack() = runTest {
        coEvery { music.searchNetease(query) } returns Outcome.Failure(AppError.Network)
        coEvery { music.searchBili(query, 1) } returns Outcome.Success(BiliPage(listOf(source), false))
        val events = finder.find(cloud, emptySet(), false).toList()
        assertTrue(VersionEvent.SearchFailed in events)
        assertTrue(VersionEvent.Candidate(source, AudioStatus.RESPONDED) in events)
        assertEquals(listOf(source), inspected)
        coVerify(exactly = 0) { local.searchTracks(any(), any()) }
    }

    @Test
    fun localSourcesAndLinksAreNeverUsedAsOnlineQueries() = runTest {
        for (track in listOf(localTrack("77", "private"), source.copy(title = "https://example.org/a"))) {
            assertTrue(finder.find(track, emptySet(), true).toList().isEmpty())
        }
        coVerify(exactly = 0) { music.searchNetease(any()) }
        coVerify(exactly = 0) { music.searchBili(any(), any()) }
        assertTrue(inspected.isEmpty())
    }

    @Test
    fun checksAtMostTwoPerSourceAndTwoConcurrently() = runTest {
        coEvery { music.searchNetease(query) } returns Outcome.Success(List(10) { cloud.copy(id = "n$it") })
        coEvery { music.searchBili(query, 1) } returns Outcome.Success(BiliPage(List(10) { upload.copy(id = "b$it") }, true))
        var active = 0
        var peak = 0
        val inspector = AudioInspector { track ->
            inspected.add(track)
            active++
            peak = maxOf(peak, active)
            delay(300)
            active--
            AudioStatus.UNAVAILABLE
        }
        FindVersions(music, local, inspector).find(source, emptySet(), false).toList()
        assertEquals(2, peak)
        assertEquals(2, inspected.count { it.isBiliAudio })
        assertEquals(2, inspected.count { it.isNetease })
    }

    @Test
    fun closingTheVersionPickerCancelsAllActiveLookups() = runTest {
        var cancelled = false
        coEvery { music.searchBili(query, 1) } coAnswers {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        coEvery { music.searchNetease(query) } returns Outcome.Success(emptyList())
        val job = launch { finder.find(source, emptySet(), false).toList() }
        runCurrent()
        job.cancelAndJoin()
        assertTrue(cancelled)
    }
}
