package com.example.freemusic.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.content.getSystemService
import com.example.freemusic.R

object NotificationChannels {
    const val DOWNLOADS = "downloads"

    /**
     * 必须和 Media3 `DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID` 一致。
     * 先注册同名渠道，系统设置里就会显示中文名称，而不用去调用 UnstableApi 换通知提供者。
     */
    const val PLAYBACK = "default_channel_id"

    fun register(context: Context) {
        val manager = context.getSystemService<NotificationManager>() ?: return

        manager.createNotificationChannel(
            NotificationChannel(
                DOWNLOADS,
                context.getString(R.string.download_notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.download_notification_channel_description)
                setShowBadge(false)
            },
        )

        // 自己建播放渠道而不是交给 Media3 默认实现，这样系统设置里显示的是中文名称和说明。
        manager.createNotificationChannel(
            NotificationChannel(
                PLAYBACK,
                context.getString(R.string.playback_notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.playback_notification_channel_description)
                setShowBadge(false)
            },
        )
    }
}
