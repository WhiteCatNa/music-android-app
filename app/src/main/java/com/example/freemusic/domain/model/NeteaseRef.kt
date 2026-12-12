package com.example.freemusic.domain.model

/** 只把公开的歌曲编号与原曲时长存进队列。 */
data class NeteaseRef(val number: Long, val durationMs: Long) {
    val id get() = "netease-$number"
    val uri get() = "cloudmusic://song/$number/$durationMs"
    val page get() = "https://music.163.com/song?id=$number"
    val valid get() = number > 0 && durationMs in 60_000L..1_800_000L

    companion object {
        private val pattern = Regex("""cloudmusic://song/([1-9]\d{0,17})/([1-9]\d{4,6})""")

        fun restore(id: String?, uri: String): NeteaseRef? {
            val (number, duration) = pattern.matchEntire(uri)?.destructured ?: return null
            val ref = NeteaseRef(number.toLong(), duration.toLong())
            return ref.takeIf { it.valid && id == it.id }
        }
    }
}
