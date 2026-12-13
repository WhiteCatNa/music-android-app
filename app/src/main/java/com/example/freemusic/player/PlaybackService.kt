package com.example.freemusic.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.freemusic.MainActivity
import com.example.freemusic.data.local.dao.DownloadDao
import com.example.freemusic.data.remote.BiliAudioApi
import com.example.freemusic.data.remote.NeteaseAudioApi
import com.example.freemusic.di.ApplicationScope
import com.example.freemusic.settings.FinishedStore
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 承载播放器的前台服务。把 ExoPlayer 从 Activity 里搬出来之后，
 * 后台/锁屏播放、通知栏控制、耳机线控、蓝牙与车机元数据才能正常工作，
 * 旋转屏幕也不会再中断播放。
 */
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {
    @Inject lateinit var downloads: DownloadDao

    @Inject lateinit var bili: BiliAudioApi

    @Inject lateinit var netease: NeteaseAudioApi

    @Inject lateinit var traffic: PlaybackTraffic

    @Inject lateinit var timer: PlaybackTimer

    @Inject lateinit var requests: PlaybackRequests

    @Inject lateinit var finished: FinishedStore

    @Inject
    @ApplicationScope
    lateinit var appScope: CoroutineScope

    private var mediaSession: MediaSession? = null

    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        val sources = DefaultDataSource.Factory(this, OkHttpDataSource.Factory(requests)).setTransferListener(traffic)
        val audio = DataSource.Factory {
            AudioDataSource(sources.createDataSource(), AudioResolver(OfflineAudioResolver(downloads), bili, netease))
        }
        val player =
            ExoPlayer
                .Builder(this)
                .setMediaSourceFactory(DefaultMediaSourceFactory(audio))
                .setAudioAttributes(
                    AudioAttributes
                        .Builder()
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .setUsage(C.USAGE_MEDIA)
                        .build(),
                    // handleAudioFocus =
                    true,
                )
                // 拔耳机/断开蓝牙时自动暂停，避免突然外放。
                .setHandleAudioBecomingNoisy(true)
                // 息屏后继续持有网络唤醒锁，否则在线流会被系统掐断。
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .build()

        player.addListener(
            PlaybackCompletion { id, uri, endMs ->
                appScope.launch {
                    try {
                        finished.record(id, uri, endMs)
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        android.util.Log.w("PlaybackService", "未能更新听完记录")
                    }
                }
            },
        )
        timer.connect(player)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()

        mediaSession =
            MediaSession
                .Builder(this, player)
                .setSessionActivity(openAppIntent())
                .build()
    }

    private fun openAppIntent(): PendingIntent {
        val intent =
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    /**
     * 用户从最近任务划掉 App 时，若已暂停就顺手结束服务，避免留下一个不播放的常驻通知。
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        timer.disconnect()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
