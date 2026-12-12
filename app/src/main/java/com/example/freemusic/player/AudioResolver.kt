package com.example.freemusic.player

import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import com.example.freemusic.data.remote.BiliAudioApi
import com.example.freemusic.data.remote.BiliAudioStream
import com.example.freemusic.data.remote.NeteaseAudioApi
import com.example.freemusic.data.remote.isConnectionFailure
import com.example.freemusic.domain.model.BiliSource
import com.example.freemusic.domain.model.NeteaseRef
import java.io.EOFException
import java.io.FileNotFoundException
import java.io.IOException
import java.net.ProtocolException
import java.util.concurrent.ExecutionException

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
        val song = BiliSource.restore(dataSpec.key, uri.toString()) ?: throw FileNotFoundException("Unknown audio track")
        val stream = biliStream?.takeIf { it.first == uri.toString() }?.second
            ?: bili.resolve(song).also { biliStream = uri.toString() to it }
        return dataSpec.withUri(stream.primary.toUri())
            .withAdditionalHeaders(mapOf("Referer" to song.page))
    }

    fun expectedLength(request: DataSpec): Long {
        val size = biliStream?.takeIf { it.first == request.uri.toString() }?.second?.size ?: return request.length
        val remaining = size - request.position
        if (remaining < 0 || request.length > remaining) throw IOException("Audio range exceeds declared size")
        return if (request.length < 0) remaining else request.length
    }

    fun mirrorFor(request: DataSpec): DataSpec? {
        val stream = biliStream?.second ?: return null
        if (request.uri.toString() != stream.primary) return null
        return stream.backup?.let { request.withUri(it.toUri()) }
    }

    fun rememberMirror(mirror: DataSpec) {
        val (key, stream) = biliStream ?: return
        val url = mirror.uri.toString()
        if (url == stream.backup) biliStream = key to stream.copy(primary = url, backup = null)
    }
}

/** 仅在同一条独立音轨内切一次节点。只计算交付给解码器的字节，拖动后从新的请求起点计算。 */
@androidx.annotation.OptIn(UnstableApi::class)
internal class AudioDataSource(private val upstream: DataSource, private val resolver: AudioResolver) : DataSource by upstream {
    private var active: DataSpec? = null
    private var delivered = 0L
    private var expected = C.LENGTH_UNSET.toLong()

    override fun open(dataSpec: DataSpec): Long {
        val request = resolver.resolveDataSpec(dataSpec)
        active = request.takeIf { dataSpec.uri.scheme == "biliaudio" }
        delivered = 0
        expected = resolver.expectedLength(dataSpec)
        val length = try {
            upstream.open(request)
        } catch (failure: IOException) {
            openMirror(failure)
        }
        val compareLength = active != null && expected >= 0 && length >= 0
        if (compareLength && length != expected) throw IOException("Audio length changed")
        if (expected == C.LENGTH_UNSET.toLong()) expected = length
        return length
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (active == null) return upstream.read(buffer, offset, length)
        return try {
            readAudio(buffer, offset, length)
        } catch (failure: IOException) {
            openMirror(failure)
            readAudio(buffer, offset, length)
        }
    }

    private fun readAudio(buffer: ByteArray, offset: Int, length: Int): Int {
        val count = upstream.read(buffer, offset, length)
        if (count == C.RESULT_END_OF_INPUT && delivered < expected) throw EOFException("Audio ended early")
        if (count > 0) delivered += count
        return count
    }

    private fun openMirror(failure: IOException): Long {
        val known = expected != C.LENGTH_UNSET.toLong()
        val request = active?.takeIf { failure.canRetryMirror() && (!known || delivered < expected) }
        val mirror = request?.let { resolver.mirrorFor(it.subrange(delivered)) } ?: throw failure
        upstream.close()
        active = mirror
        val remaining = upstream.open(mirror)
        if (known && remaining != C.LENGTH_UNSET.toLong() && remaining != expected - delivered) {
            throw IOException("Inconsistent audio length", failure)
        }
        if (!known && remaining >= 0) expected = delivered + remaining
        resolver.rememberMirror(mirror)
        return remaining
    }

    override fun close() {
        active = null
        upstream.close()
    }

    private fun IOException.canRetryMirror(): Boolean {
        if (Thread.currentThread().isInterrupted) return false
        if (this is HttpDataSource.InvalidResponseCodeException) return responseCode in 500..599
        val outer = if (this is HttpDataSource.HttpDataSourceException) cause ?: this else this
        // Media3 的 OkHttpDataSource 在异步打开时会把底层错误包装在 IOException(ExecutionException(...)) 中。
        val wrapped = if (outer.javaClass == IOException::class.java) outer.cause as? ExecutionException else null
        val reason = wrapped?.cause ?: outer
        val earlyEnd = reason is ProtocolException && reason.message?.startsWith("unexpected end of stream", true) == true
        return reason.isConnectionFailure() || reason is EOFException || reason is AudioRangeException || earlyEnd
    }
}
