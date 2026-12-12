package com.example.freemusic.domain.model

/** 分享文案只识别唯一的一条受支持链接。拒绝将其他应用传入的自由文本直接用来联网搜索。 */
object MusicShare {
    private val url = Regex("""(?i)https?://[^\s，。！？、；）】」》<>]+""")
    private val trailing = charArrayOf('.', ',', ')', ']', '"', '\'')

    fun fromIntent(text: String?): String? {
        val shared = text?.let { canonical(it) } ?: return null
        val publisher = BiliLink.parse(shared) as? BiliLink.Publisher
        return shared.takeIf { publisher?.keyword.isNullOrBlank() }
    }

    fun canonical(input: String): String? {
        if (input.length !in 1..4096) return null
        val links = url.findAll(input).take(2).toList()
        val value = when (links.size) {
            0 -> input.trim()
            1 -> links.single().value.trimEnd { it in trailing }
            else -> return null
        }
        return NeteaseLink.parse(value)?.canonical ?: BiliLink.parse(value)?.canonical ?: ShortMusicLink.parse(value)?.url
    }
}

/** 只有指定短链域名及单一代码可以被请求。去掉所有查询参数、片段和上游跟踪信息。 */
class ShortMusicLink private constructor(val host: String, private val code: String) {
    val url get() = "https://$host/$code"

    // 只解释首个 Location。绝不访问目标地址，也不跨平台或继续解析另一条短链。
    fun destination(location: String): String? {
        val address = if (location.startsWith("//")) "https:$location" else location
        if (!address.startsWith("https://") && !address.startsWith("http://")) return null
        return if (host == "b23.tv") BiliLink.parse(address)?.canonical else NeteaseLink.parse(address)?.canonical
    }

    companion object {
        private val pattern = Regex("""(?i)(?:https?://)?(b23\.tv|163cn\.tv)/([0-9a-z_-]{4,64})/?(?:[?#][^\s]*)?""")

        fun parse(text: String): ShortMusicLink? {
            if (text.length !in 1..2048) return null
            val (host, code) = pattern.matchEntire(text.trim())?.destructured ?: return null
            return ShortMusicLink(host.lowercase(), code)
        }
    }
}
