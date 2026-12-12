package com.example.freemusic.di

import com.example.freemusic.data.SampleMusicRepository
import com.example.freemusic.data.mediastore.LocalMusicRepository
import com.example.freemusic.data.repository.AudiusMusicRepository
import com.example.freemusic.data.repository.BiliSearch
import com.example.freemusic.data.repository.JamendoCatalog
import com.example.freemusic.data.repository.MusicCatalog
import com.example.freemusic.data.repository.NeteaseCatalog
import com.example.freemusic.data.repository.RoomLibraryRepository
import com.example.freemusic.data.repository.SourceInspector
import com.example.freemusic.data.repository.WorkManagerDownloadRepository
import com.example.freemusic.domain.repository.AudioInspector
import com.example.freemusic.domain.repository.DownloadRepository
import com.example.freemusic.domain.repository.LibraryRepository
import com.example.freemusic.domain.repository.LocalMusicSource
import com.example.freemusic.domain.repository.MusicRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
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
}

/** 单独成模块，方便仪器化测试用示例曲库替换，避免 UI 测试打到真实 Audius。 */
@Module
@InstallIn(SingletonComponent::class)
object CatalogModule {
    @Provides
    fun provideInspector(inspector: SourceInspector): AudioInspector = inspector

    @Provides
    @Singleton
    fun provideMusicRepository(
        audius: AudiusMusicRepository,
        jamendo: JamendoCatalog,
        bili: BiliSearch,
        netease: NeteaseCatalog,
    ): MusicRepository = MusicCatalog(audius, jamendo, bili, netease)
}
