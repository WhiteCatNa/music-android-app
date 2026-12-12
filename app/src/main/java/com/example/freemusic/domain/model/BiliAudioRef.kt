package com.example.freemusic.domain.model

/** 队列只需保存作品、发布者与时长。没有临时播放地址，重启后仍须由平台重新确认。 */
data class BiliAudioRef(val bvid: String, val publisherId: Long, val seconds: Int) {
    val id get() = "bilibili-$bvid"
    val page get() = "https://www.bilibili.com/video/$bvid/"
    val searchUri get() = "biliaudio://search/$bvid/$publisherId/$seconds"
    val valid get() = videoId.matches(bvid) && publisherId > 0 && seconds in MIN_SECONDS..MAX_SECONDS

    companion object {
        const val MIN_SECONDS = 90
        const val MAX_SECONDS = 15 * 60
        private val videoId = Regex("BV[0-9a-zA-Z]{10}")
        private val searchUriPattern = Regex("""biliaudio://search/(BV[0-9a-zA-Z]{10})/([1-9][0-9]{0,18})/([1-9][0-9]{0,2})""")
        private val videoPage = Regex(
            """(?:【[^\r\n]*】\s*)?(?:(?:https?://)?(?:www\.|m\.)?bilibili\.com/video/)?(BV[0-9a-zA-Z]{10})/?(?:[?#].*)?""",
        )

        // 仅提取编号。粘贴的地址及附带参数绝不会被访问或交给播放器。
        fun extractId(query: String): String? = videoPage.matchEntire(query.trim())?.groupValues?.get(1)

        fun looksLikeLink(text: String) = text.contains("://") ||
            text.contains("b23.tv/", true) ||
            text.contains("bilibili.com/", true) ||
            text.contains("music.163.com/", true) ||
            text.contains("163cn.tv/", true)

        fun restore(id: String?, uri: String): BiliAudioRef? {
            val known = BiliCatalog.byId[id]
            if (known != null) return known.ref.takeIf { uri == known.track.streamUrl }
            val (bvid, owner, duration) = searchUriPattern.matchEntire(uri)?.destructured ?: return null
            val ref = BiliAudioRef(bvid, owner.toLongOrNull() ?: return null, duration.toInt())
            return ref.takeIf { it.valid && it.id == id }
        }
    }
}

data class BiliPage(val tracks: List<Track>, val hasMore: Boolean)
