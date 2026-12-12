package com.example.freemusic.domain.model

/** 只代表这次请求取得的媒体头部，不表示已播放完整首歌。 */
enum class AudioStatus { RESPONDED, UNAVAILABLE, FAILED }
