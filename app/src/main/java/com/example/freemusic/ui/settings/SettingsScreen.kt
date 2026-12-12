package com.example.freemusic.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.freemusic.BuildConfig
import com.example.freemusic.R
import com.example.freemusic.data.repository.MusicSite
import com.example.freemusic.data.repository.SourceCheck
import com.example.freemusic.domain.model.Track
import com.example.freemusic.player.PlaybackTraffic
import com.example.freemusic.player.PlaybackUsage
import com.example.freemusic.player.dataSize
import com.example.freemusic.settings.AppSettings
import com.example.freemusic.settings.ThemeMode
import com.example.freemusic.ui.components.ResponsiveLazyColumn
import com.example.freemusic.ui.components.SectionTitle
import com.example.freemusic.ui.labelRes
import com.example.freemusic.ui.theme.LocalAppPalette

@Composable
fun SettingsScreen(
    settings: AppSettings,
    dynamicColorSupported: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onDownloadOnWifiOnlyChange: (Boolean) -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
    checks: Map<MusicSite, SourceCheck>? = null,
    onInspect: () -> Unit = {},
    onPlaySample: (Track) -> Unit = {},
    traffic: PlaybackTraffic? = null,
) {
    val palette = LocalAppPalette.current

    ResponsiveLazyColumn(
        gradient =
        Brush.verticalGradient(
            listOf(palette.backgroundGlow, MaterialTheme.colorScheme.background),
        ),
        modifier = modifier,
        listModifier = Modifier.testTag("settings-list"),
        contentPadding = PaddingValues(top = 24.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            SectionTitle(
                text = stringResource(R.string.settings_title),
                subtitle = stringResource(R.string.settings_subtitle),
            )
        }

        item {
            SettingsCard {
                Text(
                    stringResource(R.string.settings_theme),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                Column(Modifier.selectableGroup()) {
                    ThemeMode.entries.forEach { mode ->
                        ThemeOption(
                            label = stringResource(mode.labelRes),
                            selected = settings.themeMode == mode,
                            onSelect = { onThemeModeChange(mode) },
                        )
                    }
                }
            }
        }

        item("source-diagnostic") { SourceCard(checks, onInspect, onPlaySample) }
        if (traffic != null) item("traffic") { TrafficCard(traffic) }

        if (dynamicColorSupported) {
            item {
                SettingsCard {
                    SwitchRow(
                        title = stringResource(R.string.settings_dynamic_color),
                        description = stringResource(R.string.settings_dynamic_color_description),
                        checked = settings.dynamicColor,
                        onCheckedChange = onDynamicColorChange,
                    )
                }
            }
        }

        item {
            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.settings_download_wifi_only),
                    description = stringResource(R.string.settings_download_wifi_only_description),
                    checked = settings.downloadOnWifiOnly,
                    onCheckedChange = onDownloadOnWifiOnlyChange,
                )
            }
        }

        item {
            SettingsCard {
                Text(stringResource(R.string.import_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.import_hint), color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onImport) { Text(stringResource(R.string.import_choose)) }
            }
        }

        item {
            Text(
                stringResource(R.string.settings_license_note),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
        }
    }
}

@get:StringRes
private val ThemeMode.labelRes: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.settings_theme_system
        ThemeMode.DARK -> R.string.settings_theme_dark
        ThemeMode.LIGHT -> R.string.settings_theme_light
    }

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = LocalAppPalette.current.surfaceElevated),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

@Composable
private fun ThemeOption(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier =
        Modifier
            .fillMaxWidth()
            // 整行可点，而不是只有 RadioButton，避免小圆点的点击目标过小。
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 48.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SwitchRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = LocalAppPalette.current.textSecondary,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SourceCard(checks: Map<MusicSite, SourceCheck>?, inspect: () -> Unit, play: (Track) -> Unit) {
    val running = checks != null && checks.size < MusicSite.entries.size
    val button = when {
        running -> R.string.sources_running
        checks == null -> R.string.sources_start
        else -> R.string.sources_again
    }
    SettingsCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.sources_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = inspect, enabled = !running, modifier = Modifier.testTag("inspect-sources")) {
                Text(stringResource(button))
            }
        }
        Text(
            stringResource(if (checks == null) R.string.sources_description else R.string.sources_caption),
            color = LocalAppPalette.current.textSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        if (checks != null) {
            MusicSite.entries.forEach { site -> SourceRow(site, checks[site], play) }
            if (!running) CopySourceReport(checks)
        }
    }
}

@Composable
private fun CopySourceReport(checks: Map<MusicSite, SourceCheck>) {
    val context = LocalContext.current
    var copied by remember(checks) { mutableStateOf(false) }
    val title = stringResource(R.string.sources_title)
    val rows = MusicSite.entries.map { site -> "${site.label} · ${checks.getValue(site).summary()}" }
    val report = (listOf("$title · ${BuildConfig.VERSION_NAME}") + rows).joinToString("\n")
    TextButton(
        onClick = {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText(title, report))
            copied = clipboard != null
        },
        modifier = Modifier.fillMaxWidth().testTag("copy-checks"),
    ) {
        Text(stringResource(if (copied) R.string.sources_copied else R.string.sources_copy))
    }
}

@Composable
private fun SourceRow(site: MusicSite, check: SourceCheck?, play: (Track) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(site.label, style = MaterialTheme.typography.titleSmall)
            val status = if (check == null) stringResource(R.string.sources_running) else check.summary()
            val sample = check?.sample?.title ?: site.keyword
            Text(status, style = MaterialTheme.typography.bodyMedium)
            Text(sample, style = MaterialTheme.typography.bodySmall, color = LocalAppPalette.current.textSecondary, maxLines = 1)
        }
        if (check?.responded == true && check.sample != null) {
            TextButton(onClick = { play(check.sample) }) { Text(stringResource(R.string.player_play)) }
        }
    }
}

@Composable
private fun SourceCheck.summary(): String {
    val lookup = when {
        !search -> R.string.sources_failed
        !hasMatch -> R.string.sources_no_match
        else -> R.string.sources_ok
    }
    val audio = when {
        sample == null -> R.string.sources_audio_skip
        else -> status?.labelRes() ?: R.string.sources_audio_no
    }
    return stringResource(lookup) + " · " + stringResource(audio)
}

@Composable
private fun TrafficCard(traffic: PlaybackTraffic) {
    val usage by remember(traffic) { traffic.observe() }.collectAsStateWithLifecycle(PlaybackUsage())
    SettingsCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.traffic_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = traffic::clear, enabled = usage.total > 0) { Text(stringResource(R.string.traffic_clear)) }
        }
        Text(stringResource(R.string.traffic_amount, usage.total.dataSize(), usage.bili.dataSize()))
        Text(
            stringResource(R.string.traffic_note),
            style = MaterialTheme.typography.bodySmall,
            color = LocalAppPalette.current.textSecondary,
        )
    }
}
