package com.example.freemusic

import androidx.core.net.toUri
import androidx.test.platform.app.InstrumentationRegistry
import com.example.freemusic.data.SampleMusicRepository
import com.example.freemusic.data.remote.searchPage
import com.example.freemusic.data.repository.eligibleSongs
import com.example.freemusic.di.CatalogModule
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliPage
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.TrackSource
import com.example.freemusic.domain.model.map
import com.example.freemusic.domain.repository.AudioInspector
import com.example.freemusic.domain.repository.MusicRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import javax.inject.Singleton

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [CatalogModule::class],
)
object TestCatalogModule {
    // 沿用示例目录的标题和搜索逻辑。首页播放、封面和通知不应访问真实的站点。
    private val sampleUri by lazy {
        val runner = InstrumentationRegistry.getInstrumentation()
        val file = File(runner.targetContext.cacheDir, "catalog-test.mp3")
        runner.context.assets.open("silent-stream.mp3").use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        file.toUri().toString()
    }

    private fun Track.fixture() = copy(
        durationMs = 75_000,
        streamUrl = sampleUri,
        artworkUrl = "",
        licenseName = "测试音频",
        licenseUrl = "",
        downloadAllowed = false,
        downloadUrl = null,
        source = TrackSource.LOCAL,
    )

    @Provides
    fun provideInspector(): AudioInspector = AudioInspector { track ->
        if (track.id == "netease-123") AudioStatus.RESPONDED else AudioStatus.UNAVAILABLE
    }

    @Provides
    @Singleton
    fun provideMusicRepository(): MusicRepository = object : MusicRepository {
        private val samples = SampleMusicRepository()

        override suspend fun getFeaturedTracks() = searchTracks("")

        override suspend fun searchTracks(query: String) = withContext(Dispatchers.IO) {
            samples.searchTracks(query).map { tracks -> tracks.map { it.fixture() } }
        }

        override suspend fun getTrack(id: String) = withContext(Dispatchers.IO) { samples.getTrack(id)?.fixture() }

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
