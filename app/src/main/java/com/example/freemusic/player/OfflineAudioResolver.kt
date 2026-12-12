package com.example.freemusic.player

import android.database.sqlite.SQLiteException
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import com.example.freemusic.data.download.validPath
import com.example.freemusic.data.local.dao.DownloadDao
import com.example.freemusic.domain.model.DownloadStatus
import java.io.File

/**
 * 每个 Media3 数据源独立选择音频。首次打开时读取下载状态，拖动进度条时沿用原文件，
 * 避免在码率不同的在线流和下载文件之间混用字节偏移量。
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal class OfflineAudioResolver(private val downloads: DownloadDao) : ResolvingDataSource.Resolver {
    private var source: Uri? = null
    private var selected: Uri? = null

    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val id = dataSpec.key ?: return dataSpec
        val uri = dataSpec.uri
        if (uri.scheme != "https") return dataSpec
        if (uri != source || dataSpec.position == 0L) {
            source = uri
            selected = offlineFile(id, uri)
        }
        return selected?.let { dataSpec.withUri(it) } ?: dataSpec
    }

    private fun offlineFile(id: String, url: Uri): Uri? {
        try {
            val row = downloads.forPlayback(id, url.toString()) ?: return null
            val path = row.validPath()
            if (path != null) return File(path).toUri()
            downloads.reconcile(id, row.updatedAt, DownloadStatus.FAILED)
        } catch (error: SQLiteException) {
            Log.w("Playback", "无法核对离线文件，将使用在线音源", error)
        }
        return null
    }
}
