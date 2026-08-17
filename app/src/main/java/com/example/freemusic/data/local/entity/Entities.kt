package com.example.freemusic.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.freemusic.domain.model.DownloadStatus
import com.example.freemusic.domain.model.TrackSource

/**
 * 曲目快照表。收藏、歌单、播放历史、下载都以外键指向这里，
 * 保证任何被引用过的曲目元数据都留在本地，不依赖在线曲库或 MediaStore 仍然可达。
 */
@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val streamUrl: String,
    val artworkUrl: String,
    val licenseName: String,
    val licenseUrl: String,
    val downloadAllowed: Boolean,
    val downloadUrl: String?,
    val source: TrackSource,
    val updatedAt: Long,
)

@Entity(
    tableName = "favorites",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class FavoriteEntity(@PrimaryKey val trackId: String, val favoritedAt: Long)

@Entity(
    tableName = "playlists",
    indices = [Index(value = ["name"], unique = true)],
)
data class PlaylistEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0L, val name: String, val createdAt: Long)

/**
 * 歌单与曲目的关联表。position 显式维护顺序——早期用 SharedPreferences 的 StringSet 存储时
 * 顺序是不确定的，每次读出来的排列都可能不同。
 */
@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("trackId"), Index("playlistId")],
)
data class PlaylistTrackCrossRef(val playlistId: Long, val trackId: String, val position: Int)

@Entity(
    tableName = "play_history",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlayHistoryEntity(@PrimaryKey val trackId: String, val playedAt: Long, @ColumnInfo(defaultValue = "1") val playCount: Int)

@Entity(
    tableName = "downloads",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class DownloadEntity(
    @PrimaryKey val trackId: String,
    val status: DownloadStatus,
    val progressPercent: Int,
    val localPath: String?,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val updatedAt: Long,
)
