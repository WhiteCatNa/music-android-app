package com.example.freemusic.domain

import com.example.freemusic.domain.model.Track

/**
 * 播放授权与下载授权是两件事：能在线播放不代表能离线保存。
 * 只有曲库明确标记 downloadAllowed 且给出独立下载地址的曲目才允许缓存到本地。
 */
object DownloadPolicy {
    fun canDownload(track: Track): Boolean = !track.isLocal && track.downloadAllowed && !track.downloadUrl.isNullOrBlank()
}
