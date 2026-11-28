/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun.ui.tour

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Rect

@Stable
class TourRegistry {
    val targets: SnapshotStateMap<TourTarget, Rect> = mutableStateMapOf()
}

/**
 * Provide this at the top of the UI tree so any screen can register highlight rects.
 */
val LocalTourRegistry = staticCompositionLocalOf<TourRegistry?> { null }

/**
 * Something the user did in the app that a tour step can wait for, as in SandFly's tutorial:
 * the step asks for it, and goes on once it's done.
 */
enum class TourEvent { DRAWER_OPENED, DRAWER_CLOSED, OVERFLOW_OPENED, OVERFLOW_CLOSED, INPUT_TYPED }

/** Where screens tell the tour what the user did. Nothing listens while no tour runs. */
val LocalTourEvents = staticCompositionLocalOf<(TourEvent) -> Unit> { {} }
