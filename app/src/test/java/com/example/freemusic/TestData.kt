package com.example.freemusic

import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.TrackSource

fun onlineTrack(
    id: String,
    title: String = "曲目 $id",
    artist: String = "艺人 $id",
    album: String = "专辑 $id",
    durationMs: Long = 180_000L,
    downloadAllowed: Boolean = true,
    downloadUrl: String? = "https://example.com/$id.mp3",
): Track = Track(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    streamUrl = "https://example.com/$id/stream.mp3",
    artworkUrl = "https://example.com/$id/cover.png",
    licenseName = "CC BY",
    licenseUrl = "https://creativecommons.org/licenses/by/4.0/",
    downloadAllowed = downloadAllowed,
    downloadUrl = downloadUrl,
    source = TrackSource.ONLINE,
)

fun localTrack(id: String, title: String = "本地 $id"): Track = Track(
    id = "local-$id",
    title = title,
    artist = "本地艺人",
    album = "本地音乐",
    durationMs = 200_000L,
    streamUrl = "content://media/external/audio/media/$id",
    artworkUrl = "",
    licenseName = "本地音乐",
    licenseUrl = "",
    downloadAllowed = false,
    downloadUrl = null,
    source = TrackSource.LOCAL,
)
