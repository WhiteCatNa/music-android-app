package com.example.freemusic.data.download

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
import com.example.freemusic.data.local.entity.DownloadEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 离线音频的落盘位置。放在应用专属外部目录，卸载即清理，也不需要额外存储权限。
 */
@Singleton
class DownloadFileStore
@Inject
constructor(@ApplicationContext private val context: Context) {
    fun directory(): File = (context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir).also { it.mkdirs() }

    /** 下载中的临时文件，完成后再原子改名，避免中断的半成品被当作可播放文件。 */
    fun partialFile(trackId: String): File = File(directory(), "${trackId.sanitized()}.part")

    fun finalFile(trackId: String, extension: String): File = File(directory(), "${trackId.sanitized()}.$extension")

    fun hasEnoughSpace(requiredBytes: Long): Boolean {
        if (requiredBytes <= 0L) return true
        val dir = directory()
        val storage = context.getSystemService(StorageManager::class.java)
        val available = try {
            storage.getAllocatableBytes(storage.getUuidForPath(dir))
        } catch (_: IOException) {
            dir.usableSpace
        }
        return available - SPACE_HEADROOM_BYTES >= requiredBytes
    }

    fun deleteAll(trackId: String) {
        val base = trackId.sanitized()
        directory().listFiles { file -> file.isFile && file.nameWithoutExtension == base }?.forEach { it.delete() }
    }

    /** trackId 可能含有来自曲库的任意字符，落盘前必须约束成安全文件名。 */
    private fun String.sanitized(): String = replace(Regex("[^A-Za-z0-9._-]"), "_")

    private companion object {
        const val SPACE_HEADROOM_BYTES = 32L * 1024 * 1024
    }
}

fun extensionForContentType(contentType: String?, fallbackUrl: String): String {
    val fromType =
        when {
            contentType == null -> null
            contentType.startsWith("audio/mpeg") -> "mp3"
            contentType.startsWith("audio/mp4") || contentType.startsWith("audio/aac") -> "m4a"
            contentType.startsWith("audio/ogg") || contentType.startsWith("application/ogg") -> "ogg"
            contentType.startsWith("audio/flac") || contentType.startsWith("audio/x-flac") -> "flac"
            contentType.startsWith("audio/wav") || contentType.startsWith("audio/x-wav") -> "wav"
            contentType.startsWith("audio/opus") -> "opus"
            else -> null
        }
    if (fromType != null) return fromType

    val fromUrl = fallbackUrl.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "")
    return fromUrl.lowercase().takeIf { it in AUDIO_EXTENSIONS } ?: "mp3"
}

private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "ogg", "flac", "wav", "opus", "mp4", "webm", "oga")

internal fun DownloadEntity.validPath(): String? = localPath?.let(::File)?.takeIf {
    it.isFile && it.canRead() && it.length() > 0 && (totalBytes <= 0 || it.length() == totalBytes)
}?.absolutePath
