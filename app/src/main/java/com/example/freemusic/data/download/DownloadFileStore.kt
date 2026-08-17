package com.example.freemusic.data.download

import android.content.Context
import android.os.Environment
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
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

    fun findExisting(trackId: String): File? {
        val prefix = "${trackId.sanitized()}."
        return directory()
            .listFiles { file -> file.isFile && file.name.startsWith(prefix) && !file.name.endsWith(".part") }
            ?.firstOrNull()
    }

    fun hasEnoughSpace(requiredBytes: Long): Boolean {
        if (requiredBytes <= 0L) return true
        return directory().usableSpace > requiredBytes + SPACE_HEADROOM_BYTES
    }

    fun deleteAll(trackId: String) {
        val prefix = "${trackId.sanitized()}."
        directory().listFiles { file -> file.name.startsWith(prefix) }?.forEach { it.delete() }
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

    val fromUrl = fallbackUrl.substringBefore('?').substringAfterLast('.', "")
    return fromUrl.takeIf { it.isNotEmpty() && it.length <= 5 } ?: "mp3"
}
