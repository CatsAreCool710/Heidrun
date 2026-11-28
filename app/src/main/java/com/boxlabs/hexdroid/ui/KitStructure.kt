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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import com.boxlabs.hexdroid.R

/**
 * A title, which screen readers can jump between by heading: a section's, a screen's in its top
 * bar, or a sheet's. Bold unless [fontWeight] says otherwise.
 */
@Composable
fun Heading(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleSmall,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    fontWeight: FontWeight? = FontWeight.Bold,
    maxLines: Int = Int.MAX_VALUE,
    overflow: androidx.compose.ui.text.style.TextOverflow = androidx.compose.ui.text.style.TextOverflow.Clip,
) {
    Text(text, style = style, color = color, fontWeight = fontWeight, maxLines = maxLines, overflow = overflow, modifier = modifier.semantics { heading() })
}

/**
 * A button that opens a menu: read as a drop-down that can be expanded, which screen readers say
 * as "collapsed" or "expanded" from its expand and collapse actions, so it's clear a list follows.
 * [content] is the menu's items; each closes the menu through the given function.
 */
@Composable
fun MenuButton(
    label: String,
    modifier: Modifier = Modifier,
    tag: String? = null,
    style: ButtonStyle = ButtonStyle.OUTLINED,
    description: String? = null,
    content: @Composable (close: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        KitButton(
            label = label,
            onClick = { open = true },
            modifier = modifier.then(if (tag != null) Modifier.testTag(tag) else Modifier)
                .semantics { menuSemantics(open) { open = it } },
            style = style,
            description = description,
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) { content { open = false } }
    }
}

/** The ⋮ button for a thing's actions, named for the thing, read as a menu. */
@Composable
fun ActionsMenuButton(description: String, content: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { open = true },
            modifier = Modifier.focusHighlight().semantics { menuSemantics(open) { open = it } },
        ) { Icon(Icons.Default.MoreVert, contentDescription = description) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) { content { open = false } }
    }
}

/** A menu anchor's semantics: a drop-down, expandable or collapsible as it stands. */
private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.menuSemantics(open: Boolean, set: (Boolean) -> Unit) {
    role = Role.DropdownList
    if (open) collapse { set(false); true } else expand { set(true); true }
}

/**
 * Keeps a screen reader's place when the control just used goes away, such as an Import button
 * that turns into "Imported": put [target] on the neighbour that should take focus, and call
 * [request] from the action. Focus moves there once the screen has redrawn.
 */
class Refocus internal constructor(private val requester: FocusRequester, private val bump: () -> Unit) {
    val target: Modifier get() = Modifier.focusRequester(requester)
    fun request() = bump()
}

@Composable
fun rememberRefocus(): Refocus {
    val requester = remember { FocusRequester() }
    var asks by remember { mutableIntStateOf(0) }
    LaunchedEffect(asks) { if (asks > 0) runCatching { requester.requestFocus() } }
    return remember { Refocus(requester) { asks++ } }
}

/**
 * Tells the user something from a screen, as the view model's feedback does: a snackbar, read as a
 * polite live region, or a toast while Heydrun is in the background. Use it for what isn't
 * already plain on screen, in place of a toast or announceForAccessibility, which Android 16
 * deprecates and readers may ignore.
 */
val LocalFeedback = androidx.compose.runtime.staticCompositionLocalOf<(String) -> Unit> { {} }

/**
 * Copies [text], named [label] for the clipboard. [sensitive] text, such as a key or a password,
 * is marked so Android 13 and later leave it out of the clipboard preview. Those versions confirm
 * the copy themselves; before them, [confirmation] is shown, unless null because the caller says
 * so itself. Returns whether it was copied.
 */
fun copyText(
    ctx: android.content.Context,
    text: String,
    label: String = "",
    sensitive: Boolean = false,
    confirmation: String? = ctx.getString(com.boxlabs.hexdroid.R.string.copied),
): Boolean {
    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager ?: return false
    val clip = android.content.ClipData.newPlainText(label, text)
    if (sensitive) {
        clip.description.extras = android.os.PersistableBundle().apply {
            // ClipDescription.EXTRA_IS_SENSITIVE, which Android 13 named; earlier ones read the same key.
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
    }
    if (runCatching { cm.setPrimaryClip(clip) }.isFailure) return false
    if (confirmation != null && android.os.Build.VERSION.SDK_INT < 33) {
        android.widget.Toast.makeText(ctx, confirmation, android.widget.Toast.LENGTH_SHORT).show()
    }
    return true
}
