package com.example.freemusic.data.remote

import com.example.freemusic.data.remote.dto.AudiusTrackResponse
import com.example.freemusic.data.remote.dto.AudiusTracksResponse
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface AudiusApi {
    @GET("tracks/trending")
    suspend fun trending(@Query("limit") limit: Int = DEFAULT_LIMIT, @Query("time") time: String = TRENDING_WINDOW): AudiusTracksResponse

    @GET("tracks/search")
    suspend fun search(@Query("query") query: String, @Query("limit") limit: Int = DEFAULT_LIMIT): AudiusTracksResponse

    @GET("tracks/{id}")
    suspend fun byId(@Path("id") id: String): AudiusTrackResponse

    companion object {
        const val BASE_URL = "https://api.audius.co/v1/"
        const val SITE_URL = "https://audius.co"
        const val DEFAULT_LIMIT = 40
        const val TRENDING_WINDOW = "week"
    }
}
