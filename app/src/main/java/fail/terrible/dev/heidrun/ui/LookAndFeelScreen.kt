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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.PresenceChoice
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.data.ThemeMode
import fail.terrible.dev.heidrun.presence
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.Choice
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.RadioGroup
import fail.terrible.dev.heidrun.ui.theme.fontFamilyForChoice
import fail.terrible.dev.heidrun.withPresence

/**
 * Setup step after the welcome screen: the theme, fonts and how chat looks, each changed as it's
 * chosen, so the screen itself shows it. Also opened again from Settings, Appearance.
 */
@Composable
fun LookAndFeelScreen(s: UiSettings, onUpdate: (UiSettings.() -> UiSettings) -> Unit, onContinue: () -> Unit, onBack: (() -> Unit)? = null) {
    val title = stringResource(R.string.firstrun_look_title)
    // Opened by Choose again, Back goes back to Settings, keeping what's chosen.
    BackHandler(enabled = onBack != null) { onBack?.invoke() }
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
                text = stringResource(
                    R.string.firstrun_look_intro,
                    stringResource(SettingsCategory.APPEARANCE.titleRes),
                    stringResource(SettingsCategory.CHAT.titleRes),
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            SampleChat(s)

            SettingsSubheading(stringResource(R.string.theme_label))
            Column {
                ThemePicker(s.themeMode) { mode -> onUpdate { copy(themeMode = mode) } }
                Text(stringResource(R.string.firstrun_theme_desc, stringResource(R.string.theme_system_default)), style = MaterialTheme.typography.bodySmall)
            }
            // As in Appearance: these themes have colours of their own.
            if (s.themeMode != ThemeMode.MATRIX && s.themeMode != ThemeMode.TERMINAL &&
                s.themeMode != ThemeMode.HIGH_CONTRAST_DARK && s.themeMode != ThemeMode.HIGH_CONTRAST_LIGHT) {
                Column {
                    AccentColourSetting(s, onUpdate)
                    Text(stringResource(R.string.firstrun_accent_desc), style = MaterialTheme.typography.bodySmall)
                }
            }

            SettingsSubheading(stringResource(R.string.firstrun_group_text))
            FontPicker(
                fieldLabel = stringResource(R.string.setting_ui_font),
                current = s.fontChoice,
                onPick = { choice -> onUpdate { copy(fontChoice = choice) } },
                inOwnFont = true,
            )
            Column {
                FontPicker(
                    fieldLabel = stringResource(R.string.setting_chat_font),
                    current = s.chatFontChoice,
                    onPick = { choice -> onUpdate { copy(chatFontChoice = choice) } },
                    inOwnFont = true,
                )
                Text(stringResource(R.string.firstrun_atkinson_note), style = MaterialTheme.typography.bodySmall)
            }
            FontSizeSetting(s, onUpdate)
            SettingToggle(stringResource(R.string.setting_full_strength_text), s.fullStrengthText, description = stringResource(R.string.setting_full_strength_text_desc)) {
                onUpdate { copy(fullStrengthText = !fullStrengthText) }
            }
            SettingToggle(stringResource(R.string.setting_larger_targets), s.largerTargets, description = stringResource(R.string.setting_larger_targets_desc)) {
                onUpdate { copy(largerTargets = !largerTargets) }
            }

            SettingsSubheading(stringResource(R.string.firstrun_group_chat))
            SettingToggle(stringResource(R.string.setting_show_timestamps), s.showTimestamps) {
                onUpdate { copy(showTimestamps = !showTimestamps) }
            }
            SettingToggle(stringResource(R.string.setting_colorise_nicks), s.colorizeNicks, description = stringResource(R.string.firstrun_colorise_desc)) {
                onUpdate { copy(colorizeNicks = !colorizeNicks) }
            }
            SettingToggle(stringResource(R.string.setting_compact_mode), s.compactMode, description = stringResource(R.string.setting_compact_mode_desc)) {
                onUpdate { copy(compactMode = !compactMode) }
            }
            Column {
                Text(stringResource(R.string.firstrun_presence), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.firstrun_presence_desc), style = MaterialTheme.typography.bodySmall)
                RadioGroup(
                    choices = listOf(
                        Choice<PresenceChoice?>(PresenceChoice.EACH, stringResource(R.string.firstrun_presence_each)),
                        Choice(PresenceChoice.GROUP, stringResource(R.string.firstrun_presence_group), stringResource(R.string.setting_group_presence_desc)),
                        Choice(PresenceChoice.RECENT, stringResource(R.string.firstrun_presence_recent), stringResource(R.string.setting_smart_filter_desc)),
                        Choice(PresenceChoice.HIDE, stringResource(R.string.firstrun_presence_hide), stringResource(R.string.firstrun_presence_hide_desc)),
                    ),
                    selected = s.presence(),
                    onSelect = { p -> if (p != null) onUpdate { withPresence(p) } },
                )
                Text(
                    stringResource(R.string.firstrun_presence_sound_note, stringResource(R.string.setting_sounds_hidden_events), stringResource(SettingsCategory.SOUNDS.titleRes)),
                    style = MaterialTheme.typography.bodySmall,
                )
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

/** A join, a message and an action, drawn as chosen: font, timestamps, nick colours and dimming. */
@Composable
private fun SampleChat(s: UiSettings) {
    val bg = MaterialTheme.colorScheme.surfaceVariant
    val font = fontFamilyForChoice(s.chatFontChoice, s.customChatFontPath)
    val faint = if (s.fullStrengthText) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val time = if (s.showTimestamps) "${s.timestampStyle.open}12:34${s.timestampStyle.close} " else ""
    val minContrast = textContrast()
    fun nickColour(nick: String) = if (s.colorizeNicks) NickColors.colorForNick(nick, bg.luminance(), minContrast) else Color.Unspecified
    val join = stringResource(R.string.vm_ev_has_joined_nohost, "dave", "#heidrun")
    val message = stringResource(R.string.setting_chat_format_sample)
    val action = stringResource(R.string.firstrun_sample_action)
    Surface(color = bg, shape = RoundedCornerShape(6.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            // Hidden joins aren't in the sample either.
            if (!s.hideJoins) Text(
                buildAnnotatedString { withStyle(SpanStyle(color = faint)) { append(time); append(join) } },
                fontFamily = font, style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = faint)) { append(time) }
                    append(s.nickStyle.open)
                    withStyle(SpanStyle(color = nickColour("alice"))) { append("alice") }
                    append(s.nickStyle.close)
                    append(" ")
                    append(message)
                },
                fontFamily = font, style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = faint)) { append(time) }
                    append("* ")
                    withStyle(SpanStyle(color = nickColour("bob"))) { append("bob") }
                    append(" ")
                    append(action)
                },
                fontFamily = font, style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
