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

import fail.terrible.dev.heidrun.ui.IRC_COMMANDS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every command Heidrun handles itself is in the command hints, so it can be found by typing "/".
 * Commands it doesn't handle go to the server as typed, so a hint for one (/kline) needs no handler.
 */
class CommandHintsTest {

    private val src = File("src/main/java/fail/terrible/dev/heidrun")

    /** The quoted names on the branches of the `when (cmd)` that starts at [start] in [file], at [indent]. */
    private fun branches(file: String, start: String, indent: Int): Set<String> {
        val text = File(src, file).readText().replace("\r\n", "\n")
        val from = text.indexOf(start).also { assertTrue("$start not in $file", it >= 0) }
        val branch = Regex("^" + " ".repeat(indent) + "((?:\"[^\"]+\"(?:,\\s*)?)+)\\s*->", RegexOption.MULTILINE)
        return branch.findAll(text, from).flatMap { m -> Regex("\"([^\"]+)\"").findAll(m.groupValues[1]).map { it.groupValues[1] } }.toSet()
    }

    @Test
    fun everyHandledCommandHasAHint() {
        // Short forms such as /j are default aliases, which show in the hints as aliases.
        val handled = branches("IrcViewModelInput.kt", "        when (cmd) {\n            \"age\"", 12) +
            branches("IrcSlashCommands.kt", "    when (cmd) {", 8)
        assertTrue(handled.size > 100)
        val hinted = IRC_COMMANDS.map { it.name }.toSet()
        assertEquals(emptyList<String>(), handled.filterNot { it in hinted }.sorted())
    }
    /** Server commands hinted without a handler of Heidrun's: they go to the server as typed. */
    private val serverCommands = setOf("accept", "links", "lusers", "map", "silence", "stats", "whowas")

    @Test
    fun everyHintIsACommandThatsHandledOrTheServers() {
        val sources = src.walkTopDown().filter { it.isFile && it.extension == "kt" && it.name != "ChatCommandHints.kt" }
            .joinToString("\n") { it.readText() }
        val dead = IRC_COMMANDS.map { it.name }.distinct()
            .filterNot { it in serverCommands || "\"$it\"" in sources }
        assertEquals(emptyList<String>(), dead.sorted())
    }

    @Test
    fun everyHintedCommandIsInTheCommandsPage() {
        val doc = File("../docs/commands.md").readText()
        val missing = IRC_COMMANDS.map { it.name }.distinct()
            .filterNot { Regex("`/" + Regex.escape(it) + "[ `]").containsMatchIn(doc) }
        assertEquals(emptyList<String>(), missing.sorted())
    }

    /** A usage as written, with `|` unescaped and the spaces around it gone, to compare. */
    private fun usage(u: String) = u.replace("\\|", "|").replace(Regex("\\s*\\|\\s*"), "|").trim()

    @Test
    fun aHintsUsageIsTheCommandsPages() {
        // Where the page gives a command one row, its usage is the hint's: a hint that says an
        // argument is needed, or leaves one out, while the page says otherwise, misleads one of them.
        val doc = File("../docs/commands.md").readText()
        val rows = Regex("^\\| `(/[^`]+)` \\|", RegexOption.MULTILINE).findAll(doc).map { usage(it.groupValues[1]) }
            .groupBy { it.removePrefix("/").substringBefore(' ') }
        // /sysinfo's hint names each part, where the page says "part".
        val summarised = setOf("sysinfo")
        val differ = IRC_COMMANDS.filter { it.usage.startsWith("/") && it.name !in summarised }
            .mapNotNull { c -> rows[c.name]?.singleOrNull()?.takeIf { it != usage(c.usage) }?.let { "${c.usage}  /  $it" } }
        assertEquals(emptyList<String>(), differ)
    }

    @Test
    fun everyCommandsBranchEndsInReturn() {
        // A branch that doesn't return goes on to the send path, which sends the command line to
        // the conversation as a message: /age trust once told the person you trusted it.
        val lines = File(src, "IrcViewModelInput.kt").readText().replace("\r\n", "\n").lines()
        val from = lines.indexOfFirst { it == "        when (cmd) {" }.also { assertTrue(it >= 0) }
        val head = Regex("^ {12}\\S.*->\\s*\\{\\s*$")
        val open = mutableListOf<String>()
        var name: String? = null
        var last = ""
        for (line in lines.drop(from + 1)) {
            if (line == "        }") break
            when {
                name == null && head.matches(line) -> { name = line.trim(); last = "" }
                name != null && line == "            }" -> { if (!last.startsWith("return")) open += name!!; name = null }
                line.isNotBlank() -> last = line.trim()
            }
        }
        assertEquals(emptyList<String>(), open)
    }

    @Test
    fun theOwnCommandsAreTheOnesHandled() {
        // The names an alias can't take: those handled before aliases are looked up.
        assertEquals(branches("IrcViewModelInput.kt", "        when (cmd) {\n            \"age\"", 12), OWN_COMMANDS)
    }

    @Test
    fun noCommandIsHandledTwice() {
        // A command in a set handled first, such as the speech commands, never reaches a branch
        // of its own further down: /lag's report of every network once never ran that way.
        val handled = branches("IrcViewModelInput.kt", "        when (cmd) {\n            \"age\"", 12)
        assertEquals(emptyList<String>(), (SPEECH_COMMANDS + LINK_COMMANDS).filter { it in handled }.sorted())
    }
}
