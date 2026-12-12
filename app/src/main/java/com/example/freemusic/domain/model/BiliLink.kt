package com.example.freemusic.domain.model

/** 只保留公开编号和明确指定的分 P。输入地址不作为请求目标，也不保存分享参数。 */
sealed interface BiliLink {
    val canonical: String

    data class Video(val bvid: String, val part: Int? = null) : BiliLink {
        override val canonical get() = bvid + (part?.let { "?p=$it" } ?: "")
    }

    data class Publisher(val mid: Long, val keyword: String = "", val audio: Boolean = false) : BiliLink {
        override val canonical get() = "UID$mid" + (if (audio) "/au" else "") + (if (keyword.isEmpty()) "" else " $keyword")
    }

    data class Audio(val number: Long, val menu: Boolean) : BiliLink {
        override val canonical get() = (if (menu) "am" else "au") + number
    }

    data class Favorites(val id: Long) : BiliLink {
        override val canonical get() = "ml$id"
    }

    companion object {
        const val MAX_PARTS = 200
        private val shared = Regex("""^【[^\r\n]*】\s*""")
        private val video = Regex("""(?:(?:https?://)?(?:www\.|m\.)?bilibili\.com/video/)?(BV[0-9a-zA-Z]{10})/?""")
        private val folder =
            Regex("""(?i)(?:(?:https?://)?(?:(?:www|m)\.)?bilibili\.com/(?:medialist/play|list)/)?ml([1-9][0-9]{0,17})/?""")
        private val space = Regex("""(?:https?://)?space\.bilibili\.com/[1-9][0-9]{0,17}/favlist/?""")
        private val publisher = Regex("""(?:https?://)?space\.bilibili\.com/([1-9][0-9]{0,17})(?:/(?:upload/)?(video|audio))?/?""")
        private val uid = Regex("""(?i)UID([1-9][0-9]{0,17})(/au)?(?:\s+([^?/#:&\r\n]{1,80}))?""")
        private val audio = Regex("""(?i)(?:(?:https?://)?(?:www\.|m\.)?bilibili\.com/audio/)?(au|am)([1-9][0-9]{0,17})/?""")
        private val numericId = Regex("[1-9][0-9]{0,17}")

        fun parse(text: String): BiliLink? {
            if (text.length !in 1..2048) return null
            val clean = text.trim().replaceFirst(shared, "").substringBefore('#')
            val account = uid.matchEntire(text.trim())?.groupValues
            if (account != null) return Publisher(account[1].toLong(), account[3].trim(), audio = account[2].isNotEmpty())
            val path = clean.substringBefore('?')
            val fields = clean.substringAfter('?', "").split('&')
            val song = audio.matchEntire(path)?.groupValues
            if (song != null) return Audio(song[2].toLong(), song[1].equals("am", true))
            val bvid = video.matchEntire(path)?.groupValues?.get(1)
            val folderId = folder.matchEntire(path)?.groupValues?.get(1)
            val profile = publisher.matchEntire(path)?.groupValues
            return when {
                profile != null -> Publisher(profile[1].toLong(), audio = profile[2] == "audio")
                bvid != null -> videoLink(bvid, fields)
                folderId != null -> Favorites(folderId.toLong())
                space.matches(path) -> fields.singleField("fid")?.takeIf(numericId::matches)?.let { Favorites(it.toLong()) }
                else -> null
            }
        }

        private fun videoLink(bvid: String, fields: List<String>): Video? {
            if (fields.none { it.substringBefore('=') == "p" }) return Video(bvid)
            val page = fields.singleField("p")?.takeIf(numericId::matches)?.toIntOrNull()
            return page?.takeIf { it in 1..MAX_PARTS }?.let { Video(bvid, it) }
        }

        private fun List<String>.singleField(key: String): String? = singleOrNull { it.substringBefore('=') == key }
            ?.substringAfter('=', "")
    }
}
