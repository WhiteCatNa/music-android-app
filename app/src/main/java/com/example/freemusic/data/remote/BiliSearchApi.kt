package com.example.freemusic.data.remote

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.Query
import retrofit2.http.QueryMap
import retrofit2.http.Streaming

/** 匿名访问。检索仅获取元数据，点歌时再向播放接口确认音轨。 */
interface BiliSearchApi {
    @Streaming
    @GET("https://www.bilibili.com/")
    suspend fun visitor(): Response<ResponseBody>

    @Streaming
    @GET("x/web-interface/nav")
    suspend fun navigation(@Header("Cookie") visitor: String?): ResponseBody

    @Streaming
    @Headers("Referer: https://search.bilibili.com/")
    @GET("x/web-interface/wbi/search/type")
    suspend fun search(@Header("Cookie") visitor: String?, @QueryMap(encoded = true) parameters: Map<String, String>): ResponseBody

    @Streaming
    @GET("x/web-interface/view")
    suspend fun view(@Query("bvid") bvid: String): ResponseBody
}
