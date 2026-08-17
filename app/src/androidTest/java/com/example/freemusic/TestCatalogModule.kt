package com.example.freemusic

import com.example.freemusic.data.SampleMusicRepository
import com.example.freemusic.di.CatalogModule
import com.example.freemusic.domain.repository.MusicRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Singleton

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [CatalogModule::class],
)
object TestCatalogModule {
    @Provides
    @Singleton
    fun provideMusicRepository(): MusicRepository = SampleMusicRepository()
}
