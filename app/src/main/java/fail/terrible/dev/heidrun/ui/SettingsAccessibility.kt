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
import fail.terrible.dev.heidrun.SpeechEngine
import fail.terrible.dev.heidrun.SpeechExtra
import fail.terrible.dev.heidrun.SpeechLevel
import fail.terrible.dev.heidrun.actionFor
import fail.terrible.dev.heidrun.keyFor
import fail.terrible.dev.heidrun.resetKey
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heidrun.ChatFontStyle
import fail.terrible.dev.heidrun.FontChoice
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.SpeechOrder
import fail.terrible.dev.heidrun.SpeechTime
import fail.terrible.dev.heidrun.data.ThemeMode
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import kotlin.math.roundToInt
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField

/** The accessibility category of the settings screen. */
internal fun LazyListScope.accessibilitySettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    onOpenSpeechLevels: () -> Unit = {},
    /** Says a line in Heidrun's own voice, for Try voice; false when its engine can't start. */
    onTryVoice: () -> Boolean = { true },
) {
if (onePage) item(key = "hdr_ACCESSIBILITY") { OnePageHeader(SettingsCategory.ACCESSIBILITY) }

item(key = "a11y_hdr_voice") { SettingsSubheading(stringResource(R.string.a11y_group_voice)) }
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
// Text-to-speech once Heidrun is left, whichever Speak with is; what's read, and whether on the
// lock screen, shown under it while it's on.
item(key = "speech_background") {
    // It reads only while Heidrun is connected, which once it's left needs Keep the connection
    // alive: on without it, said with the switch, with a way to go and turn it on.
    val needsKeepAlive = s.speech.inBackground && !s.keepAliveInBackground
    val desc = stringResource(R.string.setting_tts_background_desc)
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_tts_background), s.speech.inBackground,
            description = if (needsKeepAlive) desc + " " + stringResource(R.string.setting_tts_background_needs_keep_alive) else desc,
            modifier = Modifier.settingTarget("speech_background"), reveals = true) {
            onUpdate { copy(speech = speech.copy(inBackground = !speech.inBackground)) }
        }
        if (needsKeepAlive) GoToSettingButton(SettingTargets.keepAlive, R.string.setting_keep_alive)
    }
}
if (s.speech.inBackground) {
    item(key = "speech_background_reads") {
        Column(Modifier.fillMaxWidth()) {
            ChoicePicker(
                label = stringResource(R.string.setting_tts_background_reads),
                choices = listOf(
                    fail.terrible.dev.heidrun.BackgroundReads.MENTIONS to stringResource(R.string.tts_background_reads_mentions),
                    fail.terrible.dev.heidrun.BackgroundReads.AS_WHEN_OPEN to stringResource(R.string.tts_background_reads_same),
                ),
                current = s.speech.backgroundReads,
            ) { v -> onUpdate { copy(speech = speech.copy(backgroundReads = v)) } }
            Text(stringResource(R.string.setting_tts_background_reads_desc), style = MaterialTheme.typography.bodySmall)
        }
    }
    item(key = "speech_background_locked") {
        SettingToggle(stringResource(R.string.setting_tts_background_locked), s.speech.whileLocked, description = stringResource(R.string.setting_tts_background_locked_desc)) {
            onUpdate { copy(speech = speech.copy(whileLocked = !speech.whileLocked)) }
        }
    }
}
// Heidrun's own voice only, so shown only with it: the screen reader keeps its own engine,
// voice, speed, pitch and volume.
if (fail.terrible.dev.heidrun.showsTtsVoiceSettings(s)) {
    item(key = "tts_engine_voice") { TtsEngineAndVoice(s, onUpdate) }
    item(key = "voice_rate") { VoiceRateAndPitch(s, onUpdate) }
    item(key = "voice_volume") { VoiceVolume(s, onUpdate) }
    item(key = "try_voice") { TryVoiceButton(onTryVoice) }
}
item(key = "a11y_hdr_aloud") { SettingsSubheading(stringResource(R.string.a11y_group_aloud)) }
item(key = "set_67") { SettingToggle(stringResource(R.string.setting_read_messages_aloud), s.readMessagesAloud, modifier = Modifier.settingTarget("set_67"), reveals = true) { onUpdate { copy(readMessagesAloud = !readMessagesAloud) } } }
// Shown while reading aloud is on, as is the list of what's read further down.
if (s.readMessagesAloud) {
    item(key = "set_69") { SettingToggle(stringResource(R.string.setting_read_own_messages_aloud), s.readOwnMessagesAloud) { onUpdate { copy(readOwnMessagesAloud = !readOwnMessagesAloud) } } }
    // Which buffers are read: the one on screen, the one you're in, or all.
    item(key = "speech_buffers") {
        Column(Modifier.fillMaxWidth()) {
            ChoicePicker(
                label = stringResource(R.string.setting_speech_buffers),
                choices = listOf(
                    fail.terrible.dev.heidrun.BufferSounds.ON_SCREEN to stringResource(R.string.buffer_sounds_on_screen),
                    fail.terrible.dev.heidrun.BufferSounds.CURRENT to stringResource(R.string.speech_buffers_current),
                    fail.terrible.dev.heidrun.BufferSounds.ALL to stringResource(R.string.speech_buffers_all),
                ),
                current = s.speechBuffers,
            ) { v -> onUpdate { copy(speechBuffers = v) } }
            Text(stringResource(R.string.setting_speech_buffers_desc), style = MaterialTheme.typography.bodySmall)
        }
    }
    item(key = "read_topic_join") {
        SettingToggle(stringResource(R.string.setting_read_topic_join), s.readTopicOnJoin, description = stringResource(R.string.setting_read_topic_join_desc)) {
            onUpdate { copy(readTopicOnJoin = !readTopicOnJoin) }
        }
    }
    item(key = "speech_busy") {
        Column(Modifier.fillMaxWidth()) {
            SettingToggle(stringResource(R.string.setting_busy_summary), s.speechBusySummary, description = stringResource(R.string.setting_busy_summary_desc)) {
                onUpdate { copy(speechBusySummary = !speechBusySummary) }
            }
        }
    }
}
// What is read, kind by kind, a page of its own; on one page, it follows Accessibility.
if (s.readMessagesAloud && !onePage) item(key = "speech_levels_open") {
    val all = SPEECH_LEVEL_GROUPS.flatMap { g -> g.second.map { it.level } }.toSet()
    CountsButton(
        stringResource(R.string.speech_levels_title),
        stringResource(R.string.speech_levels_on, all.count { it in s.speechLevels }, all.size),
        onOpenSpeechLevels,
        targetKey = SettingsCategory.SPEECH_LEVELS.openerKey,
        actions = listOf(
            stringResource(R.string.speech_levels_all_on) to { onUpdate { copy(speechLevels = speechLevels + all) } },
            stringResource(R.string.speech_levels_all_off) to { onUpdate { copy(speechLevels = speechLevels - all) } },
        ),
    )
}
// Not tied to reading aloud, so after what is.
item(key = "keep_screen_on") {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_keep_screen_on),
            choices = listOf(
                fail.terrible.dev.heidrun.KeepScreenOn.OFF to stringResource(R.string.keep_screen_off),
                fail.terrible.dev.heidrun.KeepScreenOn.WHILE_READING to stringResource(R.string.keep_screen_reading),
                fail.terrible.dev.heidrun.KeepScreenOn.WHILE_OPEN to stringResource(R.string.keep_screen_open),
            ),
            current = s.keepScreenOn,
        ) { v -> onUpdate { copy(keepScreenOn = v) } }
        Text(stringResource(R.string.setting_keep_screen_on_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "a11y_hdr_other") { SettingsSubheading(stringResource(R.string.a11y_group_other)) }
item(key = "announce_other") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_announce_other), s.announceOtherConversations, description = stringResource(R.string.setting_announce_other_desc)) {
            onUpdate { copy(announceOtherConversations = !announceOtherConversations) }
        }
    }
}
item(key = "read_other_private") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_read_other_private), s.readOtherPrivate, description = stringResource(R.string.setting_read_other_private_desc)) {
            onUpdate { copy(readOtherPrivate = !readOtherPrivate) }
        }
    }
}
item(key = "a11y_hdr_reading") { SettingsSubheading(stringResource(R.string.a11y_group_reading)) }
item(key = "set_71") {
    ChoicePicker(
        label = stringResource(R.string.setting_speech_order),
        choices = listOf(
            SpeechOrder.NICK_FIRST to stringResource(R.string.speech_order_nick_first),
            SpeechOrder.MESSAGE_FIRST to stringResource(R.string.speech_order_message_first),
        ),
        current = s.speechOrder,
        // A custom format places the nick itself.
        enabled = s.speechTemplate.isBlank(),
        disabledReason = stringResource(R.string.kit_not_used_while_filled, stringResource(R.string.setting_speech_template)),
    ) { v -> onUpdate { copy(speechOrder = v) } }
}
item(key = "nicklist_name_first") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_nicklist_name_first), s.nicklistNameFirst, description = stringResource(R.string.setting_nicklist_name_first_desc)) {
            onUpdate { copy(nicklistNameFirst = !nicklistNameFirst) }
        }
    }
}
// The time is read only while the chat shows it.
item(key = "speech_time") {
    val timeOff = if (s.showTimestamps) null
        else stringResource(R.string.kit_turn_on_first_in, stringResource(R.string.setting_show_timestamps), stringResource(R.string.settings_cat_chat))
    Column(Modifier.fillMaxWidth()) {
    ChoicePicker(
        label = stringResource(R.string.setting_speech_time),
        choices = listOf(
            SpeechTime.OFF to stringResource(R.string.speech_time_off),
            SpeechTime.BEFORE to stringResource(R.string.speech_time_before),
            SpeechTime.AFTER to stringResource(R.string.speech_time_after),
        ),
        current = s.speechTime,
        enabled = timeOff == null,
        disabledReason = timeOff,
    ) { v -> onUpdate { copy(speechTime = v) } }
    if (timeOff != null) GoToSettingButton(SettingTargets.showTimestamps, R.string.setting_show_timestamps)
    }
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
// What's said with a message besides its line, one switch each, then whether read-aloud says them too.
item(key = "speech_extras") {
    Heading(stringResource(R.string.setting_speech_extras), style = MaterialTheme.typography.titleSmall, fontWeight = null)
}
item(key = "speech_extras_desc") {
    Text(stringResource(R.string.setting_speech_extras_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
}
for ((extra, label, hint) in SPEECH_EXTRA_ROWS) item(key = "speech_extra_${extra.name}") {
    SettingToggle(stringResource(label), extra in s.speechExtras, description = stringResource(hint)) {
        onUpdate { copy(speechExtras = if (extra in speechExtras) speechExtras - extra else speechExtras + extra) }
    }
}
item(key = "read_aloud_extras") {
    SettingToggle(stringResource(R.string.setting_read_aloud_extras), s.readAloudExtras, description = stringResource(R.string.setting_read_aloud_extras_desc)) {
        onUpdate { copy(readAloudExtras = !readAloudExtras) }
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
                fail.terrible.dev.heidrun.SpeechSymbols.SCREEN_READER to stringResource(R.string.speech_symbols_screen_reader),
                fail.terrible.dev.heidrun.SpeechSymbols.COUNT to stringResource(R.string.speech_symbols_count),
                fail.terrible.dev.heidrun.SpeechSymbols.DROP to stringResource(R.string.speech_symbols_drop),
            ),
            current = s.speechSymbols,
        ) { v -> onUpdate { copy(speechSymbols = v) } }
        Text(stringResource(R.string.setting_speech_symbols_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "a11y_hdr_alerts") { SettingsSubheading(stringResource(R.string.a11y_group_alerts)) }
item(key = "typing_alert") {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_typing_alert),
            choices = listOf(
                fail.terrible.dev.heidrun.TypingAlert.OFF to stringResource(R.string.speech_off),
                fail.terrible.dev.heidrun.TypingAlert.SOUND to stringResource(R.string.typing_alert_sound),
                fail.terrible.dev.heidrun.TypingAlert.SPEAK to stringResource(R.string.typing_alert_speak),
                fail.terrible.dev.heidrun.TypingAlert.BOTH to stringResource(R.string.typing_alert_both),
            ),
            current = s.typingAlert,
        ) { v -> onUpdate { copy(typingAlert = v) } }
        Text(stringResource(R.string.setting_typing_alert_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "caps_lock_check") {
    SettingToggle(stringResource(R.string.setting_caps_lock_check), s.capsLockCheck, description = stringResource(R.string.setting_caps_lock_check_desc)) {
        onUpdate { copy(capsLockCheck = !capsLockCheck) }
    }
}
item(key = "read_suggestions") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_read_suggestions), s.readSuggestions, description = stringResource(R.string.setting_read_suggestions_desc)) {
            onUpdate { copy(readSuggestions = !readSuggestions) }
        }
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
            // Off puts back the theme it was turned on from, such as System default or Matrix.
            onUpdate {
                val before = appearance.themeBeforeHighContrast
                    ?.takeIf { it != ThemeMode.HIGH_CONTRAST_DARK && it != ThemeMode.HIGH_CONTRAST_LIGHT }
                copy(
                    themeMode = when {
                        on && before != null -> before
                        on && dark -> ThemeMode.DARK
                        on -> ThemeMode.LIGHT
                        dark -> ThemeMode.HIGH_CONTRAST_DARK
                        else -> ThemeMode.HIGH_CONTRAST_LIGHT
                    },
                    appearance = appearance.copy(themeBeforeHighContrast = if (on) null else themeMode),
                )
            }
        }
    }
}
item(key = "a11y_readable_font") {
    val on = s.fontChoice == FontChoice.ATKINSON_HYPERLEGIBLE && s.chatFontChoice == FontChoice.ATKINSON_HYPERLEGIBLE
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_a11y_readable_font), on, description = stringResource(R.string.setting_a11y_readable_font_desc)) {
            // Off puts back the fonts it was turned on from.
            onUpdate {
                if (on) copy(
                    fontChoice = appearance.fontBeforeReadable ?: FontChoice.OPEN_SANS,
                    chatFontChoice = appearance.chatFontBeforeReadable ?: FontChoice.MONOSPACE,
                    appearance = appearance.copy(fontBeforeReadable = null, chatFontBeforeReadable = null),
                )
                else copy(
                    fontChoice = FontChoice.ATKINSON_HYPERLEGIBLE,
                    chatFontChoice = FontChoice.ATKINSON_HYPERLEGIBLE,
                    appearance = appearance.copy(fontBeforeReadable = fontChoice, chatFontBeforeReadable = chatFontChoice),
                )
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
}

/** The keyboard category: shortcuts for going to buffers and reading messages, and each key's own. */
internal fun LazyListScope.keyboardSettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
) {
if (onePage) item(key = "hdr_KEYBOARD") { OnePageHeader(SettingsCategory.KEYBOARD) }
item(key = "send_on_enter") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_send_on_enter), s.sendOnEnter, description = stringResource(R.string.setting_send_on_enter_desc)) {
            onUpdate { copy(sendOnEnter = !sendOnEnter) }
        }
    }
}
item(key = "onscreen_enter_sends") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_onscreen_enter_sends), s.onScreenEnterSends, description = stringResource(R.string.setting_onscreen_enter_sends_desc)) {
            onUpdate { copy(onScreenEnterSends = !onScreenEnterSends) }
        }
    }
}
item(key = "keys_buffer_numbers") {
    ChoicePicker(
        label = stringResource(R.string.key_buffer_numbers),
        choices = fail.terrible.dev.heidrun.NumberModifier.entries.map { it to (it.label ?: stringResource(R.string.speech_off)) },
        current = s.bufferNumberModifier,
    ) { v -> onUpdate { copy(bufferNumberModifier = v) } }
}
item(key = "keys_review_numbers") {
    ChoicePicker(
        label = stringResource(R.string.key_review_numbers),
        choices = fail.terrible.dev.heidrun.NumberModifier.entries.map { it to (it.label ?: stringResource(R.string.speech_off)) },
        current = s.reviewNumberModifier,
    ) { v -> onUpdate { copy(reviewNumberModifier = v) } }
}
item(key = "keys_page_size") {
    ChoicePicker(
        label = stringResource(R.string.setting_page_size),
        choices = listOf(
            fail.terrible.dev.heidrun.PageSize.FULL to stringResource(R.string.page_size_full),
            fail.terrible.dev.heidrun.PageSize.KEEP_LINE to stringResource(R.string.page_size_keep_line),
            fail.terrible.dev.heidrun.PageSize.HALF to stringResource(R.string.page_size_half),
        ),
        current = s.pageSize,
    ) { v -> onUpdate { copy(pageSize = v) } }
}
for (action in fail.terrible.dev.heidrun.ChatAction.entries) {
    item(key = "key_" + action.id) {
        var capturing by remember { mutableStateOf(false) }
        val label = stringResource(action.labelRes)
        val current = s.keyFor(action)?.describe() ?: stringResource(R.string.speech_off)
        KitButton(label = stringResource(R.string.key_row, label, current), onClick = { capturing = true }, modifier = Modifier.fillMaxWidth())
        if (capturing) {
            val labels = fail.terrible.dev.heidrun.ChatAction.entries.associateWith { stringResource(it.labelRes) }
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
                onReset = { onUpdate { copy(keyBindings = resetKey(action)) }; capturing = false },
                onTurnOff = { onUpdate { copy(keyBindings = keyBindings + (action.id to "")) }; capturing = false },
                onDismiss = { capturing = false },
            )
        }
    }
}
item(key = "keys_reset_all") {
    KitButton(label = stringResource(R.string.key_reset_all), onClick = { onUpdate { copy(keyBindings = emptyMap(), bufferNumberModifier = fail.terrible.dev.heidrun.NumberModifier.CTRL, reviewNumberModifier = fail.terrible.dev.heidrun.NumberModifier.CTRL_SHIFT) } }, style = ButtonStyle.TEXT)
}
}

