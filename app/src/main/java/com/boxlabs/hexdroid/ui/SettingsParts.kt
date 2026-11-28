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

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.boxlabs.hexdroid.AppSound
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.boxlabs.hexdroid.data.eventPrefs
import com.boxlabs.hexdroid.data.withEventPrefs
import com.boxlabs.hexdroid.TimestampStyle
import com.boxlabs.hexdroid.UiSettings
import com.boxlabs.hexdroid.VibrateIntensity
import com.boxlabs.hexdroid.data.ThemeMode
import com.boxlabs.hexdroid.ui.tour.TourTarget
import com.boxlabs.hexdroid.ui.tour.tourTarget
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
import androidx.compose.ui.graphics.vector.ImageVector
import java.io.File

// Pieces of the settings screen: rows, pickers and dialogs it is built from.

// Find index of element minimising the selector
internal fun <T> List<T>.indexOfMinBy(selector: (T) -> Float): Int {
    if (isEmpty()) return -1
    var minIdx = 0
    var minVal = selector(this[0])
    for (i in 1..lastIndex) {
        val v = selector(this[i])
        if (v < minVal) { minVal = v; minIdx = i }
    }
    return minIdx
}

// Copy a font file from a content URI to internal storage
internal fun copyFontToInternal(ctx: android.content.Context, uri: Uri, prefix: String): String? {
    return try {
        val fontsDir = File(ctx.filesDir, "fonts").apply { mkdirs() }

        // Get original filename or use a default
        val cursor = ctx.contentResolver.query(uri, null, null, null, null)
        val fileName = cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) it.getString(idx) else null
            } else null
        } ?: "custom_font.ttf"
        // The display name comes from another app: keep only a plain file name.
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifBlank { "custom_font.ttf" }

        val destFile = File(fontsDir, "${prefix}_$safeName")
        val inputStream = ctx.contentResolver.openInputStream(uri) ?: return null
        inputStream.use { input -> destFile.outputStream().use { out -> input.copyTo(out) } }
        destFile.absolutePath
    } catch (e: Exception) {
        null
    }
}

// Get just the filename from a path
internal fun getCustomFontName(path: String?): String? {
    if (path.isNullOrBlank()) return null
    return File(path).name.removePrefix("ui_").removePrefix("chat_")
}

/**
 * A full-colour HSV wheel + value (lightness) slider for picking a custom nick colour.
 * Shows a preview swatch next to the current colour. Confirm saves, dismiss cancels.
 */
