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
item(key = "set_2") {
    LanguagePicker(
        currentCode = s.appLanguage,
        onPick = { code ->
            onUpdate { copy(appLanguage = code) }
            com.boxlabs.hexdroid.ui.applyLocale(ctx, code)
        }
    )
}

item(key = "set_3") {
    ThemePicker(s.themeMode) { mode -> onUpdate { copy(themeMode = mode) } }
}

if (s.themeMode != ThemeMode.MATRIX && s.themeMode != ThemeMode.TERMINAL &&
    s.themeMode != ThemeMode.HIGH_CONTRAST_DARK && s.themeMode != ThemeMode.HIGH_CONTRAST_LIGHT) {
    item(key = "set_4") {
        var showCustom by remember { mutableStateOf(false) }
        if (showCustom) {
            NickColourPickerDialog(
                initial = s.themeColorCustomInt?.let { Color(it) } ?: Color(0xFF2563EB.toInt()),
                title = stringResource(R.string.setting_theme_colour),
                onDismiss = { showCustom = false },
                onConfirm = { picked ->
                    onUpdate { copy(themeColor = ThemeColor.CUSTOM, themeColorCustomInt = picked.toArgb()) }
                    showCustom = false
                },
            )
        }
        ThemeColorPicker(
            current = s.themeColor,
            customInt = s.themeColorCustomInt,
            onPick = { c -> onUpdate { copy(themeColor = c) } },
            onCustom = { showCustom = true },
        )
    }
}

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

item(key = "set_8") {
    SettingToggle(stringResource(R.string.setting_compact_mode), s.compactMode) { onUpdate { copy(compactMode = !compactMode) } }
}

item(key = "set_9") {
    Column {
        SettingToggle(stringResource(R.string.setting_network_tabs), s.networkTabs) {
            onUpdate { copy(networkTabs = !networkTabs) }
        }
        Text(
            stringResource(R.string.setting_network_tabs_desc),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
        )
        SettingToggle(stringResource(R.string.setting_network_tabs_bottom), s.networkTabsAtBottom) {
            onUpdate { copy(networkTabsAtBottom = !networkTabsAtBottom) }
        }
        Text(
            stringResource(R.string.setting_network_tabs_bottom_desc),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
        )
    }
}

item(key = "set_10") {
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
            OutlinedButton(
                onClick = { if (currentIdx > 0) onUpdate { copy(fontScale = fontSteps[currentIdx - 1]) } },
                enabled = currentIdx > 0,
                modifier = Modifier.widthIn(min = 40.dp).focusHighlight(RoundedCornerShape(50))
            ) { SymbolIcon("−", stringResource(R.string.setting_size_smaller)) }
            Text(
                "${(s.fontScale * 100).toInt()}%",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
            OutlinedButton(
                onClick = { if (currentIdx < fontSteps.lastIndex) onUpdate { copy(fontScale = fontSteps[currentIdx + 1]) } },
                enabled = currentIdx < fontSteps.lastIndex,
                modifier = Modifier.widthIn(min = 40.dp).focusHighlight(RoundedCornerShape(50))
            ) { SymbolIcon("+", stringResource(R.string.setting_size_larger)) }
        }
        // Not on TV. A Slider consumes D-pad left and right to change its value
        // and centre does nothing, so focus lands on it and cannot be moved off
        // again. The minus and plus buttons above cover the same ground with the
        // remote, so the slider is simply not offered there.
        if (!isTvDevice()) {
            val sliderName = stringResource(R.string.setting_font_size_label)
            val sliderValue = "${(s.fontScale * 100).toInt()}%"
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
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(
                onClick = { onUpdate { copy(fontScale = 1.0f) } },
                enabled = s.fontScale != 1.0f, modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
            ) {
                Text(stringResource(R.string.settings_reset_100), style = MaterialTheme.typography.labelSmall)
            }
            Text("150%", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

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
            OutlinedButton(
                onClick = { onUpdate { copy(nicklistFontOffset = nicklistFontOffset - 1) } },
                enabled = s.nicklistFontOffset > -3,
                modifier = Modifier.widthIn(min = 40.dp).focusHighlight(RoundedCornerShape(50))
            ) { SymbolIcon("\u2212", stringResource(R.string.setting_size_smaller)) }
            Text(
                if (s.nicklistFontOffset > 0) "+${s.nicklistFontOffset}" else "${s.nicklistFontOffset}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
            OutlinedButton(
                onClick = { onUpdate { copy(nicklistFontOffset = nicklistFontOffset + 1) } },
                enabled = s.nicklistFontOffset < 4,
                modifier = Modifier.widthIn(min = 40.dp).focusHighlight(RoundedCornerShape(50))
            ) { SymbolIcon("+", stringResource(R.string.setting_size_larger)) }
        }
        Text(
            stringResource(R.string.setting_nicklist_font_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp)
        )
    }
}

}
