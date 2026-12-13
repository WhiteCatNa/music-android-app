package com.example.freemusic.domain.model

/** 分 P 同时绑定顺序与音轨编号，专辑被重新编排后旧收藏不会播放到另一首。 */
data class BiliPart(val number: Int, val cid: Long)

data class BiliAudioRef(val bvid: String, override val publisherId: Long, override val seconds: Int, val part: BiliPart? = null) :
    BiliSource {
    override val id get() = "bilibili-$bvid" + (part?.let { "-p${it.number}-${it.cid}" } ?: "")
    override val page get() = "https://www.bilibili.com/video/$bvid/" + (part?.let { "?p=${it.number}" } ?: "")
    override val searchUri get() = "biliaudio://search/$bvid/$publisherId/$seconds" + (part?.let { "/p${it.number}/${it.cid}" } ?: "")
    override val valid
        get() = videoId.matches(bvid) &&
            publisherId > 0 &&
            seconds in MIN_SECONDS..MAX_SECONDS &&
            (part == null || (part.number in 1..BiliLink.MAX_PARTS && part.cid > 0))

    companion object {
        const val MIN_SECONDS = 90
        const val MAX_SECONDS = 15 * 60
        private val videoId = Regex("BV[0-9a-zA-Z]{10}")
        private val searchUriPattern = Regex(
            """biliaudio://search/(BV[0-9a-zA-Z]{10})/([1-9][0-9]{0,18})/([1-9][0-9]{0,2})(?:/p([1-9][0-9]{0,2})/([1-9][0-9]{0,18}))?""",
        )
        private val account = Regex("""(?i)(?:UID|au|am|ml)[0-9].*""")
        private val direct = Regex("""(?i)(?:ml[0-9]+|BV[0-9a-zA-Z]{10})[?#].*""")

        fun extractId(query: String): String? = (BiliLink.parse(query) as? BiliLink.Video)?.bvid

        fun looksLikeLink(text: String) = text.contains("://") ||
            text.contains("b23.tv/", true) ||
            text.contains("bilibili.com/", true) ||
            text.contains("music.163.com/", true) ||
            text.contains("163cn.tv/", true) ||
            direct.matches(text.trim()) ||
            account.matches(text.trim()) ||
            BiliLink.parse(text) is BiliLink.Favorites

        fun restore(id: String?, uri: String): BiliAudioRef? {
            val known = BiliCatalog.byId[id]
            if (known != null) return known.ref.takeIf { uri == known.track.streamUrl }
            val fields = searchUriPattern.matchEntire(uri)?.groupValues ?: return null
            val part = if (fields[4].isBlank()) null else BiliPart(fields[4].toInt(), fields[5].toLongOrNull() ?: return null)
            val ref = BiliAudioRef(fields[1], fields[2].toLongOrNull() ?: return null, fields[3].toInt(), part)
            return ref.takeIf { it.valid && it.id == id }
        }
    }
}

data class BiliPlaylist(val link: BiliLink.Collection, val name: String, val count: Int)

data class BiliPage(
    val tracks: List<Track>,
    val hasMore: Boolean,
    val collection: String? = null,
    val lists: List<BiliPlaylist> = emptyList(),
)
