package com.example.freemusic.player

import com.example.freemusic.data.DownloadRegistry
import com.example.freemusic.domain.Track
import java.io.File

class PlaybackResolver(
    private val downloadRegistry: DownloadRegistry
) {
    fun resolveUri(track: Track): String {
        val localPath = downloadRegistry.getLocalPath(track.id)
        if (!localPath.isNullOrBlank() && File(localPath).exists()) {
            return File(localPath).toURI().toString()
        }
        return track.streamUrl
    }

    fun resolveQueue(queue: List<Track>): List<String> =
        queue.map { resolveUri(it) }
}
