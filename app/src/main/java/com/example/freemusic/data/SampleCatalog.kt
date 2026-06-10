package com.example.freemusic.data

import com.example.freemusic.domain.MusicRepository
import com.example.freemusic.domain.Track

class SampleMusicRepository : MusicRepository {
    override suspend fun getFeaturedTracks(): List<Track> = tracks

    override suspend fun searchTracks(query: String): List<Track> {
        val q = query.trim()
        if (q.isEmpty()) return tracks
        return tracks.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.album.contains(q, ignoreCase = true)
        }
    }

    override suspend fun getTrack(id: String): Track? = tracks.firstOrNull { it.id == id }

    companion object {
        private const val BASE = "https://archive.org/download/100ClassicalMusicMasterpieces"
        private const val COVER = "$BASE/1775%20Mozart%20%2C%20Violin%20Concerto%20No.%203%20in%20G%2C%201st%20movement.png"
        val tracks = listOf(
            Track(
                id = "mozart-violin-3",
                title = "小提琴协奏曲 3 号 第一乐章",
                artist = "Wolfgang Amadeus Mozart",
                album = "100 Classical Music Masterpieces",
                durationText = "8:42",
                streamUrl = "$BASE/1775%20Mozart%20%2C%20Violin%20Concerto%20No.%203%20in%20G%2C%201st%20movement.mp3",
                artworkUrl = COVER,
                licenseName = "Internet Archive 公开音频，需按来源页许可证使用",
                licenseUrl = "https://archive.org/details/100ClassicalMusicMasterpieces",
                downloadAllowed = true,
                downloadUrl = "$BASE/1775%20Mozart%20%2C%20Violin%20Concerto%20No.%203%20in%20G%2C%201st%20movement.mp3"
            ),
            Track(
                id = "mozart-serenata",
                title = "Serenata Notturna",
                artist = "Wolfgang Amadeus Mozart",
                album = "100 Classical Music Masterpieces",
                durationText = "13:05",
                streamUrl = "$BASE/1776%20Serenata%20Notturna.mp3",
                artworkUrl = "$BASE/1776%20Serenata%20Notturna.png",
                licenseName = "Internet Archive 公开音频，需按来源页许可证使用",
                licenseUrl = "https://archive.org/details/100ClassicalMusicMasterpieces",
                downloadAllowed = true,
                downloadUrl = "$BASE/1776%20Serenata%20Notturna.mp3"
            ),
            Track(
                id = "mozart-flute-2",
                title = "长笛协奏曲 2 号 第二乐章",
                artist = "Wolfgang Amadeus Mozart",
                album = "100 Classical Music Masterpieces",
                durationText = "6:12",
                streamUrl = "$BASE/1778%20Flute%20Concerto%20No.%202%20in%20D%2C%202nd%20movement.mp3",
                artworkUrl = "$BASE/1778%20Flute%20Concerto%20No.%202%20in%20D%2C%202nd%20movement.png",
                licenseName = "Internet Archive 公开音频，需按来源页许可证使用",
                licenseUrl = "https://archive.org/details/100ClassicalMusicMasterpieces",
                downloadAllowed = false
            )
        )
    }
}
