package com.example.freemusic.data.remote

import com.example.freemusic.domain.model.AudioStatus
import java.io.FileNotFoundException
import java.io.IOException

/** 仅携带分类，不向界面、剪贴板或队列写入临时 URL、请求参数及服务器错误正文。 */
internal class AudioAccess(val status: AudioStatus) : FileNotFoundException(status.name)

internal fun checkAudioResponse(code: Int) {
    val reason = when (code) {
        401, 403, 451 -> AudioStatus.RESTRICTED
        412, 429 -> AudioStatus.LIMITED
        408, 504 -> AudioStatus.TIMED_OUT
        in 500..599 -> throw IOException("Audio service unavailable")
        else -> return
    }
    throw AudioAccess(reason)
}
