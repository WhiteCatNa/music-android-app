package com.example.freemusic.player

interface PlayerEngine {
    fun setQueue(uris: List<String>, startIndex: Int, startPositionMs: Long)
    fun prepare()
    fun play()
    fun pause()
    fun release()
}
