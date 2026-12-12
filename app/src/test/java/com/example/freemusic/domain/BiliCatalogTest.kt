package com.example.freemusic.domain

import com.example.freemusic.domain.model.BiliCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BiliCatalogTest {
    @Test
    fun artistNamesAndSongNamesMatchWithoutRemoteQueries() {
        val songs = BiliCatalog.songs.filter { "周杰伦" in it.artist.split('、') }
        assertEquals(20, songs.size)
        for (alias in listOf("周杰伦", "周杰倫", "周董", "Jay Chou", "JayChou", "ZHOU JIE LUN")) {
            assertEquals(songs, BiliCatalog.matches(alias))
        }
        for (query in listOf("说好不哭", "說好不哭", "Jay Chou 说好不哭", "周杰倫《說好不哭》官方 MV")) {
            assertEquals("BV1DB4y147p6", BiliCatalog.matches(query).single().bvid)
        }
        assertEquals("BV1r1r6YfEhv", BiliCatalog.matches("six degrees").single().bvid)
        for (query in listOf(" ", "MV", "晴天", "周杰伦 七里香", "周杰伦 cover")) {
            assertTrue(BiliCatalog.matches(query).isEmpty())
        }
    }

    @Test
    fun artistFiltersAcceptAliasesAndDoNotMixUnrelatedTracks() {
        assertEquals(35, BiliCatalog.artists.size)
        assertEquals("平行世界", BiliCatalog.matches("G.E.M.平行世界").single().title)
        assertEquals("孤勇者（首唱现场）", BiliCatalog.matches("陳奕迅 孤勇者").single().title)
        assertEquals("无拘", BiliCatalog.matches("JJ Lin 無拘").single().title)
        assertEquals("Numb", BiliCatalog.matches("林肯公园").single().title)
        assertEquals("APT.", BiliCatalog.matches("Rose APT.").single().title)
        assertEquals(2, BiliCatalog.matches("邓紫棋").size)
        assertTrue(BiliCatalog.matches("邓紫棋 无数").isEmpty())
        assertEquals("如烟（现场）", BiliCatalog.matches("五月天").single().title)
        for (artist in BiliCatalog.artists) {
            val songs = BiliCatalog.matches(artist)
            assertTrue(artist, songs.isNotEmpty())
            assertTrue(artist, songs.all { artist in it.artist.split("、") })
        }
        assertEquals(BiliCatalog.songs.size, BiliCatalog.tracks.distinctBy { it.id }.size)
        assertEquals(35, BiliCatalog.tracks.take(35).distinctBy { it.artist.substringBefore('、') }.size)
    }

    @Test
    fun everySongHasADistinctAudioOnlyQueueItem() {
        val songs = BiliCatalog.songs
        assertEquals(87, songs.size)
        assertEquals(songs.size, songs.distinctBy { it.bvid }.size)
        assertEquals(songs.size, songs.distinctBy { it.title }.size)
        for (song in songs) {
            val track = song.track
            assertTrue(song.bvid.matches(Regex("BV[0-9A-Za-z]{10}")))
            assertTrue(song.seconds >= 120)
            assertTrue(song.publisherId > 0 && song.publisher.isNotBlank())
            assertTrue(BiliCatalog.matches(song.traditionalTitle).contains(song))
            assertEquals("bilibili-" + song.bvid, track.id)
            assertEquals("biliaudio://track/" + song.bvid, track.streamUrl)
            assertEquals("哔哩哔哩", track.platform)
            assertTrue(track.isBiliAudio)
            assertFalse(track.downloadAllowed)
            assertTrue(track.artworkUrl.isEmpty())
        }
    }
}
