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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import fail.terrible.dev.heidrun.ThemeColor
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.data.ThemeMode
import androidx.compose.foundation.layout.width
import fail.terrible.dev.heidrun.ui.kit.ActionRow
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.StepButton
import fail.terrible.dev.heidrun.ui.kit.isTvDevice

/** The appearance category of the settings screen. */
internal fun LazyListScope.appearanceSettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    uiFontPicker: androidx.activity.result.ActivityResultLauncher<Array<String>>,
    chatFontPicker: androidx.activity.result.ActivityResultLauncher<Array<String>>,
) {
if (onePage) item(key = "hdr_APPEARANCE") { OnePageHeader(SettingsCategory.APPEARANCE) }
// The setup step's choices again, all on one screen.
item(key = "look_again") {
    ActionRow(label = stringResource(R.string.firstrun_choose_again), description = stringResource(R.string.firstrun_look_title), onClick = { onUpdate { copy(setupStepsDone = setupStepsDone - fail.terrible.dev.heidrun.SetupStep.LOOK) } })
}
item(key = "app_hdr_theme") { SettingsSubheading(stringResource(R.string.appearance_group_theme)) }
item(key = "set_2") {
    LanguagePicker(
        currentCode = s.appLanguage,
        onPick = { code ->
            onUpdate { copy(appLanguage = code) }
            fail.terrible.dev.heidrun.ui.applyLocale(ctx, code.orEmpty())
        }
    )
}
item(key = "set_3") {
    ThemePicker(s.themeMode) { mode -> onUpdate { copy(themeMode = mode) } }
}
if (s.themeMode != ThemeMode.MATRIX && s.themeMode != ThemeMode.TERMINAL &&
    s.themeMode != ThemeMode.HIGH_CONTRAST_DARK && s.themeMode != ThemeMode.HIGH_CONTRAST_LIGHT) {
    item(key = "set_4") { AccentColourSetting(s, onUpdate) }
}
item(key = "app_hdr_text") { SettingsSubheading(stringResource(R.string.appearance_group_text)) }
item(key = "set_5") {
    FontPicker(
        fieldLabel = stringResource(R.string.setting_ui_font),
        current = s.fontChoice,
        customFontName = getCustomFontName(s.customFontPath),
        onPick = { choice ->
            onUpdate { copy(fontChoice = choice) }
        },
        onPickCustom = {
            uiFontPicker.launchPicker(ctx, arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf"))
        }
    )
}
item(key = "set_6") {
    FontPicker(
        fieldLabel = stringResource(R.string.setting_chat_font),
        current = s.chatFontChoice,
        customFontName = getCustomFontName(s.customChatFontPath),
        onPick = { choice ->
            onUpdate { copy(chatFontChoice = choice) }
        },
        onPickCustom = {
            chatFontPicker.launchPicker(ctx, arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf"))
        }
    )
}
item(key = "set_7") {
    ChatFontStylePicker(current = s.chatFontStyle) { style ->
        onUpdate { copy(chatFontStyle = style) }
    }
}
item(key = "set_10") { FontSizeSetting(s, onUpdate) }
item(key = "set_11") {
    // Gap between messages. Glyph size is the font-size slider above and the
    // leading within a message is the control below, so all three are
    // independent of each other.
    val spacingSteps = listOf(
        0.0f to R.string.setting_line_spacing_tight,
        0.15f to R.string.setting_line_spacing_normal,
        0.45f to R.string.setting_line_spacing_relaxed,
    )
    SpacingStepRow(
        label = stringResource(R.string.setting_line_spacing_label),
        desc = stringResource(R.string.setting_line_spacing_desc),
        steps = spacingSteps,
        current = s.chatLineSpacing,
        onSelect = { value -> onUpdate { copy(chatLineSpacing = value) } },
    )
}
item(key = "set_12") {
    // Leading within one message. Applied with Trim.None in ChatScreen so the
    // row pitch is identical across JetBrains Mono, Inter, Open Sans and any
    // custom font, instead of following each font's own vertical metrics.
    val lineHeightSteps = listOf(
        1.0f to R.string.setting_line_spacing_tight,
        1.15f to R.string.setting_line_spacing_normal,
        1.35f to R.string.setting_line_spacing_relaxed,
    )
    SpacingStepRow(
        label = stringResource(R.string.setting_font_line_height_label),
        desc = stringResource(R.string.setting_font_line_height_desc),
        steps = lineHeightSteps,
        current = s.chatFontLineHeight,
        onSelect = { value -> onUpdate { copy(chatFontLineHeight = value) } },
    )
}
item(key = "set_13") {
    // Offset, not an absolute size: the nicklist font is derived from the
    // pane width so dragging it wider still enlarges the text. This shifts
    // that whole ramp up or down.
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.setting_nicklist_font_label),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            // As the font size buttons: enabled at the ends, so focus stays, and each says the size.
            val offsetNow = if (s.nicklistFontOffset > 0) "+${s.nicklistFontOffset}" else "${s.nicklistFontOffset}"
            StepButton(symbol = "\u2212", description = stringResource(R.string.setting_size_smaller), state = offsetNow, onClick = { if (s.nicklistFontOffset > -3) onUpdate { copy(nicklistFontOffset = nicklistFontOffset - 1) } })
            Text(
                offsetNow,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 10.dp).clearAndSetSemantics {}
            )
            StepButton(symbol = "+", description = stringResource(R.string.setting_size_larger), state = offsetNow, onClick = { if (s.nicklistFontOffset < 4) onUpdate { copy(nicklistFontOffset = nicklistFontOffset + 1) } })
        }
        Text(
            stringResource(R.string.setting_nicklist_font_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp)
        )
    }
}
item(key = "app_hdr_layout") { SettingsSubheading(stringResource(R.string.appearance_group_layout)) }
item(key = "set_8") {
    SettingToggle(stringResource(R.string.setting_compact_mode), s.compactMode, description = stringResource(R.string.setting_compact_mode_desc)) { onUpdate { copy(compactMode = !compactMode) } }
}
item(key = "set_9") {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingToggle(stringResource(R.string.setting_network_tabs), s.networkTabs, description = stringResource(R.string.setting_network_tabs_desc)) {
            onUpdate { copy(networkTabs = !networkTabs) }
        }
        SettingToggle(stringResource(R.string.setting_network_tabs_bottom), s.networkTabsAtBottom, description = stringResource(R.string.setting_network_tabs_bottom_desc)) {
            onUpdate { copy(networkTabsAtBottom = !networkTabsAtBottom) }
        }
    }
}

}

