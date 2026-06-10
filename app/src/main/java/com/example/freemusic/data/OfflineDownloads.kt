package com.example.freemusic.data

import android.content.Context
import android.util.Log
import com.example.freemusic.domain.DownloadPolicy
import com.example.freemusic.domain.Track
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

class OfflineDownloadManager(
    private val context: Context,
    private val downloadRegistry: DownloadRegistry = SharedPrefsDownloadRegistry(context)
) {
    private val client = OkHttpClient()
    private val executor = Executors.newSingleThreadExecutor()

    fun enqueue(track: Track): Boolean {
        val url = track.downloadUrl
        if (!DownloadPolicy.canDownload(track) || url.isNullOrBlank()) return false
        val localPath = downloadRegistry.expectedFilePath(track.id)
        downloadRegistry.markQueued(track.id, localPath)
        Log.i("FreeMusicDownload", "queued track=${track.id} path=$localPath")
        executor.execute {
            val targetFile = File(localPath)
            targetFile.parentFile?.mkdirs()
            try {
                client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("http=${response.code}")
                    }
                    response.body?.byteStream()?.use { input ->
                        targetFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    } ?: throw IOException("empty_body")
                }
                Log.i("FreeMusicDownload", "completed track=${track.id} path=$localPath size=${targetFile.length()}")
            } catch (error: Exception) {
                Log.e("FreeMusicDownload", "failed track=${track.id} path=$localPath message=${error.message}")
                targetFile.delete()
            }
        }
        return true
    }
}