@Composable
internal fun NickColourPickerDialog(
    initial: Color,
    onDismiss: () -> Unit,
    onConfirm: (Color) -> Unit,
    title: String? = null,
) {
    // Decompose to HSV
    val initHsv = FloatArray(3)
    android.graphics.Color.colorToHSV(initial.toArgb(), initHsv)

    var hue   by remember { mutableFloatStateOf(initHsv[0]) }
    var sat   by remember { mutableFloatStateOf(initHsv[1]) }
    var value by remember { mutableFloatStateOf(initHsv[2]) }

    val picked = Color.hsv(hue, sat, value)

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = { onConfirm(picked) }, modifier = Modifier.tvInitialFocus().focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(android.R.string.cancel)) }
        },
        title = { Text(title ?: stringResource(R.string.setting_own_nick_colour_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Colour preview swatch, which says the colour as a hex code.
                val pickedHex = colourHex(picked)
                val previewLabel = stringResource(R.string.colour_preview, pickedHex)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(picked)
                        .semantics { contentDescription = previewLabel }
                )

                // Typing a hex code sets the colour without the wheel.
                var hexText by remember { mutableStateOf(pickedHex) }
                LaunchedEffect(pickedHex) { if (parseHexColour(hexText) != picked) hexText = pickedHex }
                // Only a complete code can be wrong; part-typed is fine.
                val hexBad = hexText.removePrefix("#").length >= 6 && parseHexColour(hexText) == null
                val hexBadText = stringResource(R.string.colour_hex_invalid)
                OutlinedTextField(
                    value = hexText,
                    onValueChange = { t ->
                        hexText = t.take(7)
                        parseHexColour(hexText)?.let { c ->
                            val hsv = FloatArray(3)
                            android.graphics.Color.colorToHSV(c.toArgb(), hsv)
                            hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                        }
                    },
                    label = { Text(stringResource(R.string.colour_hex)) },
                    singleLine = true,
                    // Only a complete code can be wrong; part-typed is fine.
                    isError = hexBad,
                    supportingText = if (hexBad) {
                        { Text(hexBadText, modifier = Modifier.announcedError(hexBadText)) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                )

                // Hue wheel. For touch and D-pad; the sliders below do the same by name.
                val wheelLabel = stringResource(R.string.colour_wheel)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(CircleShape)
                        .semantics { contentDescription = wheelLabel; stateDescription = pickedHex }
                        // D-pad path (Android TV / hardware keyboards): select engages
                        // adjust mode, then left/right = hue, up/down = saturation.
                        // Touch drag below is unaffected.
                        .dpadColourWheel(
                            onHue = { d -> hue = (hue + d + 360f) % 360f },
                            onSat = { d -> sat = (sat + d).coerceIn(0f, 1f) },
                        )
                        .pointerInput(Unit) {
                            val piF = Math.PI.toFloat()
                            detectDragGestures(
                                onDragStart = { offset: androidx.compose.ui.geometry.Offset ->
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val dx = offset.x - cx
                                    val dy = offset.y - cy
                                    val r  = size.width.coerceAtMost(size.height) / 2f
                                    val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                                    if (dist <= r) {
                                        hue = ((kotlin.math.atan2(dy, dx) * 180f / piF + 360f) % 360f)
                                        sat = (dist / r).coerceIn(0f, 1f)
                                    }
                                },
                                onDrag = { change: PointerInputChange, _: androidx.compose.ui.geometry.Offset ->
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val dx = change.position.x - cx
                                    val dy = change.position.y - cy
                                    val r  = size.width.coerceAtMost(size.height) / 2f
                                    val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                                    hue = ((kotlin.math.atan2(dy, dx) * 180f / piF + 360f) % 360f)
                                    sat = (dist / r).coerceIn(0f, 1f)
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val r  = size.width.coerceAtMost(size.height) / 2f
                        // Draw hue wheel: sweep + radial gradients stacked
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color.Red, Color.Yellow, Color.Green,
                                    Color.Cyan, Color.Blue, Color.Magenta, Color.Red
                                ),
                                center = Offset(cx, cy),
                            ),
                            radius = r,
                        )
                        // White radial fade (centre = white)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White, Color.Transparent),
                                center = Offset(cx, cy),
                                radius = r,
                            ),
                            radius = r,
                        )
                        // Selection indicator
                        val piF2 = Math.PI.toFloat()
                        val angle = hue * piF2 / 180f
                        val iX = cx + sat * r * kotlin.math.cos(angle.toDouble()).toFloat()
                        val iY = cy + sat * r * kotlin.math.sin(angle.toDouble()).toFloat()
                        drawCircle(Color.White, radius = 10f, center = Offset(iX, iY))
                        drawCircle(Color.Black, radius = 10f, center = Offset(iX, iY), style = Stroke(2f))
                    }
                }

                // Hue, saturation and brightness by name, each saying its value.
                val hueLabel = stringResource(R.string.colour_hue)
                val satLabel = stringResource(R.string.colour_saturation)
                val brightLabel = stringResource(R.string.colour_brightness)
                ColourSlider(hueLabel, hue, 0f..359f, "${hue.toInt()}°") { hue = it }
                ColourSlider(satLabel, sat, 0f..1f, "${(sat * 100).toInt()}%") { sat = it }
                ColourSlider(brightLabel, value, 0f..1f, "${(value * 100).toInt()}%") { value = it }
            }
        }
    )
}

/**
 * One of the app's sounds: its switch, Play to hear it, and Change to pick an Android sound or
 * an audio file instead, or go back to Heydrun's.
 */
