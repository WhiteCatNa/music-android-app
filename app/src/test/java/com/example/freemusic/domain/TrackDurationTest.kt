package com.example.freemusic.domain

import com.example.freemusic.domain.model.toDurationText
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackDurationTest {
    @Test
    fun `不足一小时时只显示分秒`() {
        assertEquals("3:05", 185_000L.toDurationText())
    }

    @Test
    fun `秒数补零`() {
        assertEquals("0:07", 7_000L.toDurationText())
    }

    @Test
    fun `超过一小时时显示小时`() {
        assertEquals("1:02:03", 3_723_000L.toDurationText())
    }

    @Test
    fun `零时长显示为零`() {
        assertEquals("0:00", 0L.toDurationText())
    }

    @Test
    fun `负数时长被钳制为零 避免显示出负的播放进度`() {
        assertEquals("0:00", (-5_000L).toDurationText())
    }
}
