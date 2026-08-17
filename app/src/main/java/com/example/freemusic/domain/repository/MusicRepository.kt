package com.example.freemusic.domain.repository

import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track

interface MusicRepository {
    suspend fun getFeaturedTracks(): Outcome<List<Track>>

    suspend fun searchTracks(query: String): Outcome<List<Track>>

    suspend fun getTrack(id: String): Track?
}
