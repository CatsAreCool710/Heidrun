/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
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

package fail.terrible.dev.heidrun.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SoundSet
import fail.terrible.dev.heidrun.SpeechEngine
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.showsTtsVoiceSettings
import fail.terrible.dev.heidrun.soundSet
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.Choice
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.RadioGroup
import fail.terrible.dev.heidrun.ui.kit.SwitchRow
import fail.terrible.dev.heidrun.withSoundSet
import fail.terrible.dev.heidrun.withVibration

/**
 * Setup step after Look and feel: which of Heidrun's own sounds play, as one of a few sets, with
 * or without vibration, what helps when they can't be heard, and speech. Also opened again from
 * Settings, In-app sounds.
 */
@Composable
fun SoundsAndSpeechScreen(
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onContinue: () -> Unit,
    onBack: (() -> Unit)? = null,
    /** Says a line in Heidrun's own voice, for Try voice; false when its engine can't start. */
    onTryVoice: () -> Boolean = { true },
) {
    val title = stringResource(R.string.firstrun_sound_title)
    // Opened by Choose again, Back goes back to Settings, keeping what's chosen.
    BackHandler(enabled = onBack != null) { onBack?.invoke() }
    val soundsPage = stringResource(SettingsCategory.SOUNDS.titleRes)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .semantics { paneTitle = title }
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(36.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { heading() }
            )
            Text(
                text = stringResource(R.string.firstrun_sound_intro, soundsPage, stringResource(SettingsCategory.ACCESSIBILITY.titleRes)),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            SettingsSubheading(stringResource(R.string.firstrun_group_sounds))
            Column {
                RadioGroup(
                    choices = listOf(
                        Choice<SoundSet?>(SoundSet.NONE, stringResource(R.string.sound_set_none), stringResource(R.string.sound_set_none_desc)),
                        Choice(SoundSet.ESSENTIALS, stringResource(R.string.sound_set_essentials), stringResource(R.string.sound_set_essentials_desc)),
                        Choice(SoundSet.CONVERSATIONS, stringResource(R.string.sound_set_conversations), stringResource(R.string.sound_set_conversations_desc)),
                        Choice(SoundSet.CHANNELS, stringResource(R.string.sound_set_channels), stringResource(R.string.sound_set_channels_desc)),
                        Choice(SoundSet.COMINGS_AND_GOINGS, stringResource(R.string.sound_set_comings), stringResource(R.string.sound_set_comings_desc)),
                        Choice(SoundSet.EVERY, stringResource(R.string.sound_set_every), stringResource(R.string.sound_set_every_desc)),
                    ),
                    selected = s.soundSet(),
                    onSelect = { set -> if (set != null) onUpdate { withSoundSet(set) } },
                )
                Text(stringResource(R.string.firstrun_sounds_note, soundsPage), style = MaterialTheme.typography.bodySmall)
            }
            // What goes with the sounds, once there are some, and vibration while it's on, so
            // it can be turned off with no sounds.
            if (s.appSoundsEnabled || s.appHapticsEnabled) {
                SettingToggle(stringResource(R.string.firstrun_vibrate), s.appHapticsEnabled, description = stringResource(R.string.firstrun_vibrate_desc)) {
                    onUpdate { withVibration(!appHapticsEnabled) }
                }
            }
            if (s.appSoundsEnabled) {
                BufferSoundsSetting(s, onUpdate)
                SettingToggle(stringResource(R.string.setting_sounds_hidden_events), s.soundsForHiddenEvents,
                    description = stringResource(R.string.setting_sounds_hidden_events_desc)) {
                    onUpdate { copy(soundsForHiddenEvents = !soundsForHiddenEvents) }
                }
                // As in In-app sounds: Android plays an app's sound in the background only from
                // a foreground service, which Keep the connection alive is.
                SwitchRow(
                    label = stringResource(R.string.setting_app_sounds_background),
                    checked = s.appSoundsInBackground,
                    onCheckedChange = { want -> onUpdate { copy(appSoundsInBackground = want) } },
                    description = stringResource(R.string.setting_app_sounds_background_desc),
                    enabled = s.keepAliveInBackground,
                    disabledReason = stringResource(R.string.kit_turn_on_first_in, stringResource(R.string.setting_keep_alive), stringResource(R.string.settings_cat_connection)),
                )
            }

            SettingsSubheading(stringResource(R.string.a11y_group_hearing))
            SettingToggle(stringResource(R.string.setting_sound_captions), s.soundCaptions, description = stringResource(R.string.setting_sound_captions_desc)) {
                onUpdate { copy(soundCaptions = !soundCaptions) }
            }
            SettingToggle(stringResource(R.string.setting_flash_mention), s.flashOnMention, description = stringResource(R.string.setting_flash_mention_desc)) {
                onUpdate { copy(flashOnMention = !flashOnMention) }
            }
            SettingToggle(stringResource(R.string.setting_camera_flash), s.cameraFlashOnMention, description = stringResource(R.string.setting_camera_flash_desc)) {
                onUpdate { copy(cameraFlashOnMention = !cameraFlashOnMention) }
            }

            SettingsSubheading(stringResource(R.string.firstrun_group_speech))
            SettingToggle(stringResource(R.string.setting_read_messages_aloud), s.readMessagesAloud) {
                onUpdate { copy(readMessagesAloud = !readMessagesAloud) }
            }
            Column {
                val reader = stringResource(R.string.speech_engine_screen_reader)
                val tts = stringResource(R.string.speech_engine_tts)
                ChoicePicker(
                    label = stringResource(R.string.setting_speech_engine),
                    choices = listOf(SpeechEngine.SCREEN_READER to reader, SpeechEngine.TEXT_TO_SPEECH to tts),
                    current = s.speechEngine,
                ) { v -> onUpdate { copy(speechEngine = v) } }
                Text(stringResource(R.string.firstrun_speech_engine_desc, reader, tts), style = MaterialTheme.typography.bodySmall)
            }
            if (showsTtsVoiceSettings(s)) {
                TtsEngineAndVoice(s, onUpdate)
                VoiceRateAndPitch(s, onUpdate)
                VoiceVolume(s, onUpdate)
                TryVoiceButton(onTryVoice)
            }
            Spacer(Modifier.height(12.dp))
        }

        // Outside the scroll, like the other setup steps', so it is always on screen.
        KitButton(
            label = stringResource(R.string.welcome_continue),
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            style = ButtonStyle.FILLED,
            large = true,
        )
    }
}
