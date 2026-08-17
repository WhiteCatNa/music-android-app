package com.example.freemusic.domain

import com.example.freemusic.localTrack
import com.example.freemusic.onlineTrack
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadPolicyTest {
    @Test
    fun `明确授权且有下载地址时允许下载`() {
        assertTrue(DownloadPolicy.canDownload(onlineTrack("a")))
    }

    @Test
    fun `未授权下载时拒绝`() {
        assertFalse(DownloadPolicy.canDownload(onlineTrack("a", downloadAllowed = false)))
    }

    @Test
    fun `授权了但没有下载地址时同样拒绝`() {
        assertFalse(DownloadPolicy.canDownload(onlineTrack("a", downloadUrl = null)))
    }

    @Test
    fun `下载地址为空白字符串时拒绝`() {
        assertFalse(DownloadPolicy.canDownload(onlineTrack("a", downloadUrl = "   ")))
    }

    @Test
    fun `本地曲目本身就在设备上 不进入下载流程`() {
        assertFalse(DownloadPolicy.canDownload(localTrack("1")))
    }
}
