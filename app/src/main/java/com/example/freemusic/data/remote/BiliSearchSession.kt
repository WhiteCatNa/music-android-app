package com.example.freemusic.data.remote

import com.example.freemusic.domain.model.BiliLink
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.ResponseBody
import okio.ByteString.Companion.encodeUtf8
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BiliSearchSession @Inject constructor(private val api: BiliSearchApi) {
    private val lock = Mutex()
    private var session: Visitor? = null

    private suspend fun visitor() = lock.withLock {
        val now = System.currentTimeMillis()
        session?.takeIf { it.expires > now } ?: register(now).also { session = it }
    }

    internal suspend fun publishes(link: BiliLink.Publisher, page: Int): JSONObject {
        val guest = visitor()
        val fields = mapOf(
            "mid" to link.mid.toString(),
            "ps" to "30",
            "pn" to page.toString(),
            "order" to "pubdate",
            "tid" to "0",
            "keyword" to link.keyword,
        )
        val parameters = webParameters(fields, guest.key, System.currentTimeMillis() / 1000)
        return api.publications(guest.cookie, parameters).readMetadata()
    }

    internal suspend fun search(query: String, page: Int): JSONObject {
        val guest = visitor()
        val fields = mapOf("keyword" to query, "page" to page.toString(), "search_type" to "video", "tids" to "3")
        val parameters = webParameters(fields, guest.key, System.currentTimeMillis() / 1000)
        return api.search(guest.cookie, parameters).readMetadata()
    }

    private suspend fun register(now: Long): Visitor {
        // 只读取本次访客会话的响应头，立即关闭网页响应。不读取系统浏览器或用户账号的 Cookie。
        val response = api.visitor()
        response.body()?.close()
        response.errorBody()?.close()
        if (!response.isSuccessful) throw IOException("Visitor session unavailable")
        val cookie = Cookie.parseAll("https://www.bilibili.com/".toHttpUrl(), response.headers())
            .firstOrNull { it.name == "buvid3" && it.matches("https://api.bilibili.com/".toHttpUrl()) && it.expiresAt > now }
        val header = cookie?.let { "buvid3=${it.value}" }
        val nav = api.navigation(header).readMetadata()
        // 未登录的访客返回 -101，公共导航数据仍可包含检索参数。
        if (nav.optInt("code", -1) !in setOf(0, -101)) throw IOException("Navigation unavailable")
        val key = nav.getJSONObject("data").webKey()
        return Visitor(header, key, minOf(now + 15 * 60_000L, cookie?.expiresAt ?: Long.MAX_VALUE))
    }

    private data class Visitor(val cookie: String?, val key: String, val expires: Long)
}

private const val LIMIT = 2L * 1024 * 1024

internal fun ResponseBody.readMetadata(): JSONObject = use {
    val input = it.source()
    if (input.request(LIMIT + 1)) throw IOException("Metadata too large")
    JSONObject(input.readUtf8())
}

internal fun JSONObject.webKey(): String {
    val files = optJSONObject("wbi_img") ?: throw IOException("Navigation unavailable")
    val img = files.optString("img_url").substringAfterLast('/').substringBefore('.')
    val sub = files.optString("sub_url").substringAfterLast('/').substringBefore('.')
    return searchKey(img, sub)
}

// Web 搜索和播放公开参数的 WBI 格式。只使用当次导航信息，不含用户令牌或应用私钥。
internal fun searchKey(img: String, sub: String): String {
    val names = img + sub
    if (img.length != 32 || sub.length != 32) throw IOException("Invalid search parameters")
    val positions = intArrayOf(
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
        27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
    )
    return buildString { positions.forEach { append(names[it]) } }
}

internal fun webParameters(fields: Map<String, String>, key: String, timestamp: Long): Map<String, String> {
    val encoded = (fields + ("wts" to timestamp.toString())).toSortedMap().mapValues { (_, value) ->
        URLEncoder.encode(value.filterNot { it in "!'()*" }, "UTF-8").replace("+", "%20").replace("%7E", "~")
    }
    val query = encoded.entries.joinToString("&") { "${it.key}=${it.value}" }
    return encoded + ("w_rid" to (query + key).encodeUtf8().md5().hex())
}