@Composable
internal fun SoundRow(
    snd: AppSound,
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onPreview: (AppSound) -> Unit,
    onPreviewVibration: (AppSound) -> Unit,
) {
    val ctx = LocalContext.current
    val label = stringResource(snd.labelRes)
    val chosen = s.appSoundCustom[snd.toggle]
    fun setChosen(uri: String?) = onUpdate {
        copy(appSoundCustom = if (uri == null) appSoundCustom - snd.toggle else appSoundCustom + (snd.toggle to uri))
    }
    val androidPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val uri = r.data?.let { androidx.core.content.IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
        if (r.resultCode == android.app.Activity.RESULT_OK && uri != null) setChosen(uri.toString())
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            // Kept, so the sound still plays after a restart.
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            setChosen(uri.toString())
        }
    }
    var menu by remember { mutableStateOf(false) }
    val playLabel = stringResource(R.string.sound_play_cd, label)
    val changeLabel = stringResource(R.string.sound_change_cd, label)
    val previewVibrationLabel = stringResource(R.string.haptic_feel_cd, label)
    Column(Modifier.fillMaxWidth()) {
        // The sound and the vibration each have a switch, so an event can vibrate without a sound.
        if (s.appSoundsEnabled) {
            SettingToggle(label, snd.toggle !in s.appSoundsOff) {
                onUpdate { copy(appSoundsOff = if (snd.toggle in appSoundsOff) appSoundsOff - snd.toggle else appSoundsOff + snd.toggle) }
            }
        }
        if (s.appHapticsEnabled) {
            SettingToggle(stringResource(R.string.haptic_for, label), snd.toggle !in s.appHapticsOff) {
                onUpdate { copy(appHapticsOff = if (snd.toggle in appHapticsOff) appHapticsOff - snd.toggle else appHapticsOff + snd.toggle) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (s.appHapticsEnabled) {
                OutlinedButton(
                    onClick = { onPreviewVibration(snd) },
                    modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = previewVibrationLabel },
                ) { Text(stringResource(R.string.haptic_feel)) }
            }
            if (s.appSoundsEnabled) {
            OutlinedButton(
                onClick = { onPreview(snd) },
                modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = playLabel },
            ) { Text(stringResource(R.string.sound_play)) }
            Box {
                OutlinedButton(
                    onClick = { menu = true },
                    modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = changeLabel },
                ) { Text(stringResource(R.string.sound_change)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.sound_android)) }, onClick = {
                        menu = false
                        androidPicker.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, label)
                            chosen?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it)) }
                        })
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.sound_file)) }, onClick = {
                        menu = false
                        filePicker.launch(arrayOf("audio/*"))
                    })
                    if (chosen != null) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.sound_reset)) }, onClick = {
                            menu = false
                            setChosen(null)
                        })
                    }
                }
            }
            }
            if (chosen != null && s.appSoundsEnabled) {
                Text(stringResource(R.string.sound_custom), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** A colour as #RRGGBB, which is how the picker and its swatches say it. */
internal fun colourHex(c: Color): String = "#%06X".format(c.toArgb() and 0xFFFFFF)

/** #RRGGBB or RRGGBB to a colour, or null. */
internal fun parseHexColour(t: String): Color? {
    val h = t.trim().removePrefix("#")
    if (h.length != 6) return null
    return h.toIntOrNull(16)?.let { Color(0xFF000000.toInt() or it) }
}

/**
 * A slider named [name] whose value is read as [spoken]. On TV it's minus and plus buttons that move
 * by [step] instead: a Slider takes D-pad left and right for its value, so remote focus can't leave
 * it (as with the font size, above).
 */
@Composable
internal fun RemoteSafeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    name: String,
    spoken: String,
    steps: Int = 0,
) {
    if (!isTvDevice()) {
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = name; stateDescription = spoken },
        )
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Both stay enabled, doing nothing at the end of the range: a disabled button can't keep
        // focus, so the remote would lose its place. Each says the value, which the screen
        // reader reads out as it changes on the button in focus.
        OutlinedButton(
            onClick = { onValueChange((value - step).coerceIn(range.start, range.endInclusive)) },
            modifier = Modifier.widthIn(min = 40.dp).focusHighlight(RoundedCornerShape(50))
                .semantics { stateDescription = spoken },
        ) { SymbolIcon("−", stringResource(R.string.a11y_decrease, name)) }
        Text(spoken, modifier = Modifier.weight(1f).clearAndSetSemantics {}, textAlign = TextAlign.Center)
        OutlinedButton(
            onClick = { onValueChange((value + step).coerceIn(range.start, range.endInclusive)) },
            modifier = Modifier.widthIn(min = 40.dp).focusHighlight(RoundedCornerShape(50))
                .semantics { stateDescription = spoken },
        ) { SymbolIcon("+", stringResource(R.string.a11y_increase, name)) }
    }
}

/** A labelled slider for the colour picker, whose value is read as [spoken]. */
@Composable
internal fun ColourSlider(label: String, v: Float, range: ClosedFloatingPointRange<Float>, spoken: String, onChange: (Float) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {})
        RemoteSafeSlider(v, onChange, range, (range.endInclusive - range.start) / 20f, label, spoken)
    }
}

/**
 * One page of the settings screen. Order here is the order shown in the rail and hub.
 */
enum class SettingsCategory(
    val titleRes: Int,
    val summaryRes: Int,
    val icon: ImageVector,
) {
    APPEARANCE(R.string.section_appearance, R.string.settings_cat_appearance_desc, Icons.Filled.Palette),
    CHAT(R.string.settings_cat_chat, R.string.settings_cat_chat_desc, Icons.AutoMirrored.Filled.Chat),
    MEDIA(R.string.section_media_previews, R.string.settings_cat_media_desc, Icons.Filled.Image),
    ALIASES(R.string.settings_custom_aliases, R.string.settings_cat_aliases_desc, Icons.Filled.Terminal),
    HIGHLIGHTS(R.string.section_highlights, R.string.settings_cat_highlights_desc, Icons.Filled.AlternateEmail),
    IRC(R.string.section_irc, R.string.settings_cat_irc_desc, Icons.Filled.Dns),
    NOTIFICATIONS(R.string.section_notifications, R.string.settings_cat_notifications_desc, Icons.Filled.Notifications),
    ACCESSIBILITY(R.string.section_accessibility, R.string.settings_cat_accessibility_desc, Icons.Filled.Accessibility),
    LOGGING(R.string.section_logging, R.string.settings_cat_logging_desc, Icons.AutoMirrored.Filled.Article),
    PRIVACY(R.string.section_privacy, R.string.settings_cat_privacy_desc, Icons.Filled.Lock),
    HISTORY(R.string.section_ircv3_history, R.string.settings_cat_history_desc, Icons.Filled.History),
    TRANSFERS(R.string.section_file_transfers, R.string.settings_cat_transfers_desc, Icons.Filled.SwapVert),
    BACKUP(R.string.section_backup_restore, R.string.settings_cat_backup_desc, Icons.Filled.Backup),
}

