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

import android.content.Context
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay

/**
 * For error or status text that appears in response to an action: a polite live region, so a
 * screen reader reads it out. Its text is set as the contentDescription too, since a live region
 * is only read reliably that way (issue 225780131).
 */
fun Modifier.announced(text: String): Modifier = semantics {
    contentDescription = text
    liveRegion = LiveRegionMode.Polite
}

/**
 * Like [announced], for text that changes as the user types, such as a count of search
 * results: read out only once it has stayed the same for [settleMs], so it doesn't talk over
 * every keystroke. Android asks live regions not to be used for content that updates often.
 * [fromEmpty] reads [text] when it's there from the start too, for a region that appears with it,
 * unless it's [lastSaid]: what the region last read, kept by the caller while the region comes and
 * goes, so it isn't read again only for coming back.
 */
@Composable
fun Modifier.announcedWhenSettled(
    text: String,
    settleMs: Long = 700,
    fromEmpty: Boolean = false,
    lastSaid: MutableState<String>? = null,
): Modifier {
    var settled by remember { mutableStateOf(if (fromEmpty && lastSaid?.value != text) "" else text) }
    LaunchedEffect(text) {
        delay(settleMs)
        settled = text
        lastSaid?.value = text
    }
    return semantics {
        // Empty, it has no name at all: a screen reader stops on a node named "", and may
        // recognise the text on screen to read instead.
        if (settled.isNotEmpty()) contentDescription = settled
        liveRegion = LiveRegionMode.Polite
    }
}

/**
 * Has the screen reader say [text] now, every time, even the same words twice: for what a tap did
 * where nothing focused changes to say it, such as an emoji put in a field while focus stays on the
 * emoji. Always the screen reader's own voice, whatever Speak with is, since it answers a control
 * the screen reader is working. Does nothing while no accessibility service is on.
 */
@Suppress("DEPRECATION") // TYPE_ANNOUNCEMENT and obtain(): deprecated, still read by TalkBack.
fun Context.tellScreenReader(text: String) {
    if (text.isBlank()) return
    val manager = getSystemService(AccessibilityManager::class.java) ?: return
    if (!manager.isEnabled) return
    val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_ANNOUNCEMENT)
    event.text.add(text)
    event.className = "fail.terrible.dev.heidrun.ui.kit.Announcement"
    event.packageName = packageName
    runCatching { manager.sendAccessibilityEvent(event) }
}

/** [tellScreenReader] from a screen. */
@Composable
fun rememberTellScreenReader(): (String) -> Unit {
    val ctx = LocalContext.current
    return remember(ctx) { { text: String -> ctx.tellScreenReader(text) } }
}
