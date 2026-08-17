package com.example.freemusic.data

import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.TrackSource
import com.example.freemusic.domain.repository.MusicRepository
import javax.inject.Inject

/**
 * 内置示例曲库。给单元测试提供确定性数据，也能解析旧收藏里的示例曲目 id。
 * 曲目均来自 Internet Archive 公开音频页面，许可证信息随曲目一起下发并在播放页展示。
 */
class SampleMusicRepository
@Inject
constructor() : MusicRepository {
    override suspend fun getFeaturedTracks(): Outcome<List<Track>> = Outcome.Success(TRACKS)

    override suspend fun searchTracks(query: String): Outcome<List<Track>> {
        val q = query.trim()
        if (q.isEmpty()) return Outcome.Success(TRACKS)
        return Outcome.Success(
            TRACKS.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            },
        )
    }

    override suspend fun getTrack(id: String): Track? = TRACKS.firstOrNull { it.id == id }

    companion object {
        private const val BASE = "https://archive.org/download/100ClassicalMusicMasterpieces"
        private const val SOURCE_PAGE = "https://archive.org/details/100ClassicalMusicMasterpieces"
        private const val LICENSE = "Internet Archive 公开音频，需按来源页许可证使用"

        val TRACKS: List<Track> =
            listOf(
                Track(
                    id = "mozart-violin-3",
                    title = "小提琴协奏曲 3 号 第一乐章",
                    artist = "Wolfgang Amadeus Mozart",
                    album = "100 Classical Music Masterpieces",
                    durationMs = 522_000L,
                    streamUrl = "$BASE/1775%20Mozart%20%2C%20Violin%20Concerto%20No.%203%20in%20G%2C%201st%20movement.mp3",
                    artworkUrl = "$BASE/1775%20Mozart%20%2C%20Violin%20Concerto%20No.%203%20in%20G%2C%201st%20movement.png",
                    licenseName = LICENSE,
                    licenseUrl = SOURCE_PAGE,
                    downloadAllowed = true,
                    downloadUrl = "$BASE/1775%20Mozart%20%2C%20Violin%20Concerto%20No.%203%20in%20G%2C%201st%20movement.mp3",
                    source = TrackSource.ONLINE,
                ),
                Track(
                    id = "mozart-serenata",
                    title = "Serenata Notturna",
                    artist = "Wolfgang Amadeus Mozart",
                    album = "100 Classical Music Masterpieces",
                    durationMs = 785_000L,
                    streamUrl = "$BASE/1776%20Serenata%20Notturna.mp3",
                    artworkUrl = "$BASE/1776%20Serenata%20Notturna.png",
                    licenseName = LICENSE,
                    licenseUrl = SOURCE_PAGE,
                    downloadAllowed = true,
                    downloadUrl = "$BASE/1776%20Serenata%20Notturna.mp3",
                    source = TrackSource.ONLINE,
                ),
                Track(
                    id = "mozart-flute-2",
                    title = "长笛协奏曲 2 号 第二乐章",
                    artist = "Wolfgang Amadeus Mozart",
                    album = "100 Classical Music Masterpieces",
                    durationMs = 372_000L,
                    streamUrl = "$BASE/1778%20Flute%20Concerto%20No.%202%20in%20D%2C%202nd%20movement.mp3",
                    artworkUrl = "$BASE/1778%20Flute%20Concerto%20No.%202%20in%20D%2C%202nd%20movement.png",
                    licenseName = LICENSE,
                    licenseUrl = SOURCE_PAGE,
                    downloadAllowed = false,
                    downloadUrl = null,
                    source = TrackSource.ONLINE,
                ),
            )
    }
}
