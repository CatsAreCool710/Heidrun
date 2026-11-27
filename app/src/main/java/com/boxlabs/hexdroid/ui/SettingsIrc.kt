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
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.boxlabs.hexdroid.AppSound
import com.boxlabs.hexdroid.AppSoundStream
import com.boxlabs.hexdroid.HapticType
import com.boxlabs.hexdroid.SpeechEngine
import com.boxlabs.hexdroid.actionFor
import com.boxlabs.hexdroid.keyFor
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import com.boxlabs.hexdroid.ChatFontStyle
import com.boxlabs.hexdroid.FontChoice
import com.boxlabs.hexdroid.NickStyle
import com.boxlabs.hexdroid.R
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.boxlabs.hexdroid.SmartFilter
import com.boxlabs.hexdroid.ThemeColor
import com.boxlabs.hexdroid.PasteService
import com.boxlabs.hexdroid.data.eventPrefs
import com.boxlabs.hexdroid.data.withEventPrefs
import com.boxlabs.hexdroid.TimestampStyle
import com.boxlabs.hexdroid.UiSettings
import com.boxlabs.hexdroid.UiState
import com.boxlabs.hexdroid.VibrateIntensity
import com.boxlabs.hexdroid.SpeechOrder
import com.boxlabs.hexdroid.SpeechTime
import com.boxlabs.hexdroid.data.ThemeMode
import com.boxlabs.hexdroid.ui.tour.TourTarget
import com.boxlabs.hexdroid.ui.tour.tourTarget
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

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
) {
    var showBatteryHelpDialog by showBatteryHelpDialogState
if (onePage) item(key = "hdr_IRC") { OnePageHeader(SettingsCategory.IRC) }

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
            OutlinedButton(onClick = onOpenIgnoreList, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.manage)) }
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
            OutlinedButton(onClick = onOpenScripts, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.manage)) }
        }
    }
}

item(key = "set_46") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_script_images), s.scriptImagesEnabled) {
            onUpdate { copy(scriptImagesEnabled = !scriptImagesEnabled) }
        }
        Text(stringResource(R.string.setting_script_images_desc), style = MaterialTheme.typography.bodySmall)
    }
}

item(key = "set_47") {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = s.rawLog, role = Role.Switch, onValueChange = { want -> onUpdate { copy(rawLog = want) } }).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_raw_log), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.settings_raw_log_desc), style = MaterialTheme.typography.bodySmall)
            }
            Switch(
                checked = s.rawLog,
                onCheckedChange = null,
                modifier = Modifier.minimumInteractiveComponentSize(),
            )
        }
    }
}

