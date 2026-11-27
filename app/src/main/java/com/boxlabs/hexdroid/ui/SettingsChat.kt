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

/** The chat category of the settings screen. */
internal fun LazyListScope.chatSettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
) {
if (onePage) item(key = "hdr_CHAT") { OnePageHeader(SettingsCategory.CHAT) }
item(key = "set_18") {
    SettingToggle(stringResource(R.string.setting_colorise_nicks), s.colorizeNicks) { onUpdate { copy(colorizeNicks = !colorizeNicks) } }
    SettingToggle(stringResource(R.string.setting_show_nick_icons), s.showNickIcons) { onUpdate { copy(showNickIcons = !showNickIcons) } }
}

// Own nick colour: Auto (hash-based) or Custom (colour wheel)
item(key = "set_19") {
    var showPicker by remember { mutableStateOf(false) }
    val customArgb = s.ownNickColorInt
    val customColor = if (customArgb != null) Color(customArgb) else null

    if (showPicker) {
        NickColourPickerDialog(
            initial = customColor ?: Color(0xFF_FF6600.toInt()),
            onDismiss = { showPicker = false },
            onConfirm = { picked ->
                onUpdate { copy(ownNickColorInt = picked.toArgb()) }
                showPicker = false
            },
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.setting_own_nick_colour_title))
            Text(
                if (customColor == null)
                    stringResource(R.string.setting_own_nick_colour_auto)
                else
                    stringResource(R.string.setting_own_nick_colour_custom),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (customColor != null) {
                // Swatch showing current colour — tap to re-pick
                val pickLabel = stringResource(R.string.setting_own_nick_colour_pick)
                val swatchHex = colourHex(customColor)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(customColor)
                        .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .focusHighlight(CircleShape)
                        .semantics { contentDescription = pickLabel; stateDescription = swatchHex }
                        .clickable(role = Role.Button) { showPicker = true }
                )
                TextButton(onClick = { onUpdate { copy(ownNickColorInt = null) } }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                    Text(stringResource(R.string.setting_own_nick_colour_reset))
                }
            } else {
                OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                    Text(stringResource(R.string.setting_own_nick_colour_pick))
                }
            }
        }
    }
}

item(key = "set_20") {
    SettingToggle(stringResource(R.string.setting_mirc_colours), s.mircColorsEnabled) { onUpdate { copy(mircColorsEnabled = !mircColorsEnabled) } }
}

