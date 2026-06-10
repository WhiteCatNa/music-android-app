package com.example.freemusic

import com.example.freemusic.data.SampleMusicRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleMusicRepositoryTest {
    private val repository = SampleMusicRepository()

    @Test
    fun featuredTracksHavePlayableStreamsAndLicenses() = runTest {
        val tracks = repository.getFeaturedTracks()

        assertTrue(tracks.isNotEmpty())
        assertTrue(tracks.all { it.streamUrl.startsWith("https://") })
        assertTrue(tracks.all { it.licenseName.isNotBlank() && it.licenseUrl.startsWith("https://") })
    }

    @Test
    fun searchFindsByChineseTitleAndArtist() = runTest {
        assertEquals(1, repository.searchTracks("小提琴").size)
        assertTrue(repository.searchTracks("Mozart").isNotEmpty())
    }

    @Test
    fun getTrackReturnsMatchingTrack() = runTest {
        val track = repository.getTrack("mozart-violin-3")

        assertNotNull(track)
        assertEquals("小提琴协奏曲 3 号 第一乐章", track?.title)
    }
}
