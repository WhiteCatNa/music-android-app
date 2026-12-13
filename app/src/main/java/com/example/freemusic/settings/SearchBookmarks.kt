package com.example.freemusic.settings

import com.example.freemusic.domain.model.SearchBookmark
import com.example.freemusic.domain.model.SearchSource
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal fun String?.bookmarks(): List<SearchBookmark> {
    if (isNullOrBlank()) return emptyList()
    val array = try {
        JSONArray(this)
    } catch (_: JSONException) {
        return emptyList()
    }
    return (0 until minOf(array.length(), SearchBookmark.LIMIT)).mapNotNull { i ->
        val item = array.optJSONObject(i) ?: return@mapNotNull null
        val mode = SearchSource.entries.find { it.name == item.optString("source") } ?: return@mapNotNull null
        val target = SearchBookmark.from(item.optString("query", ""), mode)
        target?.rename(item.optString("name", ""))
    }.distinctBy { it.key }
}

internal fun List<SearchBookmark>.serialize() = JSONArray().apply {
    for (item in this@serialize) {
        put(JSONObject().put("name", item.name).put("source", item.source.name).put("query", item.query))
    }
}.toString()
