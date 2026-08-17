package com.example.freemusic.data.local

import com.example.freemusic.data.local.dao.PlaylistSummary
import com.example.freemusic.data.local.entity.DownloadEntity
import com.example.freemusic.data.local.entity.TrackEntity
import com.example.freemusic.domain.model.DownloadState
import com.example.freemusic.domain.model.Playlist
import com.example.freemusic.domain.model.Track

fun TrackEntity.toDomain(): Track = Track(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    streamUrl = streamUrl,
    artworkUrl = artworkUrl,
    licenseName = licenseName,
    licenseUrl = licenseUrl,
    downloadAllowed = downloadAllowed,
    downloadUrl = downloadUrl,
    source = source,
)

fun Track.toEntity(updatedAt: Long = System.currentTimeMillis()): TrackEntity = TrackEntity(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    streamUrl = streamUrl,
    artworkUrl = artworkUrl,
    licenseName = licenseName,
    licenseUrl = licenseUrl,
    downloadAllowed = downloadAllowed,
    downloadUrl = downloadUrl,
    source = source,
    updatedAt = updatedAt,
)

fun List<TrackEntity>.toDomain(): List<Track> = map { it.toDomain() }

fun PlaylistSummary.toDomain(): Playlist = Playlist(
    id = id,
    name = name,
    trackCount = trackCount,
    createdAt = createdAt,
)

fun DownloadEntity.toDomain(): DownloadState = DownloadState(
    trackId = trackId,
    status = status,
    progressPercent = progressPercent,
    localPath = localPath,
    bytesDownloaded = bytesDownloaded,
    totalBytes = totalBytes,
)
