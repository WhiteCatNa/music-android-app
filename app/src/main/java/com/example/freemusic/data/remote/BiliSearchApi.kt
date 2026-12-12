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
    @Headers("Referer: https://space.bilibili.com/")
    @GET("x/space/wbi/arc/search")
    suspend fun publications(@Header("Cookie") visitor: String?, @QueryMap(encoded = true) parameters: Map<String, String>): ResponseBody

    // 视频投稿查询用 mid，音频区的独立接口用 uid。
    @Streaming
    @GET("audio/music-service/web/song/upper?ps=30&order=1")
    suspend fun audioPublications(@Query("uid") uid: Long, @Query("pn") page: Int): ResponseBody

    @Streaming
    @GET("x/v3/fav/resource/list?ps=20&tid=3&order=mtime&type=0&platform=web")
    suspend fun favorites(@Query("media_id") id: Long, @Query("pn") page: Int): ResponseBody

    @Streaming
    @GET("https://www.bilibili.com/audio/music-service-c/web/song/info")
    suspend fun song(@Query("sid") number: Long): ResponseBody

    @Streaming
    @GET("https://www.bilibili.com/audio/music-service-c/web/song/of-menu?ps=30")
    suspend fun menu(@Query("sid") number: Long, @Query("pn") page: Int): ResponseBody

    @Streaming
    @GET("x/web-interface/view")
    suspend fun view(@Query("bvid") bvid: String): ResponseBody
}
