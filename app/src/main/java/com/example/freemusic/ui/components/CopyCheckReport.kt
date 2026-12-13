package com.example.freemusic.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.example.freemusic.BuildConfig
import com.example.freemusic.R

/** 只在点击时写入本机剪贴板，不读取剪贴板，也不自动发送报告。 */
@Composable
internal fun CopyCheckReport(title: String, rows: List<String>, label: Int = R.string.sources_copy) {
    val context = LocalContext.current
    val report = (listOf("$title · ${BuildConfig.VERSION_NAME}") + rows).joinToString("\n")
    var status by remember(report) { mutableIntStateOf(label) }
    TextButton(
        onClick = {
            val copied = try {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText(title, report))
                clipboard != null
            } catch (_: SecurityException) {
                false
            }
            status = if (copied) R.string.sources_copied else R.string.check_copy_failed
        },
        modifier = Modifier.fillMaxWidth().testTag("copy-checks"),
    ) { Text(stringResource(status)) }
}