/** A reading level's switch: its name, and what it covers when the name alone doesn't say. */
internal data class SpeechLevelRow(val level: SpeechLevel, val label: Int, val desc: Int? = null)

/** The reading levels' switches by heading, as Settings shows them and search finds them. */
/** Also read with each message: each thing said with a message besides its line, in the order it's said. */
/** Each of Also read with each message: what it is, its label, and a hint at what's said and where. */
internal val SPEECH_EXTRA_ROWS: List<Triple<SpeechExtra, Int, Int>> = listOf(
    Triple(SpeechExtra.OPER, R.string.speech_extra_oper, R.string.speech_extra_oper_desc),
    Triple(SpeechExtra.BOT, R.string.speech_extra_bot, R.string.speech_extra_bot_desc),
    Triple(SpeechExtra.ENCRYPTION, R.string.speech_extra_encryption, R.string.speech_extra_encryption_desc),
    Triple(SpeechExtra.DISPLAY_NAME, R.string.speech_extra_display_name, R.string.speech_extra_display_name_desc),
    Triple(SpeechExtra.READ, R.string.speech_extra_read, R.string.speech_extra_read_desc),
    Triple(SpeechExtra.REACTIONS, R.string.speech_extra_reactions, R.string.speech_extra_reactions_desc),
    Triple(SpeechExtra.POSITION, R.string.speech_extra_position, R.string.speech_extra_position_desc),
)

