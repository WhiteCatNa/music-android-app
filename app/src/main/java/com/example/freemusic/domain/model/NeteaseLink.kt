package com.example.freemusic.domain.model

/** 仅识别网易云的公开单曲和歌单编号。分享参数不进入历史记录或网络请求。 */
@ConsistentCopyVisibility
data class NeteaseLink private constructor(val number: Long, val playlist: Boolean) {
    val canonical get() = "https://music.163.com/" + (if (playlist) "playlist" else "song") + "?id=$number"

    companion object {
        private val link = Regex(
            """(?i)(?:https?://)?(?:(?:y|m|www)\.)?music\.163\.com/(?:#/)?(?:m/)?(song|playlist)/?\?([^#\s]+)(?:#\S*)?""",
        )
        private val numberFormat = Regex("[1-9][0-9]{0,17}")

        fun parse(text: String): NeteaseLink? {
            if (text.length !in 1..2048) return null
            val match = link.matchEntire(text.trim()) ?: return null
            val id = match.groupValues[2].split('&').singleOrNull { it.startsWith("id=") }?.removePrefix("id=") ?: return null
            if (!numberFormat.matches(id)) return null
            return NeteaseLink(id.toLong(), match.groupValues[1].equals("playlist", true))
        }
    }
}
