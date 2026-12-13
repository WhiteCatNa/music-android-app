package com.example.freemusic.data.repository

import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.repository.MusicRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withTimeoutOrNull

/** 首页优先展示网易云热歌，慢请求才并发获取备用榜单。搜索时独立请求各平台，避免慢请求挡住已返回的歌曲。 */
internal class MusicCatalog(
    private val audius: MusicRepository,
    private val jamendo: JamendoCatalog,
    private val bili: BiliSearch,
    private val netease: NeteaseCatalog,
) : MusicRepository {
    override suspend fun searchNetease(query: String) = netease.search(query)

    override suspend fun cloudPage(query: String, page: Int) = netease.page(query, page)

    override suspend fun searchBili(query: String, page: Int) = bili.search(query, page)

    override suspend fun getFeaturedTracks(): Outcome<List<Track>> = coroutineScope {
        val backup = async {
            delay(600)
            audius.getFeaturedTracks()
        }
        val preferred = withTimeoutOrNull(3_000) { netease.featured() }
        if (preferred is Outcome.Success && preferred.data.isNotEmpty()) {
            backup.cancel()
            preferred
        } else {
            backup.await()
        }
    }

    override fun searchSources(query: String): Flow<Outcome<List<Track>>> {
        val text = query.trim()
        return if (text.isEmpty()) {
            flow { emit(getFeaturedTracks()) }
        } else {
            merge(flow { emit(netease.search(text)) }, audius.searchSources(text), flow { emit(jamendo.search(text)) })
                .filterNot { it is Outcome.Success && it.data.isEmpty() }
        }
    }

    override suspend fun searchTracks(query: String): Outcome<List<Track>> {
        val results = searchSources(query).toList()
        val tracks = results.filterIsInstance<Outcome.Success<List<Track>>>().flatMap { it.data }.distinctBy { it.id }
        return if (tracks.isEmpty()) {
            results.filterIsInstance<Outcome.Failure>().firstOrNull() ?: Outcome.Success(emptyList())
        } else {
            Outcome.Success(tracks)
        }
    }

    override suspend fun getTrack(id: String): Track? = when {
        id.startsWith("netease-") -> netease.getTrack(id)
        id.startsWith("bilibili-") -> BiliCatalog.byId[id]?.track
        id.startsWith(JamendoCatalog.PREFIX) -> jamendo.getTrack(id)
        id.startsWith("local-") -> null
        else -> audius.getTrack(id)
    }
}
