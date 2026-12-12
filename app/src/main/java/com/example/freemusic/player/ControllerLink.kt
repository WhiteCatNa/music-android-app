package com.example.freemusic.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** 在主线程串行建立控制器。失败、超时和断开后，下一条指令可以创建新的连接。 */
internal class ControllerLink(
    private val context: Context,
    private val onConnected: suspend (MediaController) -> Unit,
    private val onLost: () -> Unit,
) : MediaController.Listener {
    private val connecting = Mutex()
    var current: MediaController? = null
        private set

    suspend fun get(): MediaController = connecting.withLock {
        current?.takeIf { it.isConnected }?.let { return@withLock it }
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).setListener(this).buildAsync()
        val ready = CompletableDeferred<Unit>()
        future.addListener({ ready.complete(Unit) }, ContextCompat.getMainExecutor(context))
        try {
            check(withTimeoutOrNull(10_000L) { ready.await() } != null) { "播放服务连接超时" }
            val connected = future.get()
            current = connected
            onConnected(connected)
            check(connected.isConnected)
            connected
        } catch (error: Exception) {
            current = null
            MediaController.releaseFuture(future)
            throw error
        }
    }

    override fun onDisconnected(controller: MediaController) {
        if (current === controller) {
            current = null
            onLost()
        }
    }
}
