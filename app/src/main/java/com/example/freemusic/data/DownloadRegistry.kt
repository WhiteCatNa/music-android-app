package com.example.freemusic.data

import android.content.Context
import java.io.File

interface DownloadRegistry {
    fun expectedFilePath(trackId: String): String
    fun markQueued(trackId: String, localPath: String)
    fun getLocalPath(trackId: String): String?
    fun hasPlayableDownload(trackId: String): Boolean
}

class SharedPrefsDownloadRegistry(
    private val context: Context
) : DownloadRegistry {
    private val prefs = context.getSharedPreferences("downloads", Context.MODE_PRIVATE)

    override fun expectedFilePath(trackId: String): String {
        val musicDir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_MUSIC)
            ?: context.filesDir
        return File(musicDir, "$trackId.mp3").absolutePath
    }

    override fun markQueued(trackId: String, localPath: String) {
        prefs.edit().putString("download:$trackId", localPath).apply()
    }

    override fun getLocalPath(trackId: String): String? = prefs.getString("download:$trackId", null)

    override fun hasPlayableDownload(trackId: String): Boolean =
        getLocalPath(trackId)?.let { File(it).exists() } == true
}
