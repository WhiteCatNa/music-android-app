package com.example.freemusic.domain.model

/** 状态只代表本次检测。取得媒体头部不能证明整首都能播放。 */
enum class AudioStatus {
    RESPONDED,
    UNAVAILABLE,
    RESTRICTED,
    LIMITED,
    INCOMPLETE,
    TIMED_OUT,
    FAILED,
}
