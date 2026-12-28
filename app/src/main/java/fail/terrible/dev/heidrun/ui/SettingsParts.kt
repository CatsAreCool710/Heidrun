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

import fail.terrible.dev.heidrun.ui.theme.fontFamilyForChoice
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Keyboard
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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import fail.terrible.dev.heidrun.AppSound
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
import fail.terrible.dev.heidrun.ChatFontStyle
import fail.terrible.dev.heidrun.FontChoice
import fail.terrible.dev.heidrun.NickStyle
import fail.terrible.dev.heidrun.R
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import fail.terrible.dev.heidrun.SmartFilter
import fail.terrible.dev.heidrun.ThemeColor
import fail.terrible.dev.heidrun.data.eventPrefs
import fail.terrible.dev.heidrun.data.withEventPrefs
import fail.terrible.dev.heidrun.TimestampStyle
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.VibrateIntensity
import fail.terrible.dev.heidrun.data.ThemeMode
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Info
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
import fail.terrible.dev.heidrun.ui.kit.AnnotatedChoicePicker
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitChip
import fail.terrible.dev.heidrun.ui.kit.KitDialog
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.MenuButton
import fail.terrible.dev.heidrun.ui.kit.StepButton
import fail.terrible.dev.heidrun.ui.kit.SwitchRow
import fail.terrible.dev.heidrun.ui.kit.dpadColourWheel
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.isTvDevice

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
 * A button that puts a page's choices back as Heidrun starts with them: [label] on the button and
 * the question's title, [ask] says what goes back and what stays, Reset does [onReset], and
 * [done] says it's done, as nothing focused changes.
 */
@Composable
internal fun BackToUsualButton(label: String, ask: String, done: String, onReset: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    val feedback = fail.terrible.dev.heidrun.ui.kit.LocalFeedback.current
    KitButton(label = label, onClick = { asking = true })
    if (asking) {
        fail.terrible.dev.heidrun.ui.kit.ConfirmDialog(
            title = label,
            body = ask,
            confirmLabel = stringResource(R.string.reset),
            onConfirm = { asking = false; onReset(); feedback(done) },
            onDismiss = { asking = false },
        )
    }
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

    // The wheel is dragged, so the dialog doesn't scroll and take the drag from it.
    KitDialog(
        title = title ?: stringResource(R.string.setting_own_nick_colour_title),
        onDismiss = onDismiss,
        scroll = false,
        confirm = DialogAction(stringResource(R.string.ok)) { onConfirm(picked) },
    ) {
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
            KitField(
                value = hexText,
                onValueChange = { t ->
                    hexText = t.take(7)
                    parseHexColour(hexText)?.let { c ->
                        val hsv = FloatArray(3)
                        android.graphics.Color.colorToHSV(c.toArgb(), hsv)
                        hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                    }
                },
                label = stringResource(R.string.colour_hex),
                kind = FieldKind.IDENTIFIER,
                error = if (hexBad) hexBadText else null,
                announceError = true,
                imeAction = ImeAction.Done,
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
            ColourSlider(satLabel, sat, 0f..1f, "${Math.round(sat * 100)}%") { sat = it }
            ColourSlider(brightLabel, value, 0f..1f, "${Math.round(value * 100)}%") { value = it }
        }
    }
}

/**
 * What an event's Preview plays, its sound and its vibration: what a real one would with the
 * switches as they are; with neither, both, so it can be tried before it's turned on.
 *
 * A mention, a highlight word and a private message sound as alerts (playAlertSound): with In-app
 * sounds off they still play their sound, and with In-app vibration off they vibrate as Vibrate
 * on highlight says.
 */
internal fun previewPlays(s: UiSettings, snd: AppSound): Pair<Boolean, Boolean> {
    val alert = snd == AppSound.MENTION || snd == AppSound.HIGHLIGHT_WORD || snd == AppSound.PRIVATE
    val soundOn = if (s.appSoundsEnabled) snd.toggle !in s.appSoundsOff else alert
    val vibrationOn = if (s.appHapticsEnabled) snd.toggle !in s.appHapticsOff else alert && s.vibrateOnHighlight
    return if (!soundOn && !vibrationOn) s.appSoundsEnabled to s.appHapticsEnabled else soundOn to vibrationOn
}