/** The accent colour's choices, with a dialog for picking a colour of your own. */
@Composable
internal fun AccentColourSetting(s: UiSettings, onUpdate: (UiSettings.() -> UiSettings) -> Unit) {
    var showCustom by remember { mutableStateOf(false) }
    if (showCustom) {
        NickColourPickerDialog(
            initial = s.appearance.themeColorCustomInt?.let { Color(it) } ?: Color(0xFF2563EB.toInt()),
            title = stringResource(R.string.setting_theme_colour),
            onDismiss = { showCustom = false },
            onConfirm = { picked ->
                onUpdate { copy(themeColor = ThemeColor.CUSTOM, appearance = appearance.copy(themeColorCustomInt = picked.toArgb())) }
                showCustom = false
            },
        )
    }
    ThemeColorPicker(
        current = s.themeColor,
        customInt = s.appearance.themeColorCustomInt,
        onPick = { c -> onUpdate { copy(themeColor = c) } },
        onCustom = { showCustom = true },
    )
}

/** The size of text: steps down and up, a slider but on TV, and a reset to 100%. */
@Composable
internal fun FontSizeSetting(s: UiSettings, onUpdate: (UiSettings.() -> UiSettings) -> Unit) {
    val fontSteps = listOf(0.60f, 0.70f, 0.75f, 0.80f, 0.85f, 0.90f, 0.95f, 1.00f,
                           1.05f, 1.10f, 1.15f, 1.20f, 1.30f, 1.40f, 1.50f, 1.75f, 2.00f)
    val currentIdx = fontSteps.indexOfMinBy { kotlin.math.abs(it - s.fontScale) }
        .coerceIn(0, fontSteps.lastIndex)
    Column {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.setting_font_size_label),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            // Both stay enabled, doing nothing at the end, so focus isn't dropped there (as in
            // RemoteSafeSlider), and each says the size, which is read out as it changes.
            val sizeNow = "${Math.round(s.fontScale * 100)}%"
            StepButton(symbol = "−", description = stringResource(R.string.setting_size_smaller), state = sizeNow, onClick = { if (currentIdx > 0) onUpdate { copy(fontScale = fontSteps[currentIdx - 1]) } })
            // For the eye: the buttons on either side say it.
            Text(
                "${Math.round(s.fontScale * 100)}%",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 10.dp).clearAndSetSemantics {}
            )
            StepButton(symbol = "+", description = stringResource(R.string.setting_size_larger), state = sizeNow, onClick = { if (currentIdx < fontSteps.lastIndex) onUpdate { copy(fontScale = fontSteps[currentIdx + 1]) } })
        }
        // Not on TV. A Slider consumes D-pad left and right to change its value
        // and centre does nothing, so focus lands on it and cannot be moved off
        // again. The minus and plus buttons above cover the same ground with the
        // remote, so the slider is simply not offered there.
        if (!isTvDevice()) {
            val sliderName = stringResource(R.string.setting_font_size_label)
            val sliderValue = "${Math.round(s.fontScale * 100)}%"
            Slider(
                value = currentIdx.toFloat(),
                onValueChange = { v ->
                    val idx = v.toInt().coerceIn(0, fontSteps.lastIndex)
                    onUpdate { copy(fontScale = fontSteps[idx]) }
                },
                valueRange = 0f..(fontSteps.lastIndex.toFloat()),
                steps = fontSteps.lastIndex - 1,
                // The slider moves over step numbers; say the size they stand for.
                modifier = Modifier.semantics {
                    contentDescription = sliderName
                    stateDescription = sliderValue
                },
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text("60%", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics {})
            KitButton(
                label = stringResource(R.string.settings_reset_100),
                onClick = { onUpdate { copy(fontScale = 1.0f) } },
                enabled = s.fontScale != 1.0f,
                textStyle = MaterialTheme.typography.labelSmall,
            )
            Text("200%", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics {})
        }
    }
}
