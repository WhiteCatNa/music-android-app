package com.example.freemusic.domain.model

data class Playlist(val id: Long, val name: String, val trackCount: Int, val createdAt: Long)

data class PlaylistWithTracks(val playlist: Playlist, val tracks: List<Track>)
