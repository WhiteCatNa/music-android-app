package com.example.freemusic.data.repository

import com.example.freemusic.data.remote.BiliSearchApi
import com.example.freemusic.data.remote.BiliSearchSession
import com.example.freemusic.data.remote.audioMenu
import com.example.freemusic.data.remote.audioPublications
import com.example.freemusic.data.remote.audioSong
import com.example.freemusic.data.remote.collectionPage
import com.example.freemusic.data.remote.favoritesPage
import com.example.freemusic.data.remote.listsPage
import com.example.freemusic.data.remote.publicationPage
import com.example.freemusic.data.remote.readMetadata
import com.example.freemusic.data.remote.searchPage
import com.example.freemusic.data.remote.viewPage
import com.example.freemusic.di.IoDispatcher
import com.example.freemusic.domain.model.BiliAudioRef
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.BiliLink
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
        val link = BiliLink.parse(text)
        when {
            page !in 1..50 || text.isBlank() -> BiliPage(emptyList(), false)
            link is BiliLink.Publisher && link.audio ->
                api.audioPublications(link.mid, page).readMetadata().audioPublications(link, page)
            link is BiliLink.Publisher -> session.publishes(link, page).publicationPage(link.mid, page)
            link is BiliLink.Audio && link.menu -> api.menu(link.number, page).readMetadata().audioMenu(link.number, page)
            link is BiliLink.Audio && page == 1 -> api.song(link.number).readMetadata().audioSong(link.number)
            link is BiliLink.Favorites -> api.favorites(link.id, page).readMetadata().favoritesPage(link.id, page)
            link is BiliLink.Lists -> api.lists(link.mid, page).readMetadata().listsPage(link.mid, page)
            link is BiliLink.Collection -> api.collectionPage(link, page)
            link is BiliLink.Video && page == 1 -> video(link)
            link != null || BiliAudioRef.looksLikeLink(text) || text.length > 120 -> BiliPage(emptyList(), false)
            else -> {
                val hits = session.search(BiliCatalog.lookup(text), page).searchPage(page)
                hits.copy(tracks = hits.tracks.preferRecordings(text))
            }
        }
    }

    private suspend fun video(link: BiliLink.Video): BiliPage {
        val known = BiliCatalog.byId["bilibili-${link.bvid}"]
        if (known == null) return api.view(link.bvid).readMetadata().viewPage(link)
        return BiliPage(listOfNotNull(known.track.takeIf { (link.part ?: 1) == 1 }), false)
    }
}
