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

package fail.terrible.dev.heidrun.ui

import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat

/**
 * Whether the screen reader's focus is inside [area], given in [view]'s window: Compose says
 * which of [view]'s items has it, and where it is on screen. False with no screen reader on, or
 * with its focus outside [view].
 */
internal fun screenReaderFocusIsIn(view: View, area: Rect): Boolean {
    val manager = view.context.getSystemService(AccessibilityManager::class.java) ?: return false
    if (!manager.isEnabled) return false
    val provider = ViewCompat.getAccessibilityNodeProvider(view) ?: return false
    val node = runCatching { provider.findFocus(AccessibilityNodeInfoCompat.FOCUS_ACCESSIBILITY) }.getOrNull()
        ?: return false
    if (!node.isAccessibilityFocused) return false
    val onScreen = android.graphics.Rect().also { node.getBoundsInScreen(it) }
    val origin = IntArray(2).also { view.getLocationOnScreen(it) }
    return area.contains(Offset(onScreen.exactCenterX() - origin[0], onScreen.exactCenterY() - origin[1]))
}
