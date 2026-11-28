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

    /**
     * Buttons and text fields left hand-built, because they carry an icon, colours or a picker
     * the kit's don't: no file may gain one. Use KitButton and KitField; when one of these moves
     * to the kit, lower its count.
     */
    private val rawButtons = mapOf(
        "ui/BouncerNetworks.kt" to 1, "ui/ChannelToolsSheet.kt" to 2, "ui/ChatMessagesPane.kt" to 3, "ui/ChatRows.kt" to 1,
        "ui/ComposerDialogs.kt" to 1, "ui/DccTrustedScreen.kt" to 1, "ui/EncryptionDialog.kt" to 2, "ui/IgnoreListScreen.kt" to 1,
        "ui/IrcOpToolsSheet.kt" to 1, "ui/KitButtons.kt" to 3, "ui/KitDialogs.kt" to 3, "ui/KitStructure.kt" to 1,
        "ui/NetworkEditScreen.kt" to 3, "ui/NetworksScreen.kt" to 7, "ui/PermissionsScreen.kt" to 2, "ui/RegistrationDialog.kt" to 1,
        "ui/SettingsAccessibility.kt" to 1, "ui/SettingsAliases.kt" to 1, "ui/SettingsAppearance.kt" to 5, "ui/SettingsIrc.kt" to 1,
        "ui/SettingsParts.kt" to 4, "ui/TransfersScreen.kt" to 2, "ui/WelcomeScreen.kt" to 1, "ui/script/ScriptsScreen.kt" to 2,
    )
    private val rawFields = mapOf(
        "ui/EncryptionDialog.kt" to 4, "ui/FloatingChat.kt" to 1, "ui/KitFields.kt" to 1, "ui/ListScreen.kt" to 2,
        "ui/LogSearchDialog.kt" to 1, "ui/NetworkEditScreen.kt" to 12, "ui/RegistrationDialog.kt" to 3, "ui/SettingsChat.kt" to 1,
        "ui/SettingsIrc.kt" to 3, "ui/SettingsNotifications.kt" to 1, "ui/SettingsParts.kt" to 10, "ui/SettingsPrivacy.kt" to 2,
        "ui/SettingsScreen.kt" to 1, "ui/WelcomeScreen.kt" to 2, "ui/script/ScriptEditor.kt" to 1, "ui/script/ScriptsScreen.kt" to 1,
    )

    private fun atMost(allowed: Map<String, Int>, found: Map<String, Int>): List<String> =
        found.filter { (f, n) -> n > (allowed[f] ?: 0) }.map { (f, n) -> "$f has $n, at most ${allowed[f] ?: 0}" }

    @Test
    fun buttonsAndFieldsAreTheKits() {
        val ui = count(Regex("""(?<![A-Za-z.])(OutlinedButton|TextButton|Button)\(""")).filterKeys { it.startsWith("ui/") }
        val fields = count(Regex("""\bOutlinedTextField\(""")).filterKeys { it.startsWith("ui/") }
        assertEquals(emptyList<String>(), atMost(rawButtons, ui) + atMost(rawFields, fields))
    }

    /** A hand-built field that shows an error gives it to screen readers as the field's own (Modifier.fieldError). */
    @Test
    fun fieldErrorsAreRead() {
        val wrong = mutableListOf<String>()
        ui.walkTopDown().filter { it.isFile && it.extension == "kt" && it.name != "KitFields.kt" }.forEach { f ->
            val text = f.readText()
            Regex("""\bOutlinedTextField\(""").findAll(text).forEach { m ->
                var depth = 0; var end = m.range.last
                for (i in m.range.last until text.length) {
                    if (text[i] == '(') depth++ else if (text[i] == ')') { depth--; if (depth == 0) { end = i; break } }
                }
                val call = text.substring(m.range.first, end)
                if ("isError" in call && "fieldError(" !in call && "error(" !in call.replace("isError", "")) {
                    wrong += f.name + ":" + (text.substring(0, m.range.first).count { it == '\n' } + 1)
                }
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    /** announceForAccessibility is deprecated in Android 16, and some readers ignore it: use LocalFeedback. */
    @Test
    fun noAnnouncements() {
        assertEquals(emptyMap<String, Int>(), count(Regex("""\.announceForAccessibility\(""")))
    }

    /** Screens build buffer keys with bufferKey, not "net::name" by hand. */
    @Test
    fun bufferKeysAreBuiltInOnePlace() {
        val byHand = count(Regex(""""\$\{?\w+(\.\w+)*\}?::\$""")).filterKeys { it.startsWith("ui/") }
        assertEquals(emptyMap<String, Int>(), byHand)
    }
}
