package com.example.freemusic.player

import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import com.example.freemusic.data.remote.BiliAudioApi
import com.example.freemusic.data.remote.BiliAudioStream
import com.example.freemusic.data.remote.NeteaseAudioApi
import com.example.freemusic.data.remote.isConnectionFailure
import com.example.freemusic.domain.model.BiliAudioRef
import com.example.freemusic.domain.model.NeteaseRef
import java.io.FileNotFoundException
import java.io.IOException

/** 每个数据源单独保存当前音轨，拖动进度时不再请求清单，也不将 CDN 地址写入队列。 */
@androidx.annotation.OptIn(UnstableApi::class)
internal class AudioResolver(
    private val offline: OfflineAudioResolver,
    private val bili: BiliAudioApi,
    private val netease: NeteaseAudioApi? = null,
) : ResolvingDataSource.Resolver {
    private var selected: Pair<String, String>? = null
    private var biliStream: Pair<String, BiliAudioStream>? = null

    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri
        if (uri.scheme == "cloudmusic") {
            val ref = NeteaseRef.restore(dataSpec.key, uri.toString()) ?: throw FileNotFoundException("Unknown cloud track")
            val audio = selected?.takeIf { it.first == ref.uri }?.second
                ?: netease?.resolve(ref)?.also { selected = ref.uri to it }
                ?: throw FileNotFoundException("No cloud source")
            return dataSpec.withUri(audio.toUri())
        }
        if (uri.scheme != "biliaudio") return offline.resolveDataSpec(dataSpec)
        val song = BiliAudioRef.restore(dataSpec.key, uri.toString()) ?: throw FileNotFoundException("Unknown audio track")
        val stream = biliStream?.takeIf { it.first == uri.toString() }?.second
            ?: bili.resolve(song).also { biliStream = uri.toString() to it }
        return dataSpec.withUri(stream.primary.toUri())
            .withAdditionalHeaders(mapOf("Referer" to song.page))
    }

    fun switchMirror(request: DataSpec): DataSpec? {
        val (key, stream) = biliStream ?: return null
        if (request.uri.toString() != stream.primary) return null
        val backup = stream.backup ?: return null
        biliStream = key to BiliAudioStream(backup, null)
        return request.withUri(backup.toUri())
    }
}

/** 只在打开独立音轨的网络连接失败时尝试同一档位的备用节点。保留请求范围和进度。 */
@androidx.annotation.OptIn(UnstableApi::class)
internal class AudioDataSource(private val upstream: DataSource, private val resolver: AudioResolver) : DataSource by upstream {
    override fun open(dataSpec: DataSpec): Long {
        val request = resolver.resolveDataSpec(dataSpec)
        return try {
            upstream.open(request)
        } catch (failure: IOException) {
            if (dataSpec.uri.scheme != "biliaudio" || !failure.canRetryMirror()) throw failure
            val backup = resolver.switchMirror(request) ?: throw failure
            upstream.close()
            upstream.open(backup)
        }
    }

    private fun IOException.canRetryMirror(): Boolean {
        if (this is HttpDataSource.InvalidResponseCodeException) return responseCode in 500..599
        val reason = if (this is HttpDataSource.HttpDataSourceException) cause else this
        return reason.isConnectionFailure()
    }
}
