package com.example.freemusic.data.remote

import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Query
import retrofit2.http.Streaming

interface LyricsApi {
    @Streaming
    @GET("https://music.163.com/api/song/lyric?lv=1")
    suspend fun netease(@Query("id") id: Long): ResponseBody

    @Streaming
    @Headers("User-Agent: FreeMusicAndroid/1.7 (personal Android music player)")
    @GET("api/search")
    suspend fun search(@Query("track_name") title: String, @Query("artist_name") artist: String): ResponseBody
}
