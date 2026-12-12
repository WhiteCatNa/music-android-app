package com.example.freemusic

import com.example.freemusic.data.SampleMusicRepository
import com.example.freemusic.data.remote.searchPage
import com.example.freemusic.data.repository.eligibleSongs
import com.example.freemusic.di.CatalogModule
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliPage
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.repository.AudioInspector
import com.example.freemusic.domain.repository.MusicRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import org.json.JSONObject
import javax.inject.Singleton

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [CatalogModule::class],
)
object TestCatalogModule {
    @Provides
    fun provideInspector(): AudioInspector = AudioInspector { track ->
        if (track.id == "netease-123") AudioStatus.RESPONDED else AudioStatus.UNAVAILABLE
    }

    @Provides
    @Singleton
    fun provideMusicRepository(): MusicRepository = object : MusicRepository by SampleMusicRepository() {
        override suspend fun searchNetease(query: String) = Outcome.Success(
            if (query == "Ocean" ||
                query == "https://music.163.com/song?id=123"
            ) {
                JSONObject(CLOUD_DETAILS).eligibleSongs()
            } else {
                emptyList()
            },
        )

        override suspend fun searchBili(query: String, page: Int): Outcome<BiliPage> =
            Outcome.Success(if (query == "Ocean" && page == 1) searchFixture() else BiliPage(emptyList(), false))
    }

    const val CLOUD_DETAILS = """{"code":200,"songs":[{"id":123,"duration":75000,"name":"Ocean Song",
        "fee":0,"artists":[{"name":"乐队"}],"album":{"name":"测试专辑"}}]}"""

    fun searchFixture() = JSONObject(
        """{"code":0,"data":{"numPages":1,"result":[{"typeid":193,"mid":1745584728,
            "title":"Ocean Studio","duration":"5:07","author":"音乐作者","bvid":"BV1abcDE1234"}]}}""",
    ).searchPage(1)
}
