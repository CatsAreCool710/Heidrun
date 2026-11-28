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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heydrun.SpeechEngine
import fail.terrible.dev.heydrun.actionFor
import fail.terrible.dev.heydrun.keyFor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heydrun.ChatFontStyle
import fail.terrible.dev.heydrun.FontChoice
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.UiSettings
import fail.terrible.dev.heydrun.UiState
import fail.terrible.dev.heydrun.SpeechOrder
import fail.terrible.dev.heydrun.SpeechTime
import fail.terrible.dev.heydrun.data.ThemeMode
import fail.terrible.dev.heydrun.ui.kit.focusHighlight
import kotlin.math.roundToInt
import fail.terrible.dev.heydrun.ui.kit.ButtonStyle
import fail.terrible.dev.heydrun.ui.kit.ChoicePicker
import fail.terrible.dev.heydrun.ui.kit.Heading
import fail.terrible.dev.heydrun.ui.kit.KitButton
import fail.terrible.dev.heydrun.ui.kit.KitField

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
        KitField(
            value = s.speechTemplate,
            onValueChange = { v -> onUpdate { copy(speechTemplate = v) } },
            label = stringResource(R.string.setting_speech_template),
        )
        Text(stringResource(R.string.setting_speech_template_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "speech_brief") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_speech_brief), s.speechBrief, description = stringResource(R.string.setting_speech_brief_desc)) {
            onUpdate { copy(speechBrief = !speechBrief) }
        }
    }
}
item(key = "speech_units") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_units_in_full), s.readUnitsInFull, description = stringResource(R.string.setting_units_in_full_desc)) {
            onUpdate { copy(readUnitsInFull = !readUnitsInFull) }
        }
    }
}
item(key = "speech_symbols") {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_speech_symbols),
            choices = listOf(
                fail.terrible.dev.heydrun.SpeechSymbols.SCREEN_READER to stringResource(R.string.speech_symbols_screen_reader),
                fail.terrible.dev.heydrun.SpeechSymbols.COUNT to stringResource(R.string.speech_symbols_count),
                fail.terrible.dev.heydrun.SpeechSymbols.DROP to stringResource(R.string.speech_symbols_drop),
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
    // Services talk in notices, so these are on whether or not events are read.
    item(key = "read_notices") {
        SettingToggle(stringResource(R.string.setting_read_notices_aloud), s.readNoticesAloud, description = stringResource(R.string.setting_read_notices_aloud_desc)) {
            onUpdate { copy(readNoticesAloud = !readNoticesAloud) }
        }
    }
    item(key = "read_server_notices") {
        SettingToggle(stringResource(R.string.setting_read_server_notices_aloud), s.readServerNoticesAloud, description = stringResource(R.string.setting_read_server_notices_aloud_desc)) {
            onUpdate { copy(readServerNoticesAloud = !readServerNoticesAloud) }
        }
    }
    item(key = "set_69") { SettingToggle(stringResource(R.string.setting_read_own_messages_aloud), s.readOwnMessagesAloud) { onUpdate { copy(readOwnMessagesAloud = !readOwnMessagesAloud) } } }
    item(key = "speech_busy") {
        Column(Modifier.fillMaxWidth()) {
            SettingToggle(stringResource(R.string.setting_busy_summary), s.speechBusySummary, description = stringResource(R.string.setting_busy_summary_desc)) {
                onUpdate { copy(speechBusySummary = !speechBusySummary) }
            }
        }
    }
}
if (s.readMessagesAloud && s.readEventsAloud) item(key = "speech_event_kinds") {
    // Which events are read: the same kinds as the channel events picker.
    val kinds = listOf(
        "join" to R.string.event_joins, "part" to R.string.event_parts, "quit" to R.string.event_quits,
        "nick" to R.string.event_nick_changes, "topic" to R.string.event_topic_changes,
        "kick" to R.string.event_kicks, "mode" to R.string.event_mode_changes,
    )
    Column(Modifier.fillMaxWidth()) {
        Heading(stringResource(R.string.setting_speech_event_kinds), style = MaterialTheme.typography.titleSmall, fontWeight = null)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            for ((k, label) in kinds) {
                val on = k !in s.speechEventsOff
                androidx.compose.material3.FilterChip(
                    selected = on,
                    onClick = { onUpdate { copy(speechEventsOff = if (on) speechEventsOff + k else speechEventsOff - k) } },
                    label = { Text(stringResource(label)) },
                    modifier = Modifier.focusHighlight(RoundedCornerShape(8.dp)),
                )
            }
        }
    }
}
item(key = "read_topic_join") {
    SettingToggle(stringResource(R.string.setting_read_topic_join), s.readTopicOnJoin, description = stringResource(R.string.setting_read_topic_join_desc)) {
        onUpdate { copy(readTopicOnJoin = !readTopicOnJoin) }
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
// Heydrun's own voice only: the screen reader keeps its own speed and pitch.
if (s.speechEngine == SpeechEngine.TEXT_TO_SPEECH) item(key = "voice_rate") {
    val rateName = stringResource(R.string.setting_voice_rate)
    val pitchName = stringResource(R.string.setting_voice_pitch)
    Column(Modifier.fillMaxWidth()) {
        Text(rateName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.clearAndSetSemantics {})
        RemoteSafeSlider(s.speechRate, { v -> onUpdate { copy(speechRate = (v * 10).roundToInt() / 10f) } }, 0.5f..3f, 0.1f, rateName, "${"%.1f".format(s.speechRate)}")
        Text(pitchName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.clearAndSetSemantics {})
        RemoteSafeSlider(s.speechPitch, { v -> onUpdate { copy(speechPitch = (v * 10).roundToInt() / 10f) } }, 0.5f..2f, 0.1f, pitchName, "${"%.1f".format(s.speechPitch)}")
        Text(stringResource(R.string.setting_voice_rate_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "scripts_speak") {
    SettingToggle(stringResource(R.string.setting_scripts_speak), s.scriptsCanSpeak, description = stringResource(R.string.setting_scripts_speak_desc)) {
        onUpdate { copy(scriptsCanSpeak = !scriptsCanSpeak) }
    }
}
item(key = "announce_other") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_announce_other), s.announceOtherConversations, description = stringResource(R.string.setting_announce_other_desc)) {
            onUpdate { copy(announceOtherConversations = !announceOtherConversations) }
        }
    }
}
item(key = "typing_alert") {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_typing_alert),
            choices = listOf(
                fail.terrible.dev.heydrun.TypingAlert.OFF to stringResource(R.string.speech_off),
                fail.terrible.dev.heydrun.TypingAlert.SOUND to stringResource(R.string.typing_alert_sound),
                fail.terrible.dev.heydrun.TypingAlert.SPEAK to stringResource(R.string.typing_alert_speak),
                fail.terrible.dev.heydrun.TypingAlert.BOTH to stringResource(R.string.typing_alert_both),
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
        SettingToggle(stringResource(R.string.setting_a11y_high_contrast), on, description = stringResource(R.string.setting_a11y_high_contrast_desc)) {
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
    }
}
item(key = "a11y_readable_font") {
    val on = s.fontChoice == FontChoice.ATKINSON_HYPERLEGIBLE && s.chatFontChoice == FontChoice.ATKINSON_HYPERLEGIBLE
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_a11y_readable_font), on, description = stringResource(R.string.setting_a11y_readable_font_desc)) {
            onUpdate {
                if (on) copy(fontChoice = FontChoice.OPEN_SANS, chatFontChoice = FontChoice.MONOSPACE)
                else copy(fontChoice = FontChoice.ATKINSON_HYPERLEGIBLE, chatFontChoice = FontChoice.ATKINSON_HYPERLEGIBLE)
            }
        }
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
        SettingToggle(stringResource(R.string.setting_full_strength_text), s.fullStrengthText, description = stringResource(R.string.setting_full_strength_text_desc)) {
            onUpdate { copy(fullStrengthText = !fullStrengthText) }
        }
    }
}
item(key = "a11y_nick_markers") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_nick_markers), s.nickMarkers, description = stringResource(R.string.setting_nick_markers_desc)) {
            onUpdate { copy(nickMarkers = !nickMarkers) }
        }
    }
}
item(key = "a11y_thick_focus") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_thick_focus), s.thickFocus, description = stringResource(R.string.setting_thick_focus_desc)) {
            onUpdate { copy(thickFocus = !thickFocus) }
        }
    }
}
item(key = "a11y_hdr_hearing") { SettingsSubheading(stringResource(R.string.a11y_group_hearing)) }
item(key = "sound_captions") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_sound_captions), s.soundCaptions, description = stringResource(R.string.setting_sound_captions_desc)) {
            onUpdate { copy(soundCaptions = !soundCaptions) }
        }
    }
}
item(key = "camera_flash_mention") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_camera_flash), s.cameraFlashOnMention, description = stringResource(R.string.setting_camera_flash_desc)) {
            onUpdate { copy(cameraFlashOnMention = !cameraFlashOnMention) }
        }
    }
}
item(key = "flash_mention") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_flash_mention), s.flashOnMention, description = stringResource(R.string.setting_flash_mention_desc)) {
            onUpdate { copy(flashOnMention = !flashOnMention) }
        }
    }
}
item(key = "a11y_hdr_interaction") { SettingsSubheading(stringResource(R.string.a11y_group_interaction)) }
item(key = "larger_targets") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_larger_targets), s.largerTargets, description = stringResource(R.string.setting_larger_targets_desc)) {
            onUpdate { copy(largerTargets = !largerTargets) }
        }
    }
}
item(key = "a11y_hdr_keys") { SettingsSubheading(stringResource(R.string.key_group)) }
item(key = "keys_buffer_numbers") {
    ChoicePicker(
        label = stringResource(R.string.key_buffer_numbers),
        choices = fail.terrible.dev.heydrun.NumberModifier.entries.map { it to (it.label ?: stringResource(R.string.speech_off)) },
        current = s.bufferNumberModifier,
    ) { v -> onUpdate { copy(bufferNumberModifier = v) } }
}
item(key = "keys_review_numbers") {
    ChoicePicker(
        label = stringResource(R.string.key_review_numbers),
        choices = fail.terrible.dev.heydrun.NumberModifier.entries.map { it to (it.label ?: stringResource(R.string.speech_off)) },
        current = s.reviewNumberModifier,
    ) { v -> onUpdate { copy(reviewNumberModifier = v) } }
}
for (action in fail.terrible.dev.heydrun.ChatAction.entries) {
    item(key = "key_" + action.id) {
        var capturing by remember { mutableStateOf(false) }
        val label = stringResource(action.labelRes)
        val current = s.keyFor(action)?.describe() ?: stringResource(R.string.speech_off)
        KitButton(label = stringResource(R.string.key_row, label, current), onClick = { capturing = true }, modifier = Modifier.fillMaxWidth())
        if (capturing) {
            val labels = fail.terrible.dev.heydrun.ChatAction.entries.associateWith { stringResource(it.labelRes) }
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
    KitButton(label = stringResource(R.string.key_reset_all), onClick = { onUpdate { copy(keyBindings = emptyMap(), bufferNumberModifier = fail.terrible.dev.heydrun.NumberModifier.CTRL, reviewNumberModifier = fail.terrible.dev.heydrun.NumberModifier.CTRL_SHIFT) } }, style = ButtonStyle.TEXT)
}
}
