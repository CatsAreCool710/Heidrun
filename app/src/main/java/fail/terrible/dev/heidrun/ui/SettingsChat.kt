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

import androidx.compose.foundation.lazy.LazyListScope
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import fail.terrible.dev.heidrun.NamesLayout
import fail.terrible.dev.heidrun.PasteService
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.timePattern
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.KitNumberField
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

/** The chat category of the settings screen. */
internal fun LazyListScope.chatSettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
) {
if (onePage) item(key = "hdr_CHAT") { OnePageHeader(SettingsCategory.CHAT) }
item(key = "chat_hdr_colours") { SettingsSubheading(stringResource(R.string.chat_group_colours)) }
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
                KitButton(label = stringResource(R.string.setting_own_nick_colour_reset), onClick = { onUpdate { copy(ownNickColorInt = null) } }, style = ButtonStyle.TEXT)
            } else {
                KitButton(label = stringResource(R.string.setting_own_nick_colour_pick), onClick = { showPicker = true })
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
item(key = "chat_hdr_messages") { SettingsSubheading(stringResource(R.string.chat_group_messages)) }
item(key = "set_32") {
    ChannelEventsCard(
        s = s,
        // The window applies wherever the filter is on, including a channel's own setting.
        showWindow = s.smartFilter || state.channelPrefs.values.any { it.events?.smartFilter == true },
        onUpdate = onUpdate,
    )
}
item(key = "group_presence") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_group_presence), s.groupPresence, description = stringResource(R.string.setting_group_presence_desc)) {
            onUpdate { copy(groupPresence = !groupPresence) }
        }
    }
}
item(key = "fold_long_messages") {
    SettingToggle(stringResource(R.string.setting_fold_long_messages), s.foldLongMessages, description = stringResource(R.string.setting_fold_long_messages_desc)) {
        onUpdate { copy(foldLongMessages = !foldLongMessages) }
    }
}
item(key = "fold_netsplits") {
    SettingToggle(stringResource(R.string.setting_fold_netsplits), s.foldNetsplits, description = stringResource(R.string.setting_fold_netsplits_desc)) {
        onUpdate { copy(foldNetsplits = !foldNetsplits) }
    }
}
item(key = "open_first_unread") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_open_first_unread), s.openAtFirstUnread, description = stringResource(R.string.setting_open_first_unread_desc)) {
            onUpdate { copy(openAtFirstUnread = !openAtFirstUnread) }
        }
    }
}
item(key = "swipe_to_reply") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_swipe_to_reply), s.swipeToReply, description = stringResource(R.string.setting_swipe_to_reply_desc)) {
            onUpdate { copy(swipeToReply = !swipeToReply) }
        }
    }
}
item(key = "reply_names_nick") {
    SettingToggle(stringResource(R.string.setting_reply_names_nick), s.replyNamesNick, description = stringResource(R.string.setting_reply_names_nick_desc)) {
        onUpdate { copy(replyNamesNick = !replyNamesNick) }
    }
    SettingToggle(stringResource(R.string.setting_reply_quote_untagged), s.replyQuoteUntagged, description = stringResource(R.string.setting_reply_quote_untagged_desc)) {
        onUpdate { copy(replyQuoteUntagged = !replyQuoteUntagged) }
    }
}
item(key = "collect_links") {
    SettingToggle(stringResource(R.string.setting_collect_links), s.collectLinks, description = stringResource(R.string.setting_collect_links_desc), modifier = Modifier.settingTarget("collect_links")) {
        onUpdate { copy(collectLinks = !collectLinks) }
    }
}
item(key = "collect_own_links") {
    SettingToggle(stringResource(R.string.setting_collect_own_links), s.collectOwnLinks,
        disabledReason = turnOnFirst(s.collectLinks, R.string.setting_collect_links)) {
        onUpdate { copy(collectOwnLinks = !collectOwnLinks) }
    }
}
item(key = "part_closes_buffer") {
    SettingToggle(stringResource(R.string.setting_part_closes), s.partClosesBuffer, description = stringResource(R.string.setting_part_closes_desc)) {
        onUpdate { copy(partClosesBuffer = !partClosesBuffer) }
    }
}
item(key = "list_modes_apart") {
    SettingToggle(stringResource(R.string.setting_list_modes_apart), s.listModesApart, description = stringResource(R.string.setting_list_modes_apart_desc)) {
        onUpdate { copy(listModesApart = !listModesApart) }
    }
}
item(key = "set_names_layout") {
    ChoicePicker(
        label = stringResource(R.string.setting_names_layout),
        choices = listOf(
            NamesLayout.COLUMNS to stringResource(R.string.names_layout_columns),
            NamesLayout.COLUMNS_SHRUNK to stringResource(R.string.names_layout_shrunk),
            NamesLayout.ONE_LINE to stringResource(R.string.names_layout_one_line),
        ),
        current = s.namesLayout,
        onPick = { onUpdate { copy(namesLayout = it) } },
    )
}
// What happens in the chat when someone invites you: where it shows and whether to join.
item(key = "chat_hdr_invites") { SettingsSubheading(stringResource(R.string.notif_group_invites)) }
item(key = "invites_where_you_are") {
    Column(Modifier.fillMaxWidth()) {
        ShownWherePicker(stringResource(R.string.setting_invites_where_you_are), s.invitesShown) { pick ->
            onUpdate { copy(invitesShown = pick) }
        }
        Text(stringResource(R.string.setting_invites_where_you_are_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "auto_join_invites") {
    SettingToggle(stringResource(R.string.setting_auto_join_invites), s.autoJoinInvites, description = stringResource(R.string.setting_auto_join_invites_desc)) {
        onUpdate { copy(autoJoinInvites = !autoJoinInvites) }
    }
}
item(key = "ask_invites") {
    SettingToggle(stringResource(R.string.setting_ask_invites), s.askInvites, description = stringResource(R.string.setting_ask_invites_desc)) {
        onUpdate { copy(askInvites = !askInvites) }
    }
}
// What the server tells everyone: its message of the day, its errors (those about a channel
// apart, as they can show there too) and wallops. Server notices for IRC operators have a page.
item(key = "chat_hdr_server") { SettingsSubheading(stringResource(R.string.chat_group_server)) }
item(key = "set_31") { SettingToggle(stringResource(R.string.setting_hide_motd), s.hideMotdOnConnect) { onUpdate { copy(hideMotdOnConnect = !hideMotdOnConnect) } } }
item(key = "server_supports") { SettingToggle(stringResource(R.string.setting_show_server_supports), s.showServerSupports) { onUpdate { copy(showServerSupports = !showServerSupports) } } }
item(key = "errors_shown") {
    Column(Modifier.fillMaxWidth()) {
        ShownWherePicker(stringResource(R.string.setting_errors_shown), s.errorsShown) { pick ->
            onUpdate { copy(errorsShown = pick) }
        }
        Text(stringResource(R.string.setting_errors_shown_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "channel_errors_shown") {
    Column(Modifier.fillMaxWidth()) {
        ShownWherePicker(stringResource(R.string.setting_channel_errors_shown), s.channelErrorsShown, aboutChannel = true) { pick ->
            onUpdate { copy(channelErrorsShown = pick) }
        }
        Text(stringResource(R.string.setting_channel_errors_shown_desc), style = MaterialTheme.typography.bodySmall)
    }
}
// Anyone with user mode +w gets wallops, not only operators.
item(key = "wallops_where") {
    ShownWherePicker(stringResource(R.string.wallops_where), s.wallopsShown) { pick -> onUpdate { copy(wallopsShown = pick) } }
}
item(key = "chat_hdr_format") { SettingsSubheading(stringResource(R.string.chat_group_format)) }
item(key = "set_25") { SettingToggle(stringResource(R.string.setting_show_timestamps), s.showTimestamps, modifier = Modifier.settingTarget("set_25"), reveals = true) { onUpdate { copy(showTimestamps = !showTimestamps) } } }
// The time's own settings, shown with it.
if (s.showTimestamps) item(key = "show_server_time") {
    SettingToggle(stringResource(R.string.setting_show_server_time), s.showServerTime, description = stringResource(R.string.setting_show_server_time_desc)) {
        onUpdate { copy(showServerTime = !showServerTime) }
    }
}
// How times are written: as the phone does, 24- or 12-hour, or a pattern; each choice says how it looks.
if (s.showTimestamps) item(key = "set_26") {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val sample = remember { java.util.Calendar.getInstance().apply { set(2026, 0, 1, 14, 5, 9) }.time }
    fun shown(f: fail.terrible.dev.heidrun.TimeFormat) = fail.terrible.dev.heidrun.timeFormatter(
        s.copy(timeFormat = f).timePattern(android.text.format.DateFormat.is24HourFormat(ctx))).format(sample)
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_time_format),
            choices = listOf(
                fail.terrible.dev.heidrun.TimeFormat.PHONE to stringResource(R.string.time_format_phone, shown(fail.terrible.dev.heidrun.TimeFormat.PHONE)),
                fail.terrible.dev.heidrun.TimeFormat.H24 to stringResource(R.string.time_format_24, shown(fail.terrible.dev.heidrun.TimeFormat.H24)),
                fail.terrible.dev.heidrun.TimeFormat.H12 to stringResource(R.string.time_format_12, shown(fail.terrible.dev.heidrun.TimeFormat.H12)),
                fail.terrible.dev.heidrun.TimeFormat.CUSTOM to stringResource(R.string.time_format_custom),
            ),
            current = s.timeFormat,
        ) { v -> onUpdate { copy(timeFormat = v) } }
        if (s.timeFormat == fail.terrible.dev.heidrun.TimeFormat.CUSTOM) {
            KitField(
                value = s.timestampFormat,
                onValueChange = { v -> onUpdate { copy(timestampFormat = v) } },
                label = stringResource(R.string.setting_timestamp_format),
                hint = stringResource(R.string.setting_timestamp_format_hint),
            )
        } else {
            SettingToggle(stringResource(R.string.setting_time_seconds), s.timeSeconds) { onUpdate { copy(timeSeconds = !timeSeconds) } }
        }
    }
}
item(key = "day_change") {
    ChoicePicker(
        label = stringResource(R.string.setting_day_change),
        choices = listOf(
            fail.terrible.dev.heidrun.DayChange.HEADING to stringResource(R.string.day_change_heading),
            fail.terrible.dev.heidrun.DayChange.IRSSI to stringResource(R.string.day_change_irssi),
            fail.terrible.dev.heidrun.DayChange.OFF to stringResource(R.string.day_change_off),
        ),
        current = s.dayChange,
    ) { v -> onUpdate { copy(dayChange = v) } }
}
if (s.showTimestamps) item(key = "set_27") { TimestampStylePicker(s.timestampStyle) { v -> onUpdate { copy(timestampStyle = v) } } }
if (s.showTimestamps) item(key = "time_when_changed") {
    SettingToggle(stringResource(R.string.setting_time_when_changed), s.timeOnlyWhenChanged, description = stringResource(R.string.setting_time_when_changed_desc)) {
        onUpdate { copy(timeOnlyWhenChanged = !timeOnlyWhenChanged) }
    }
}
if (s.showTimestamps) item(key = "set_28") {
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
                KitButton(label = stringResource(R.string.setting_own_nick_colour_reset), onClick = { onUpdate { copy(timestampColorInt = null) } }, style = ButtonStyle.TEXT)
            } else {
                KitButton(label = stringResource(R.string.setting_own_nick_colour_pick), onClick = { showPicker = true })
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
item(key = "set_38") { SettingsSubheading(stringResource(R.string.section_paste_guard)) }
item(key = "set_39") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_paste_guard), s.pasteGuardEnabled, description = stringResource(R.string.setting_paste_guard_desc)) {
            onUpdate { copy(pasteGuardEnabled = !pasteGuardEnabled) }
        }
        Spacer(Modifier.height(8.dp))
        KitNumberField(
            value = s.pasteGuardLines,
            range = 1..50,
            onCommit = { n -> onUpdate { copy(pasteGuardLines = n) } },
            label = stringResource(R.string.setting_paste_guard_lines),
            enabled = s.pasteGuardEnabled,
            disabledReason = turnOnFirst(s.pasteGuardEnabled, R.string.setting_paste_guard),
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
        KitField(
            value = s.pasteServiceUrl,
            onValueChange = { v -> onUpdate { copy(pasteServiceUrl = v.trim()) } },
            label = stringResource(R.string.setting_paste_service),
            placeholder = "https://paste.example/api.php",
            kind = FieldKind.HOST,
            error = if (urlOk) null else stringResource(R.string.setting_paste_service_https),
            imeAction = ImeAction.Done,
        )
    }
}

}

