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

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Dialogs and switch rows come from the accessibility kit (KitDialogs.kt, KitRows.kt), so each
 * has the same button order, focus, errors and spoken state. A hand-built one fails here; the few
 * that can't be the kit's are listed, each with why. See dev-docs/accessibility-kit.md.
 */
class AccessibilityKitTest {

    private val ui = File("src/main/java/fail/terrible/dev/heidrun")

    /** Files that may build their own, how many, and why. */
    private val dialogs = mapOf(
        "ui/kit/KitDialogs.kt" to 3, // the kit's own: KitDialog, InfoDialog, ChoiceDialog
        // Full-screen pages in a window of their own, with a back button and a heading, not a
        // question with buttons to answer it, which is what KitDialog is.
        "ui/LogSearchDialog.kt" to 1, // searching the logs and history
        "ui/script/ScriptViewHost.kt" to 1, // a script's own screen, immersive and always dark
    )
    private val toggles = mapOf(
        "ui/kit/KitRows.kt" to 2, // the kit's own
    )

    private fun count(pattern: Regex): Map<String, Int> =
        ui.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .associate { it.relativeTo(ui).invariantSeparatorsPath to pattern.findAll(it.readText()).count() }
            .filterValues { it > 0 }

    /** Material's and Compose's own, fully qualified or not. */
    private fun material(names: String, packages: String = "material3") =
        Regex("""(?<![A-Za-z.])(?:androidx\.compose\.(?:$packages)\.)?($names)\(""")

    @Test
    fun dialogsAreTheKits() {
        assertEquals(dialogs, count(material("AlertDialog|BasicAlertDialog|Dialog|DatePickerDialog|TimePickerDialog|Popup", "material3|ui\\.window")))
    }

    @Test
    fun switchRowsAreTheKits() {
        assertEquals(toggles, count(Regex("""\.toggleable\(""")))
    }

    /**
     * A switch, box or radio button shows the state of a kit row or menu item it's in: SwitchRow,
     * CheckRow, RadioGroup or CheckMenuItem, which read the state, label and description as one.
     */
    @Test
    fun switchesAndBoxesAreInTheKitsRows() {
        assertEquals(
            mapOf("ui/kit/KitRows.kt" to 3, "ui/kit/KitDropdown.kt" to 1),
            count(material("Switch|Checkbox|TriStateCheckbox|RadioButton")),
        )
    }

    /**
     * Buttons and text fields left hand-built, because they carry an icon, colours or a picker
     * the kit's don't: no file may gain one. Use KitButton and KitField; when one of these moves
     * to the kit, lower its count.
     */
    private val rawButtons = mapOf(
        "ui/kit/KitButtons.kt" to 5, "ui/kit/KitDialogs.kt" to 4, // the kit's own
        // Add network, floating over the list as Android's main action on a screen does.
        "ui/NetworksScreen.kt" to 1,
    )
    private val rawFields = mapOf(
        "ui/kit/KitFields.kt" to 1, "ui/kit/KitRows.kt" to 1, // the kit's own
        // The script editor's code: monospaced, unframed, with line numbers beside it.
        "ui/script/ScriptEditor.kt" to 1,
    )

    private fun atMost(allowed: Map<String, Int>, found: Map<String, Int>): List<String> =
        found.filter { (f, n) -> n > (allowed[f] ?: 0) }.map { (f, n) -> "$f has $n, at most ${allowed[f] ?: 0}" }

    @Test
    fun buttonsAndFieldsAreTheKits() {
        val ui = count(material(
            "OutlinedButton|TextButton|Button|FilledTonalButton|ElevatedButton|" +
                "FloatingActionButton|SmallFloatingActionButton|LargeFloatingActionButton|ExtendedFloatingActionButton",
        )).filterKeys { it.startsWith("ui/") }
        val fields = count(material(
            "OutlinedTextField|TextField|BasicTextField|OutlinedSecureTextField|SecureTextField|BasicSecureTextField",
            "material3|foundation\\.text",
        )).filterKeys { it.startsWith("ui/") }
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

    /**
     * Every drop-down is the kit's ChoicePicker, so each opens, reads and shows its choice the one
     * way, rather than a button and a menu of choices. Menus of actions are MenuButton's and
     * ActionsMenuButton's, and the chat's top bar's, opened by its own buttons with opensMenu.
     */
    @Test
    fun dropDownsAreTheKits() {
        assertEquals(mapOf("ui/kit/KitRows.kt" to 1), count(Regex("""ExposedDropdownMenuBox\(""")))
        assertEquals(mapOf("ui/kit/KitStructure.kt" to 2, "ui/ChatTopBar.kt" to 2), count(material("DropdownMenu")))
    }

    /**
     * Every chip to choose is the kit's KitChip, so the chosen one has a tick, not only its fill.
     * The formatting panel's chips have a mark of their own, and the list's sort chip an arrow.
     */
    @Test
    fun chipsAreTheKits() {
        assertEquals(
            mapOf("ui/kit/KitChip.kt" to 1, "ui/TextFormattingPanel.kt" to 4, "ui/ListScreen.kt" to 1),
            count(Regex("""\bFilterChip\(""")),
        )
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
