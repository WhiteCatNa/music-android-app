package com.example.freemusic.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.freemusic.data.repository.MusicSite
import com.example.freemusic.data.repository.SourceCheck
import com.example.freemusic.data.repository.SourceInspector
import com.example.freemusic.settings.AppSettings
import com.example.freemusic.settings.SettingsRepository
import com.example.freemusic.settings.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel
@Inject
constructor(private val settingsRepository: SettingsRepository, private val inspector: SourceInspector) :
    ViewModel() {
    private val results = MutableStateFlow<Map<MusicSite, SourceCheck>?>(null)
    val checks = results.asStateFlow()

    fun inspect() {
        if (results.value?.size?.let { it < MusicSite.entries.size } == true) return
        results.value = emptyMap()
        viewModelScope.launch {
            inspector.checkAll().collect { check -> results.update { it.orEmpty() + (check.site to check) } }
        }
    }

    val settings: StateFlow<AppSettings> =
        settingsRepository.settings.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AppSettings(),
        )

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepository.setThemeMode(mode) }

    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { settingsRepository.setDynamicColor(enabled) }

    fun setDownloadOnWifiOnly(enabled: Boolean) = viewModelScope.launch { settingsRepository.setDownloadOnWifiOnly(enabled) }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
