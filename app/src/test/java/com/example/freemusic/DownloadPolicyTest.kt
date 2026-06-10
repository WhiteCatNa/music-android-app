package com.example.freemusic

import com.example.freemusic.data.SampleMusicRepository
import com.example.freemusic.domain.DownloadPolicy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadPolicyTest {
    @Test
    fun onlyAllowsTracksWithExplicitDownloadPermissionAndUrl() = runTest {
        val tracks = SampleMusicRepository().getFeaturedTracks()

        assertTrue(DownloadPolicy.canDownload(tracks.first { it.id == "mozart-violin-3" }))
        assertFalse(DownloadPolicy.canDownload(tracks.first { it.id == "mozart-flute-2" }))
    }
}