/** Where the panes show in landscape and portrait and how wide, and the topic bar: on Appearance, under Layout. */
internal fun LazyListScope.paneLayoutSettings(
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
) {
item(key = "set_24") { SettingToggle(stringResource(R.string.setting_show_topic_bar), s.showTopicBar) { onUpdate { copy(showTopicBar = !showTopicBar) } } }
item(key = "set_33") { SettingsSubheading(stringResource(R.string.section_landscape)) }
item(key = "set_34") { SettingToggle(stringResource(R.string.setting_show_buffers_default), s.defaultShowBufferList) { onUpdate { copy(defaultShowBufferList = !defaultShowBufferList) } } }
item(key = "set_35") { SettingToggle(stringResource(R.string.setting_show_nicklist_default), s.defaultShowNickList) { onUpdate { copy(defaultShowNickList = !defaultShowNickList) } } }
item(key = "pane_w_buffers") {
    // The same as dragging the divider, for anyone who can't drag a thin strip.
    val name = stringResource(R.string.setting_buffer_list_width)
    val frac = s.bufferPaneFracLandscape.coerceIn(0.10f, 0.60f)
    val spoken = stringResource(R.string.setting_width_spoken, Math.round(frac * 100))
    Column(Modifier.fillMaxWidth()) {
        Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.clearAndSetSemantics {})
        RemoteSafeSlider(frac, { v -> onUpdate { copy(bufferPaneFracLandscape = v) } }, 0.10f..0.60f, 0.02f, name, spoken)
    }
}
item(key = "pane_w_nicks") {
    // The same as dragging the divider, for anyone who can't drag a thin strip.
    val name = stringResource(R.string.setting_nicklist_width)
    val frac = s.nickPaneFracLandscape.coerceIn(0.05f, 0.55f)
    val spoken = stringResource(R.string.setting_width_spoken, Math.round(frac * 100))
    Column(Modifier.fillMaxWidth()) {
        Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.clearAndSetSemantics {})
        RemoteSafeSlider(frac, { v -> onUpdate { copy(nickPaneFracLandscape = v) } }, 0.05f..0.55f, 0.02f, name, spoken)
    }
}
item(key = "set_36") { SettingsSubheading(stringResource(R.string.section_portrait)) }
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
item(key = "pane_w_nicks_portrait") {
    // The same as dragging the divider, for anyone who can't drag a thin strip.
    val name = stringResource(R.string.setting_nicklist_width)
    val frac = s.portraitNickPaneFrac.coerceIn(0.20f, 0.55f)
    val spoken = stringResource(R.string.setting_width_spoken, Math.round(frac * 100))
    Column(Modifier.fillMaxWidth()) {
        Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.clearAndSetSemantics {})
        RemoteSafeSlider(frac, { v -> onUpdate { copy(portraitNickPaneFrac = v) } }, 0.20f..0.55f, 0.02f, name, spoken)
    }
}
}
