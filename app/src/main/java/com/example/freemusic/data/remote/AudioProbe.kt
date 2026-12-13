package com.example.freemusic.data.remote

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Response
import java.io.InterruptedIOException
import java.util.concurrent.Executor
import java.util.concurrent.FutureTask

/** 只绑定本次检测的串行请求。取消检测不会碰共享客户端上正在播放的歌曲。 */
internal class AudioProbe {
    @Volatile private var stopped = false

    @Volatile private var abort: (() -> Unit)? = null

    fun track(cancel: () -> Unit) {
        abort = cancel
        if (stopped) {
            cancel()
            throw InterruptedIOException("Audio check cancelled")
        }
    }

    fun stop() {
        stopped = true
        abort?.invoke()
    }
}

internal fun Call.executeFor(probe: AudioProbe?): Response {
    probe?.track(::cancel)
    return execute()
}

/**
 * DNS 等系统调用可能忽略线程中断。等待方可以按时返回，旧任务即使晚返回也不能再请求下一次或更新界面。
 * 工作线程由有限并行度的 IO 调度器提供，取消时同时关闭本次 HTTP 请求和已排队的任务。
 */
internal suspend fun Executor.runProbe(check: (AudioProbe) -> Boolean): Boolean = suspendCancellableCoroutine { continuation ->
    val probe = AudioProbe()
    val task = FutureTask {
        if (continuation.isActive) {
            val result = runCatching { check(probe) }
            continuation.resumeWith(result)
        }
    }
    continuation.invokeOnCancellation {
        probe.stop()
        task.cancel(true)
    }
    execute(task)
}
