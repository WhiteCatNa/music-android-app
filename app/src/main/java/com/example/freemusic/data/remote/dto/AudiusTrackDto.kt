package com.example.freemusic.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AudiusTrackDto(
    val id: String? = null,
    val title: String? = null,
    val duration: Int = 0,
    val genre: String? = null,
    val permalink: String? = null,
    val license: String? = null,
    @Json(name = "is_downloadable") val isDownloadable: Boolean = false,
    @Json(name = "is_download_gated") val isDownloadGated: Boolean = false,
    @Json(name = "is_stream_gated") val isStreamGated: Boolean = false,
    @Json(name = "is_available") val isAvailable: Boolean = true,
    @Json(name = "is_delete") val isDelete: Boolean = false,
    @Json(name = "is_streamable") val isStreamable: Boolean = true,
    val artwork: AudiusArtworkDto? = null,
    val user: AudiusUserDto? = null,
    val access: AudiusAccessDto? = null,
    val stream: AudiusUrlDto? = null,
    val download: AudiusUrlDto? = null,
)

@JsonClass(generateAdapter = true)
data class AudiusUserDto(val name: String? = null)

@JsonClass(generateAdapter = true)
data class AudiusArtworkDto(
    @Json(name = "150x150") val small: String? = null,
    @Json(name = "480x480") val medium: String? = null,
    @Json(name = "1000x1000") val large: String? = null,
)

@JsonClass(generateAdapter = true)
data class AudiusAccessDto(val stream: Boolean = true, val download: Boolean = false)

@JsonClass(generateAdapter = true)
data class AudiusUrlDto(val url: String? = null, val mirrors: List<String> = emptyList())

@JsonClass(generateAdapter = true)
data class AudiusTracksResponse(val data: List<AudiusTrackDto>? = null)

@JsonClass(generateAdapter = true)
data class AudiusTrackResponse(val data: AudiusTrackDto? = null)
