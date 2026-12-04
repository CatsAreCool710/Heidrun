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

import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString

/**
 * Whether a screen reader that explores by touch, such as TalkBack, is on now, following it as
 * it's turned on and off. Used sparingly, as AOSP Messaging and Element do: for speech that says
 * what a sighted user sees happen, never to show anything differently. Switch Access, braille
 * alone and a keyboard alone don't turn it on, so nothing may depend on it to be usable.
 */
@Composable
fun screenReaderOn(): Boolean {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(AccessibilityManager::class.java) }
    var on by remember { mutableStateOf(manager?.isTouchExplorationEnabled == true) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { on = it }
        manager?.addTouchExplorationStateChangeListener(listener)
        onDispose { manager?.removeTouchExplorationStateChangeListener(listener) }
    }
    return on
}

/**
 * A row read as [text], the words it shows, held by the row itself, so a screen reader moving by
 * character or word reads them. Compose otherwise keeps them on the texts inside, and a merged
 * row's description on a part of its own, where those moves find nothing. Place it after the
 * row's clickable, toggleable or selectable, whose role, state and actions it keeps; what's
 * inside is no longer read, so [text] has to say all it shows.
 */
fun Modifier.readsAs(text: String): Modifier = clearAndSetSemantics { contentDescription = text }

/** As above, for [text] that carries its own language, which a description would lose. */
fun Modifier.readsAs(text: AnnotatedString): Modifier = clearAndSetSemantics { this.text = text }

/**
 * For a row with buttons of its own inside, which [readsAs] would hide: the row is read as
 * [text], held by the row itself as [readsAs] does, and its buttons stay stops of their own. It's
 * the row's text, not its description, which Compose would move to a part of its own beside the
 * buttons. Place it after the row's clickable, and mark the texts [text] says [saidByItsRow], so
 * they aren't read twice.
 */
fun Modifier.readsAsBesideButtons(text: String): Modifier = semantics { this.text = AnnotatedString(text) }

/** Text that a [readsAsBesideButtons] row says for it. */
fun Modifier.saidByItsRow(): Modifier = clearAndSetSemantics {}
