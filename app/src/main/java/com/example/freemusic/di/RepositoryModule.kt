package com.example.freemusic.di

import android.content.Context
import com.example.freemusic.data.SampleMusicRepository
import com.example.freemusic.data.local.FreeMusicDatabase
import com.example.freemusic.data.local.LegacyPreferencesMigration
import com.example.freemusic.data.mediastore.LocalMusicRepository
import com.example.freemusic.data.remote.AudiusApi
import com.example.freemusic.data.repository.AudiusMusicRepository
import com.example.freemusic.data.repository.RoomLibraryRepository
import com.example.freemusic.data.repository.WorkManagerDownloadRepository
import com.example.freemusic.domain.repository.DownloadRepository
import com.example.freemusic.domain.repository.LibraryRepository
import com.example.freemusic.domain.repository.LocalMusicSource
import com.example.freemusic.domain.repository.MusicRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindingModule {
    @Binds
    @Singleton
    abstract fun bindLibraryRepository(impl: RoomLibraryRepository): LibraryRepository

    @Binds
    @Singleton
    abstract fun bindDownloadRepository(impl: WorkManagerDownloadRepository): DownloadRepository

    @Binds
    @Singleton
    abstract fun bindLocalMusicSource(impl: LocalMusicRepository): LocalMusicSource
}

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {
    @Provides
    @Singleton
    @FallbackCatalog
    fun provideFallbackCatalog(): MusicRepository = SampleMusicRepository()

    @Provides
    @Singleton
    fun provideLegacyMigration(
        @ApplicationContext context: Context,
        database: FreeMusicDatabase,
        musicRepository: MusicRepository,
    ): LegacyPreferencesMigration = LegacyPreferencesMigration(context, database, musicRepository)
}

/** 单独成模块，方便仪器化测试用示例曲库替换，避免 UI 测试打到真实 Audius。 */
@Module
@InstallIn(SingletonComponent::class)
object CatalogModule {
    @Provides
    @Singleton
    fun provideMusicRepository(
        api: AudiusApi,
        @FallbackCatalog fallback: MusicRepository,
        @IoDispatcher dispatcher: CoroutineDispatcher,
    ): MusicRepository = AudiusMusicRepository(
        api = api,
        fallback = fallback,
        dispatcher = dispatcher,
    )
}
