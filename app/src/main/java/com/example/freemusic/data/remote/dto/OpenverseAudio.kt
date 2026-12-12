package com.example.freemusic.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class OpenverseResults(val results: List<OpenverseAudio>? = null)

@JsonClass(generateAdapter = true)
data class OpenverseAudio(
    val id: String? = null,
    val title: String? = null,
    val creator: String? = null,
    val url: String? = null,
    val duration: Long? = null,
    val source: String? = null,
    val category: String? = null,
    val license: String? = null,
    @Json(name = "license_version") val version: String? = null,
    val filetype: String? = null,
    val mature: Boolean? = null,
    @Json(name = "foreign_landing_url") val page: String? = null,
    @Json(name = "audio_set") val album: OpenverseAlbum? = null,
)

@JsonClass(generateAdapter = true)
data class OpenverseAlbum(val title: String? = null, val url: String? = null)
