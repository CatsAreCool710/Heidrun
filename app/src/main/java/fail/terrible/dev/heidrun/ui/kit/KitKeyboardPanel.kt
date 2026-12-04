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

package fail.terrible.dev.heidrun.ui.kit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R

/**
 * A panel in the keyboard's place under a field, such as the emoji: the field and the screen above
 * stay within reach, where a sheet over the screen hides the rest of it from a screen reader. Keep
 * it under the field whether or not [open], as it remembers how tall the keyboard was, to stand as
 * tall: at least 40% of the screen, and at most 200dp while the keyboard is up for a field in it,
 * such as a search. It closes for Back, and when the keyboard comes back for the field, touched or
 * reached ([fieldFocused]). [title] names it, as a pane, for a screen reader.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyboardPanel(
    open: Boolean,
    onClose: () -> Unit,
    fieldFocused: Boolean,
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val imeVisible = WindowInsets.isImeVisible
    val density = LocalDensity.current
    val imeHeight = WindowInsets.ime.exclude(WindowInsets.navigationBars).getBottom(density)
    val config = LocalConfiguration.current
    // For each way up, since the keyboard is shorter held sideways.
    var tallest by remember(config.orientation) { mutableIntStateOf(0) }
    LaunchedEffect(imeHeight) { if (imeHeight > tallest) tallest = imeHeight }
    // Closed when the keyboard comes up for the field, or focus moves to the field while it's up;
    // not when it's up for the panel's own search.
    var imeWasVisible by remember { mutableStateOf(imeVisible) }
    var fieldHadFocus by remember { mutableStateOf(fieldFocused) }
    LaunchedEffect(imeVisible, fieldFocused) {
        val cameUp = imeVisible && !imeWasVisible
        val movedToField = fieldFocused && !fieldHadFocus
        if (open && imeVisible && fieldFocused && (cameUp || movedToField)) onClose()
        imeWasVisible = imeVisible
        fieldHadFocus = fieldFocused
    }
    if (!open) return
    // Back closes the panel, as it does the keyboard.
    BackHandler(onBack = onClose)
    val full = maxOf(with(density) { tallest.toDp() }, (config.screenHeightDp * 0.4f).dp)
    Column(
        modifier
            .fillMaxWidth()
            .height(if (imeVisible) minOf(full, 200.dp) else full)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .semantics { paneTitle = title },
        content = content,
    )
}

/**
 * The button by the field that opens a [KeyboardPanel] and, while it's open, brings the keyboard
 * back in its place. [icon] and [label] say what it opens; open, it shows a keyboard and says Show
 * keyboard. [hideKeyboard] and [showKeyboard] put the field's keyboard away and bring it back.
 */
@Composable
fun KeyboardPanelButton(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    icon: ImageVector,
    label: String,
    hideKeyboard: () -> Unit,
    showKeyboard: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    IconButton(
        onClick = {
            if (open) {
                onOpenChange(false)
                showKeyboard()
            } else {
                hideKeyboard()
                onOpenChange(true)
            }
        },
        modifier = modifier,
    ) {
        Icon(
            imageVector = if (open) Icons.Filled.Keyboard else icon,
            contentDescription = if (open) stringResource(R.string.chat_cd_keyboard) else label,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}
