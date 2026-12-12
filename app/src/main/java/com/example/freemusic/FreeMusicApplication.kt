package com.example.freemusic

import android.app.Application
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.example.freemusic.data.local.LegacyPreferencesMigration
import com.example.freemusic.data.repository.WorkManagerDownloadRepository
import com.example.freemusic.di.ApplicationScope
import com.example.freemusic.notification.NotificationChannels
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Provider

@HiltAndroidApp
class FreeMusicApplication :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var legacyMigration: Provider<LegacyPreferencesMigration>

    @Inject lateinit var downloadRepository: Provider<WorkManagerDownloadRepository>

    @Inject @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(workerFactory)
                .setMinimumLoggingLevel(if (BuildConfig.DEBUG) Log.DEBUG else Log.ERROR)
                .build()

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.register(this)

        applicationScope.launch { legacyMigration.get().migrateIfNeeded() }
        applicationScope.launch {
            try {
                downloadRepository.get().monitorDownloads()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e("Downloads", "下载状态同步中断", error)
            }
        }
    }
}