/**
 * One of the app's sounds: its switches, Preview to hear and feel it, and Change to pick an Android
 * sound or an audio file instead, or go back to Heidrun's.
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
    val previewLabel = stringResource(R.string.sound_preview_cd, label)
    val changeLabel = stringResource(R.string.sound_change_cd, label)
    fun preview() {
        val (sound, vibration) = previewPlays(s, snd)
        if (sound) onPreview(snd)
        if (vibration) onPreviewVibration(snd)
    }
    fun pickAndroidSound() = androidPicker.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, label)
        chosen?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it)) }
    })
    // The buttons below as actions on its switches too, so a screen reader needn't move to them.
    val previewAction = stringResource(R.string.sound_preview)
    val androidAction = stringResource(R.string.sound_action_android)
    val fileAction = stringResource(R.string.sound_action_file)
    val resetAction = stringResource(R.string.sound_action_reset)
    val actions = Modifier.semantics {
        customActions = listOfNotNull(
            CustomAccessibilityAction(previewAction) { preview(); true },
            if (s.appSoundsEnabled) CustomAccessibilityAction(androidAction) { pickAndroidSound(); true } else null,
            if (s.appSoundsEnabled) CustomAccessibilityAction(fileAction) { filePicker.launch(arrayOf("audio/*")); true } else null,
            if (s.appSoundsEnabled && chosen != null) CustomAccessibilityAction(resetAction) { setChosen(null); true } else null,
        )
    }
    Column(Modifier.fillMaxWidth()) {
        // The sound and the vibration each have a switch, so an event can vibrate without a sound.
        if (s.appSoundsEnabled) {
            SettingToggle(label, snd.toggle !in s.appSoundsOff, modifier = actions) {
                onUpdate { copy(appSoundsOff = if (snd.toggle in appSoundsOff) appSoundsOff - snd.toggle else appSoundsOff + snd.toggle) }
            }
        }
        if (s.appHapticsEnabled) {
            SettingToggle(stringResource(R.string.haptic_for, label), snd.toggle !in s.appHapticsOff, modifier = actions) {
                onUpdate { copy(appHapticsOff = if (snd.toggle in appHapticsOff) appHapticsOff - snd.toggle else appHapticsOff + snd.toggle) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            KitButton(label = stringResource(R.string.sound_preview), onClick = { preview() }, description = previewLabel)
            if (s.appSoundsEnabled) {
            MenuButton(label = stringResource(R.string.sound_change), description = changeLabel) { close ->
                    DropdownMenuItem(text = { Text(stringResource(R.string.sound_android)) }, onClick = {
                        close()
                        pickAndroidSound()
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.sound_file)) }, onClick = {
                        close()
                        filePicker.launch(arrayOf("audio/*"))
                    })
                    if (chosen != null) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.sound_reset)) }, onClick = {
                            close()
                            setChosen(null)
                        })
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
    disabledReason: String? = null,
) {
    // Greyed out while [disabledReason] is given, which is read with its value and shown under it.
    val enabled = disabledReason == null
    val state = if (enabled) spoken else "$spoken, $disabledReason"
    if (!isTvDevice()) {
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = name; stateDescription = state },
        )
        if (!enabled) Text(disabledReason!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {})
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Both stay enabled, doing nothing at the end of the range: a disabled button can't keep
        // focus, so the remote would lose its place. Each says the value, which the screen
        // reader reads out as it changes on the button in focus.
        StepButton(symbol = "−", description = stringResource(R.string.a11y_decrease, name), state = state, onClick = { if (enabled) onValueChange((value - step).coerceIn(range.start, range.endInclusive)) })
        Text(if (enabled) spoken else state, modifier = Modifier.weight(1f).clearAndSetSemantics {}, textAlign = TextAlign.Center)
        StepButton(symbol = "+", description = stringResource(R.string.a11y_increase, name), state = state, onClick = { if (enabled) onValueChange((value + step).coerceIn(range.start, range.endInclusive)) })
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
    /** The page this one opens from, and Back returns to; null for one in the main list. */
    val parent: SettingsCategory? = null,
) {
    ACCESSIBILITY(R.string.section_accessibility, R.string.settings_cat_accessibility_desc, Icons.Filled.Accessibility),
    KEYBOARD(R.string.settings_cat_keyboard, R.string.settings_cat_keyboard_desc, Icons.Filled.Keyboard),
    // Highlights and Server notices with it, as they're about what alerts you.
    NOTIFICATIONS(R.string.section_notifications, R.string.settings_cat_notifications_desc, Icons.Filled.Notifications),
    SOUNDS(R.string.setting_app_sounds, R.string.settings_cat_sounds_desc, Icons.AutoMirrored.Filled.VolumeUp),
    CHAT(R.string.settings_cat_chat, R.string.settings_cat_chat_desc, Icons.AutoMirrored.Filled.Chat),
    APPEARANCE(R.string.section_appearance, R.string.settings_cat_appearance_desc, Icons.Filled.Palette),
    IRC(R.string.settings_cat_connection, R.string.settings_cat_irc_desc, Icons.Filled.Dns),
    // What Heidrun does beyond chatting: /sysinfo, /np, scripts and aliases.
    EXTRAS(R.string.settings_cat_extras, R.string.settings_cat_extras_desc, Icons.Filled.AutoAwesome),
    // Your own commands, on a page of their own rather than inside Extras.
    ALIASES(R.string.settings_cat_aliases, R.string.settings_cat_aliases_desc, Icons.Filled.Code),
    PRIVACY(R.string.section_privacy, R.string.settings_cat_privacy_desc, Icons.Filled.Lock),
    // Media previews, and file transfers.
    MEDIA(R.string.settings_cat_media_files, R.string.settings_cat_media_desc, Icons.Filled.Image),
    // Logs kept on the phone, and history from the server.
    LOGGING(R.string.settings_cat_history_logs, R.string.settings_cat_logging_desc, Icons.AutoMirrored.Filled.Article),
    BACKUP(R.string.section_backup_restore, R.string.settings_cat_backup_desc, Icons.Filled.Backup),
    // Opened from Extras and Notifications.
    SYSINFO(R.string.sysinfo_title, R.string.sysinfo_title_desc, Icons.Filled.Info, parent = EXTRAS),
    SNOTES(R.string.snote_title, R.string.snote_title_desc, Icons.Filled.Notifications, parent = NOTIFICATIONS),
    KEPT_HISTORY(R.string.settings_history_heading, R.string.kept_history_desc, Icons.AutoMirrored.Filled.Article, parent = LOGGING),
    // In-app sounds' events, a page for each kind, as SOUND_GROUPS has them.
    SOUNDS_MESSAGES(R.string.sound_group_messages, R.string.sound_group_messages, Icons.AutoMirrored.Filled.VolumeUp, parent = SOUNDS),
    SOUNDS_PRIVATE(R.string.sound_group_private, R.string.sound_group_private, Icons.AutoMirrored.Filled.VolumeUp, parent = SOUNDS),
    SOUNDS_CHANNEL(R.string.sound_group_channel, R.string.sound_group_channel, Icons.AutoMirrored.Filled.VolumeUp, parent = SOUNDS),
    SOUNDS_YOU(R.string.sound_group_you, R.string.sound_group_you, Icons.AutoMirrored.Filled.VolumeUp, parent = SOUNDS),
    SOUNDS_ACCOUNT(R.string.sound_group_account, R.string.sound_group_account, Icons.AutoMirrored.Filled.VolumeUp, parent = SOUNDS),
    SOUNDS_CONNECTION(R.string.sound_group_connection, R.string.sound_group_connection, Icons.AutoMirrored.Filled.VolumeUp, parent = SOUNDS),
    SOUNDS_NOTIFY_FILES(R.string.sound_group_notify_files, R.string.sound_group_notify_files, Icons.AutoMirrored.Filled.VolumeUp, parent = SOUNDS),
    SOUNDS_AROUND(R.string.sound_group_around, R.string.sound_group_around, Icons.AutoMirrored.Filled.VolumeUp, parent = SOUNDS),
    SOUNDS_SNOTES(R.string.sound_group_snotes, R.string.sound_group_snotes, Icons.AutoMirrored.Filled.VolumeUp, parent = SOUNDS),
    // How sounds are spaced out and floods quieted, a page opened from In-app sounds.
    SOUND_FLOOD(R.string.sound_flood_title, R.string.sound_flood_title, Icons.AutoMirrored.Filled.VolumeUp, parent = SOUNDS),
    // System info's parts, by how much they tell, each a page opened from System info.
    SYSINFO_LITTLE(R.string.sysinfo_group_little, R.string.sysinfo_group_little, Icons.Filled.Info, parent = SYSINFO),
    SYSINFO_REVEALING(R.string.sysinfo_group_revealing, R.string.sysinfo_group_revealing, Icons.Filled.Info, parent = SYSINFO),
    SYSINFO_VERY_REVEALING(R.string.sysinfo_group_very_revealing, R.string.sysinfo_group_very_revealing, Icons.Filled.Info, parent = SYSINFO),
    // What's read aloud, kind by kind, a page opened from Accessibility.
    SPEECH_LEVELS(R.string.speech_levels_title, R.string.speech_levels_title, Icons.Filled.Accessibility, parent = ACCESSIBILITY),
    // Each group of server notices, a page opened from Server notices.
    SNOTES_PEOPLE(R.string.snote_group_people, R.string.snote_group_people, Icons.Filled.Notifications, parent = SNOTES),
    SNOTES_OPERS(R.string.snote_group_opers, R.string.snote_group_opers, Icons.Filled.Notifications, parent = SNOTES),
    SNOTES_BANS(R.string.snote_group_bans, R.string.snote_group_bans, Icons.Filled.Notifications, parent = SNOTES),
    SNOTES_SERVERS(R.string.snote_group_servers, R.string.snote_group_servers, Icons.Filled.Notifications, parent = SNOTES),
}

