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

/** The accessibility category of the settings screen. */
internal fun LazyListScope.accessibilitySettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
) {
if (onePage) item(key = "hdr_ACCESSIBILITY") { OnePageHeader(SettingsCategory.ACCESSIBILITY) }

item(key = "a11y_hdr_reading") { SettingsSubheading(stringResource(R.string.a11y_group_reading)) }
item(key = "set_71") {
    ChoicePicker(
        label = stringResource(R.string.setting_speech_order),
        choices = listOf(
            SpeechOrder.NICK_FIRST to stringResource(R.string.speech_order_nick_first),
            SpeechOrder.MESSAGE_FIRST to stringResource(R.string.speech_order_message_first),
        ),
        current = s.speechOrder,
    ) { v -> onUpdate { copy(speechOrder = v) } }
}
if (s.showTimestamps) item {
    ChoicePicker(
        label = stringResource(R.string.setting_speech_time),
        choices = listOf(
            SpeechTime.BEFORE to stringResource(R.string.speech_time_before),
            SpeechTime.AFTER to stringResource(R.string.speech_time_after),
        ),
        current = s.speechTime,
    ) { v -> onUpdate { copy(speechTime = v) } }
}
item(key = "set_72") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_speech_strip_brackets), s.speechStripBrackets) { onUpdate { copy(speechStripBrackets = !speechStripBrackets) } }
        Text(stringResource(R.string.setting_speech_strip_brackets_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "set_73") {
    Column(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = s.speechTemplate,
            onValueChange = { v -> onUpdate { copy(speechTemplate = v) } },
            label = { Text(stringResource(R.string.setting_speech_template)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text(stringResource(R.string.setting_speech_template_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "speech_brief") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_speech_brief), s.speechBrief) {
            onUpdate { copy(speechBrief = !speechBrief) }
        }
        Text(stringResource(R.string.setting_speech_brief_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "speech_symbols") {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_speech_symbols),
            choices = listOf(
                com.boxlabs.hexdroid.SpeechSymbols.SCREEN_READER to stringResource(R.string.speech_symbols_screen_reader),
                com.boxlabs.hexdroid.SpeechSymbols.COUNT to stringResource(R.string.speech_symbols_count),
                com.boxlabs.hexdroid.SpeechSymbols.DROP to stringResource(R.string.speech_symbols_drop),
            ),
            current = s.speechSymbols,
        ) { v -> onUpdate { copy(speechSymbols = v) } }
        Text(stringResource(R.string.setting_speech_symbols_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "a11y_hdr_aloud") { SettingsSubheading(stringResource(R.string.a11y_group_aloud)) }
item(key = "set_67") { SettingToggle(stringResource(R.string.setting_read_messages_aloud), s.readMessagesAloud) { onUpdate { copy(readMessagesAloud = !readMessagesAloud) } } }
if (s.readMessagesAloud) {
    item(key = "set_68") {
        Column(Modifier.fillMaxWidth()) {
            SettingToggle(stringResource(R.string.setting_read_events_aloud), s.readEventsAloud) { onUpdate { copy(readEventsAloud = !readEventsAloud) } }
            Text(stringResource(R.string.setting_read_events_aloud_desc), style = MaterialTheme.typography.bodySmall)
        }
    }
    item(key = "set_69") { SettingToggle(stringResource(R.string.setting_read_own_messages_aloud), s.readOwnMessagesAloud) { onUpdate { copy(readOwnMessagesAloud = !readOwnMessagesAloud) } } }
    item(key = "speech_busy") {
        Column(Modifier.fillMaxWidth()) {
            SettingToggle(stringResource(R.string.setting_busy_summary), s.speechBusySummary) {
                onUpdate { copy(speechBusySummary = !speechBusySummary) }
            }
            Text(stringResource(R.string.setting_busy_summary_desc), style = MaterialTheme.typography.bodySmall)
        }
    }
}
item(key = "a11y_hdr_alerts") { SettingsSubheading(stringResource(R.string.a11y_group_alerts)) }
item(key = "set_70") {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_speech_engine),
            choices = listOf(
                SpeechEngine.SCREEN_READER to stringResource(R.string.speech_engine_screen_reader),
                SpeechEngine.TEXT_TO_SPEECH to stringResource(R.string.speech_engine_tts),
            ),
            current = s.speechEngine,
        ) { v -> onUpdate { copy(speechEngine = v) } }
        Text(stringResource(R.string.setting_speech_engine_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "announce_other") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_announce_other), s.announceOtherConversations) {
            onUpdate { copy(announceOtherConversations = !announceOtherConversations) }
        }
        Text(stringResource(R.string.setting_announce_other_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "typing_alert") {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_typing_alert),
            choices = listOf(
                com.boxlabs.hexdroid.TypingAlert.OFF to stringResource(R.string.speech_off),
                com.boxlabs.hexdroid.TypingAlert.SOUND to stringResource(R.string.typing_alert_sound),
                com.boxlabs.hexdroid.TypingAlert.SPEAK to stringResource(R.string.typing_alert_speak),
                com.boxlabs.hexdroid.TypingAlert.BOTH to stringResource(R.string.typing_alert_both),
            ),
            current = s.typingAlert,
        ) { v -> onUpdate { copy(typingAlert = v) } }
        Text(stringResource(R.string.setting_typing_alert_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "a11y_hdr_vision") { SettingsSubheading(stringResource(R.string.a11y_group_vision)) }
// Shortcuts to the Appearance settings low vision needs most, kept in step with them.
item(key = "a11y_high_contrast") {
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val on = s.themeMode == ThemeMode.HIGH_CONTRAST_DARK || s.themeMode == ThemeMode.HIGH_CONTRAST_LIGHT
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_a11y_high_contrast), on) {
            val dark = when (s.themeMode) {
                ThemeMode.LIGHT, ThemeMode.HIGH_CONTRAST_LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
                else -> true
            }
            onUpdate {
                copy(themeMode = when {
                    on && dark -> ThemeMode.DARK
                    on -> ThemeMode.LIGHT
                    dark -> ThemeMode.HIGH_CONTRAST_DARK
                    else -> ThemeMode.HIGH_CONTRAST_LIGHT
                })
            }
        }
        Text(stringResource(R.string.setting_a11y_high_contrast_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "a11y_readable_font") {
    val on = s.fontChoice == FontChoice.ATKINSON_HYPERLEGIBLE && s.chatFontChoice == FontChoice.ATKINSON_HYPERLEGIBLE
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_a11y_readable_font), on) {
            onUpdate {
                if (on) copy(fontChoice = FontChoice.OPEN_SANS, chatFontChoice = FontChoice.MONOSPACE)
                else copy(fontChoice = FontChoice.ATKINSON_HYPERLEGIBLE, chatFontChoice = FontChoice.ATKINSON_HYPERLEGIBLE)
            }
        }
        Text(stringResource(R.string.setting_a11y_readable_font_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "a11y_bold_text") {
    val on = s.chatFontStyle == ChatFontStyle.BOLD || s.chatFontStyle == ChatFontStyle.BOLD_ITALIC
    SettingToggle(stringResource(R.string.setting_a11y_bold_text), on) {
        onUpdate {
            copy(chatFontStyle = when (chatFontStyle) {
                ChatFontStyle.REGULAR -> ChatFontStyle.BOLD
                ChatFontStyle.ITALIC -> ChatFontStyle.BOLD_ITALIC
                ChatFontStyle.BOLD -> ChatFontStyle.REGULAR
                ChatFontStyle.BOLD_ITALIC -> ChatFontStyle.ITALIC
            })
        }
    }
}
item(key = "a11y_full_strength") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_full_strength_text), s.fullStrengthText) {
            onUpdate { copy(fullStrengthText = !fullStrengthText) }
        }
        Text(stringResource(R.string.setting_full_strength_text_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "a11y_nick_markers") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_nick_markers), s.nickMarkers) {
            onUpdate { copy(nickMarkers = !nickMarkers) }
        }
        Text(stringResource(R.string.setting_nick_markers_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "a11y_thick_focus") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_thick_focus), s.thickFocus) {
            onUpdate { copy(thickFocus = !thickFocus) }
        }
        Text(stringResource(R.string.setting_thick_focus_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "a11y_hdr_hearing") { SettingsSubheading(stringResource(R.string.a11y_group_hearing)) }
item(key = "sound_captions") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_sound_captions), s.soundCaptions) {
            onUpdate { copy(soundCaptions = !soundCaptions) }
        }
        Text(stringResource(R.string.setting_sound_captions_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "camera_flash_mention") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_camera_flash), s.cameraFlashOnMention) {
            onUpdate { copy(cameraFlashOnMention = !cameraFlashOnMention) }
        }
        Text(stringResource(R.string.setting_camera_flash_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "flash_mention") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_flash_mention), s.flashOnMention) {
            onUpdate { copy(flashOnMention = !flashOnMention) }
        }
        Text(stringResource(R.string.setting_flash_mention_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "a11y_hdr_interaction") { SettingsSubheading(stringResource(R.string.a11y_group_interaction)) }
item(key = "a11y_hdr_keys") { SettingsSubheading(stringResource(R.string.key_group)) }
item(key = "keys_buffer_numbers") {
    ChoicePicker(
        label = stringResource(R.string.key_buffer_numbers),
        choices = com.boxlabs.hexdroid.NumberModifier.entries.map { it to (it.label ?: stringResource(R.string.speech_off)) },
        current = s.bufferNumberModifier,
    ) { v -> onUpdate { copy(bufferNumberModifier = v) } }
}
item(key = "keys_review_numbers") {
    ChoicePicker(
        label = stringResource(R.string.key_review_numbers),
        choices = com.boxlabs.hexdroid.NumberModifier.entries.map { it to (it.label ?: stringResource(R.string.speech_off)) },
        current = s.reviewNumberModifier,
    ) { v -> onUpdate { copy(reviewNumberModifier = v) } }
}
for (action in com.boxlabs.hexdroid.ChatAction.entries) {
    item(key = "key_" + action.id) {
        var capturing by remember { mutableStateOf(false) }
        val label = stringResource(action.labelRes)
        val current = s.keyFor(action)?.describe() ?: stringResource(R.string.speech_off)
        OutlinedButton(
            onClick = { capturing = true },
            modifier = Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(50)),
        ) { Text(stringResource(R.string.key_row, label, current)) }
        if (capturing) {
            val labels = com.boxlabs.hexdroid.ChatAction.entries.associateWith { stringResource(it.labelRes) }
            KeyCaptureDialog(
                actionLabel = label,
                usedBy = { combo -> s.actionFor(combo)?.takeIf { it != action }?.let { labels[it] } },
                onSave = { combo ->
                    // The key moves here from any action that had it.
                    val taken = s.actionFor(combo)?.takeIf { it != action }
                    onUpdate {
                        copy(keyBindings = keyBindings + (action.id to combo.encode()) +
                            (if (taken != null) mapOf(taken.id to "") else emptyMap()))
                    }
                    capturing = false
                },
                onReset = { onUpdate { copy(keyBindings = keyBindings - action.id) }; capturing = false },
                onTurnOff = { onUpdate { copy(keyBindings = keyBindings + (action.id to "")) }; capturing = false },
                onDismiss = { capturing = false },
            )
        }
    }
}
item(key = "keys_reset_all") {
    TextButton(
        onClick = { onUpdate { copy(keyBindings = emptyMap(), bufferNumberModifier = com.boxlabs.hexdroid.NumberModifier.CTRL, reviewNumberModifier = com.boxlabs.hexdroid.NumberModifier.CTRL_SHIFT) } },
        modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
    ) { Text(stringResource(R.string.key_reset_all)) }
}
item(key = "swipe_to_reply") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_swipe_to_reply), s.swipeToReply) {
            onUpdate { copy(swipeToReply = !swipeToReply) }
        }
        Text(stringResource(R.string.setting_swipe_to_reply_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "larger_targets") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_larger_targets), s.largerTargets) {
            onUpdate { copy(largerTargets = !largerTargets) }
        }
        Text(stringResource(R.string.setting_larger_targets_desc), style = MaterialTheme.typography.bodySmall)
    }
}
}
