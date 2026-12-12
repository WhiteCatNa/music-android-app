package com.example.freemusic.data

import android.app.Application
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.example.freemusic.player.PlaybackTraffic
import com.example.freemusic.player.PlaybackUsage
import com.example.freemusic.player.dataSize
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class PlaybackTrafficTest {
    private val source = mockk<DataSource>()
    private val traffic = PlaybackTraffic()

    private fun record(id: String?, bytes: Int, online: Boolean = true) {
        val request = DataSpec.Builder().setUri("https://example.org/unused").setKey(id).build()
        traffic.onBytesTransferred(source, request, online, bytes)
    }

    @Test
    fun onlyCountsNetworkPlaybackIncludingSeeksOrReconnectsAndCanReset() = runBlocking {
        val song = "bilibili-BV1abcDE1234"
        record(song, 1000)
        record(song, 1200)
        record("bilibili-other", 800)
        record("netease-1", 50)
        record("netease-1", 99, online = false)
        record("local-17", 1_000_000, online = false)
        record(null, 420)
        record(song, -1)
        assertEquals(PlaybackUsage(3470, 3000, 2200), traffic.observe(song).first())
        assertEquals(PlaybackUsage(3470, 3000, 50), traffic.observe("netease-1").first())
        assertEquals(PlaybackUsage(3470, 3000, 0), traffic.observe().first())
        traffic.clear()
        assertEquals(PlaybackUsage(), traffic.observe(song).first())
    }

    @Test
    fun evictionDoesNotLoseOverallTotalsAndLargeCountersUseLongValues() = runBlocking {
        repeat(270) { record("bilibili-$it", 10_000_000) }
        assertEquals(PlaybackUsage(2_700_000_000L, 2_700_000_000L, 0), traffic.observe("bilibili-0").first())
        assertEquals(10_000_000L, traffic.observe("bilibili-269").first().song)
        assertEquals("2.70 GB", traffic.observe().first().total.dataSize())
        assertEquals("28.80 MB", 28_800_000L.dataSize())
    }
}
