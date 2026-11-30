/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heydrun contributors
*
* This program is free software: you can redistribute it and/or modify
* it under the terms of the GNU General Public License as published by
* the Free Software Foundation, either version 3 of the License, or
* (at your option) any later version.
*
* This program is distributed in the hope that it will be useful,
* but WITHOUT ANY WARRANTY; without even the implied warranty of
* MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
* GNU General Public License for more details.
*
* You should have received a copy of the GNU General Public License
* along with this program.  If not, see <http://www.gnu.org/licenses/>.
*/

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fail.terrible.dev.heydrun.ui

import androidx.compose.foundation.lazy.LazyListScope
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heydrun.R
import androidx.compose.ui.semantics.contentDescription
import fail.terrible.dev.heydrun.UiSettings
import fail.terrible.dev.heydrun.UiState
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import fail.terrible.dev.heydrun.ui.kit.ButtonStyle
import fail.terrible.dev.heydrun.ui.kit.KitButton
import fail.terrible.dev.heydrun.ui.kit.KitNumberField

/** The logging category of the settings screen. */
internal fun LazyListScope.loggingSettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    logsBytesState: androidx.compose.runtime.MutableState<Long?>,
    confirmDeleteLogsState: androidx.compose.runtime.MutableState<Boolean>,
    exportLogsLauncher: androidx.activity.result.ActivityResultLauncher<String>,
    folderPicker: androidx.activity.result.ActivityResultLauncher<Uri?>,
    historyBytesState: androidx.compose.runtime.MutableState<Long?>,
    confirmDeleteHistoryState: androidx.compose.runtime.MutableState<Boolean>,
) {
    var logsBytes by logsBytesState
    var confirmDeleteLogs by confirmDeleteLogsState
    val historyBytes by historyBytesState
    var confirmDeleteHistory by confirmDeleteHistoryState
if (onePage) item(key = "hdr_LOGGING") { OnePageHeader(SettingsCategory.LOGGING) }

// The history kept to scroll back through, then the text logs.
item(key = "history_hdr") { SettingsSubheading(stringResource(R.string.settings_history_heading)) }
item(key = "keep_history") {
    SettingToggle(stringResource(R.string.setting_keep_history), s.keepHistory, description = stringResource(R.string.setting_keep_history_desc)) {
        onUpdate { copy(keepHistory = !keepHistory) }
    }
}
item(key = "history_days") {
    KitNumberField(
        value = s.historyDays,
        range = 0..3650,
        onCommit = { n -> onUpdate { copy(historyDays = n) } },
        label = stringResource(R.string.setting_history_days),
        hint = stringResource(R.string.setting_retention_days_hint),
        enabled = s.keepHistory,
        disabledReason = turnOnFirst(s.keepHistory, R.string.setting_keep_history),
    )
}
// What it takes and a way to delete it, with history on or off: turning it off keeps what's kept.
item(key = "history_size") {
    val bytes = historyBytes
    if (bytes != null) Column(Modifier.fillMaxWidth()) {
        Text(
            if (bytes == 0L) stringResource(R.string.setting_history_none)
            else stringResource(R.string.setting_history_size, android.text.format.Formatter.formatShortFileSize(ctx, bytes)),
            style = MaterialTheme.typography.bodySmall,
        )
        if (bytes > 0L) KitButton(label = stringResource(R.string.setting_history_delete), onClick = { confirmDeleteHistory = true })
    }
}
// For both: decrypted lines go into neither unless this is on.
item(key = "log_encrypted") {
    SettingToggle(stringResource(R.string.setting_log_encrypted), s.logEncrypted, description = stringResource(R.string.setting_log_encrypted_desc),
        disabledReason = if (s.keepHistory || s.loggingEnabled) null
            else stringResource(R.string.kit_turn_on_either, stringResource(R.string.setting_keep_history), stringResource(R.string.setting_enable_logging))) {
        onUpdate { copy(logEncrypted = !logEncrypted) }
    }
}
item(key = "logs_hdr") { SettingsSubheading(stringResource(R.string.settings_logs_heading)) }

item(key = "set_74") { SettingToggle(stringResource(R.string.setting_enable_logging), s.loggingEnabled) { onUpdate { copy(loggingEnabled = !loggingEnabled) } } }
item(key = "set_75") { SettingToggle(stringResource(R.string.setting_log_server), s.logServerBuffer) { onUpdate { copy(logServerBuffer = !logServerBuffer) } } }

item(key = "set_76") {
    val label = if (s.logFolderUri.isNullOrBlank()) stringResource(R.string.setting_log_internal) else stringResource(R.string.setting_log_custom)
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.setting_log_folder), style = MaterialTheme.typography.titleSmall)
        Text(label, style = MaterialTheme.typography.bodySmall)
        if (!s.logFolderUri.isNullOrBlank()) {
            Text(s.logFolderUri, style = MaterialTheme.typography.bodySmall)
        }
        // Shown when LogWriter has flagged this tree URI as unreadable, typically after
        // a backup restore on a fresh install, since SAF grants don't survive a
        // restore. "Choose folder" below re-grants it, and the warning clears when
        // settings update.
        if (state.logFolderUnreadable) {
            Spacer(Modifier.height(4.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.setting_log_permission_lost),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KitButton(label = stringResource(R.string.setting_choose_folder), onClick = { folderPicker.launchPicker(ctx, null) }, style = ButtonStyle.FILLED)
            if (!s.logFolderUri.isNullOrBlank()) {
                KitButton(label = stringResource(R.string.reset), onClick = {
                    releaseFolderGrant(ctx, s.logFolderUri, s.dccDownloadFolderUri)
                    onUpdate { copy(logFolderUri = null) }
                })
            }
        }
        // Logs in app storage: what they take, and a way to export or delete them. Shown
        // without a folder, and with one while older logs remain in app storage. Nothing
        // is shown until the size has been measured.
        val bytes = logsBytes
        val usingFolder = !s.logFolderUri.isNullOrBlank()
        if (bytes != null && (!usingFolder || bytes > 0L)) {
            val size = android.text.format.Formatter.formatShortFileSize(ctx, bytes)
            Text(
                when {
                    bytes == 0L -> stringResource(R.string.setting_logs_none)
                    usingFolder -> stringResource(R.string.setting_logs_size_leftover, size)
                    else -> stringResource(R.string.setting_logs_size, size)
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (bytes > 0L) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KitButton(label = stringResource(R.string.setting_logs_export), onClick = {
                            val ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
                            exportLogsLauncher.launchPicker(ctx, "heydrun_logs_$ts.zip")
                        })
                    KitButton(label = stringResource(R.string.setting_logs_delete), onClick = { confirmDeleteLogs = true })
                }
            }
        }
    }
}

item(key = "set_77") {
    KitNumberField(
        value = s.retentionDays,
        range = 0..365,
        onCommit = { n -> onUpdate { copy(retentionDays = n) } },
        label = stringResource(R.string.setting_retention_days),
        hint = if (s.retentionDays <= 0) stringResource(R.string.setting_retention_forever) else stringResource(R.string.setting_retention_days_hint),
    )
}

item(key = "set_78") {
    KitNumberField(
        value = s.maxScrollbackLines,
        range = 200..5000,
        onCommit = { n -> onUpdate { copy(maxScrollbackLines = n) } },
        label = stringResource(R.string.setting_max_scrollback),
    )
}

}
