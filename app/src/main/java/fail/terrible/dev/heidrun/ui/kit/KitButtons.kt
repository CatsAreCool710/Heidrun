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

package fail.terrible.dev.heidrun.ui.kit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

/**
 * How a [KitButton] looks: [FILLED] for a screen's main action, [TONAL] for a quieter one beside
 * it (Disconnect beside Connect), [OUTLINED] for others, [TEXT] in bars and dialogs.
 */
enum class ButtonStyle { FILLED, TONAL, OUTLINED, TEXT }

/**
 * The app's button. It has the focus outline, an outline that shows on a card as well as on the
 * background, and, when [destructive], the error colour. [description] is what a screen reader
 * says in place of [label] when the label alone doesn't say enough, such as "Import, libera" for
 * a row's Import; it should start with [label], so voice control can still say what's shown.
 *
 * [large] is a setup screen's main button, tall and with large text. [compact] has little padding,
 * for a button that sits in a line of text. [textStyle] sets the label's style, and
 * [contentColor] its colour on a coloured bar.
 *
 * While [loading], the button shows a spinner and [loadingLabel] in place of [label], and a press
 * does nothing; it stays enabled, so keyboard and screen reader focus isn't dropped. When loading
 * ends, [doneLabel] is said as its state for a few seconds. With a [loadingLabel], once the button
 * is pressed the label is a polite live region until the load ends, so the change is heard without
 * moving focus; a load started some other way changes the label silently.
 */
@Composable
fun KitButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.OUTLINED,
    destructive: Boolean = false,
    enabled: Boolean = true,
    description: String? = null,
    icon: ImageVector? = null,
    large: Boolean = false,
    compact: Boolean = false,
    textStyle: androidx.compose.ui.text.TextStyle? = null,
    contentColor: androidx.compose.ui.graphics.Color? = null,
    loading: Boolean = false,
    loadingLabel: String? = null,
    doneLabel: String? = null,
) {
    var wasLoading by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(loading) }
    var justDone by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    // Only a load this button started is said: one the app starts by itself, such as the history
    // fetched on opening a conversation, changes the label without speaking.
    var pressed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(loading) {
        if (wasLoading && !loading) {
            if (doneLabel != null) {
                justDone = true
                wasLoading = false
                kotlinx.coroutines.delay(4_000)
                justDone = false
            }
            pressed = false
        }
        wasLoading = loading
    }
    val shownLabel = if (loading && loadingLabel != null) loadingLabel else label
    val click: () -> Unit = { if (!loading) { pressed = true; onClick() } }
    val m = modifier
        .then(if (large) Modifier.heightIn(min = 52.dp) else Modifier)
        .focusHighlight(RoundedCornerShape(if (large) 14.dp else 50.dp))
        .then(if (description != null && !loading) Modifier.semantics { contentDescription = description } else Modifier)
        .then(if (loadingLabel != null) Modifier.semantics {
            // While loading, the label itself says so; a state too would read it twice.
            if (!loading && justDone && doneLabel != null && pressed) stateDescription = doneLabel
            if (pressed) liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
        } else Modifier)
    val error = MaterialTheme.colorScheme.error
    val shape = if (large) RoundedCornerShape(14.dp) else ButtonDefaults.shape
    val padding = if (compact) androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp) else ButtonDefaults.ContentPadding
    val labelStyle = textStyle ?: if (large) MaterialTheme.typography.titleMedium else androidx.compose.material3.LocalTextStyle.current
    val content: @Composable () -> Unit = {
        if (loading) {
            // The label says it's loading; the spinner adds no reading of its own.
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.size(16.dp).clearAndSetSemantics {},
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            // Only a picture: the label says what it does.
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        // With a description, that's what's read: the label inside too would make
        // "Connect, Libera.Chat, Connect".
        Text(shownLabel, style = labelStyle,
            modifier = if (description != null && !loading) Modifier.clearAndSetSemantics {} else Modifier)
    }
    val tint = if (destructive) error else contentColor
    when (style) {
        ButtonStyle.FILLED -> Button(
            onClick = click, modifier = m, enabled = enabled, shape = shape, contentPadding = padding,
            colors = if (destructive) ButtonDefaults.buttonColors(containerColor = error, contentColor = MaterialTheme.colorScheme.onError)
            else ButtonDefaults.buttonColors(),
        ) { content() }
        ButtonStyle.TONAL -> androidx.compose.material3.FilledTonalButton(
            onClick = click, modifier = m, enabled = enabled, shape = shape, contentPadding = padding,
        ) { content() }
        ButtonStyle.OUTLINED -> OutlinedButton(
            onClick = click, modifier = m, enabled = enabled, shape = shape, contentPadding = padding,
            // Material's default outline is barely darker than a card behind it.
            border = BorderStroke(1.dp, if (destructive) error else MaterialTheme.colorScheme.outline),
            colors = if (tint != null) ButtonDefaults.outlinedButtonColors(contentColor = tint) else ButtonDefaults.outlinedButtonColors(),
        ) { content() }
        ButtonStyle.TEXT -> TextButton(
            onClick = click, modifier = m, enabled = enabled, shape = shape,
            contentPadding = if (compact) padding else ButtonDefaults.TextButtonContentPadding,
            colors = if (tint != null) ButtonDefaults.textButtonColors(contentColor = tint, disabledContentColor = tint.copy(alpha = 0.38f))
            else ButtonDefaults.textButtonColors(),
        ) { content() }
    }
}

/**
 * A − or + button that steps a value, such as text size: [symbol] shown, [description] read
 * ("Smaller"), and [state], the value now ("120%"), read as its state so each press is heard.
 */
@Composable
fun StepButton(symbol: String, description: String, state: String, onClick: () -> Unit, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.widthIn(min = 40.dp).focusHighlight(RoundedCornerShape(50))
            .semantics { stateDescription = state },
    ) { SymbolIcon(symbol, description) }
}

/**
 * A full-width row that does one thing when chosen, such as an item in an actions sheet or a
 * link on the About screen: [label], with [description] below it and an [icon] before it, both
 * read as part of the row; [iconTint] colours the icon to show a state, such as on. [destructive]
 * marks one that deletes or can't be undone. A disabled row is faded and read as disabled.
 */
@Composable
fun ActionRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    destructive: Boolean = false,
    enabled: Boolean = true,
    iconTint: androidx.compose.ui.graphics.Color? = null,
) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).focusHighlight(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .readsAs(listOfNotNull(label, description).joinToString(", "))
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .alpha(if (enabled) 1f else 0.38f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = iconTint ?: color, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = color, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
