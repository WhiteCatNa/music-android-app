package com.example.freemusic.data

import android.app.Application
import android.content.Context
import androidx.core.net.toUri
import androidx.media3.datasource.DataSpec
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.freemusic.data.download.DownloadFileStore
import com.example.freemusic.data.download.DownloadWorker
import com.example.freemusic.data.download.resumedLength
import com.example.freemusic.data.local.FreeMusicDatabase
import com.example.freemusic.data.local.LegacyPreferencesMigration
import com.example.freemusic.data.local.entity.DownloadEntity
import com.example.freemusic.data.local.readLegacyBackup
import com.example.freemusic.data.repository.RoomLibraryRepository
import com.example.freemusic.data.repository.WorkManagerDownloadRepository
import com.example.freemusic.domain.model.DownloadStatus
import com.example.freemusic.domain.model.PlayerState
import com.example.freemusic.domain.model.RepeatMode
import com.example.freemusic.domain.repository.LibraryRepository
import com.example.freemusic.domain.repository.LocalMusicSource
import com.example.freemusic.localTrack
import com.example.freemusic.onlineTrack
import com.example.freemusic.player.OfflineAudioResolver
import com.example.freemusic.player.PlaybackStore
import com.example.freemusic.player.sameCheckpoint
import com.google.common.util.concurrent.ListenableFuture
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class RecoveryTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private inline fun withDatabase(block: (FreeMusicDatabase) -> Unit) {
        val db = Room.inMemoryDatabaseBuilder(context, FreeMusicDatabase::class.java).allowMainThreadQueries().build()
        try {
            block(db)
        } finally {
            db.close()
        }
    }

    @Test
    fun missingPermissionDefersOnlyUnresolvedSongs() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val local = mockk<LocalMusicSource>()
        coEvery { local.getById("local-7") } throws SecurityException()
        val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
        val ids = setOf("mozart-violin-3", "local-7")
        prefs.edit().putStringSet("favorites", ids).putStringSet("playlist:我的歌单", ids).commit()
        withDatabase { db ->
            val migration = LegacyPreferencesMigration(context, db, SampleMusicRepository(), local, dispatcher)
            migration.migrateIfNeeded()
            assertEquals(setOf("local-7"), prefs.getStringSet("favorites", null))
            assertEquals(listOf("mozart-violin-3"), db.favoriteDao().observeIds().first())
            coEvery { local.getById("local-7") } returns localTrack("7")
            migration.migrateIfNeeded()
            migration.migrateIfNeeded()
            assertTrue(prefs.all.isEmpty())
            assertEquals(ids, db.favoriteDao().observeIds().first().toSet())
            val playlist = db.playlistDao().observePlaylists().first().single()
            assertEquals(2, playlist.trackCount)
            assertEquals(listOf(0, 1), db.playlistDao().crossRefs(playlist.id).map { it.position })
        }
    }

    @Test
    fun readsOnlyLibraryPreferences() {
        val xml = """<map>
            <set name="favorites"><string>local-9</string></set>
            <set name="playlists"><string>Test A</string></set>
            <set name="playlist:test-a"><string>mozart-violin-3</string></set>
        </map>
        """
        assertEquals(setOf("local-9"), readLegacyBackup(xml.byteInputStream())["favorites"])
        assertThrows(IllegalArgumentException::class.java) {
            readLegacyBackup("""<map><set name="unknown"/></map>""".byteInputStream())
        }
        assertThrows(IllegalArgumentException::class.java) { readLegacyBackup("<!DOCTYPE map><map/>".byteInputStream()) }
    }

    @Test
    fun checkpointRestoresSelectionOrderModesAndPausedPosition() = runTest {
        val tracks = listOf(localTrack("6"), onlineTrack("A"))
        val library = mockk<LibraryRepository>()
        coEvery { library.cacheTracks(tracks) } returns Unit
        coEvery { library.getTracks(listOf("local-6", "A")) } returns tracks
        val io = UnconfinedTestDispatcher(testScheduler)
        val initial = PlayerState(
            currentTrack = tracks[1],
            queue = tracks,
            currentIndex = 1,
            positionMs = 5_200,
            shuffleEnabled = true,
            repeatMode = RepeatMode.ALL,
            isPlaying = true,
        )
        val state = MutableStateFlow(initial)
        val store = PlaybackStore(context, library, io)
        assertFalse(store.hasQueue())
        assertEquals(null, store.restore())
        backgroundScope.launch(io) { store.observe(state) }
        assertTrue(PlaybackStore(context, library, io).hasQueue())
        assertTrue(sameCheckpoint(initial, initial.copy(positionMs = 5_700)))
        state.value = initial.copy(isPlaying = false, positionMs = 5_800)
        assertFalse(sameCheckpoint(initial, state.value))
        assertEquals(state.value, PlaybackStore(context, library, io).restore())
        coVerify(exactly = 1) { library.cacheTracks(tracks) }
    }

    @Test
    fun startupReconcilesWaitingCancelledAndMissingDownloads() = runTest {
        withDatabase { db ->
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            val files = DownloadFileStore(context)
            val dao = db.downloadDao()
            val work = mockk<WorkManager>()
            val downloads = WorkManagerDownloadRepository(work, dao, db.trackDao(), files, mockk(), dispatcher)
            val ids = listOf("wait", "cancel", "gone", "ready")
            RoomLibraryRepository(db, dispatcher).cacheTracks(ids.map { onlineTrack(it) })
            for (id in ids.take(2)) {
                dao.upsert(DownloadEntity(id, DownloadStatus.RUNNING, 50, null, 2, 4, 1))
                val info = mockk<WorkInfo>()
                every { info.state } returns if (id == "wait") WorkInfo.State.ENQUEUED else WorkInfo.State.CANCELLED
                val future = mockk<ListenableFuture<List<WorkInfo>>>()
                every { future.get() } returns listOf(info)
                every { work.getWorkInfosForUniqueWork(DownloadWorker.workName(id)) } returns future
            }
            files.partialFile("cancel").writeText("ab")
            for (id in ids.takeLast(2)) {
                val file = files.finalFile(id, "mp3")
                if (id == "ready") file.writeText("abcd")
                dao.upsert(DownloadEntity(id, DownloadStatus.COMPLETED, 100, file.absolutePath, 4, 4, 1))
            }
            every { work.getWorkInfosByTagFlow(DownloadWorker.TAG) } returns flowOf(emptyList())
            downloads.monitorDownloads()
            assertEquals(DownloadStatus.QUEUED, dao.find("wait")?.status)
            assertNull(dao.find("cancel"))
            assertFalse(files.partialFile("cancel").exists())
            assertEquals(DownloadStatus.FAILED, dao.find("gone")?.status)
            assertEquals(mapOf("ready" to files.finalFile("ready", "mp3").absolutePath), downloads.playableLocalPaths(ids))
        }
    }

    @Test
    fun queuedStreamUsesNewDownloadAtOpenButNeverSwitchesBytesMidStream() = runTest {
        withDatabase { db ->
            val track = onlineTrack("late")
            RoomLibraryRepository(db, UnconfinedTestDispatcher(testScheduler)).cacheTracks(listOf(track))
            val dao = db.downloadDao()
            val request = DataSpec.Builder().setUri(track.streamUrl).setKey(track.id).build()
            val activeStream = OfflineAudioResolver(dao)
            assertEquals(request.uri, activeStream.resolveDataSpec(request).uri)
            val audio = DownloadFileStore(context).finalFile(track.id, "mp3").apply { writeText("audio") }
            dao.upsert(DownloadEntity(track.id, DownloadStatus.COMPLETED, 100, audio.absolutePath, 5, 5, 10))

            // 已开启的网络流继续使用原地址。队列中的同一请求重新打开后读取刚下载的文件。
            assertEquals(request.uri, activeStream.resolveDataSpec(request.subrange(2)).uri)
            val reopened = OfflineAudioResolver(dao)
            assertEquals(audio.toUri(), reopened.resolveDataSpec(request).uri)
            assertEquals(2L, reopened.resolveDataSpec(request.subrange(2)).position)
            assertEquals(audio.toUri(), reopened.resolveDataSpec(request.subrange(2)).uri)
            val other = request.withUri("https://example.com/other".toUri())
            assertEquals(other.uri, OfflineAudioResolver(dao).resolveDataSpec(other).uri)
            audio.writeText("bad")
            assertEquals(request.uri, OfflineAudioResolver(dao).resolveDataSpec(request).uri)
            assertEquals(DownloadStatus.FAILED, dao.find(track.id)?.status)
        }
    }

    @Test
    fun deletingOneDownloadKeepsOtherTracksWithSimilarNames() {
        val files = DownloadFileStore(context)
        files.partialFile("song").writeText("ab")
        val other = files.finalFile("song.live", "mp3").apply { writeText("abcd") }
        files.deleteAll("song")
        assertTrue(other.exists())
        assertFalse(files.partialFile("song").exists())
    }

    @Test
    fun staleWorkerProgressCannotResurrectDeletedDownload() = runTest {
        withDatabase { db ->
            val library = RoomLibraryRepository(db, UnconfinedTestDispatcher(testScheduler))
            library.cacheTracks(listOf(onlineTrack("id")))
            val dao = db.downloadDao()
            dao.upsert(DownloadEntity("id", DownloadStatus.QUEUED, 0, null, 0, 0, 1))
            dao.delete("id")
            dao.setProgress("id", DownloadStatus.RUNNING, 10, null, 1, 10, 2)
            assertNull(dao.find("id"))
        }
    }

    @Test
    fun bulkLookupPreservesQueueOrderAcrossSqliteParameterLimit() = runTest {
        withDatabase { db ->
            val library = RoomLibraryRepository(db, UnconfinedTestDispatcher(testScheduler))
            val tracks = List(1_002) { onlineTrack("track-$it") }
            library.cacheTracks(tracks)
            val order = tracks.reversed() + tracks.first()
            assertEquals(order, library.getTracks(order.map { it.id }))
            val id = library.createPlaylist("列表")
            assertTrue(library.addToPlaylist(id, tracks.first()))
            assertFalse(library.addToPlaylist(id, tracks.first()))
        }
    }

    @Test
    fun resumeRequiresMatchingOffsetAndCompleteRange() {
        assertEquals(500L, resumedLength("bytes 100-499/500", 100, 400))
        assertEquals(500L, resumedLength("bytes 100-499/500", 100, -1))
        assertNull(resumedLength(null, 100, 400))
        assertNull(resumedLength("bytes 0-399/500", 100, 400))
        assertNull(resumedLength("bytes 100-499/500", 100, 300))
        assertNull(resumedLength("bytes 100-299/500", 100, 200))
    }
}
