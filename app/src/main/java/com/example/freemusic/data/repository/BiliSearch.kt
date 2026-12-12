package com.example.freemusic.data.repository

import com.example.freemusic.data.remote.BiliSearchApi
import com.example.freemusic.data.remote.BiliSearchSession
import com.example.freemusic.data.remote.readMetadata
import com.example.freemusic.data.remote.searchPage
import com.example.freemusic.data.remote.viewPage
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.BiliAudioRef
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.BiliPage
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.preferRecordings
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BiliSearch @Inject constructor(
    private val api: BiliSearchApi,
    private val session: BiliSearchSession,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    suspend fun search(query: String, page: Int): Outcome<BiliPage> = catalogRequest(io) {
        val text = query.trim()
        val bvid = BiliAudioRef.extractId(text)
        when {
            page !in 1..50 || text.isBlank() -> BiliPage(emptyList(), false)
            bvid != null && page == 1 -> {
                val known = BiliCatalog.byId["bilibili-$bvid"]
                if (known != null) {
                    BiliPage(listOf(known.track), false)
                } else {
                    api.view(bvid).readMetadata().viewPage(bvid)
                }
            }
            bvid != null || BiliAudioRef.looksLikeLink(text) || text.length > 120 -> BiliPage(emptyList(), false)
            else -> {
                val hits = session.search(BiliCatalog.lookup(text), page).searchPage(page)
                hits.copy(tracks = hits.tracks.preferRecordings(text))
            }
        }
    }
}
