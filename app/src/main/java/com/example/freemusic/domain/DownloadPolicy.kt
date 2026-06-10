package com.example.freemusic.domain

object DownloadPolicy {
    fun canDownload(track: Track): Boolean =
        track.downloadAllowed && !track.downloadUrl.isNullOrBlank()
}