/**
 * Category list for the settings screen. Shown as a rail beside the content pane on
 * TV and tablets, and as the top level page on phones.
 */
@Composable
internal fun SettingsNavPanel(
    current: SettingsCategory?,
    rail: Boolean,
    onSelect: (SettingsCategory) -> Unit,
    onRunTour: () -> Unit,
    modifier: Modifier = Modifier,
    returnTo: SettingsCategory? = null,
) {
    SectionRail(
        entries = SettingsCategory.values().toList(),
        selected = current,
        returnTo = returnTo,
        label = { stringResource(it.titleRes) },
        summary = if (rail) null else ({ stringResource(it.summaryRes) }),
        icon = { it.icon },
        entryModifier = {
            if (it == SettingsCategory.APPEARANCE) {
                Modifier.tourTarget(TourTarget.SETTINGS_APPEARANCE_SECTION)
            } else {
                Modifier
            }
        },
        onSelect = onSelect,
        modifier = modifier,
        header = { IntroTourCard(onRunTour) },
    )
}

/** The intro tour card, at the top of the category list or of the one page. */
@Composable
internal fun IntroTourCard(onRunTour: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.setting_intro_tour), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.setting_intro_tour_desc),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            OutlinedButton(
                onClick = onRunTour,
                modifier = Modifier
                    .tourTarget(TourTarget.SETTINGS_RUN_TOUR)
                    .focusHighlight(RoundedCornerShape(50))
            ) { Text(stringResource(R.string.intro_tour_start)) }
        }
    }
}

/** A heading within a settings section, so heading navigation can move between groups. */
@Composable
internal fun SettingsSubheading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp).semantics { heading() },
    )
}

@Composable
internal fun OnePageHeader(category: SettingsCategory) {
    // After a jump here, the screen reader moves to this heading, not the menu it came from.
    val jumped = LocalJumpedCategory.current == category
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(category.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(
            stringResource(category.titleRes),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics {
                heading()
                if (jumped) focused = true
            },
        )
    }
}

/** The one-page category just jumped to, whose heading takes the screen reader's focus. */
internal val LocalJumpedCategory = androidx.compose.runtime.compositionLocalOf<SettingsCategory?> { null }

/** A menu of every category, for moving around the one-page layout. */
@Composable
internal fun OnePageJumpMenu(onJump: (SettingsCategory) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
        ) { Text(stringResource(R.string.settings_go_to_section)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (c in SettingsCategory.entries) {
                DropdownMenuItem(
                    text = { Text(stringResource(c.titleRes)) },
                    onClick = { open = false; onJump(c) },
                )
            }
        }
    }
}

/**
 * Top bar button switching between the categorised layout and one continuous page.
 * Shared with the network editor.
 */
@Composable
internal fun OnePageToggle(onePage: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle, modifier = Modifier.focusHighlight()) {
        Icon(
            if (onePage) Icons.Filled.GridView else Icons.Filled.ViewAgenda,
            contentDescription = stringResource(
                if (onePage) R.string.settings_view_categories else R.string.settings_view_one_page
            ),
        )
    }
}

/**
 * A text field's supporting line with a character count at its end, as Material's counter, so
 * the limit is stated before it's reached. The count is read as "37 of 200 characters".
 */
@Composable
internal fun SupportingTextWithCount(help: String?, count: Int, max: Int) {
    val spoken = stringResource(R.string.char_count, count, max)
    Row(Modifier.fillMaxWidth()) {
        Text(help.orEmpty(), modifier = Modifier.weight(1f))
        Text(
            "$count/$max",
            modifier = Modifier
                .padding(start = 8.dp)
                .semantics { contentDescription = spoken },
        )
    }
}

