package com.example.freemusic.di

import android.content.Context
import androidx.room.Room
import com.example.freemusic.data.local.FreeMusicDatabase
import com.example.freemusic.data.local.dao.DownloadDao
import com.example.freemusic.data.local.dao.FavoriteDao
import com.example.freemusic.data.local.dao.PlayHistoryDao
import com.example.freemusic.data.local.dao.PlaylistDao
import com.example.freemusic.data.local.dao.TrackDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FreeMusicDatabase = Room
        .databaseBuilder(context, FreeMusicDatabase::class.java, FreeMusicDatabase.NAME)
        // 外键级联删除依赖 SQLite 的外键约束，Room 默认不开启。
        .setJournalMode(androidx.room.RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
        .build()

    @Provides
    fun provideTrackDao(database: FreeMusicDatabase): TrackDao = database.trackDao()

    @Provides
    fun provideFavoriteDao(database: FreeMusicDatabase): FavoriteDao = database.favoriteDao()

    @Provides
    fun providePlaylistDao(database: FreeMusicDatabase): PlaylistDao = database.playlistDao()

    @Provides
    fun providePlayHistoryDao(database: FreeMusicDatabase): PlayHistoryDao = database.playHistoryDao()

    @Provides
    fun provideDownloadDao(database: FreeMusicDatabase): DownloadDao = database.downloadDao()
}
