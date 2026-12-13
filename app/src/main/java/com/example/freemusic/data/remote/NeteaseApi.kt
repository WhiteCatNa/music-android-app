package com.example.freemusic.data.remote

import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Streaming

/** 访客搜索只读取歌曲资料，播放权限在点歌时重新核对。 */
interface NeteaseApi {
    @Streaming
    @GET("api/playlist/detail")
    suspend fun playlist(@Query("id") number: Long, @Query("n") limit: Int): ResponseBody

    @Streaming
    @GET("api/search/get/web?type=1")
    suspend fun search(@Query("s") query: String, @Query("offset") offset: Int, @Query("limit") limit: Int): ResponseBody

    @Streaming
    @GET("api/song/detail")
    suspend fun details(@Query("ids") ids: String): ResponseBody

    @Streaming
    @GET("api/song/detail")
    fun check(@Query("ids") ids: String): Call<ResponseBody>
}
