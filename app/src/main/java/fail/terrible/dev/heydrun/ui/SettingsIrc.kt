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
import android.os.PowerManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heydrun.NowPlayingReader
import fail.terrible.dev.heydrun.R
import androidx.compose.ui.semantics.Role
import fail.terrible.dev.heydrun.UiSettings
import fail.terrible.dev.heydrun.UiState
import kotlin.math.roundToInt
import fail.terrible.dev.heydrun.ui.kit.ButtonStyle
import fail.terrible.dev.heydrun.ui.kit.ChoicePicker
import fail.terrible.dev.heydrun.ui.kit.FieldKind
import fail.terrible.dev.heydrun.ui.kit.KitButton
import fail.terrible.dev.heydrun.ui.kit.KitField
import fail.terrible.dev.heydrun.ui.kit.KitNumberField
import fail.terrible.dev.heydrun.ui.kit.SwitchRow

/** The irc category of the settings screen. */
internal fun LazyListScope.ircSettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    onOpenIgnoreList: () -> Unit,
    onOpenScripts: () -> Unit,
    onWebPushToggled: (Boolean) -> Unit,
    onSelectPushDistributor: (distributor: String) -> Unit,
    showBatteryHelpDialogState: androidx.compose.runtime.MutableState<Boolean>,
    onOpenSysinfo: () -> Unit = {},
    onOpenServerNotices: () -> Unit = {},
) {
    var showBatteryHelpDialog by showBatteryHelpDialogState
if (onePage) item(key = "hdr_IRC") { OnePageHeader(SettingsCategory.IRC) }
item(key = "irc_hdr_sent") { SettingsSubheading(stringResource(R.string.irc_group_sent)) }
item(key = "set_48") {
    KitField(
        value = s.quitMessage,
        onValueChange = { v -> onUpdate { copy(quitMessage = v) } },
        label = stringResource(R.string.setting_quit_message),
        hint = stringResource(R.string.setting_message_vars_hint),
    )
}
item(key = "set_49") {
    KitField(
        value = s.partMessage,
        onValueChange = { v -> onUpdate { copy(partMessage = v) } },
        label = stringResource(R.string.setting_part_message),
        hint = stringResource(R.string.setting_message_vars_hint),
    )
}
// /sysinfo has a page of its own, a switch for each part; on one page it follows this one.
if (!onePage) item(key = "sysinfo_open") {
    Column(Modifier.fillMaxWidth()) {
        KitButton(label = stringResource(R.string.sysinfo_title), onClick = onOpenSysinfo)
        Text(stringResource(R.string.sysinfo_title_desc), style = MaterialTheme.typography.bodySmall)
    }
}
if (!onePage) item(key = "snote_open") {
    Column(Modifier.fillMaxWidth()) {
        KitButton(label = stringResource(R.string.snote_title), onClick = onOpenServerNotices)
        Text(stringResource(R.string.snote_title_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "np_format") {
    KitField(
        value = s.nowPlayingFormat,
        onValueChange = { v -> onUpdate { copy(nowPlayingFormat = v) } },
        label = stringResource(R.string.setting_np_format),
        placeholder = NowPlayingReader.DEFAULT_FORMAT,
        hint = stringResource(R.string.setting_np_format_desc),
    )
}
// When buffers set to announce what's playing say it, and how often at most.
item(key = "np_announce") {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_np_announce_after),
            choices = listOf(0, 15, 30, 60, 120).map { sec ->
                sec to if (sec == 0) stringResource(R.string.np_after_now) else stringResource(R.string.np_after_seconds, sec)
            },
            current = s.npAnnounceAfterSec,
        ) { v -> onUpdate { copy(npAnnounceAfterSec = v) } }
        ChoicePicker(
            label = stringResource(R.string.setting_np_announce_every),
            choices = listOf(0, 1, 2, 3, 5, 10, 15).map { min ->
                min to if (min == 0) stringResource(R.string.np_every_track) else stringResource(R.string.np_every_minutes, min)
            },
            current = s.npAnnounceEveryMin,
        ) { v -> onUpdate { copy(npAnnounceEveryMin = v) } }
        Text(stringResource(R.string.setting_np_announce_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "irc_hdr_connection") { SettingsSubheading(stringResource(R.string.irc_group_connection)) }
item(key = "set_52") {
    SettingToggle(
        stringResource(R.string.setting_keep_alive),
        s.keepAliveInBackground
    ) {
        val newValue = !s.keepAliveInBackground
        // connectOnBoot is inert without the foreground service, so clear it here
        // rather than leaving a stored true behind a disabled switch.
        onUpdate {
            copy(
                keepAliveInBackground = newValue,
                connectOnBoot = if (newValue) connectOnBoot else false,
            )
        }

        // When enabling, guide user to disable battery optimizations (user-driven, Play-safe)
        if (newValue) {
            val pm = ctx.getSystemService(PowerManager::class.java)
            if (!pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
                showBatteryHelpDialog = true
            }
        }
    }
}
item(key = "set_51") { SettingToggle(stringResource(R.string.setting_connection_status), s.showConnectionStatusNotification) { onUpdate { copy(showConnectionStatusNotification = !showConnectionStatusNotification) } } }
item(key = "set_52_start") {
    SettingToggle(stringResource(R.string.setting_connect_on_start), s.connectOnStart, description = stringResource(R.string.setting_connect_on_start_desc)) {
        onUpdate { copy(connectOnStart = !connectOnStart) }
    }
}
item(key = "set_53") {
    // Only meaningful with keep-alive on: without the foreground service a
    // boot-time connection is killed almost immediately, so the toggle is
    // disabled (and forced off) rather than doing nothing.
    val bootLabel = stringResource(R.string.setting_connect_on_boot)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Store what the switch shows. Deriving `checked` from
        // keepAliveInBackground while toggling only connectOnBoot let the
        // stored value stay true behind an unchecked switch, then snap back
        // on when keep-alive was re-enabled.
        SwitchRow(
            label = bootLabel,
            checked = s.connectOnBoot,
            onCheckedChange = { want -> onUpdate { copy(connectOnBoot = want) } },
            description = stringResource(R.string.setting_connect_on_boot_desc),
            enabled = s.keepAliveInBackground,
            disabledReason = stringResource(R.string.kit_turn_on_first, stringResource(R.string.setting_keep_alive)),
        )
        SwitchRow(
            label = stringResource(R.string.setting_boot_wifi_only),
            checked = s.connectOnBootWifiOnly,
            onCheckedChange = { want -> onUpdate { copy(connectOnBootWifiOnly = want) } },
            description = stringResource(R.string.setting_boot_wifi_only_desc),
            enabled = s.keepAliveInBackground && s.connectOnBoot,
            disabledReason = stringResource(
                R.string.kit_turn_on_first,
                if (!s.keepAliveInBackground) stringResource(R.string.setting_keep_alive) else bootLabel,
            ),
        )
    }
}
item(key = "set_54") { SettingToggle(stringResource(R.string.setting_auto_reconnect), s.autoReconnectEnabled) { onUpdate { copy(autoReconnectEnabled = !autoReconnectEnabled) } } }
item(key = "set_56") {
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.setting_reconnect_interval), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.setting_reconnect_interval_desc), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        KitNumberField(
            value = s.autoReconnectDelaySec,
            range = 5..600,
            onCommit = { n -> onUpdate { copy(autoReconnectDelaySec = n) } },
            label = stringResource(R.string.setting_seconds),
            enabled = s.autoReconnectEnabled,
            modifier = Modifier.widthIn(max = 180.dp)
        )
    }
}
item(key = "set_57") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_rejoin_on_kick), s.rejoinOnKick) {
            onUpdate { copy(rejoinOnKick = !rejoinOnKick) }
        }
        Text(
            stringResource(R.string.setting_rejoin_on_kick_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
item(key = "identify_again") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_identify_again), s.identifyAgainWhenAsked) {
            onUpdate { copy(identifyAgainWhenAsked = !identifyAgainWhenAsked) }
        }
        Text(
            stringResource(R.string.setting_identify_again_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
item(key = "set_58") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_nick_regain), s.nickRegainEnabled) {
            onUpdate { copy(nickRegainEnabled = !nickRegainEnabled) }
        }
        Text(
            stringResource(R.string.setting_nick_regain_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
item(key = "set_50") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_auto_away), s.autoAwayEnabled, description = stringResource(R.string.setting_auto_away_desc)) {
            onUpdate { copy(autoAwayEnabled = !autoAwayEnabled) }
        }
        if (s.autoAwayEnabled) {
            Spacer(Modifier.height(8.dp))
            KitNumberField(
                value = s.autoAwayMinutes,
                range = 1..240,
                onCommit = { n -> onUpdate { copy(autoAwayMinutes = n) } },
                label = stringResource(R.string.setting_auto_away_minutes),
                modifier = Modifier.widthIn(max = 220.dp),
            )
            Spacer(Modifier.height(8.dp))
            KitField(
                value = s.autoAwayMessage,
                onValueChange = { v -> onUpdate { copy(autoAwayMessage = v) } },
                label = stringResource(R.string.setting_auto_away_message),
                placeholder = stringResource(R.string.auto_away_default),
                hint = stringResource(R.string.setting_message_vars_hint),
            )
            SettingToggle(stringResource(R.string.setting_auto_away_bouncers), s.autoAwayOnBouncers, description = stringResource(R.string.setting_auto_away_bouncers_desc)) {
                onUpdate { copy(autoAwayOnBouncers = !autoAwayOnBouncers) }
            }
        }
    }
}
item(key = "set_55") {
    // Web Push. Needs both a distributor app on the device and a server that supports the extension
    val distributors = remember { fail.terrible.dev.heydrun.push.WebPushManager.availableDistributors(ctx) }
    val current = fail.terrible.dev.heydrun.push.WebPushManager.currentDistributor(ctx)
    Column(Modifier.fillMaxWidth()) {
        // Without a push app it can't be on, and says so in place of being only greyed out.
        SwitchRow(
            label = stringResource(R.string.setting_webpush),
            checked = s.webPushEnabled,
            onCheckedChange = { want ->
                onUpdate { copy(webPushEnabled = want) }
                onWebPushToggled(want)
            },
            description = stringResource(R.string.setting_webpush_desc),
            enabled = distributors.isNotEmpty(),
            disabledReason = stringResource(R.string.setting_webpush_no_distributor),
        )
        // ZNC push leaves the message out unless asked: it can't be encrypted on the way.
        if (s.webPushEnabled) {
            SettingToggle(stringResource(R.string.setting_znc_push_text), s.zncPushText, description = stringResource(R.string.setting_znc_push_text_desc)) {
                onUpdate { copy(zncPushText = !zncPushText) }
            }
            if (s.zncPushText) {
                // Typed, as a number of characters; saved once it's a whole number in range.
                var lengthText by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(s.zncPushTextLength.toString()) }
                val lengthValue = lengthText.trim().toIntOrNull()
                val lengthBad = lengthValue == null || lengthValue !in 50..1000
                val badText = stringResource(R.string.setting_znc_push_text_length_range)
                KitField(
                    value = lengthText,
                    onValueChange = { v ->
                        lengthText = v.filter { it.isDigit() }.take(4)
                        lengthText.toIntOrNull()?.takeIf { it in 50..1000 }?.let { n -> onUpdate { copy(zncPushTextLength = n) } }
                    },
                    label = stringResource(R.string.setting_znc_push_text_length),
                    kind = FieldKind.NUMBER,
                    hint = stringResource(R.string.setting_znc_push_text_length_desc),
                    error = if (lengthBad) badText else null,
                    announceError = true,
                )
            }
        }
        // Loading ZNC modules: asked first unless these say not to.
        if (s.webPushEnabled) {
            SettingToggle(stringResource(R.string.setting_znc_autoload_push), s.zncAutoLoadPush, description = stringResource(R.string.setting_znc_autoload_push_desc)) {
                onUpdate { copy(zncAutoLoadPush = !zncAutoLoadPush) }
            }
        }
        if (s.webPushEnabled && distributors.size > 1) {
            // Only worth asking when there is a choice to make; with one
            // installed the connector's default resolution is the right answer.
            Spacer(Modifier.height(4.dp))
            distributors.forEach { d ->
                KitButton(
                    label = if (d == current) stringResource(R.string.setting_webpush_distributor_current, d) else d,
                    onClick = { onSelectPushDistributor(d) },
                    style = ButtonStyle.TEXT,
                    textStyle = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
// ZNC's controlpanel serves more than push (networks, servers), so it's its own setting.
item(key = "set_55_cp") {
    SettingToggle(stringResource(R.string.setting_znc_autoload_cp), s.zncAutoLoadControlpanel, description = stringResource(R.string.setting_znc_autoload_cp_desc)) {
        onUpdate { copy(zncAutoLoadControlpanel = !zncAutoLoadControlpanel) }
    }
}
item(key = "irc_hdr_tools") { SettingsSubheading(stringResource(R.string.irc_group_tools)) }
item(key = "set_44") {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.setting_ignore_list), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.setting_ignore_list_desc), style = MaterialTheme.typography.bodySmall)
            }
            KitButton(label = stringResource(R.string.manage), onClick = onOpenIgnoreList)
        }
    }
}
item(key = "set_45") {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_scripts), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.settings_scripts_desc), style = MaterialTheme.typography.bodySmall)
            }
            KitButton(label = stringResource(R.string.manage), onClick = onOpenScripts)
        }
    }
}
item(key = "set_46") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_script_images), s.scriptImagesEnabled, description = stringResource(R.string.setting_script_images_desc)) {
            onUpdate { copy(scriptImagesEnabled = !scriptImagesEnabled) }
        }
    }
}
item(key = "set_47") {
    Card(Modifier.fillMaxWidth()) {
        SwitchRow(
            label = stringResource(R.string.settings_raw_log),
            checked = s.rawLog,
            onCheckedChange = { want -> onUpdate { copy(rawLog = want) } },
            modifier = Modifier.padding(12.dp),
            description = stringResource(R.string.settings_raw_log_desc),
        )
    }
}

}
