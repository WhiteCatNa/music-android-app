package com.example.freemusic.domain.model

/** 只保存搜索条件和用户给的名称，播放地址、分享参数和搜索结果均不入库。 */
@ConsistentCopyVisibility
data class SearchBookmark private constructor(val query: String, val source: SearchSource, val name: String) {
    val key get() = "${source.name}/$query"

    fun rename(value: String): SearchBookmark? {
        val label = value.trim()
        return if (label.length in 1..MAX_NAME && label.none { it.isISOControl() }) copy(name = label) else null
    }

    companion object {
        const val MAX_NAME = 36
        const val LIMIT = 24
        private val unsupported = Regex("""(?i)^(?:content:|file:|data:|www\.|/)|://|[?&][a-z0-9_]+=|[\r\n]""")
        private val spaces = Regex("""\s+""")

        fun from(text: String, source: SearchSource, title: String? = null): SearchBookmark? {
            val raw = text.trim()
            if (source == SearchSource.LOCAL || raw.length !in 1..2048 || raw.any { it.isISOControl() }) return null
            val bili = BiliLink.parse(raw)
            val cloud = NeteaseLink.parse(raw)
            val result = when {
                bili != null && source.includesBili -> SearchBookmark(bili.canonical, SearchSource.BILIBILI, bili.shortName())
                cloud != null && source != SearchSource.BILIBILI -> {
                    val type = if (cloud.playlist) "网易云歌单" else "网易云单曲"
                    SearchBookmark(cloud.canonical, SearchSource.NETEASE, "$type ${cloud.number}")
                }
                bili != null || cloud != null || BiliAudioRef.looksLikeLink(raw) -> return null
                raw.length > 100 || unsupported.containsMatchIn(raw) -> return null
                else -> {
                    val words = raw.replace(spaces, " ")
                    SearchBookmark(words, source, words.take(MAX_NAME))
                }
            }
            return title?.takeIf { bili != null || cloud != null }?.let { result.rename(it.take(MAX_NAME)) } ?: result
        }

        private fun BiliLink.shortName(): String = when (this) {
            is BiliLink.Publisher -> canonical.take(MAX_NAME)
            is BiliLink.Lists -> "UID$mid 的合集"
            is BiliLink.Collection -> if (series) "系列 $id" else "合集 $id"
            is BiliLink.Video, is BiliLink.Audio, is BiliLink.Favorites -> canonical
        }
    }
}