item(key = "set_21") {
    SettingToggle(stringResource(R.string.setting_ansi_colours), s.ansiColorsEnabled) { onUpdate { copy(ansiColorsEnabled = !ansiColorsEnabled) } }
}
item(key = "set_22") {
    SettingToggle(stringResource(R.string.setting_art_detection), s.artDetectionEnabled) { onUpdate { copy(artDetectionEnabled = !artDetectionEnabled) } }
}
item(key = "set_23") { SettingToggle(stringResource(R.string.setting_color_channel_events), s.colorChannelEvents) { onUpdate { copy(colorChannelEvents = !colorChannelEvents) } } }
item(key = "group_presence") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_group_presence), s.groupPresence) {
            onUpdate { copy(groupPresence = !groupPresence) }
        }
        Text(stringResource(R.string.setting_group_presence_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "set_24") { SettingToggle(stringResource(R.string.setting_show_topic_bar), s.showTopicBar) { onUpdate { copy(showTopicBar = !showTopicBar) } } }
item(key = "open_first_unread") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_open_first_unread), s.openAtFirstUnread) {
            onUpdate { copy(openAtFirstUnread = !openAtFirstUnread) }
        }
        Text(stringResource(R.string.setting_open_first_unread_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "set_25") { SettingToggle(stringResource(R.string.setting_show_timestamps), s.showTimestamps) { onUpdate { copy(showTimestamps = !showTimestamps) } } }
item(key = "set_26") {
    OutlinedTextField(
        value = s.timestampFormat,
        onValueChange = { v -> onUpdate { copy(timestampFormat = v) } },
        label = { Text(stringResource(R.string.setting_timestamp_format)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}
item(key = "set_27") { TimestampStylePicker(s.timestampStyle) { v -> onUpdate { copy(timestampStyle = v) } } }
item(key = "set_28") {
    var showPicker by remember { mutableStateOf(false) }
    val tsColor = s.timestampColorInt?.let { Color(it) }

    if (showPicker) {
        NickColourPickerDialog(
            initial = tsColor ?: Color(0xFF_9E9E9E.toInt()),
            onDismiss = { showPicker = false },
            onConfirm = { picked ->
                onUpdate { copy(timestampColorInt = picked.toArgb()) }
                showPicker = false
            },
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.setting_timestamp_colour))
            Text(
                if (tsColor == null) stringResource(R.string.setting_timestamp_colour_default)
                else stringResource(R.string.setting_own_nick_colour_custom),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tsColor != null) {
                val pickLabel = stringResource(R.string.setting_own_nick_colour_pick)
                val swatchHex = colourHex(tsColor)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(tsColor)
                        .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .focusHighlight(CircleShape)
                        .semantics { contentDescription = pickLabel; stateDescription = swatchHex }
                        .clickable(role = Role.Button) { showPicker = true }
                )
                TextButton(onClick = { onUpdate { copy(timestampColorInt = null) } }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                    Text(stringResource(R.string.setting_own_nick_colour_reset))
                }
            } else {
                OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                    Text(stringResource(R.string.setting_own_nick_colour_pick))
                }
            }
        }
    }
}
item(key = "set_29") { NickStylePicker(s.nickStyle) { v -> onUpdate { copy(nickStyle = v) } } }
item(key = "set_30") {
    ChatFormatPreview(
        timestampStyle = s.timestampStyle,
        timestampColor = s.timestampColorInt?.let { Color(it) },
        nickStyle = s.nickStyle,
    )
}
item(key = "set_31") { SettingToggle(stringResource(R.string.setting_hide_motd), s.hideMotdOnConnect) { onUpdate { copy(hideMotdOnConnect = !hideMotdOnConnect) } } }
item(key = "set_32") {
    ChannelEventsCard(
        s = s,
        // The window applies wherever the filter is on, including a channel's own setting.
        showWindow = s.smartFilter || state.channelPrefs.values.any { it.events?.smartFilter == true },
        onUpdate = onUpdate,
    )
}
item(key = "set_33") { SectionTitle(stringResource(R.string.section_landscape)) }
item(key = "set_34") { SettingToggle(stringResource(R.string.setting_show_buffers_default), s.defaultShowBufferList) { onUpdate { copy(defaultShowBufferList = !defaultShowBufferList) } } }
item(key = "set_35") { SettingToggle(stringResource(R.string.setting_show_nicklist_default), s.defaultShowNickList) { onUpdate { copy(defaultShowNickList = !defaultShowNickList) } } }

item(key = "set_36") { SectionTitle(stringResource(R.string.section_portrait)) }
item(key = "set_37") {
    Column {
        SettingToggle(stringResource(R.string.setting_portrait_nicklist_overlay), s.portraitNicklistOverlay) {
            onUpdate { copy(portraitNicklistOverlay = !portraitNicklistOverlay) }
        }
        Text(
            stringResource(R.string.setting_portrait_nicklist_overlay_desc),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
        )
    }
}

item(key = "set_38") { SectionTitle(stringResource(R.string.section_paste_guard)) }
item(key = "set_39") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_paste_guard), s.pasteGuardEnabled) {
            onUpdate { copy(pasteGuardEnabled = !pasteGuardEnabled) }
        }
        Text(stringResource(R.string.setting_paste_guard_desc), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        NumberSettingField(
            value = s.pasteGuardLines,
            range = 1..50,
            onCommit = { n -> onUpdate { copy(pasteGuardLines = n) } },
            label = { Text(stringResource(R.string.setting_paste_guard_lines)) },
            enabled = s.pasteGuardEnabled,
            modifier = Modifier.widthIn(max = 220.dp),
        )
    }
}
item(key = "set_40") {
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.setting_paste_service_desc), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(4.dp))
        val urlOk = s.pasteServiceUrl.isBlank() || PasteService.isUsable(s.pasteServiceUrl)
        // The field's own label, so a screen reader names it (a title above isn't tied to it).
        OutlinedTextField(
            value = s.pasteServiceUrl,
            onValueChange = { v -> onUpdate { copy(pasteServiceUrl = v.trim()) } },
            label = { Text(stringResource(R.string.setting_paste_service)) },
            placeholder = { Text("https://paste.example/api.php") },
            isError = !urlOk,
            supportingText = if (urlOk) null else ({ Text(stringResource(R.string.setting_paste_service_https)) }),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
}