@Composable
internal fun SectionTitle(t: String, modifier: Modifier = Modifier) {
    Text(t, style = MaterialTheme.typography.titleMedium, modifier = modifier.semantics { heading() })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LanguagePicker(currentCode: String?, onPick: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val languages = com.boxlabs.hexdroid.ui.SUPPORTED_LANGUAGES
    val systemLabel = stringResource(R.string.setting_lang_system)
    val currentLabel = languages.firstOrNull { it.code == currentCode }?.nativeName ?: systemLabel
    val currentSpoken = languages.firstOrNull { it.code == currentCode }?.spokenName
        ?: androidx.compose.ui.text.AnnotatedString(systemLabel)

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        Box(Modifier.dropdownSemantics(stringResource(R.string.welcome_language_label), currentSpoken, expanded) { expanded = !expanded }) {
            OutlinedTextField(
                value = currentLabel,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.welcome_language_label)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusHighlight(RoundedCornerShape(4.dp))
                    // D-pad path: the anchor opens its menu from a tap detector, so a
                    // remote or keyboard select needs to toggle the menu explicitly.
                    .dpadActivate { expanded = !expanded }
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
            )
        }
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (lang in languages) {
                ChoiceMenuItem(
                    text = { Text(lang.spokenName) },
                    selected = lang.code == currentCode,
                    onClick = { onPick(lang.code); expanded = false }
                )
            }
        }
    }
}

/**
 * Numeric setting field. Typing stays local; the value is clamped to [range] and saved
 * when the field loses focus, the user presses Done, or the field leaves the screen.
 */
@Composable
internal fun NumberSettingField(
    value: Int,
    range: IntRange,
    onCommit: (Int) -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    supportingText: (@Composable () -> Unit)? = null,
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val currentValue by rememberUpdatedState(value)
    val currentOnCommit by rememberUpdatedState(onCommit)

    fun commit() {
        val n = text.toIntOrNull()?.coerceIn(range) ?: currentValue
        text = n.toString()
        if (n != currentValue) currentOnCommit(n)
    }

    DisposableEffect(Unit) {
        onDispose { if (focused) commit() }
    }

    OutlinedTextField(
        value = text,
        onValueChange = { v -> text = v.filter { it.isDigit() }.take(range.last.toString().length) },
        enabled = enabled,
        label = label,
        supportingText = supportingText,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = modifier.onFocusChanged { f ->
            if (focused && !f.isFocused) commit()
            focused = f.isFocused
        },
    )
}

