package com.example.freemusic.domain.model

/** 有明确歌手名时，把歌手、曲名和发布者都符合预期的版本放到前面。保留同分结果的平台顺序。 */
internal fun List<Track>.preferRecordings(query: String): List<Track> {
    val normalized = BiliCatalog.lookup(query)
    val artist = BiliCatalog.artists.firstOrNull { normalized.contains(it, ignoreCase = true) } ?: return this
    val names = BiliCatalog.artistNamesFor(artist)
    val publishers = BiliCatalog.songs.filter { artist in it.artist.split('、') }.mapTo(mutableSetOf()) { it.publisherId }
    val title = normalized.replace(artist, "", ignoreCase = true).filter(Char::isLetterOrDigit)
    return sortedByDescending { track ->
        val matchesTitle = track.title.filter(Char::isLetterOrDigit).contains(title, ignoreCase = true)
        val matchesArtist = if (track.isBiliAudio) {
            BiliAudioRef.restore(track.id, track.streamUrl)?.publisherId in publishers
        } else {
            track.artist.split('、').any { singer -> names.any { it.equals(singer.trim(), ignoreCase = true) } }
        }
        when {
            !matchesTitle -> 0
            matchesArtist -> 2
            else -> 1
        }
    }
}
