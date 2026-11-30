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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.UiSettings
import fail.terrible.dev.heydrun.UiState
import fail.terrible.dev.heydrun.ui.kit.ButtonStyle
import fail.terrible.dev.heydrun.ui.kit.KitButton
import fail.terrible.dev.heydrun.ui.kit.KitNumberField

/** The transfers category of the settings screen. */
internal fun LazyListScope.transferSettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    dccFolderPicker: androidx.activity.result.ActivityResultLauncher<Uri?>,
) {
item(key = "hdr_TRANSFERS") { SettingsSubheading(stringResource(R.string.section_file_transfers)) }

item(key = "set_86") { SettingToggle(stringResource(R.string.setting_enable_dcc), s.dccEnabled) { onUpdate { copy(dccEnabled = !dccEnabled) } } }

// Greyed out with transfers off.
run {
    item(key = "set_87") {
        SettingToggle(stringResource(R.string.setting_dcc_secure), s.dccSecure, disabledReason = turnOnFirst(s.dccEnabled, R.string.setting_enable_dcc)) {
            onUpdate { copy(dccSecure = !dccSecure) }
        }
    }
    item(key = "set_88") {
        Text(
            stringResource(R.string.setting_dcc_secure_desc),
            style = MaterialTheme.typography.bodySmall,
            modifier = androidx.compose.ui.Modifier.padding(bottom = 4.dp)
        )
    }
}

item(key = "set_89") {
    val dccFolderLabel = if (s.dccDownloadFolderUri.isNullOrBlank()) stringResource(R.string.setting_dcc_downloads_default) else stringResource(R.string.setting_dcc_downloads_custom)
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.setting_download_folder), style = MaterialTheme.typography.titleSmall)
        Text(dccFolderLabel, style = MaterialTheme.typography.bodySmall)
        turnOnFirst(s.dccEnabled, R.string.setting_enable_dcc)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (!s.dccDownloadFolderUri.isNullOrBlank()) {
            Text(s.dccDownloadFolderUri, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KitButton(label = stringResource(R.string.setting_choose_folder), onClick = { dccFolderPicker.launchPicker(ctx, null) }, style = ButtonStyle.FILLED, enabled = s.dccEnabled)
            if (!s.dccDownloadFolderUri.isNullOrBlank()) {
                KitButton(label = stringResource(R.string.reset), onClick = {
                    releaseFolderGrant(ctx, s.dccDownloadFolderUri, s.logFolderUri)
                    onUpdate { copy(dccDownloadFolderUri = null) }
                })
            }
        }
    }
}

item(key = "set_90") {
    KitNumberField(
        value = s.dccIncomingPortMin,
        range = 1..65535,
        onCommit = { n ->
            onUpdate { copy(dccIncomingPortMin = n, dccIncomingPortMax = maxOf(dccIncomingPortMax, n)) }
        },
        label = stringResource(R.string.setting_incoming_port_min),
        enabled = s.dccEnabled,
        disabledReason = turnOnFirst(s.dccEnabled, R.string.setting_enable_dcc),
    )
}

item(key = "set_91") {
    KitNumberField(
        value = s.dccIncomingPortMax,
        range = 1..65535,
        onCommit = { n ->
            onUpdate { copy(dccIncomingPortMax = n, dccIncomingPortMin = minOf(dccIncomingPortMin, n)) }
        },
        label = stringResource(R.string.setting_incoming_port_max),
        enabled = s.dccEnabled,
        disabledReason = turnOnFirst(s.dccEnabled, R.string.setting_enable_dcc),
    )
}

}