internal val SPEECH_LEVEL_GROUPS: List<Pair<Int, List<SpeechLevelRow>>> = listOf(
    R.string.speech_levels_messages to listOf(
        SpeechLevelRow(SpeechLevel.PUBLIC, R.string.speech_level_public),
        SpeechLevelRow(SpeechLevel.MSGS, R.string.speech_level_msgs),
        SpeechLevelRow(SpeechLevel.ACTIONS, R.string.speech_level_actions, R.string.speech_level_actions_desc),
        SpeechLevelRow(SpeechLevel.PUBNOTICES, R.string.speech_level_pubnotices, R.string.speech_level_pubnotices_desc),
        SpeechLevelRow(SpeechLevel.NOTICES, R.string.setting_read_notices_aloud, R.string.setting_read_notices_aloud_desc),
        SpeechLevelRow(SpeechLevel.CTCPS, R.string.speech_level_ctcps, R.string.speech_level_ctcps_desc),
        SpeechLevelRow(SpeechLevel.DCC, R.string.speech_level_dcc),
    ),
    R.string.speech_levels_server to listOf(
        SpeechLevelRow(SpeechLevel.CRAP, R.string.speech_level_crap, R.string.speech_level_crap_desc),
        SpeechLevelRow(SpeechLevel.SNOTES, R.string.setting_read_server_notices_aloud, R.string.setting_read_server_notices_aloud_desc),
        SpeechLevelRow(SpeechLevel.WALLOPS, R.string.speech_level_wallops, R.string.speech_level_wallops_desc),
        SpeechLevelRow(SpeechLevel.INVITES, R.string.speech_level_invites),
    ),
    R.string.speech_levels_heidrun to listOf(
        SpeechLevelRow(SpeechLevel.CLIENTNOTICES, R.string.speech_level_clientnotices, R.string.speech_level_clientnotices_desc),
        SpeechLevelRow(SpeechLevel.CLIENTCRAP, R.string.speech_level_clientcrap, R.string.speech_level_clientcrap_desc),
    ),
    R.string.setting_speech_event_kinds to listOf(
        SpeechLevelRow(SpeechLevel.JOINS, R.string.event_joins),
        SpeechLevelRow(SpeechLevel.PARTS, R.string.event_parts),
        SpeechLevelRow(SpeechLevel.QUITS, R.string.event_quits),
        SpeechLevelRow(SpeechLevel.NICKS, R.string.event_nick_changes),
        SpeechLevelRow(SpeechLevel.TOPICS, R.string.event_topic_changes),
        SpeechLevelRow(SpeechLevel.KICKS, R.string.event_kicks),
        SpeechLevelRow(SpeechLevel.MODES, R.string.event_mode_changes),
    ),
)