@Composable
internal fun SettingToggle(
    label: String,
    checked: Boolean,
    description: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    // The whole row is the switch, with its description under the label as in Android's own
    // settings, so screen readers read the label, description and state as one item and a tap
    // anywhere on the row toggles it.
    Row(
        modifier
            .fillMaxWidth()
            .focusHighlight(RoundedCornerShape(16.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = { onClick() }),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (description == null) {
            Text(label, modifier = Modifier.weight(1f))
        } else {
            Column(Modifier.weight(1f)) {
                Text(label)
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(checked = checked, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
    }
}

/**
 * Which channel events appear in chat, the smart filter and its window, and the other event-line
 * options underneath.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChannelEventsCard(s: UiSettings, showWindow: Boolean, onUpdate: (UiSettings.() -> UiSettings) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChannelEventChips(
                prefs = s.eventPrefs(),
                onChange = { transform -> onUpdate { withEventPrefs(transform(eventPrefs())) } },
            )
            if (showWindow) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.setting_smart_filter_window),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (minutes in SmartFilter.WINDOW_CHOICES) {
                        FilterChip(
                            selected = s.smartFilterMinutes == minutes,
                            onClick = { onUpdate { copy(smartFilterMinutes = minutes) } },
                            label = { Text(stringResource(R.string.setting_smart_filter_minutes, minutes)) },
                            modifier = Modifier.focusHighlight(RoundedCornerShape(8.dp)),
                        )
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            SettingToggle(stringResource(R.string.setting_hide_hostnames), s.hideHostnames) { onUpdate { copy(hideHostnames = !hideHostnames) } }
            SettingToggle(stringResource(R.string.setting_hide_topic_on_entry), s.hideTopicOnEntry) { onUpdate { copy(hideTopicOnEntry = !hideTopicOnEntry) } }
            SettingToggle(stringResource(R.string.setting_hide_away_notify), s.hideAwayNotify) { onUpdate { copy(hideAwayNotify = !hideAwayNotify) } }
        }
    }
}

/** The label of a theme colour choice. */
@Composable
internal fun themeColorLabel(c: ThemeColor): String = stringResource(
    when (c) {
        ThemeColor.DEFAULT -> R.string.theme_colour_default
        ThemeColor.DYNAMIC -> R.string.theme_colour_dynamic
        ThemeColor.TEAL -> R.string.theme_colour_teal
        ThemeColor.GREEN -> R.string.theme_colour_green
        ThemeColor.PURPLE -> R.string.theme_colour_purple
        ThemeColor.PINK -> R.string.theme_colour_pink
        ThemeColor.ORANGE -> R.string.theme_colour_orange
        ThemeColor.RED -> R.string.theme_colour_red
        ThemeColor.CUSTOM -> R.string.theme_colour_custom
    }
)

/**
 * Accent colour swatches: the HexDroid blue, the wallpaper's colours on Android 12 and later,
 * the presets, and a custom colour from the colour wheel.
 */
@Composable
internal fun ThemeColorPicker(
    current: ThemeColor,
    customInt: Int?,
    onPick: (ThemeColor) -> Unit,
    onCustom: () -> Unit,
) {
    // Below Android 12 wallpaper colours fall back to the default palette.
    val shown = if (current == ThemeColor.DYNAMIC && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) ThemeColor.DEFAULT else current
    val rainbow = Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red))
    val wallpaper = Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.setting_theme_colour), style = MaterialTheme.typography.titleSmall)
        // One set of choices, read as radio buttons in a group, as Compose's radio groups are.
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (c in ThemeColor.values()) {
                if (c == ThemeColor.DYNAMIC && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) continue
                val label = themeColorLabel(c)
                val selected = shown == c
                val fill: Modifier = when (c) {
                    ThemeColor.DEFAULT -> Modifier.background(Color(0xFF2563EB))
                    ThemeColor.DYNAMIC -> Modifier.background(wallpaper)
                    ThemeColor.CUSTOM -> customInt?.let { Modifier.background(Color(it)) } ?: Modifier.background(rainbow)
                    else -> Modifier.background(Color(c.seed ?: 0xFF2563EB))
                }
                Box(
                    Modifier
                        .size(40.dp)
                        .focusHighlight(CircleShape)
                        .clip(CircleShape)
                        .then(fill)
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                        )
                        .selectable(selected = selected, role = Role.RadioButton) {
                            if (c == ThemeColor.CUSTOM) onCustom() else onPick(c)
                        }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier
                                .size(20.dp)
                                .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                                .padding(2.dp),
                        )
                    }
                }
            }
        }
        Text(
            themeColorLabel(shown),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThemePicker(current: ThemeMode, onPick: (ThemeMode) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val label = when (current) {
        ThemeMode.DARK -> stringResource(R.string.theme_dark)
        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
        ThemeMode.MATRIX -> stringResource(R.string.theme_matrix)
        ThemeMode.TERMINAL -> stringResource(R.string.theme_terminal)
        ThemeMode.HIGH_CONTRAST_DARK -> stringResource(R.string.theme_high_contrast_dark)
        ThemeMode.HIGH_CONTRAST_LIGHT -> stringResource(R.string.theme_high_contrast_light)
        ThemeMode.SYSTEM -> stringResource(R.string.theme_system_default)
    }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        Box(Modifier.dropdownSemantics(stringResource(R.string.theme_label), label, expanded) { expanded = !expanded }) {
            OutlinedTextField(
                value = label,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.theme_label)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusHighlight(RoundedCornerShape(4.dp))
                    // D-pad path: the anchor opens its menu from a tap detector, so a
                    // remote or keyboard select needs to toggle the menu explicitly.
                    .dpadActivate { expanded = !expanded }
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
            )
        }
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ChoiceMenuItem(text = { Text(stringResource(R.string.theme_dark)) }, selected = current == ThemeMode.DARK, onClick = { onPick(ThemeMode.DARK); expanded = false })
            ChoiceMenuItem(text = { Text(stringResource(R.string.theme_light)) }, selected = current == ThemeMode.LIGHT, onClick = { onPick(ThemeMode.LIGHT); expanded = false })
            ChoiceMenuItem(text = { Text(stringResource(R.string.settings_matrix_theme)) }, selected = current == ThemeMode.MATRIX, onClick = { onPick(ThemeMode.MATRIX); expanded = false })
            ChoiceMenuItem(text = { Text(stringResource(R.string.theme_terminal)) }, selected = current == ThemeMode.TERMINAL, onClick = { onPick(ThemeMode.TERMINAL); expanded = false })
            ChoiceMenuItem(text = { Text(stringResource(R.string.theme_high_contrast_dark)) }, selected = current == ThemeMode.HIGH_CONTRAST_DARK, onClick = { onPick(ThemeMode.HIGH_CONTRAST_DARK); expanded = false })
            ChoiceMenuItem(text = { Text(stringResource(R.string.theme_high_contrast_light)) }, selected = current == ThemeMode.HIGH_CONTRAST_LIGHT, onClick = { onPick(ThemeMode.HIGH_CONTRAST_LIGHT); expanded = false })
            ChoiceMenuItem(text = { Text(stringResource(R.string.settings_system_default)) }, selected = current == ThemeMode.SYSTEM, onClick = { onPick(ThemeMode.SYSTEM); expanded = false })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FontPicker(
    fieldLabel: String,
    current: FontChoice,
    customFontName: String? = null,
    onPick: (FontChoice) -> Unit,
    onPickCustom: (() -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }
    val currentLabel = when (current) {
        FontChoice.OPEN_SANS -> "Open Sans"
        FontChoice.INTER -> "Inter"
        FontChoice.MONOSPACE -> stringResource(R.string.font_monospace)
        FontChoice.ATKINSON_HYPERLEGIBLE -> stringResource(R.string.font_atkinson)
        FontChoice.CUSTOM -> customFontName ?: stringResource(R.string.theme_colour_custom)
    }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        Box(Modifier.dropdownSemantics(fieldLabel, currentLabel, expanded) { expanded = !expanded }) {
            OutlinedTextField(
                value = currentLabel,
                onValueChange = {},
                readOnly = true,
                label = { Text(fieldLabel) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusHighlight(RoundedCornerShape(4.dp))
                    // D-pad path: the anchor opens its menu from a tap detector, so a
                    // remote or keyboard select needs to toggle the menu explicitly.
                    .dpadActivate { expanded = !expanded }
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
            )
        }
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            // Open Sans is the default UI font.
            ChoiceMenuItem(text = { Text(stringResource(R.string.font_open_sans)) }, selected = current == FontChoice.OPEN_SANS, onClick = { onPick(FontChoice.OPEN_SANS); expanded = false })
            ChoiceMenuItem(text = { Text(stringResource(R.string.font_inter)) }, selected = current == FontChoice.INTER, onClick = { onPick(FontChoice.INTER); expanded = false })
            ChoiceMenuItem(text = { Text(stringResource(R.string.font_monospace)) }, selected = current == FontChoice.MONOSPACE, onClick = { onPick(FontChoice.MONOSPACE); expanded = false })
            ChoiceMenuItem(text = { Text(stringResource(R.string.font_atkinson)) }, selected = current == FontChoice.ATKINSON_HYPERLEGIBLE, onClick = { onPick(FontChoice.ATKINSON_HYPERLEGIBLE); expanded = false })
            if (onPickCustom != null) {
                ChoiceMenuItem(
                    text = { Text(stringResource(R.string.settings_custom_font)) },
                    selected = current == FontChoice.CUSTOM,
                    onClick = {
                        expanded = false
                        onPickCustom()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatFontStylePicker(current: ChatFontStyle, onPick: (ChatFontStyle) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val currentLabel = when (current) {
        ChatFontStyle.REGULAR -> stringResource(R.string.style_regular)
        ChatFontStyle.BOLD -> stringResource(R.string.style_bold)
        ChatFontStyle.ITALIC -> stringResource(R.string.style_italic)
        ChatFontStyle.BOLD_ITALIC -> stringResource(R.string.style_bold_italic)
    }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        Box(Modifier.dropdownSemantics(stringResource(R.string.chat_font_style), currentLabel, expanded) { expanded = !expanded }) {
            OutlinedTextField(
                value = currentLabel,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.chat_font_style)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusHighlight(RoundedCornerShape(4.dp))
                    // D-pad path: the anchor opens its menu from a tap detector, so a
                    // remote or keyboard select needs to toggle the menu explicitly.
                    .dpadActivate { expanded = !expanded }
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
            )
        }
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ChoiceMenuItem(text = { Text(stringResource(R.string.style_regular)) }, selected = current == ChatFontStyle.REGULAR, onClick = { onPick(ChatFontStyle.REGULAR); expanded = false })
            ChoiceMenuItem(text = { Text(stringResource(R.string.style_bold)) }, selected = current == ChatFontStyle.BOLD, onClick = { onPick(ChatFontStyle.BOLD); expanded = false })
            ChoiceMenuItem(text = { Text(stringResource(R.string.style_italic)) }, selected = current == ChatFontStyle.ITALIC, onClick = { onPick(ChatFontStyle.ITALIC); expanded = false })
            ChoiceMenuItem(text = { Text(stringResource(R.string.style_bold_italic)) }, selected = current == ChatFontStyle.BOLD_ITALIC, onClick = { onPick(ChatFontStyle.BOLD_ITALIC); expanded = false })
        }
    }
}

/** Sample of how a chat line will look with the chosen brackets and colour. */
@Composable
internal fun ChatFormatPreview(
    timestampStyle: TimestampStyle,
    timestampColor: Color?,
    nickStyle: NickStyle,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            buildAnnotatedString {
                val ts = "${timestampStyle.open}12:34:56${timestampStyle.close} "
                if (timestampColor != null) {
                    withStyle(SpanStyle(color = timestampColor)) { append(ts) }
                } else {
                    append(ts)
                }
                append("${nickStyle.open}nick${nickStyle.close} ")
                append(stringResource(R.string.setting_chat_format_sample))
            },
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimestampStylePicker(current: TimestampStyle, onPick: (TimestampStyle) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    // Show the brackets themselves rather than naming them, since the name of a
    // bracket is less recognisable than the bracket.
    fun label(style: TimestampStyle): String =
        if (style == TimestampStyle.NONE) "12:34:56" else "${style.open}12:34:56${style.close}"

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        Box(Modifier.dropdownSemantics(stringResource(R.string.setting_timestamp_style), label(current), expanded) { expanded = !expanded }) {
            OutlinedTextField(
                value = label(current),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.setting_timestamp_style)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusHighlight(RoundedCornerShape(4.dp))
                    .dpadActivate { expanded = !expanded }
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
            )
        }
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            TimestampStyle.values().forEach { style ->
                ChoiceMenuItem(
                    text = { Text(label(style)) },
                    selected = current == style,
                    onClick = { onPick(style); expanded = false },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NickStylePicker(current: NickStyle, onPick: (NickStyle) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    fun label(style: NickStyle): String = "${style.open}nick${style.close}"

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        Box(Modifier.dropdownSemantics(stringResource(R.string.setting_nick_style), label(current), expanded) { expanded = !expanded }) {
            OutlinedTextField(
                value = label(current),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.setting_nick_style)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusHighlight(RoundedCornerShape(4.dp))
                    .dpadActivate { expanded = !expanded }
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
            )
        }
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            NickStyle.values().forEach { style ->
                ChoiceMenuItem(
                    text = { Text(label(style)) },
                    selected = current == style,
                    onClick = { onPick(style); expanded = false },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VibrateIntensityPicker(current: VibrateIntensity, onPick: (VibrateIntensity) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val label = when (current) {
        VibrateIntensity.LOW -> stringResource(R.string.vibration_low)
        VibrateIntensity.MEDIUM -> stringResource(R.string.vibration_medium)
        VibrateIntensity.HIGH -> stringResource(R.string.vibration_high)
    }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        Box(Modifier.dropdownSemantics(stringResource(R.string.vibration_intensity), label, expanded) { expanded = !expanded }) {
            OutlinedTextField(
                value = label,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.vibration_intensity)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusHighlight(RoundedCornerShape(4.dp))
                    // D-pad path: the anchor opens its menu from a tap detector, so a
                    // remote or keyboard select needs to toggle the menu explicitly.
                    .dpadActivate { expanded = !expanded }
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
            )
        }
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ChoiceMenuItem(text = { Text(stringResource(R.string.vibration_low)) }, selected = current == VibrateIntensity.LOW, onClick = { onPick(VibrateIntensity.LOW); expanded = false })
            ChoiceMenuItem(text = { Text(stringResource(R.string.vibration_medium)) }, selected = current == VibrateIntensity.MEDIUM, onClick = { onPick(VibrateIntensity.MEDIUM); expanded = false })
            ChoiceMenuItem(text = { Text(stringResource(R.string.vibration_high)) }, selected = current == VibrateIntensity.HIGH, onClick = { onPick(VibrateIntensity.HIGH); expanded = false })
        }
    }
}

/** Dropdown of [choices], each value paired with its label; the field shows [current]'s label. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> ChoicePicker(label: String, choices: List<Pair<T, String>>, current: T, onPick: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }

    val currentText = choices.firstOrNull { it.first == current }?.second.orEmpty()
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        Box(Modifier.dropdownSemantics(label, currentText, expanded) { expanded = !expanded }) {
            OutlinedTextField(
                value = currentText,
                onValueChange = {},
                readOnly = true,
                label = { Text(label) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusHighlight(RoundedCornerShape(4.dp))
                    // D-pad path, as in VibrateIntensityPicker.
                    .dpadActivate { expanded = !expanded }
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
            )
        }
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for ((value, text) in choices) {
                ChoiceMenuItem(text = { Text(text) }, selected = current == value, onClick = { onPick(value); expanded = false })
            }
        }
    }
}

/**
 * Three-way Tight / Normal / Relaxed selector, shared by the chat line spacing and font
 * line height settings. [steps] pairs each stored value with its label resource, and
 * [current] is matched against those values with a tolerance so a float round-trip
 * through JSON still highlights the right button.
 */
@Composable
internal fun SpacingStepRow(
    label: String,
    desc: String,
    steps: List<Pair<Float, Int>>,
    current: Float,
    onSelect: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Text(
            desc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        // One choice of three, so each says whether it's the one chosen, not just its look.
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            steps.forEach { (value, labelRes) ->
                val selected = kotlin.math.abs(current - value) < 0.02f
                val choice = Modifier.weight(1f).focusHighlight(RoundedCornerShape(50))
                    .semantics { this.selected = selected; role = Role.RadioButton }
                if (selected) {
                    Button(
                        onClick = { onSelect(value) },
                        modifier = choice
                    ) { Text(stringResource(labelRes), style = MaterialTheme.typography.labelLarge) }
                } else {
                    OutlinedButton(
                        onClick = { onSelect(value) },
                        modifier = choice
                    ) { Text(stringResource(labelRes), style = MaterialTheme.typography.labelLarge) }
                }
            }
        }
    }
}

/** Give up the folder grant for [old] unless [stillUsed] (the other folder setting) is the same tree. */
internal fun releaseFolderGrant(ctx: android.content.Context, old: String?, stillUsed: String?) {
    if (old.isNullOrBlank() || old == stillUsed) return
    runCatching {
        ctx.contentResolver.releasePersistableUriPermission(
            Uri.parse(old),
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
    }
}
