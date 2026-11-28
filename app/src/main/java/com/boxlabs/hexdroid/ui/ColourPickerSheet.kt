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

package com.boxlabs.hexdroid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.boxlabs.hexdroid.R
import kotlinx.coroutines.flow.first

/** The IRC colour picker (foreground and background colours for the message being written) as a bottom sheet. Moved from ChatScreen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ColourPickerSheet(
    boldActive: Boolean,
    onBoldActiveChange: (Boolean) -> Unit,
    chatTextStyle: androidx.compose.ui.text.TextStyle,
    colourForSelection: TextRange?,
    input: TextFieldValue,
    onInputChange: (TextFieldValue) -> Unit,
    italicActive: Boolean,
    onItalicActiveChange: (Boolean) -> Unit,
    reverseActive: Boolean,
    onReverseActiveChange: (Boolean) -> Unit,
    selectedBgColor: Int?,
    onSelectedBgColorChange: (Int?) -> Unit,
    selectedFgColor: Int?,
    onSelectedFgColorChange: (Int?) -> Unit,
    showColorPicker: Boolean,
    onShowColorPickerChange: (Boolean) -> Unit,
    underlineActive: Boolean,
    onUnderlineActiveChange: (Boolean) -> Unit,
) {
    if (showColorPicker) {
        // ── IRC text formatting: 99-colour mIRC picker ──
        // Live preview, style chips, FG/BG tab, colour grid and hex label. A swatch sets the text
        // colour in FG mode and the highlight in BG mode; tapping the active swatch clears it.

        var colorMode by remember { mutableIntStateOf(0) } // 0 = FG, 1 = BG

        // Insets are handled by the content, not the sheet: see the note on the channel
        // tools sheet above.
        // Named as a pane, so the screen reader says which sheet opened.
        val sheetTitle = stringResource(R.string.chat_text_formatting)
        ModalBottomSheet(
            modifier = Modifier.semantics { paneTitle = sheetTitle },
            onDismissRequest = { onShowColorPickerChange(false) },
            sheetMaxWidth = 600.dp,
            contentWindowInsets = { WindowInsets(0) },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Every colour has a name: the 16 standard ones their own, the 6x12 spectrum its
                // hue and shade, and the grey ramp how light it is.
                val colourNames = stringArrayResource(R.array.mirc_colour_names)
                val hueNames = stringArrayResource(R.array.mirc_hue_names)
                val shadeNames = stringArrayResource(R.array.mirc_shade_names)
                val hueShade = stringResource(R.string.mirc_hue_shade)
                val greyLevel = stringResource(R.string.mirc_grey_level)
                fun colourName(code: Int): String = when {
                    code < 16 -> colourNames.getOrNull(code).orEmpty()
                    code < 88 -> hueShade.format(hueNames[(code - 16) % 12], shadeNames[(code - 16) / 12])
                    else -> greyLevel.format(((MIRC_PALETTE.getOrNull(code) ?: 0) and 0xFF) * 100 / 255)
                }

                // ── Header ────────────────────────────────────────────────────
                Text(
                    stringResource(R.string.chat_text_formatting),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )

                // ── Live preview ──────────────────────────────────────────────
                val previewText = buildAnnotatedString {
                    val styleState = MircStyleState(
                        fg = selectedFgColor,
                        bg = selectedBgColor,
                        bold = boldActive,
                        italic = italicActive,
                        underline = underlineActive,
                        reverse = reverseActive
                    )
                    withStyle(styleState.toSpanStyle()) {
                        append(stringResource(R.string.chat_font_preview))
                    }
                }
                Surface(
                    tonalElevation = 1.dp,
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = previewText,
                        modifier = Modifier.padding(12.dp),
                        style = chatTextStyle
                    )
                }

                // ── Style chips (B / I / U / Rev) ─────────────────────────────
                val boldName = stringResource(R.string.format_bold)
                val italicName = stringResource(R.string.format_italic)
                val underlineName = stringResource(R.string.format_underline)
                val reverseName = stringResource(R.string.format_reverse)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = boldActive,
                        onClick = { onBoldActiveChange(!boldActive) },
                        // The letter alone reads as "B"; say what it does.
                        modifier = Modifier.semantics { contentDescription = boldName },
                        label = { Text(stringResource(R.string.chat_fmt_bold), fontWeight = FontWeight.Bold) }
                    )
                    FilterChip(
                        selected = italicActive,
                        onClick = { onItalicActiveChange(!italicActive) },
                        modifier = Modifier.semantics { contentDescription = italicName },
                        label = { Text(stringResource(R.string.chat_fmt_italic), fontStyle = FontStyle.Italic) }
                    )
                    FilterChip(
                        selected = underlineActive,
                        onClick = { onUnderlineActiveChange(!underlineActive) },
                        modifier = Modifier.semantics { contentDescription = underlineName },
                        label = { Text(stringResource(R.string.chat_fmt_underline), textDecoration = TextDecoration.Underline) }
                    )
                    FilterChip(
                        selected = reverseActive,
                        onClick = { onReverseActiveChange(!reverseActive) },
                        modifier = Modifier.semantics { contentDescription = reverseName },
                        label = { Text(stringResource(R.string.chat_fmt_reverse)) }
                    )
                    Spacer(Modifier.weight(1f))
                    // Active colour chips showing current selection
                    if (selectedFgColor != null) {
                        val fgCol = mircColor(selectedFgColor!!) ?: Color.Gray
                        val clearFg = stringResource(R.string.chat_fmt_clear_text_colour, colourName(selectedFgColor!!))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = fgCol,
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(28.dp)
                                .focusHighlight(CircleShape)
                                .semantics { contentDescription = clearFg }
                                .clickable(role = Role.Button) { onSelectedFgColorChange(null) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.chat_fmt_colour), style = MaterialTheme.typography.labelSmall,
                                    color = if (fgCol.luminance() > 0.4f) Color.Black else Color.White)
                            }
                        }
                    }
                    if (selectedBgColor != null) {
                        val bgCol = mircColor(selectedBgColor!!) ?: Color.Gray
                        val clearBg = stringResource(R.string.chat_fmt_clear_bg_colour, colourName(selectedBgColor!!))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = bgCol,
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(28.dp)
                                .focusHighlight(CircleShape)
                                .semantics { contentDescription = clearBg }
                                .clickable(role = Role.Button) { onSelectedBgColorChange(null) }
                        ) {}
                    }
                }

                // ── FG / BG mode selector ─────────────────────────────────────
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // FG tab
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (colorMode == 0) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .focusHighlight(RoundedCornerShape(8.dp))
                            .selectable(selected = colorMode == 0, role = Role.Tab) { colorMode = 0 }
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                Modifier
                                    .size(16.dp)
                                    .background(
                                        selectedFgColor?.let { mircColor(it) } ?: Color(0xFF888888),
                                        CircleShape
                                    )
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            )
                            Text(stringResource(R.string.chat_text_colour),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (colorMode == 0) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant)
                            if (selectedFgColor != null) {
                                Text("#${"%06X".format(MIRC_PALETTE.getOrNull(selectedFgColor!!)?.and(0xFFFFFF) ?: 0)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    // BG tab
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (colorMode == 1) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .focusHighlight(RoundedCornerShape(8.dp))
                            .selectable(selected = colorMode == 1, role = Role.Tab) { colorMode = 1 }
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                Modifier
                                    .size(16.dp)
                                    .background(
                                        selectedBgColor?.let { mircColor(it) } ?: Color(0xFF888888),
                                        CircleShape
                                    )
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            )
                            Text(stringResource(R.string.chat_bg_colour),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (colorMode == 1) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant)
                            if (selectedBgColor != null) {
                                Text("#${"%06X".format(MIRC_PALETTE.getOrNull(selectedBgColor!!)?.and(0xFFFFFF) ?: 0)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                // ── Colour grid ──
                // The standard mIRC layout: codes 0-15 in the first row, 16-87 as a 6x12 spectrum
                // (dark to light, red through pink), 88-98 as the greyscale ramp.

                val activeSel = if (colorMode == 0) selectedFgColor else selectedBgColor

                @Composable
                fun ColorSwatch(code: Int, modifier: Modifier = Modifier) {
                    val col = mircColor(code) ?: return
                    val isSelected = activeSel == code
                    // Named by its mIRC number, as IRC users know the colours, and its colour name.
                    val colourLabel = stringResource(R.string.chat_fmt_colour_code, code) + ", " + colourName(code)
                    Box(
                        modifier = modifier
                            .semantics {
                                contentDescription = colourLabel
                                this.selected = isSelected
                            }
                            .background(col)
                            .then(
                                if (isSelected) Modifier.border(2.dp, Color.White)
                                else Modifier
                            )
                            .focusHighlight(RoundedCornerShape(4.dp))
                            .clickable(role = Role.Button) {
                                val range = colourForSelection
                                if (range != null) {
                                    onInputChange(colourFormat(
                                        input.copy(selection = range),
                                        fg = if (colorMode == 0) code else null,
                                        bg = if (colorMode == 1) code else null,
                                    ))
                                    onShowColorPickerChange(false)
                                } else if (colorMode == 0)
                                    onSelectedFgColorChange(if (selectedFgColor == code) null else code)
                                else
                                    onSelectedBgColorChange(if (selectedBgColor == code) null else code)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            // Filled circle marker - visible on both light and dark swatches
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .background(
                                        if (col.luminance() > 0.45f) Color(0xB3000000)
                                        else Color(0xCCFFFFFF),
                                        CircleShape
                                    )
                            )
                        }
                    }
                }

                // Rows 0 and 1: the 16 standard colours, eight to a row so each is a fair
                // target (one row of 16 made them about 21dp on a phone).
                for (half in 0 until 2) {
                    Row(Modifier.fillMaxWidth()) {
                        for (code in half * 8 until half * 8 + 8) {
                            ColorSwatch(
                                code = code,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))

                // Rows 1–6: extended colour spectrum, 12 columns × 6 rows (codes 16–87).
                // The column axis maps to hue; the row axis maps to lightness (dark->light).
                // This creates the gradient grid that looks like a mini HTML colour picker.
                val spectrumCols = 12
                for (row in 0 until 6) {
                    Row(Modifier.fillMaxWidth()) {
                        for (col in 0 until spectrumCols) {
                            val code = 16 + row * spectrumCols + col
                            ColorSwatch(
                                code = code,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(0.85f) // slightly taller than wide - better touch target
                            )
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))

                // Greyscale ramp: codes 88–98 (11 swatches - black to silver), sharing the row so
                // each is about as big as a spectrum swatch.
                Row(Modifier.fillMaxWidth()) {
                    for (code in 88 until MIRC_COLOR_COUNT) {
                        ColorSwatch(
                            code = code,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                        )
                    }
                }

                // ── Hex label for hovered/selected colour ─────────────────────
                val labelCode = activeSel
                if (labelCode != null) {
                    val labelColor = mircColor(labelCode) ?: Color.Gray
                    val hexStr = "#%06X".format(MIRC_PALETTE.getOrNull(labelCode)?.and(0xFFFFFF) ?: 0)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(Modifier.size(18.dp).background(labelColor, RoundedCornerShape(4.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp)))
                        Text(
                            stringResource(R.string.chat_fmt_colour_code, labelCode) + ", " + colourName(labelCode) + "  " + hexStr,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // ── Bottom buttons ─────────────────────────────────────────────
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onSelectedFgColorChange(null)
                            onSelectedBgColorChange(null)
                            onBoldActiveChange(false)
                            onItalicActiveChange(false)
                            onUnderlineActiveChange(false)
                            onReverseActiveChange(false)
                        },
                        modifier = Modifier.weight(1f).focusHighlight(RoundedCornerShape(50))
                    ) { Text(stringResource(R.string.chat_clear_all)) }

                    Button(
                        onClick = { onShowColorPickerChange(false) },
                        modifier = Modifier.weight(1f).focusHighlight(RoundedCornerShape(50))
                    ) { Text(stringResource(R.string.done)) }
                }
            }
        }
    }
}
