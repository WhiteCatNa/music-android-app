package com.example.freemusic.domain.model

/** 仅持久化作品标识，播放时才按编号和发布者核对独立音轨。 */
data class BiliSong(
    val title: String,
    val bvid: String,
    val seconds: Int,
    val artist: String,
    val publisherId: Long,
    val publisher: String,
    val traditionalTitle: String = title,
) {
    val ref = BiliAudioRef(bvid, publisherId, seconds)
    val leadArtist = artist.substringBefore('、')
    val track = Track(
        id = ref.id,
        title = title,
        artist = artist,
        album = "$publisher · 哔哩哔哩",
        durationMs = seconds * 1000L,
        streamUrl = "biliaudio://track/$bvid",
        artworkUrl = "",
        licenseName = "哔哩哔哩 · 仅在线收听",
        licenseUrl = ref.page,
        downloadAllowed = false,
    )
}

object BiliCatalog {
    val songs = biliEntries
    val byId = songs.associateBy { it.track.id }
    private val groups = songs.groupBy { it.leadArtist }
    val artists = groups.keys.toList()

    // 每轮各取一首，避免打开总目录时前几屏全是同一人。
    val tracks = (0 until groups.values.maxOf { it.size }).flatMap { round ->
        groups.values.mapNotNull { it.getOrNull(round)?.track }
    }

    private val aliases = mapOf(
        "周杰伦" to listOf("周杰倫", "Jay Chou", "JayChou", "周董", "Zhou Jie Lun"),
        "邓紫棋" to listOf("鄧紫棋", "G.E.M.", "Gloria Tang"),
        "林俊杰" to listOf("林俊傑", "JJ Lin", "JJ"),
        "陈奕迅" to listOf("陳奕迅", "Eason Chan", "Eason"),
        "薛之谦" to listOf("薛之謙", "Joker Xue"),
        "周深" to listOf("Charlie Zhou", "Zhou Shen"),
        "许嵩" to listOf("許嵩", "Vae"),
        "五月天" to listOf("Mayday"),
        "蔡依林" to listOf("Jolin Tsai", "Jolin"),
        "张杰" to listOf("張傑", "Jason Zhang"),
        "陶喆" to listOf("David Tao"),
        "毛不易" to listOf("Mao Buyi"),
        "汪苏泷" to listOf("汪蘇瀧", "Silence Wang"),
        "单依纯" to listOf("單依純"),
        "王力宏" to listOf("Leehom Wang"),
        "华晨宇" to listOf("華晨宇"),
        "凤凰传奇" to listOf("鳳凰傳奇"),
        "张韶涵" to listOf("張韶涵", "Angela Chang"),
        "GAI周延" to listOf("GAI"),
        "小鬼王琳凯" to listOf("小鬼", "王琳凱", "王琳凯"),
        "Linkin Park" to listOf("林肯公园", "林肯公園"),
        "中岛美嘉" to listOf("中島美嘉", "Mika Nakashima"),
        "宇多田光" to listOf("Hikaru Utada", "宇多田ヒカル"),
        "Shakira" to listOf("夏奇拉"),
        "ROSÉ" to listOf("朴彩英", "Rose"),
    )

    private val names = artists.associateWith { listOf(it) + aliases[it].orEmpty() }
    private val searchNames = names.flatMap { (artist, variants) -> variants.map { it.key() to artist } }
        .sortedByDescending { it.first.length }

    private fun String.key() = lowercase().replace('é', 'e').filter(Char::isLetterOrDigit)

    fun artistNamesFor(query: String): List<String> {
        val text = query.key()
        val artist = searchNames.firstOrNull { it.first == text }?.second
        return names[artist] ?: listOf(query)
    }

    // 连续几个词可以组成同一个歌手名。先匹配最长的已知别名，再分别匹配余下的词。
    fun terms(query: String): List<List<String>> {
        val words = query.trim().split(Regex("""\s+"""), limit = 8)
        val groups = mutableListOf<List<String>>()
        var start = 0
        while (start < words.size) {
            val end = (words.size downTo start + 1).firstOrNull { index ->
                val joined = words.subList(start, index).joinToString(" ")
                artistNamesFor(joined).size > 1
            } ?: (start + 1)
            groups += artistNamesFor(words.subList(start, end).joinToString(" "))
            start = end
        }
        return groups
    }

    fun lookup(query: String) = terms(query).joinToString(" ") { it.first() }

    fun matches(query: String): List<BiliSong> {
        val video = BiliLink.parse(query) as? BiliLink.Video
        if (video != null) return listOfNotNull(byId["bilibili-${video.bvid}"]?.takeIf { (video.part ?: 1) == 1 })
        if (BiliAudioRef.looksLikeLink(query)) return emptyList()
        val text = query.key().removeSuffix("纯音频").removeSuffix("音轨").removeSuffix("mv").removeSuffix("官方")
        if (text.length < 2) return emptyList()
        val singer = searchNames.firstOrNull { text.startsWith(it.first) || text.endsWith(it.first) }
        val title = if (singer == null) text else text.removePrefix(singer.first).removeSuffix(singer.first)
        return songs.filter { song ->
            val byArtist = singer == null || singer.second in song.artist.split('、')
            val byTitle = title.isEmpty() || song.title.key().contains(title) || song.traditionalTitle.key().contains(title)
            (byArtist && byTitle) || (singer == null && song.artist.key().contains(text))
        }
    }
}