item(key = "set_48") {
    OutlinedTextField(
        value = s.quitMessage,
        onValueChange = { v -> onUpdate { copy(quitMessage = v) } },
        label = { Text(stringResource(R.string.setting_quit_message)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
}

item(key = "set_49") {
    OutlinedTextField(
        value = s.partMessage,
        onValueChange = { v -> onUpdate { copy(partMessage = v) } },
        label = { Text(stringResource(R.string.setting_part_message)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
}
item(key = "set_50") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_auto_away), s.autoAwayEnabled) {
            onUpdate { copy(autoAwayEnabled = !autoAwayEnabled) }
        }
        Text(stringResource(R.string.setting_auto_away_desc), style = MaterialTheme.typography.bodySmall)
        if (s.autoAwayEnabled) {
            Spacer(Modifier.height(8.dp))
            NumberSettingField(
                value = s.autoAwayMinutes,
                range = 1..240,
                onCommit = { n -> onUpdate { copy(autoAwayMinutes = n) } },
                label = { Text(stringResource(R.string.setting_auto_away_minutes)) },
                modifier = Modifier.widthIn(max = 220.dp),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = s.autoAwayMessage,
                onValueChange = { v -> onUpdate { copy(autoAwayMessage = v) } },
                label = { Text(stringResource(R.string.setting_auto_away_message)) },
                placeholder = { Text(stringResource(R.string.auto_away_default)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            SettingToggle(stringResource(R.string.setting_auto_away_bouncers), s.autoAwayOnBouncers) {
                onUpdate { copy(autoAwayOnBouncers = !autoAwayOnBouncers) }
            }
            Text(stringResource(R.string.setting_auto_away_bouncers_desc), style = MaterialTheme.typography.bodySmall)
        }
    }
}
item(key = "set_51") { SettingToggle(stringResource(R.string.setting_connection_status), s.showConnectionStatusNotification) { onUpdate { copy(showConnectionStatusNotification = !showConnectionStatusNotification) } } }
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

item(key = "set_53") {
    // Only meaningful with keep-alive on: without the foreground service a
    // boot-time connection is killed almost immediately, so the toggle is
    // disabled (and forced off) rather than doing nothing.
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = s.connectOnBoot, enabled = s.keepAliveInBackground, role = Role.Switch, onValueChange = { want -> onUpdate { copy(connectOnBoot = want) } }),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stringResource(R.string.setting_connect_on_boot), modifier = Modifier.weight(1f))
            Switch(
                // Store what the switch shows. Deriving `checked` from
                // keepAliveInBackground while toggling only connectOnBoot let the
                // stored value stay true behind an unchecked switch, then snap back
                // on when keep-alive was re-enabled.
                checked = s.connectOnBoot,
                enabled = s.keepAliveInBackground,
                onCheckedChange = null,
                modifier = Modifier.minimumInteractiveComponentSize(),
            )
        }
        Text(
            stringResource(R.string.setting_connect_on_boot_desc),
            style = MaterialTheme.typography.bodySmall,
        )

        Row(
            Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = s.connectOnBootWifiOnly, enabled = s.keepAliveInBackground && s.connectOnBoot, role = Role.Switch, onValueChange = { want -> onUpdate { copy(connectOnBootWifiOnly = want) } }).padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.setting_boot_wifi_only))
                Text(
                    stringResource(R.string.setting_boot_wifi_only_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = s.connectOnBootWifiOnly,
                enabled = s.keepAliveInBackground && s.connectOnBoot,
                onCheckedChange = null,
                modifier = Modifier.minimumInteractiveComponentSize(),
            )
        }
    }
}

item(key = "set_54") { SettingToggle(stringResource(R.string.setting_auto_reconnect), s.autoReconnectEnabled) { onUpdate { copy(autoReconnectEnabled = !autoReconnectEnabled) } } }

item(key = "set_55") {
    // Web Push. Needs both a distributor app on the device and a server that supports the extension
    val distributors = remember { com.boxlabs.hexdroid.push.WebPushManager.availableDistributors(ctx) }
    val current = com.boxlabs.hexdroid.push.WebPushManager.currentDistributor(ctx)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .focusHighlight(RoundedCornerShape(16.dp))
                .toggleable(value = s.webPushEnabled, enabled = distributors.isNotEmpty(), role = Role.Switch) { want ->
                    onUpdate { copy(webPushEnabled = want) }
                    onWebPushToggled(want)
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stringResource(R.string.setting_webpush), modifier = Modifier.weight(1f))
            Switch(
                checked = s.webPushEnabled,
                enabled = distributors.isNotEmpty(),
                onCheckedChange = null,
                modifier = Modifier.minimumInteractiveComponentSize(),
            )
        }
        Text(
            stringResource(R.string.setting_webpush_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (distributors.isEmpty()) {
            Text(
                stringResource(R.string.setting_webpush_no_distributor),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        } else if (s.webPushEnabled && distributors.size > 1) {
            // Only worth asking when there is a choice to make; with one
            // installed the connector's default resolution is the right answer.
            Spacer(Modifier.height(4.dp))
            distributors.forEach { d ->
                TextButton(
                    onClick = { onSelectPushDistributor(d) },
                    modifier = Modifier.focusHighlight(RoundedCornerShape(16.dp)),
                ) {
                    Text(
                        if (d == current) stringResource(R.string.setting_webpush_distributor_current, d) else d,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

item(key = "set_56") {
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.setting_reconnect_interval), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.setting_reconnect_interval_desc), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        NumberSettingField(
            value = s.autoReconnectDelaySec,
            range = 5..600,
            onCommit = { n -> onUpdate { copy(autoReconnectDelaySec = n) } },
            label = { Text(stringResource(R.string.setting_seconds)) },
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
}
