package com.example.freemusic

import androidx.core.net.toUri
import androidx.test.platform.app.InstrumentationRegistry
import com.example.freemusic.data.SampleMusicRepository
import com.example.freemusic.data.remote.searchPage
import com.example.freemusic.data.repository.eligibleSongs
import com.example.freemusic.di.CatalogModule
import com.example.freemusic.domain.model.AudioStatus
import com.example.freemusic.domain.model.BiliCatalog
import com.example.freemusic.domain.model.BiliLink
import com.example.freemusic.domain.model.BiliPage
import com.example.freemusic.domain.model.BiliPlaylist
import com.example.freemusic.domain.model.CloudPage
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
        when (track.id) {
            "netease-123", "netease-129", BiliCatalog.songs.first().track.id -> AudioStatus.RESPONDED
            else -> AudioStatus.UNAVAILABLE
        }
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

        override suspend fun cloudPage(query: String, page: Int): Outcome<CloudPage> {
            if (query != "https://music.163.com/playlist?id=8877") return super.cloudPage(query, page)
            val song = JSONObject(CLOUD_DETAILS).eligibleSongs().single()
            val tracks = (123..if (page == 1) 123 else 129).map { id ->
                song.copy(id = "netease-$id", title = "Ocean $id", streamUrl = "cloudmusic://song/$id/75000")
            }
            return Outcome.Success(CloudPage(tracks, page == 1, "周末音乐测试"))
        }

        override suspend fun searchBili(query: String, page: Int): Outcome<BiliPage> {
            val link = BiliLink.Collection(103L, 88L, series = true)
            val item = BiliPlaylist(link, "乐队现场测试", 6)
            val result = when {
                page != 1 -> BiliPage(emptyList(), false)
                query == "Ocean" -> searchFixture()
                query == BiliLink.Lists(103L).canonical -> BiliPage(emptyList(), false, lists = listOf(item))
                query == link.canonical -> searchFixture().copy(collection = item.name)
                else -> BiliPage(emptyList(), false)
            }
            return Outcome.Success(result)
        }
    }

    const val CLOUD_DETAILS = """{"code":200,"songs":[{"id":123,"duration":75000,"name":"Ocean Song",
        "fee":0,"artists":[{"name":"乐队"}],"album":{"name":"测试专辑"}}]}"""

    fun searchFixture() = JSONObject(
        """{"code":0,"data":{"numPages":1,"result":[{"typeid":193,"mid":1745584728,
            "title":"Ocean Studio","duration":"5:07","author":"音乐作者","bvid":"BV1abcDE1234"}]}}""",
    ).searchPage(1)
}
