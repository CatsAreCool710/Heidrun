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


package com.boxlabs.hexdroid

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Dialogs and switch rows come from the accessibility kit (KitDialogs.kt, KitRows.kt), so each
 * has the same button order, focus, errors and spoken state. A hand-built one fails here; the few
 * that can't be the kit's are listed, each with why. See docs/accessibility-kit.md.
 */
class AccessibilityKitTest {

    private val ui = File("src/main/java/com/boxlabs/hexdroid")

    /** Files that may build their own, how many, and why. */
    private val dialogs = mapOf(
        "ui/KitDialogs.kt" to 2,           // the kit's own
        "ui/ComposerDialogs.kt" to 1,      // the paste guard: its choices are its content, and Cancel waits while uploading
        "ui/EncryptionDialog.kt" to 1,     // a control panel whose button row changes with the scheme
        "ui/KeyCaptureDialog.kt" to 1,     // its content takes every key pressed
        "ui/RegistrationDialog.kt" to 1,   // a flow whose buttons change at each step
    )
    private val toggles = mapOf(
        "ui/KitRows.kt" to 2,              // the kit's own
        "ui/ChannelToolsSheet.kt" to 1,    // channel modes: show the mode letter and a pending state
        "ui/NetworksScreen.kt" to 1,       // the compact switches side by side on a network's row
        "ui/script/ScriptsScreen.kt" to 1, // a script's row: its name, badges and status
    )

    private fun count(pattern: Regex): Map<String, Int> =
        ui.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .associate { it.relativeTo(ui).invariantSeparatorsPath to pattern.findAll(it.readText()).count() }
            .filterValues { it > 0 }

    @Test
    fun dialogsAreTheKits() {
        assertEquals(dialogs, count(Regex("""\bAlertDialog\(""")))
    }

    @Test
    fun switchRowsAreTheKits() {
        assertEquals(toggles, count(Regex("""\.toggleable\(""")))
    }
}
