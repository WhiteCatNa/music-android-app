package com.example.freemusic.data

import android.app.Application
import com.example.freemusic.data.remote.BiliSearchSession
import com.example.freemusic.data.repository.BiliSearch
import com.example.freemusic.di.NetworkModule
import com.example.freemusic.domain.model.BiliAudioRef
import com.example.freemusic.domain.model.BiliLink
import com.example.freemusic.domain.model.MusicShare
import com.example.freemusic.domain.model.Outcome
import com.example.freemusic.domain.model.ShortMusicLink
import com.example.freemusic.domain.model.getOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class BiliListsTest {
    private val profile = "https://space.bilibili.com/123"
    private val lists = "$profile/lists"
    private val season = BiliLink.Collection(123, 818)
    private val series = season.copy(series = true)
    private val meta = """{"mid":123,"name":"<b>乐队</b> · 新歌","season_id":818,"total":21}"""
    private val seriesMeta = """{"mid":123,"name":"现场音乐","series_id":818,"total":21,"state":2}"""
    private val page = """{"page_num":1,"page_size":20,"total":21}"""
    private val bvid = "BV1abcDE1234"
    private val archive = """{"bvid":"$bvid","title":"清风 MV","duration":242,"state":0,"ugc_pay":0,"interactive_video":false}"""
    private var account = """{"items_lists":{"page":$page,"seasons_list":[{"meta":$meta,"archives":[$archive]},{"meta":$meta}],
        "series_list":[{"meta":$seriesMeta}]}}"""
    private var playlist = """{"meta":$meta,"page":$page,"archives":[$archive,$archive]}"""
    private var details = """{"meta":$seriesMeta}"""
    private var entries = """{"page":{"num":2,"size":20,"total":21},"archives":[$archive]}"""
    private val requests = CopyOnWriteArrayList<Request>()
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        requests += request
        val data = when (request.url.encodedPath) {
            "/x/polymer/web-space/seasons_series_list" -> account
            "/x/polymer/web-space/seasons_archives_list" -> playlist
            "/x/series/series" -> details
            "/x/series/archives" -> entries
            else -> error("Browsing must not request other addresses or media")
        }
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body("""{"code":0,"data":$data}""".toResponseBody()).build()
    }.build()
    private val api = NetworkModule.provideBiliSearchApi(client)
    private val search = BiliSearch(api, BiliSearchSession(api), Dispatchers.IO)

    @Test
    fun canonicalizesOnlySupportedPublicListForms() {
        assertEquals(BiliLink.Lists(123), BiliLink.parse("$lists/?spm=unused"))
        assertEquals(season, BiliLink.parse("$lists/818"))
        assertEquals(season, BiliLink.parse("$profile/channel/collectiondetail?sid=818"))
        assertEquals(series, BiliLink.parse("$profile/channel/seriesdetail?ctype=0&sid=818"))
        assertEquals(series, BiliLink.parse("https://www.bilibili.com/list/123?sid=818&bvid=$bvid"))
        assertEquals(series.canonical, MusicShare.fromIntent("【试听推荐】 $lists/818?from=ignored&type=series#unused"))
        assertEquals(season.canonical, ShortMusicLink.parse("b23.tv/aBcD")?.destination("$lists/818?type=season&spm=x"))
        assertEquals(series, BiliLink.parse(series.canonical))
        assertEquals(season, BiliLink.parse(season.canonical))
    }

    @Test
    fun rejectsInvalidIdsAmbiguousLinksAndForeignHostsWithoutNetworkCalls() = runBlocking {
        listOf(
            "$lists/0", "$lists/-9", "$lists/818?type=unknown", "$lists/818?type=series&type=season",
            "$lists/818?sid=991", "$profile/channel/seriesdetail?sid=818&sid=912",
            "$profile/channel/seriesdetail?sid=818&type=season", "$lists/818/video",
            "https://space.bilibili.com.example.org/123/lists/818", "$lists/818?type",
        ).forEach {
            assertNull(it, BiliLink.parse(it))
            assertTrue(search.search(it, 1).getOrNull()?.tracks.isNullOrEmpty())
        }
        assertTrue(requests.isEmpty())
    }

    @Test
    fun keepsSeriesSeparateFromSeasonsAndNeverUsesPreviewTracks() = runBlocking {
        val result = requireNotNull(search.search(lists, 1).getOrNull())
        assertTrue(result.tracks.isEmpty() && result.hasMore)
        assertEquals(listOf(season, series), result.lists.map { it.link })
        assertEquals(listOf("乐队 · 新歌", "现场音乐"), result.lists.map { it.name })
        assertEquals(listOf(21, 21), result.lists.map { it.count })
        val request = requests.single()
        assertEquals("api.bilibili.com", request.url.host)
        assertEquals("123", request.url.queryParameter("mid"))
        assertEquals("https://space.bilibili.com/", request.header("Referer"))
        assertNull(request.header("Cookie"))
        account = account.replace("\"mid\":123", "\"mid\":89")
        assertTrue(requireNotNull(search.search(lists, 1).getOrNull()).lists.isEmpty())
        assertTrue(search.search(lists, 2) is Outcome.Failure)
    }

    @Test
    fun seasonPreservesOrderAndExcludesPreviewsPrivatePaidAndNonMusicItems() = runBlocking {
        val unsafe = listOf(
            "ugc_pay" to 1, "no_background" to 1, "is_preview" to 1, "is_private" to true,
            "interactive_video" to true, "title" to "清风 翻唱", "title" to "新歌预告",
            "duration" to 30, "state" to -1, "mid" to 87, "videos" to 2, "tid" to 100,
            "owner" to JSONObject("""{"mid":789}"""), "rights" to JSONObject("""{"pay":1}"""),
        ).mapIndexed { i, (field, value) ->
            JSONObject(archive).put("bvid", "BV1abcDE${4000 + i}").put(field, value)
        }
        val last = archive.replace(bvid, "BV1abcDE5000").replace("清风 MV", "《月色》")
        playlist = playlist.replace("[$archive,$archive]", "[$archive,${unsafe.joinToString()},$archive,$last]")
        val result = requireNotNull(search.search(season.canonical, 1).getOrNull())
        assertEquals(listOf("清风 MV", "《月色》"), result.tracks.map { it.title })
        assertEquals("乐队 · 新歌", result.collection)
        assertTrue(result.hasMore)
        val track = result.tracks.first()
        assertEquals("UP 主 · UID123", track.artist)
        assertFalse(track.downloadAllowed)
        assertEquals(BiliAudioRef(bvid, 123, 242), BiliAudioRef.restore(track.id, track.streamUrl))
        assertEquals("818", requests.single().url.queryParameter("season_id"))
    }

    @Test
    fun wrongIdentityOrNonPublicDetailsBlockTheSeriesBeforeRequestingItsSongs() = runBlocking {
        val valid = details
        listOf("mid" to 654, "series_id" to 654, "is_private" to 1, "is_charge_video" to 1, "state" to 0).forEach { (key, value) ->
            details = JSONObject(valid).apply { getJSONObject("meta").put(key, value) }.toString()
            assertTrue(search.search(series.canonical, 2) is Outcome.Failure)
        }
        assertTrue(requests.all { it.url.encodedPath == "/x/series/series" })
        playlist = playlist.replace("\"mid\":123", "\"mid\":456")
        assertTrue(search.search(season.canonical, 1) is Outcome.Failure)
        playlist = playlist.replace("\"mid\":456", "\"mid\":123").replace("\"season_id\":818", "\"season_id\":999")
        assertTrue(search.search(season.canonical, 1) is Outcome.Failure)
    }

    @Test
    fun seriesChecksOwnershipAndVerifiesPaginationBeforeShowingSongs() = runBlocking {
        val result = requireNotNull(search.search(series.canonical, 2).getOrNull())
        assertFalse(result.hasMore)
        assertEquals("现场音乐", result.collection)
        assertEquals("清风 MV", result.tracks.single().title)
        assertEquals(listOf("/x/series/series", "/x/series/archives"), requests.map { it.url.encodedPath })
        assertEquals("818", requests.first().url.queryParameter("series_id"))
        assertEquals("123", requests.last().url.queryParameter("mid"))
        assertEquals("2", requests.last().url.queryParameter("pn"))
        assertEquals("true", requests.last().url.queryParameter("only_normal"))
        assertTrue(search.search(series.canonical, 1) is Outcome.Failure)
        entries = """{"v_voucher":"limited"}"""
        assertTrue(search.search(series.canonical, 2) is Outcome.Failure)
    }
}
