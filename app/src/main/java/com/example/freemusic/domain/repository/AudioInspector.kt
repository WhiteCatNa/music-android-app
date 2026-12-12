package com.example.freemusic.domain.repository

import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.Track

fun interface AudioInspector {
    suspend fun inspect(track: Track): AudioStatus
}
