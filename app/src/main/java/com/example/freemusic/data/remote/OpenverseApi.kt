package com.example.freemusic.data.remote

import com.example.freemusic.data.remote.dto.OpenverseAudio
import com.example.freemusic.data.remote.dto.OpenverseResults
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface OpenverseApi {
    @GET("audio/?category=music&source=jamendo&mature=false&page_size=20")
    suspend fun search(@Query("q") query: String): OpenverseResults

    @GET("audio/{id}/")
    suspend fun byId(@Path("id") id: String): OpenverseAudio

    companion object {
        const val BASE_URL = "https://api.openverse.org/v1/"
    }
}
