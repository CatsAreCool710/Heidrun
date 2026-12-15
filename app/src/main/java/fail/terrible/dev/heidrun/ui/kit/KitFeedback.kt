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

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

// Telling the user something, and copying for them: each done one way.

/**
 * Tells the user something from a screen, as the view model's feedback does: a snackbar, read as a
 * polite live region, or a toast while Heidrun is in the background. Use it for what isn't
 * already plain on screen, in place of a toast or announceForAccessibility, which Android 16
 * deprecates and readers may ignore.
 */
val LocalFeedback = androidx.compose.runtime.staticCompositionLocalOf<(String) -> Unit> { {} }

/**
 * Where controls at the foot of the screen start, in the window, so the feedback snackbar sits
 * above them rather than over them. Screens mark them with [feedbackAbove].
 */
class FeedbackClearance {
    internal val tops = androidx.compose.runtime.mutableStateMapOf<Any, Float>()

    /** The highest top marked, or null with none on screen. */
    val top: Float? get() = tops.values.minOrNull()
}

val LocalFeedbackClearance = androidx.compose.runtime.staticCompositionLocalOf { FeedbackClearance() }

/**
 * Keeps the feedback snackbar above this, such as a message field and what's under it, or a
 * floating button, while it's on screen.
 */
@androidx.compose.runtime.Composable
fun Modifier.feedbackAbove(): Modifier {
    val clearance = LocalFeedbackClearance.current
    val key = androidx.compose.runtime.remember { Any() }
    androidx.compose.runtime.DisposableEffect(clearance, key) { onDispose { clearance.tops.remove(key) } }
    return onGloballyPositioned { clearance.tops[key] = it.boundsInWindow().top }
}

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
    confirmation: String? = ctx.getString(fail.terrible.dev.heidrun.R.string.copied),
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
    if (confirmation != null && android.os.Build.VERSION.SDK_INT < 33) showToast(ctx, confirmation, long = false)
    return true
}

/**
 * Shows [text] as a toast, which screen readers read too: for feedback while Heidrun is in the
 * background, where no screen of its own can say it, and [copyText]'s confirmation. From the
 * main thread; [ctx] may be the application's.
 */
fun showToast(ctx: android.content.Context, text: String, long: Boolean = true) {
    android.widget.Toast.makeText(ctx, text, if (long) android.widget.Toast.LENGTH_LONG else android.widget.Toast.LENGTH_SHORT).show()
}
