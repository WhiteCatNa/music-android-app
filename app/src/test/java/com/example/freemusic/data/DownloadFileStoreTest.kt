package com.example.freemusic.data

import com.example.freemusic.data.download.extensionForContentType
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadFileStoreTest {
    @Test
    fun `根据 Content-Type 推断扩展名`() {
        assertEquals("mp3", extensionForContentType("audio/mpeg", "https://x/a"))
        assertEquals("m4a", extensionForContentType("audio/mp4", "https://x/a"))
        assertEquals("ogg", extensionForContentType("audio/ogg", "https://x/a"))
        assertEquals("flac", extensionForContentType("audio/x-flac", "https://x/a"))
    }

    @Test
    fun `Content-Type 带字符集参数时仍能识别`() {
        assertEquals("mp3", extensionForContentType("audio/mpeg; charset=utf-8", "https://x/a"))
    }

    @Test
    fun `没有 Content-Type 时回退到 URL 后缀`() {
        assertEquals("flac", extensionForContentType(null, "https://example.com/song.flac"))
    }

    @Test
    fun `URL 带查询串时不会把查询参数当成扩展名`() {
        assertEquals("mp3", extensionForContentType(null, "https://example.com/song.mp3?token=abc.def"))
    }

    @Test
    fun `完全无法判断时默认 mp3 而不是留空扩展名`() {
        assertEquals("mp3", extensionForContentType("application/octet-stream", "https://example.com/stream"))
    }
}
