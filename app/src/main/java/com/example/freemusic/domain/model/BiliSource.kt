package com.example.freemusic.domain.model

sealed interface BiliSource {
    val id: String
    val publisherId: Long
    val seconds: Int
    val page: String
    val searchUri: String
    val valid: Boolean

    companion object {
        fun restore(id: String?, uri: String): BiliSource? = if (uri.startsWith("biliaudio://au/")) {
            BiliMusicRef.restore(id, uri)
        } else {
            BiliAudioRef.restore(id, uri)
        }
    }
}

/** B 站原生音乐条目与视频投稿分开标识。只保存 au 编号、发布者和时长。 */
data class BiliMusicRef(val number: Long, override val publisherId: Long, override val seconds: Int) : BiliSource {
    override val id get() = "bilibili-au$number"
    override val page get() = "https://www.bilibili.com/audio/au$number"
    override val searchUri get() = "biliaudio://au/$number/$publisherId/$seconds"
    override val valid get() = number in 1..999_999_999_999_999_999L &&
        publisherId > 0 &&
        seconds in BiliAudioRef.MIN_SECONDS..BiliAudioRef.MAX_SECONDS

    companion object {
        private val pattern = Regex("""biliaudio://au/([1-9][0-9]{0,17})/([1-9][0-9]{0,18})/([1-9][0-9]{0,2})""")

        fun restore(id: String?, uri: String): BiliMusicRef? {
            val (number, mid, seconds) = pattern.matchEntire(uri)?.destructured ?: return null
            val ref = BiliMusicRef(number.toLong(), mid.toLongOrNull() ?: return null, seconds.toInt())
            return ref.takeIf { it.id == id && it.valid }
        }
    }
}
