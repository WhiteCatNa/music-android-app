package com.example.freemusic.player

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class PlaybackUsage(val total: Long = 0, val bili: Long = 0, val song: Long = 0)

internal fun Long.dataSize(): String = when {
    this < 1000 -> "$this B"
    this < 1_000_000 -> String.format(Locale.ROOT, "%.1f KB", this / 1000.0)
    this < 1_000_000_000 -> String.format(Locale.ROOT, "%.2f MB", this / 1_000_000.0)
    else -> String.format(Locale.ROOT, "%.2f GB", this / 1_000_000_000.0)
}

/** 只在内存中按播放器的实际网络读取量计数，不记录请求地址、账号和时间线。 */
@Singleton
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackTraffic @Inject constructor() : TransferListener {
    private val bytes = MutableStateFlow(0L)
    private var bili = 0L
    private val bySong = LinkedHashMap<String, Long>(16, 0.75f, true)

    fun observe(trackId: String? = null): Flow<PlaybackUsage> = bytes.map { snapshot(trackId) }.distinctUntilChanged()

    @Synchronized
    private fun snapshot(trackId: String?) = PlaybackUsage(bytes.value, bili, bySong[trackId] ?: 0L)

    @Synchronized
    fun clear() {
        bySong.clear()
        bili = 0
        bytes.value = 0
    }

    @Synchronized
    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
        if (!isNetwork || bytesTransferred <= 0) return
        val key = dataSpec.key
        if (key != null) {
            if (key.startsWith("bilibili-")) bili += bytesTransferred
            bySong[key] = (bySong[key] ?: 0L) + bytesTransferred
            if (bySong.size > RECENT_SONG_LIMIT) bySong.remove(bySong.keys.first())
        }
        bytes.value += bytesTransferred
    }

    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit

    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit

    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit

    private companion object {
        const val RECENT_SONG_LIMIT = 256
    }
}
