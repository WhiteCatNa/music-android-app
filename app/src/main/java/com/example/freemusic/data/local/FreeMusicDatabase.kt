package com.example.freemusic.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.example.freemusic.data.local.dao.DownloadDao
import com.example.freemusic.data.local.dao.FavoriteDao
import com.example.freemusic.data.local.dao.PlayHistoryDao
import com.example.freemusic.data.local.dao.PlaylistDao
import com.example.freemusic.data.local.dao.TrackDao
import com.example.freemusic.data.local.entity.DownloadEntity
import com.example.freemusic.data.local.entity.FavoriteEntity
import com.example.freemusic.data.local.entity.PlayHistoryEntity
import com.example.freemusic.data.local.entity.PlaylistEntity
import com.example.freemusic.data.local.entity.PlaylistTrackCrossRef
import com.example.freemusic.data.local.entity.TrackEntity
import com.example.freemusic.domain.model.DownloadStatus
import com.example.freemusic.domain.model.TrackSource

class Converters {
    @TypeConverter
    fun fromTrackSource(value: TrackSource): String = value.name

    @TypeConverter
    fun toTrackSource(value: String): TrackSource = runCatching { TrackSource.valueOf(value) }.getOrDefault(TrackSource.ONLINE)

    @TypeConverter
    fun fromDownloadStatus(value: DownloadStatus): String = value.name

    @TypeConverter
    fun toDownloadStatus(value: String): DownloadStatus =
        runCatching { DownloadStatus.valueOf(value) }.getOrDefault(DownloadStatus.NOT_DOWNLOADED)
}

@Database(
    entities = [
        TrackEntity::class,
        FavoriteEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        PlayHistoryEntity::class,
        DownloadEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class FreeMusicDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao

    abstract fun favoriteDao(): FavoriteDao

    abstract fun playlistDao(): PlaylistDao

    abstract fun playHistoryDao(): PlayHistoryDao

    abstract fun downloadDao(): DownloadDao

    companion object {
        const val NAME = "freemusic.db"
    }
}
