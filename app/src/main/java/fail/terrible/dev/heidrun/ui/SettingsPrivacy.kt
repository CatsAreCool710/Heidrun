/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heidrun contributors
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

package fail.terrible.dev.heidrun.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.CTCP_USERINFO_REPLY_MAX
import fail.terrible.dev.heidrun.CTCP_VERSION_REPLY_MAX
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.crypto.OtrAnswer
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField

/** The privacy category of the settings screen. */
internal fun LazyListScope.privacySettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    onOpenIgnoreList: () -> Unit,
) {
if (onePage) item(key = "hdr_PRIVACY") { OnePageHeader(SettingsCategory.PRIVACY) }
item(key = "set_44") {
    val ignoreList = stringResource(R.string.setting_ignore_list)
    val manage = stringResource(R.string.manage)
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(ignoreList, style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.setting_ignore_list_desc), style = MaterialTheme.typography.bodySmall)
            }
            // Said with what it manages, so it isn't only "Manage" when moving from button to button.
            KitButton(label = manage, onClick = onOpenIgnoreList, description = "$manage, $ignoreList")
        }
    }
}

// First, as Android's own privacy settings put their permission manager: the permissions
// screen again, with what each permission is for.
item(key = "review_permissions") {
    Column(Modifier.fillMaxWidth()) {
        KitButton(label = stringResource(R.string.setting_review_permissions), onClick = { onUpdate { copy(permissionsStepDone = false) } })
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
item(key = "accept_fish_ecb") {
    SettingToggle(stringResource(R.string.setting_accept_fish_ecb), s.encryption.acceptFishEcb, description = stringResource(R.string.setting_accept_fish_ecb_desc)) {
        onUpdate { copy(encryption = encryption.copy(acceptFishEcb = !encryption.acceptFishEcb)) }
    }
}
item(key = "notify_encrypted_text") {
    SettingToggle(stringResource(R.string.setting_notify_encrypted_text), s.encryption.notifyEncryptedText, description = stringResource(R.string.setting_notify_encrypted_text_desc)) {
        onUpdate { copy(encryption = encryption.copy(notifyEncryptedText = !encryption.notifyEncryptedText)) }
    }
}
// Beside the other encryption choice: what Off-the-Record does when someone new asks for it.
item(key = "otr_answer") {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_otr_answer),
            choices = listOf(
                OtrAnswer.ASK to stringResource(R.string.otr_answer_ask),
                OtrAnswer.AUTO to stringResource(R.string.otr_answer_auto),
                OtrAnswer.NEVER to stringResource(R.string.otr_answer_never),
            ),
            current = s.encryption.otrAnswer,
        ) { v -> onUpdate { copy(encryption = encryption.copy(otrAnswer = v)) } }
        Text(stringResource(R.string.setting_otr_answer_desc), style = MaterialTheme.typography.bodySmall)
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
        SettingToggle(stringResource(R.string.setting_ctcp_replies), s.ctcpRepliesEnabled, description = stringResource(R.string.setting_ctcp_replies_desc), modifier = Modifier.padding(bottom = 8.dp).settingTarget("set_82"), reveals = true) {
            onUpdate { copy(ctcpRepliesEnabled = !ctcpRepliesEnabled) }
        }
    }
}
// The replies themselves, shown while Heidrun answers CTCP.
if (s.ctcpRepliesEnabled) {
    item(key = "ctcp_version_reply") {
        KitField(
            value = s.ctcpVersionReply,
            onValueChange = { v -> onUpdate { copy(ctcpVersionReply = v.take(CTCP_VERSION_REPLY_MAX)) } },
            label = stringResource(R.string.setting_ctcp_version_reply),
            hint = stringResource(R.string.setting_ctcp_reply_blank),
            maxLength = CTCP_VERSION_REPLY_MAX,
        )
    }
    item(key = "ctcp_userinfo_reply") {
        KitField(
            value = s.ctcpUserinfoReply,
            onValueChange = { v -> onUpdate { copy(ctcpUserinfoReply = v.take(CTCP_USERINFO_REPLY_MAX)) } },
            label = stringResource(R.string.setting_ctcp_userinfo_reply),
            hint = stringResource(R.string.setting_ctcp_reply_blank_name),
            maxLength = CTCP_USERINFO_REPLY_MAX,
        )
    }
    // irssi's variables, which both replies fill in.
    item(key = "ctcp_reply_vars") {
        Text(stringResource(R.string.setting_ctcp_reply_vars), style = MaterialTheme.typography.bodySmall)
    }
}

}
