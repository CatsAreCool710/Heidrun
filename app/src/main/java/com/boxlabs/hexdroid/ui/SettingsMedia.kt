/*
* HexDroidIRC - An IRC Client for Android
* Copyright (C) 2026 boxlabs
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

package com.boxlabs.hexdroid.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.boxlabs.hexdroid.R
import com.boxlabs.hexdroid.UiSettings
import com.boxlabs.hexdroid.UiState

/** The media category of the settings screen. */
internal fun LazyListScope.mediaSettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
) {
if (onePage) item(key = "hdr_MEDIA") { OnePageHeader(SettingsCategory.MEDIA) }

item(key = "set_14") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_image_previews), s.imagePreviewsEnabled) {
            onUpdate { copy(imagePreviewsEnabled = !imagePreviewsEnabled) }
        }
        Text(stringResource(R.string.setting_image_previews_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
    }
}

item(key = "set_15") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_avatars), s.avatarsEnabled) {
            onUpdate { copy(avatarsEnabled = !avatarsEnabled) }
        }
        Text(stringResource(R.string.setting_avatars_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
    }
}

item(key = "set_16") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_link_previews), s.linkPreviewsEnabled) {
            onUpdate { copy(linkPreviewsEnabled = !linkPreviewsEnabled) }
        }
        Text(stringResource(R.string.setting_link_previews_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
    }
}

if (s.imagePreviewsEnabled || s.linkPreviewsEnabled) {
    item(key = "set_17") {
        Column(Modifier.fillMaxWidth()) {
            SettingToggle(stringResource(R.string.setting_previews_wifi_only), s.imagePreviewsWifiOnly) {
                onUpdate { copy(imagePreviewsWifiOnly = !imagePreviewsWifiOnly) }
            }
            Text(stringResource(R.string.setting_previews_wifi_only_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
        }
    }
}

}
