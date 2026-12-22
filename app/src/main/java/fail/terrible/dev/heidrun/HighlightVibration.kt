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

package fail.terrible.dev.heidrun

import android.content.Context

/**
 * Vibrate for a highlight, or ([private]) a private message, at [intensity].
 *
 * Top-level rather than a ViewModel member because the push service alerts for the same
 * messages with no ViewModel in the process.
 */
fun vibrateForHighlight(ctx: Context, intensity: VibrateIntensity, private: Boolean = false) {
    highlightVibrated?.invoke(private)
    // The same patterns as the in-app vibrations, so a mention (two knocks and a thud) and a
    // private message (a swirl and two knocks) can be told apart, rather than one plain buzz.
    AppHaptics(ctx).play(
        if (private) AppSound.PRIVATE else AppSound.MENTION,
        HapticType.EFFECTS,
        intensity,
        whenSilent = false,
    )
}

/** Told of each vibration for a mention or private message, for a test that counts them. */
@androidx.annotation.VisibleForTesting
@Volatile
internal var highlightVibrated: ((private: Boolean) -> Unit)? = null

/**
 * Told of each vibration Heidrun starts, for a test that counts them: one of its own patterns by
 * its sound's name, and a notification category's, as Android would have vibrated, as "category".
 */
@androidx.annotation.VisibleForTesting(otherwise = androidx.annotation.VisibleForTesting.PACKAGE_PRIVATE)
@Volatile
internal var vibrationStarted: ((what: String) -> Unit)? = null
