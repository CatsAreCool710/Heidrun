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

package fail.terrible.dev.heidrun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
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
import androidx.compose.ui.unit.takeOrElse
import fail.terrible.dev.heidrun.R
import kotlinx.coroutines.flow.first
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

/**
 * Text formatting: the IRC styles and the 99 mIRC colours for the message being written, in a
 * [fail.terrible.dev.heidrun.ui.kit.KeyboardPanel] under the message field. [onClose] closes it.
 */
@Composable
internal fun ColumnScope.TextFormattingPanel(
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
    onClose: () -> Unit,
    underlineActive: Boolean,
    onUnderlineActiveChange: (Boolean) -> Unit,
) {
    // ── IRC text formatting: 99-colour mIRC picker ──
    // Live preview, style chips, FG/BG tab, colour grid and hex label. A swatch sets the text
    // colour in FG mode and the highlight in BG mode; tapping the active swatch clears it.

    var colorMode by remember { mutableIntStateOf(0) } // 0 = FG, 1 = BG

    Column(
        Modifier
            .fillMaxWidth()
            .weight(1f)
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

        // The heading, Clear all and Done are at the top, by Show keyboard: TextFormattingKeys.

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
        // A tick on a style that's on, so it isn't told by the chip's fill alone.
        val onMark: @Composable () -> Unit = {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = boldActive,
                onClick = { onBoldActiveChange(!boldActive) },
                leadingIcon = if (boldActive) onMark else null,
                // The letter alone reads as "B"; say what it does.
                modifier = Modifier.semantics { contentDescription = boldName },
                label = { Text(stringResource(R.string.chat_fmt_bold), fontWeight = FontWeight.Bold) }
            )
            FilterChip(
                selected = italicActive,
                onClick = { onItalicActiveChange(!italicActive) },
                leadingIcon = if (italicActive) onMark else null,
                modifier = Modifier.semantics { contentDescription = italicName },
                label = { Text(stringResource(R.string.chat_fmt_italic), fontStyle = FontStyle.Italic) }
            )
            FilterChip(
                selected = underlineActive,
                onClick = { onUnderlineActiveChange(!underlineActive) },
                leadingIcon = if (underlineActive) onMark else null,
                modifier = Modifier.semantics { contentDescription = underlineName },
                label = { Text(stringResource(R.string.chat_fmt_underline), textDecoration = TextDecoration.Underline) }
            )
            FilterChip(
                selected = reverseActive,
                onClick = { onReverseActiveChange(!reverseActive) },
                leadingIcon = if (reverseActive) onMark else null,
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
                // The chosen tab is outlined and its name bold, not told by its fill alone.
                border = if (colorMode == 0) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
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
                        fontWeight = if (colorMode == 0) FontWeight.Bold else null,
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
                // The chosen tab is outlined and its name bold, not told by its fill alone.
                border = if (colorMode == 1) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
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
                        fontWeight = if (colorMode == 1) FontWeight.Bold else null,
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

        // ── The colours, which scroll ──
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        // As many colours to a row as fit at the smallest touch target, which is larger with
        // Larger touch targets on; a phone has room for six.
        val target = LocalMinimumInteractiveComponentSize.current.takeOrElse { 48.dp }
        val fit = (maxWidth / target).toInt().coerceAtLeast(1)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
                                onClose()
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

            // [codes] in rows of [cols], each the same size; a short last row keeps its
            // colours in their columns.
            @Composable
            fun SwatchRows(codes: List<Int>, cols: Int, aspect: Float) {
                for (row in codes.chunked(cols)) {
                    Row(Modifier.fillMaxWidth()) {
                        for (code in row) {
                            ColorSwatch(code = code, modifier = Modifier.weight(1f).aspectRatio(aspect))
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            // The 16 standard colours, eight to a row where they fit.
            SwatchRows((0 until 16).toList(), minOf(8, fit), 1f)

            Spacer(Modifier.height(2.dp))

            // The extended spectrum, codes 16–87: 12 hues by 6 shades (dark to light), like a
            // mini HTML colour picker. Where 12 don't fit, each shade's hues go over two or
            // more rows of equal length, so every hue stays in its column.
            val spectrumCols = listOf(12, 6, 4, 3, 2, 1).first { it <= fit }
            for (shade in 0 until 6) {
                // Slightly taller than wide: a better touch target.
                SwatchRows((16 + shade * 12 until 16 + shade * 12 + 12).toList(), spectrumCols, 0.85f)
            }

            Spacer(Modifier.height(2.dp))

            // Greyscale ramp: codes 88–98 (11 swatches, black to silver).
            SwatchRows((88 until MIRC_COLOR_COUNT).toList(), minOf(11, fit), 1f)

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
        }
        } // end BoxWithConstraints
    }
}

/**
 * Text formatting's heading, with Clear all and Done beside it, at the top of its panel by Show
 * keyboard. They stay put, as a keyboard's emoji page keeps its search and tabs, within reach by
 * touch, while only the colours scroll.
 */
@Composable
internal fun RowScope.TextFormattingKeys(onClearAll: () -> Unit, onClose: () -> Unit) {
    Heading(
        stringResource(R.string.chat_text_formatting),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = null,
        modifier = Modifier.weight(1f).padding(start = 8.dp),
    )
    KitButton(label = stringResource(R.string.chat_clear_all), onClick = onClearAll, style = ButtonStyle.TEXT)
    KitButton(label = stringResource(R.string.done), onClick = onClose, style = ButtonStyle.FILLED)
}
