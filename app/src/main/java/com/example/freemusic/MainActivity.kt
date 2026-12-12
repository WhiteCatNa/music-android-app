package com.example.freemusic

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.freemusic.data.local.LegacyPreferencesMigration
import com.example.freemusic.settings.AppSettings
import com.example.freemusic.settings.SettingsRepository
import com.example.freemusic.ui.FreeMusicApp
import com.example.freemusic.ui.theme.FreeMusicTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settingsRepository: SettingsRepository

    @Inject lateinit var migration: LegacyPreferencesMigration

    private val importPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                val message = try {
                    val pending = migration.importBackup(uri)
                    if (pending == 0) getString(R.string.import_done) else getString(R.string.import_pending, pending)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    android.util.Log.w("LegacyMigration", "无法导入备份", error)
                    getString(R.string.import_failed)
                }
                Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.value.toInt()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.value.toInt()),
        )
        super.onCreate(savedInstanceState)

        val settingsFlow =
            settingsRepository.settings.stateIn(
                scope = lifecycleScope,
                started = SharingStarted.Eagerly,
                initialValue = AppSettings(),
            )

        setContent {
            val settings by settingsFlow.collectAsStateWithLifecycle()

            FreeMusicTheme(themeMode = settings.themeMode, dynamicColor = settings.dynamicColor) {
                FreeMusicApp(
                    onImport = { importPicker.launch(arrayOf("application/xml", "text/xml", "application/octet-stream")) },
                    onAudioAccess = { lifecycleScope.launch { migration.migrateIfNeeded() } },
                    modifier =
                    Modifier
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars),
                )
            }
        }
    }
}
