package com.example.freemusic.data

import android.app.Application
import com.example.freemusic.data.remote.LyricsApi
import com.example.freemusic.data.repository.LyricsRepository
import com.example.freemusic.data.repository.matchLyrics
import com.example.freemusic.domain.model.getOrNull
import com.example.freemusic.domain.model.parseLyrics
import com.example.freemusic.localTrack
import com.example.freemusic.onlineTrack
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class LyricsTest {
    @Test
    fun multipleTimeTagsSubsecondsOffsetAndLyricsTranslationStayTogether() {
        val song = requireNotNull(
            parseLyrics(
                "\uFEFF[ti:测试]\n[offset:120]\n[00:04.5][01:04.500]第二行\n[00:02.05]第一行\n[00:02.05]First\n[00:04.50]第二行",
                "demo",
            ),
        )
        assertEquals(listOf(2170L, 4620L, 64620L), song.lines.map { it.timeMs })
        assertEquals("第一行\nFirst", song.lines[0].text)
        assertEquals(-1, song.activeLine(0))
        assertEquals(0, song.activeLine(2170))
        assertEquals(0, song.activeLine(4619))
        assertEquals(1, song.activeLine(4620))
        assertEquals(2, song.activeLine(70000))
    }

    @Test
    fun untimedTextIsReadableAndMalformedOrLargeFilesAreRejected() {
        val plain = requireNotNull(parseLyrics("上行\n\n下行", "test"))
        assertEquals(-1, plain.activeLine(0))
        assertEquals(2, plain.lines.size)
        assertNull(parseLyrics("[ar:test]\n[00:00.000]", "test"))
        assertNull(parseLyrics("a\u0000bc", "test"))
        assertNull(parseLyrics("音".repeat(262145), "test"))
    }

    @Test
    fun onlyMatchingTitleSingerAndDurationCanSupplyLyrics() {
        val rows = JSONArray(
            """[{"trackName":"歌","artistName":"其他歌手","duration":180,"syncedLyrics":"[00:01]错误歌手"},
                {"trackName":"歌","artistName":"乐队","duration":210,"syncedLyrics":"[00:01]错误时长"},
                {"trackName":"歌","artistName":"乐队","duration":180,"plainLyrics":"无时间轴"},
                {"trackName":"歌","artistName":"乐队","duration":181,"syncedLyrics":"[00:01]正确"}]""",
        )
        assertEquals("正确", rows.matchLyrics(onlineTrack("one", "歌", "乐队"))?.lines?.single()?.text)
        assertNull(rows.matchLyrics(onlineTrack("other", "其他", "乐队")))
    }

    @Test
    fun localSongNamesAndUnknownUploadersAreNeverUploaded() = runBlocking {
        val api = mockk<LyricsApi>()
        val repository = LyricsRepository(RuntimeEnvironment.getApplication(), api, Dispatchers.IO)
        assertNull(repository.find(localTrack("private")).getOrNull())
        assertNull(repository.find(onlineTrack("upl", "歌", "UP 主 · 账号")).getOrNull())
        coVerify(exactly = 0) { api.search(any(), any()) }
        coVerify(exactly = 0) { api.netease(any()) }
    }
}
