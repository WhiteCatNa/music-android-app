package com.example.freemusic.domain.repository

import com.example.freemusic.domain.model.BiliPage
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

interface MusicRepository {
    fun searchSources(query: String): Flow<Outcome<List<Track>>> = flow { emit(searchTracks(query)) }

    suspend fun searchNetease(query: String): Outcome<List<Track>> = Outcome.Success(emptyList())

    suspend fun searchBili(query: String, page: Int): Outcome<BiliPage> = Outcome.Success(BiliPage(emptyList(), false))

    suspend fun getFeaturedTracks(): Outcome<List<Track>>

    suspend fun searchTracks(query: String): Outcome<List<Track>>

    suspend fun getTrack(id: String): Track?
}