/**
 * What's read aloud, kind by kind: the levels /set speech_levels takes, under plainer names, shown
 * while Read messages aloud is on. The note is about every group, so it comes before their headings
 * rather than under the first.
 */
internal fun LazyListScope.speechLevelSettings(
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
) {
    if (!s.readMessagesAloud) return
    if (onePage) item(key = "hdr_SPEECH_LEVELS") { OnePageHeader(SettingsCategory.SPEECH_LEVELS) }
    item(key = "speech_levels_desc") {
        Text(stringResource(R.string.speech_levels_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
    }
    for ((group, rows) in SPEECH_LEVEL_GROUPS) {
        item(key = "speech_levels_$group") {
            Heading(stringResource(group), style = MaterialTheme.typography.titleSmall, fontWeight = null)
        }
        for (r in rows) item(key = "speech_level_${r.level.name}") {
            SettingToggle(stringResource(r.label), r.level in s.speechLevels, description = r.desc?.let { stringResource(it) }) {
                onUpdate { copy(speechLevels = if (r.level in speechLevels) speechLevels - r.level else speechLevels + r.level) }
            }
        }
    }
}

/** Text-to-speech's rate and pitch, for Heidrun's own voice. */
@Composable
internal fun VoiceRateAndPitch(s: UiSettings, onUpdate: (UiSettings.() -> UiSettings) -> Unit) {
    val rateName = stringResource(R.string.setting_voice_rate)
    val pitchName = stringResource(R.string.setting_voice_pitch)
    Column(Modifier.fillMaxWidth()) {
        Text(rateName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.clearAndSetSemantics {})
        RemoteSafeSlider(s.speech.rate, { v -> onUpdate { copy(speech = speech.copy(rate = (v * 10).roundToInt() / 10f)) } }, 0.5f..3f, 0.1f, rateName, "${"%.1f".format(s.speech.rate)}")
        Text(pitchName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.clearAndSetSemantics {})
        RemoteSafeSlider(s.speech.pitch, { v -> onUpdate { copy(speech = speech.copy(pitch = (v * 10).roundToInt() / 10f)) } }, 0.5f..2f, 0.1f, pitchName, "${"%.1f".format(s.speech.pitch)}")
        Text(stringResource(R.string.setting_voice_rate_desc), style = MaterialTheme.typography.bodySmall)
    }
}
