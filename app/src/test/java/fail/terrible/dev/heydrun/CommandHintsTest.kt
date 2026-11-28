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


package fail.terrible.dev.heydrun

import fail.terrible.dev.heydrun.ui.IRC_COMMANDS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every command Heydrun handles itself is in the command hints, so it can be found by typing "/".
 * Commands it doesn't handle go to the server as typed, so a hint for one (/kline) needs no handler.
 */
class CommandHintsTest {

    private val src = File("src/main/java/fail/terrible/dev/heydrun")

    /** The quoted names on the branches of the `when (cmd)` that starts at [start] in [file], at [indent]. */
    private fun branches(file: String, start: String, indent: Int): Set<String> {
        val text = File(src, file).readText().replace("\r\n", "\n")
        val from = text.indexOf(start).also { assertTrue("$start not in $file", it >= 0) }
        val branch = Regex("^" + " ".repeat(indent) + "((?:\"[^\"]+\"(?:,\\s*)?)+)\\s*->", RegexOption.MULTILINE)
        return branch.findAll(text, from).flatMap { m -> Regex("\"([^\"]+)\"").findAll(m.groupValues[1]).map { it.groupValues[1] } }.toSet()
    }

    @Test
    fun everyHandledCommandHasAHint() {
        val handled = branches("IrcViewModelInput.kt", "        when (cmd) {\n            \"age\"", 12) +
            branches("IrcSlashCommands.kt", "    when (cmd) {", 8) +
            // irssi's short forms, turned into the long ones before either.
            setOf("j", "q", "wc", "win", "w")
        assertTrue(handled.size > 100)
        val hinted = IRC_COMMANDS.map { it.name }.toSet()
        assertEquals(emptyList<String>(), handled.filterNot { it in hinted }.sorted())
    }
}
