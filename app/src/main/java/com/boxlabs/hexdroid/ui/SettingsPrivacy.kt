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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.boxlabs.hexdroid.CTCP_USERINFO_REPLY_MAX
import com.boxlabs.hexdroid.CTCP_VERSION_REPLY_MAX
import com.boxlabs.hexdroid.R
import com.boxlabs.hexdroid.UiSettings
import com.boxlabs.hexdroid.UiState

/** The privacy category of the settings screen. */
internal fun LazyListScope.privacySettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
) {
if (onePage) item(key = "hdr_PRIVACY") { OnePageHeader(SettingsCategory.PRIVACY) }

// First, as Android's own privacy settings put their permission manager: the permissions
// screen again, with what each permission is for.
item(key = "review_permissions") {
    Column(Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { onUpdate { copy(permissionsStepDone = false) } },
            modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
        ) { Text(stringResource(R.string.setting_review_permissions)) }
        Text(stringResource(R.string.setting_review_permissions_desc), style = MaterialTheme.typography.bodySmall)
    }
}


item(key = "confirm_irc_links") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_confirm_irc_links), s.confirmIrcLinks, description = stringResource(R.string.setting_confirm_irc_links_desc), modifier = Modifier.padding(bottom = 8.dp)) {
            onUpdate { copy(confirmIrcLinks = !confirmIrcLinks) }
        }
    }
}

item(key = "set_79") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_send_typing), s.sendTypingIndicator, description = stringResource(R.string.setting_send_typing_desc), modifier = Modifier.padding(bottom = 8.dp)) {
            onUpdate { copy(sendTypingIndicator = !sendTypingIndicator) }
        }
    }
}

item(key = "set_80") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_receive_typing), s.receiveTypingIndicator, description = stringResource(R.string.setting_receive_typing_desc), modifier = Modifier.padding(bottom = 8.dp)) {
            onUpdate { copy(receiveTypingIndicator = !receiveTypingIndicator) }
        }
    }
}

item(key = "set_81") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_read_receipts), s.readReceiptsEnabled, description = stringResource(R.string.setting_read_receipts_desc), modifier = Modifier.padding(bottom = 8.dp)) {
            onUpdate { copy(readReceiptsEnabled = !readReceiptsEnabled) }
        }
    }
}

item(key = "set_82") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_ctcp_replies), s.ctcpRepliesEnabled, description = stringResource(R.string.setting_ctcp_replies_desc), modifier = Modifier.padding(bottom = 8.dp)) {
            onUpdate { copy(ctcpRepliesEnabled = !ctcpRepliesEnabled) }
        }
    }
}
item(key = "scripts_read_encrypted") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_scripts_read_encrypted), s.scriptsReadEncrypted, description = stringResource(R.string.setting_scripts_read_encrypted_desc), modifier = Modifier.padding(bottom = 8.dp)) {
            onUpdate { copy(scriptsReadEncrypted = !scriptsReadEncrypted) }
        }
    }
}

if (s.ctcpRepliesEnabled) {
    item(key = "ctcp_version_reply") {
        OutlinedTextField(
            value = s.ctcpVersionReply,
            onValueChange = { v -> onUpdate { copy(ctcpVersionReply = v.take(CTCP_VERSION_REPLY_MAX)) } },
            label = { Text(stringResource(R.string.setting_ctcp_version_reply)) },
            supportingText = {
                SupportingTextWithCount(
                    stringResource(R.string.setting_ctcp_reply_blank),
                    s.ctcpVersionReply.length,
                    CTCP_VERSION_REPLY_MAX,
                )
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
    }
    item(key = "ctcp_userinfo_reply") {
        OutlinedTextField(
            value = s.ctcpUserinfoReply,
            onValueChange = { v -> onUpdate { copy(ctcpUserinfoReply = v.take(CTCP_USERINFO_REPLY_MAX)) } },
            label = { Text(stringResource(R.string.setting_ctcp_userinfo_reply)) },
            supportingText = {
                SupportingTextWithCount(
                    stringResource(R.string.setting_ctcp_reply_blank_name),
                    s.ctcpUserinfoReply.length,
                    CTCP_USERINFO_REPLY_MAX,
                )
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
    }
}

}
