package com.example.freemusic.domain

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationText: String,
    val streamUrl: String,
    val artworkUrl: String,
    val licenseName: String,
    val licenseUrl: String,
    val downloadAllowed: Boolean,
    val downloadUrl: String? = null
)

data class Playlist(
    val id: String,
    val name: String,
    val trackIds: List<String>
)

data class PlayerState(
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val queue: List<Track> = emptyList(),
    val currentMediaUri: String? = null
)

interface MusicRepository {
    suspend fun getFeaturedTracks(): List<Track>
    suspend fun searchTracks(query: String): List<Track>
    suspend fun getTrack(id: String): Track?
}

interface LibraryRepository {
    fun getFavoriteIds(): Set<String>
    fun toggleFavorite(track: Track)
    fun getPlaylists(): List<Playlist>
    fun createPlaylist(name: String): Playlist
    fun addToPlaylist(playlistId: String, track: Track)
}