/** The key of the row on its parent page that opens this page, which takes the focus on coming back. */
internal val SettingsCategory.openerKey: String? get() = when {
    this == SettingsCategory.SYSINFO -> "sysinfo_open"
    this == SettingsCategory.SNOTES -> "snote_open"
    this == SettingsCategory.KEPT_HISTORY -> "kept_history_open"
    this == SettingsCategory.SPEECH_LEVELS -> "speech_levels_open"
    this == SettingsCategory.SOUND_FLOOD -> "sound_flood_open"
    parent == SettingsCategory.SOUNDS -> "sound_group_$name"
    parent == SettingsCategory.SYSINFO -> "sysinfo_open_$name"
    parent == SettingsCategory.SNOTES -> "snote_open_$name"
    else -> null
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
    modifier: Modifier = Modifier,
    returnTo: SettingsCategory? = null,
) {
    SectionRail(
        entries = SettingsCategory.values().filter { it.parent == null },
        selected = current,
        returnTo = returnTo,
        label = { stringResource(it.titleRes) },
        summary = if (rail) null else ({ stringResource(it.summaryRes) }),
        icon = { it.icon },
        onSelect = onSelect,
        modifier = modifier,
    )
}

/** A heading within a settings section, so heading navigation can move between groups. */
@Composable
internal fun SettingsSubheading(text: String, modifier: Modifier = Modifier) {
    Heading(text, modifier = modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = null)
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
    MenuButton(label = stringResource(R.string.settings_go_to_section)) { close ->
            for (c in SettingsCategory.entries.filter { it.parent == null }) {
                DropdownMenuItem(
                    text = { Text(stringResource(c.titleRes)) },
                    onClick = { close(); onJump(c) },
                )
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



@Composable
internal fun LanguagePicker(currentCode: String?, onPick: (String?) -> Unit) {
    val languages = fail.terrible.dev.heidrun.ui.SUPPORTED_LANGUAGES
    val systemLabel = stringResource(R.string.setting_lang_system)
    val current = languages.firstOrNull { it.code == currentCode }
    // Each name is read in its own language; the field shows it as written there. System, null,
    // follows the phone's language.
    AnnotatedChoicePicker(
        label = stringResource(R.string.welcome_language_label),
        choices = listOf<Pair<String?, androidx.compose.ui.text.AnnotatedString>>(null to androidx.compose.ui.text.AnnotatedString(systemLabel)) +
            languages.map { it.code to it.spokenName },
        current = current?.code,
        shown = current?.nativeName ?: systemLabel,
        spoken = current?.spokenName ?: androidx.compose.ui.text.AnnotatedString(systemLabel),
    ) { code -> onPick(code) }
}


/** Why a setting is greyed out until another, [label], is [on]: "Turn on “…” first."; null once it is. */
@Composable
internal fun turnOnFirst(on: Boolean, label: Int): String? =
    if (on) null else stringResource(R.string.kit_turn_on_first, stringResource(label))

@Composable
internal fun SettingToggle(
    label: String,
    checked: Boolean,
    description: String? = null,
    modifier: Modifier = Modifier,
    disabledReason: String? = null,
    reveals: Boolean = false,
    onClick: () -> Unit,
) {
    // The kit's switch row: label, description and state read as one item, the whole row tappable.
    // Greyed out while [disabledReason] is given, which says why. [reveals]: settings show below
    // it while it's on.
    SwitchRow(label, checked, { onClick() }, modifier, description = description, enabled = disabledReason == null, disabledReason = disabledReason, reveals = reveals)
}

/** A setting to go to: its page and its row's key in that page's list. */
data class SettingTarget(val category: SettingsCategory, val key: String)

/** Opens a [SettingTarget]'s page with that setting in view and the screen reader on it. */
internal val LocalGoToSetting = androidx.compose.runtime.staticCompositionLocalOf<(SettingTarget) -> Unit> { {} }

/** The row just gone to, by key, which takes the screen reader's focus. */
internal val LocalTargetSetting = androidx.compose.runtime.compositionLocalOf<String?> { null }

/** Marks the row [key]: once gone to, it takes the screen reader's focus, as a jumped-to heading does. */
@Composable
internal fun Modifier.settingTarget(key: String): Modifier =
    if (LocalTargetSetting.current == key) this.semantics { focused = true } else this

/**
 * Under a setting greyed out until one on another page is on: a button to go there, "Go to “Keep
 * alive”", so it's changed in its one place.
 */
@Composable
internal fun GoToSettingButton(target: SettingTarget, label: Int) {
    val go = LocalGoToSetting.current
    KitButton(label = stringResource(R.string.settings_go_to, stringResource(label)), onClick = { go(target) }, style = ButtonStyle.TEXT)
}

/** Where the settings others wait for live, so a greyed-out one can go there. */
internal object SettingTargets {
    val readAloud = SettingTarget(SettingsCategory.ACCESSIBILITY, "set_67")
    val backgroundSpeech = SettingTarget(SettingsCategory.ACCESSIBILITY, "speech_background")
    val showTimestamps = SettingTarget(SettingsCategory.CHAT, "set_25")
    val collectLinks = SettingTarget(SettingsCategory.CHAT, "collect_links")
    val keepAlive = SettingTarget(SettingsCategory.IRC, "set_52")
    val autoAway = SettingTarget(SettingsCategory.IRC, "set_50")
    val awayReply = SettingTarget(SettingsCategory.IRC, "away_reply")
    val webPush = SettingTarget(SettingsCategory.IRC, "set_55")
    val vibrateHighlight = SettingTarget(SettingsCategory.NOTIFICATIONS, "set_65")
    val appSounds = SettingTarget(SettingsCategory.SOUNDS, "app_sounds")
    val appHaptics = SettingTarget(SettingsCategory.SOUNDS, "app_haptics")
    val ctcpReplies = SettingTarget(SettingsCategory.PRIVACY, "set_82")
    val dcc = SettingTarget(SettingsCategory.MEDIA, "set_86")
    val keepHistory = SettingTarget(SettingsCategory.KEPT_HISTORY, "keep_history")
    val logging = SettingTarget(SettingsCategory.LOGGING, "set_74")
    val sysinfo = SettingTarget(SettingsCategory.SYSINFO, "sysinfo_enabled")
    val nowPlaying = SettingTarget(SettingsCategory.EXTRAS, "np_enabled")
    val limitSoundFloods = SettingTarget(SettingsCategory.SOUND_FLOOD, "limit_sound_floods")
    val quietFloods = SettingTarget(SettingsCategory.SOUND_FLOOD, "quiet_floods")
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
                        KitChip(
                            selected = s.smartFilterMinutes == minutes,
                            onClick = { onUpdate { copy(smartFilterMinutes = minutes) } },
                            label = { Text(stringResource(R.string.setting_smart_filter_minutes, minutes)) },
                        )
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            SettingToggle(stringResource(R.string.setting_hide_hostnames), s.hideHostnames) { onUpdate { copy(hideHostnames = !hideHostnames) } }
            SettingToggle(stringResource(R.string.setting_hide_topic_on_entry), s.hideTopicOnEntry) { onUpdate { copy(hideTopicOnEntry = !hideTopicOnEntry) } }
            SettingToggle(stringResource(R.string.setting_hide_away_notify), s.hideAwayNotify) { onUpdate { copy(hideAwayNotify = !hideAwayNotify) } }
            SettingToggle(stringResource(R.string.setting_away_messages_once), s.awayMessagesOnce,
                description = stringResource(R.string.setting_away_messages_once_desc)) { onUpdate { copy(awayMessagesOnce = !awayMessagesOnce) } }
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
 * Accent colour swatches: Heidrun's blue, the wallpaper's colours on Android 12 and later,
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
        // The chosen colour's name, for the eye: the screen reader has it from the chosen swatch.
        Text(
            themeColorLabel(shown),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
internal fun ThemePicker(current: ThemeMode, onPick: (ThemeMode) -> Unit) {
    val label = when (current) {
        ThemeMode.DARK -> stringResource(R.string.theme_dark)
        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
        ThemeMode.MATRIX -> stringResource(R.string.theme_matrix)
        ThemeMode.TERMINAL -> stringResource(R.string.theme_terminal)
        ThemeMode.HIGH_CONTRAST_DARK -> stringResource(R.string.theme_high_contrast_dark)
        ThemeMode.HIGH_CONTRAST_LIGHT -> stringResource(R.string.theme_high_contrast_light)
        ThemeMode.SYSTEM -> stringResource(R.string.theme_system_default)
    }
    ChoicePicker(
        label = stringResource(R.string.theme_label),
        choices = listOf(
            ThemeMode.DARK to stringResource(R.string.theme_dark),
            ThemeMode.LIGHT to stringResource(R.string.theme_light),
            ThemeMode.MATRIX to stringResource(R.string.settings_matrix_theme),
            ThemeMode.TERMINAL to stringResource(R.string.theme_terminal),
            ThemeMode.HIGH_CONTRAST_DARK to stringResource(R.string.theme_high_contrast_dark),
            ThemeMode.HIGH_CONTRAST_LIGHT to stringResource(R.string.theme_high_contrast_light),
            ThemeMode.SYSTEM to stringResource(R.string.settings_system_default),
        ),
        current = current,
        shown = label,
        onPick = onPick,
    )
}

@Composable
internal fun FontPicker(
    fieldLabel: String,
    current: FontChoice,
    customFontName: String? = null,
    onPick: (FontChoice) -> Unit,
    onPickCustom: (() -> Unit)? = null,
    /** Each font's name drawn in that font. */
    inOwnFont: Boolean = false,
) {
    val currentLabel = when (current) {
        FontChoice.OPEN_SANS -> "Open Sans"
        FontChoice.INTER -> "Inter"
        FontChoice.MONOSPACE -> stringResource(R.string.font_monospace)
        FontChoice.ATKINSON_HYPERLEGIBLE -> stringResource(R.string.font_atkinson)
        FontChoice.CUSTOM -> customFontName ?: stringResource(R.string.theme_colour_custom)
    }
    // Open Sans is the default UI font. A custom font is picked as a file, not set directly.
    val choices = listOfNotNull(
        FontChoice.OPEN_SANS to stringResource(R.string.font_open_sans),
        FontChoice.INTER to stringResource(R.string.font_inter),
        FontChoice.MONOSPACE to stringResource(R.string.font_monospace),
        FontChoice.ATKINSON_HYPERLEGIBLE to stringResource(R.string.font_atkinson),
        if (onPickCustom != null) FontChoice.CUSTOM to stringResource(R.string.settings_custom_font) else null,
    )
    val pick: (FontChoice) -> Unit = { choice -> if (choice == FontChoice.CUSTOM) onPickCustom?.invoke() else onPick(choice) }
    if (inOwnFont) {
        AnnotatedChoicePicker(
            label = fieldLabel,
            choices = choices.map { (c, name) ->
                c to buildAnnotatedString { withStyle(SpanStyle(fontFamily = fontFamilyForChoice(c))) { append(name) } }
            },
            current = current,
            shown = currentLabel,
            onPick = pick,
        )
    } else {
        ChoicePicker(label = fieldLabel, choices = choices, current = current, shown = currentLabel, onPick = pick)
    }
}

@Composable
internal fun ChatFontStylePicker(current: ChatFontStyle, onPick: (ChatFontStyle) -> Unit) {
    ChoicePicker(
        label = stringResource(R.string.chat_font_style),
        choices = listOf(
            ChatFontStyle.REGULAR to stringResource(R.string.style_regular),
            ChatFontStyle.BOLD to stringResource(R.string.style_bold),
            ChatFontStyle.ITALIC to stringResource(R.string.style_italic),
            ChatFontStyle.BOLD_ITALIC to stringResource(R.string.style_bold_italic),
        ),
        current = current,
        onPick = onPick,
    )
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

@Composable
internal fun TimestampStylePicker(current: TimestampStyle, disabledReason: String? = null, onPick: (TimestampStyle) -> Unit) {
    // Show the brackets themselves rather than naming them, since the name of a
    // bracket is less recognisable than the bracket.
    fun label(style: TimestampStyle): String =
        if (style == TimestampStyle.NONE) "12:34:56" else "${style.open}12:34:56${style.close}"
    ChoicePicker(
        label = stringResource(R.string.setting_timestamp_style),
        choices = TimestampStyle.values().map { it to label(it) },
        current = current,
        enabled = disabledReason == null,
        disabledReason = disabledReason,
        onPick = onPick,
    )
}

@Composable
internal fun NickStylePicker(current: NickStyle, onPick: (NickStyle) -> Unit) {
    ChoicePicker(
        label = stringResource(R.string.setting_nick_style),
        choices = NickStyle.values().map { it to "${it.open}nick${it.close}" },
        current = current,
        onPick = onPick,
    )
}

@Composable
internal fun VibrateIntensityPicker(current: VibrateIntensity, disabledReason: String? = null, onPick: (VibrateIntensity) -> Unit) {
    ChoicePicker(
        label = stringResource(R.string.vibration_intensity),
        choices = listOf(
            VibrateIntensity.LOW to stringResource(R.string.vibration_low),
            VibrateIntensity.MEDIUM to stringResource(R.string.vibration_medium),
            VibrateIntensity.HIGH to stringResource(R.string.vibration_high),
        ),
        current = current,
        enabled = disabledReason == null,
        disabledReason = disabledReason,
        onPick = onPick,
    )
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
                    KitButton(
                        label = stringResource(labelRes),
                        onClick = { onSelect(value) },
                        modifier = choice,
                        style = ButtonStyle.FILLED,
                        textStyle = MaterialTheme.typography.labelLarge,
                    )
                } else {
                    KitButton(
                        label = stringResource(labelRes),
                        onClick = { onSelect(value) },
                        modifier = choice,
                        textStyle = MaterialTheme.typography.labelLarge,
                    )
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
