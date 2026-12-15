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

package fail.terrible.dev.heidrun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What you type: long lines split to fit, aliases, and a paste of many lines held to ask first. */
class VmTypingTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))
    /** As typed in the box, where the paste guard applies. */
    private fun VmHarness.typeInBox(text: String, where: String = "#c") = vm.sendUserInput(text, vm.bufKey(netId, where))
    /** Sending pace off: every piece goes at once, rather than over the seconds flood control takes. */
    private fun unpaced() = app(profile = { copy(sendPace = SendPace.OFF) })

    /** The texts of the PRIVMSGs to [target] sent so far, once [count] have been. */
    private fun VmHarness.sentTexts(target: String, count: Int): List<String> {
        val prefix = "PRIVMSG $target :"
        waitFor { server.pending().count { it.startsWith(prefix) } >= count }
        return server.pending().filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }
    }

    private fun VmHarness.budget(target: String) = vm.outgoingByteBudget(netId, target)

    private fun VmHarness.checkSplit(text: String, rejoin: (List<String>) -> String) {
        type(text)
        fun all() = server.pending().filter { it.startsWith("PRIVMSG #c :") }.map { it.removePrefix("PRIVMSG #c :") }
        // Every piece sent, once they add up to as much as was typed.
        waitFor { rejoin(all()).length >= text.length }
        val all = all()
        assertTrue("${all.size} parts", all.size >= 2)
        for (p in all) {
            assertTrue("${p.toByteArray().size} bytes", p.toByteArray(Charsets.UTF_8).size <= budget("#c"))
            // And, not taking the app's word for its budget, within an IRC line as passed on.
            assertTrue("${relayedBytes("PRIVMSG #c :$p")} bytes relayed", relayedBytes("PRIVMSG #c :$p") <= 512)
            assertFalse("broken character in $p", '�' in p)
        }
        assertEquals(text, rejoin(all))
        assertEquals(emptyList<String>(), server.overlong)
    }

    @Test
    fun aLongLineSplitsBetweenWordsAndLosesNone() {
        val h = unpaced()
        h.join("#c", "me", "bob")
        val text = (1..150).joinToString(" ") { "word$it" }
        h.checkSplit(text) { it.joinToString(" ") }
    }

    @Test
    fun accentedLettersAreNeverCutInHalf() {
        val h = unpaced()
        h.join("#c", "me", "bob")
        h.checkSplit("ü".repeat(700)) { it.joinToString("") }
    }

    @Test
    fun emojiAreNeverCutInHalf() {
        val h = unpaced()
        h.join("#c", "me", "bob")
        h.checkSplit("🦋".repeat(300)) { it.joinToString("") }
    }

    @Test
    fun aLongActionSplitsIntoActions() {
        val h = unpaced()
        h.join("#c", "me", "bob")
        val text = (1..150).joinToString(" ") { "dances$it" }
        h.type("/me $text")
        fun actions() = h.server.pending().filter { it.startsWith("PRIVMSG #c :\u0001ACTION") }.map { it.removePrefix("PRIVMSG #c :") }
        // Every piece, once they add up to the whole.
        h.waitFor { actions().sumOf { it.length - 9 } + actions().size - 1 >= text.length }
        val parts = actions()
        assertTrue(parts.all { it.startsWith("\u0001ACTION ") && it.endsWith("\u0001") })
        assertEquals(text, parts.joinToString(" ") { it.removePrefix("\u0001ACTION ").removeSuffix("\u0001") })
        // Each fits once the server adds who it's from.
        assertTrue(parts.all { it.toByteArray().size <= h.budget("#c") })
        assertTrue(parts.all { h.relayedBytes("PRIVMSG #c :$it") <= 512 })
        assertEquals(emptyList<String>(), h.server.overlong)
    }

    @Test
    fun aliasesTakeTheirArguments() {
        val h = app {
            copy(commandAliases = mapOf(
                "tell" to "/msg \$1 \$2-",
                "here" to "/say I'm in \$chan as \$nick",
                "greet" to "/say hi all",
                "cost" to "/say that's \$\$5",
            ))
        }
        h.join("#c", "me", "bob")
        h.type("/tell bob see you soon")
        h.sent { it == "PRIVMSG bob :see you soon" }
        h.type("/here")
        h.sent { it == "PRIVMSG #c :I'm in #c as me" }
        // No arguments in the alias: what's typed after it goes on the end.
        h.type("/greet and welcome")
        h.sent { it == "PRIVMSG #c :hi all and welcome" }
        h.type("/cost")
        h.sent { it == "PRIVMSG #c :that's \$5" }
    }

    @Test
    fun aMissingArgumentIsLeftEmpty() {
        val h = app { copy(commandAliases = mapOf("tell" to "/msg \$1 \$2-")) }
        h.join("#c", "me", "bob")
        h.type("/tell bob")
        h.type("after")
        h.sent { it == "PRIVMSG #c :after" }
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("PRIVMSG bob") && it.length > "PRIVMSG bob :".length })
    }

    @Test
    fun manyLinesAreHeldUntilYouChoose() {
        val h = unpaced()
        h.join("#c", "me", "bob")
        val paste = (1..8).joinToString("\n") { "line $it" }
        h.typeInBox(paste)
        h.waitFor { h.vm.state.value.pasteGuard != null }
        assertEquals(8, h.vm.state.value.pasteGuard!!.lines)
        assertTrue(h.server.pending().none { it.startsWith("PRIVMSG #c") })
        h.vm.resolvePasteGuard(PasteChoice.SEND_LINES)
        val sent = h.sentTexts("#c", 8)
        assertEquals((1..8).map { "line $it" }, sent)
    }

    @Test
    fun aPasteCanGoAsOneLine() {
        val h = app()
        h.join("#c", "me", "bob")
        h.typeInBox((1..8).joinToString("\n") { "  part $it  " })
        h.waitFor { h.vm.state.value.pasteGuard != null }
        h.vm.resolvePasteGuard(PasteChoice.ONE_LINE)
        h.sent { it == "PRIVMSG #c :" + (1..8).joinToString(" ") { "part $it" } }
    }

    @Test
    fun aSlashLineInsideAPasteIsSentAsText() {
        val h = app()
        h.join("#c", "me", "bob")
        h.typeInBox((listOf("line 0", "/quit bye") + (1..7).map { "line $it" }).joinToString("\n"))
        h.waitFor { h.vm.state.value.pasteGuard != null }
        h.vm.resolvePasteGuard(PasteChoice.SEND_LINES)
        h.sent { it == "PRIVMSG #c :/quit bye" }
        assertTrue(h.server.pending().none { it.startsWith("QUIT") })
    }

    @Test
    fun aPasteStartingWithACommandIsHeldAndSentAsText() {
        val h = unpaced()
        h.join("#c", "me", "bob")
        h.typeInBox((listOf("/quit bye") + (1..7).map { "line $it" }).joinToString("\n"))
        h.waitFor { h.vm.state.value.pasteGuard != null }
        assertEquals(8, h.vm.state.value.pasteGuard!!.lines)
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("QUIT") || it.startsWith("PRIVMSG #c") })
        h.vm.resolvePasteGuard(PasteChoice.SEND_LINES)
        assertEquals(listOf("/quit bye") + (1..7).map { "line $it" }, h.sentTexts("#c", 8))
        assertTrue(h.server.pending().none { it.startsWith("QUIT") })
    }

    @Test
    fun aCommandWithAFewLinesAfterItStillRuns() {
        val h = app()
        h.join("#c", "me", "bob")
        h.typeInBox("/me waves\nhello")
        h.sent { it == "PRIVMSG #c :\u0001ACTION waves\u0001" }
        h.sent { it == "PRIVMSG #c :hello" }
    }

    @Test
    fun cancellingAPasteSendsNothingAndGivesItBack() {
        val h = app()
        h.join("#c", "me", "bob")
        h.typeInBox((1..8).joinToString("\n") { "line $it" })
        h.waitFor { h.vm.state.value.pasteGuard != null }
        h.vm.resolvePasteGuard(PasteChoice.CANCEL)
        h.waitFor { h.vm.state.value.pasteGuard == null }
        h.hear(":srv NOTICE me :after")
        assertTrue(h.server.pending().none { it.startsWith("PRIVMSG #c") })
    }

    @Test
    fun spacesAtTheStartAreSentAsTyped() {
        val h = app()
        h.join("#c", "me", "bob")
        h.typeInBox("    indented  ")
        h.sent { it == "PRIVMSG #c :    indented" }
        h.typeInBox("if x:\n    y()\nz")
        assertEquals(listOf("    indented", "if x:", "    y()", "z"), h.sentTexts("#c", 4))
    }

    @Test
    fun aSpaceBeforeASlashMakesItText() {
        val h = app()
        h.join("#c", "me", "bob")
        h.typeInBox(" /quit bye")
        h.sent { it == "PRIVMSG #c : /quit bye" }
        assertTrue(h.server.pending().none { it.startsWith("QUIT") })
    }

    @Test
    fun sayAndMeKeepSpacesAtTheStartOfTheirText() {
        val h = app()
        h.join("#c", "me", "bob")
        // One space ends the command's name; any more are the text's own, as typed.
        h.typeInBox("/say    indented")
        h.sent { it == "PRIVMSG #c :   indented" }
        h.typeInBox("/me  waves")
        h.sent { it == "PRIVMSG #c :\u0001ACTION  waves\u0001" }
    }

    @Test
    fun blankLinesBeforeACommandDontStopIt() {
        val h = app()
        h.join("#c", "me", "bob")
        h.typeInBox("\n  \n/me waves  ")
        h.sent { it == "PRIVMSG #c :\u0001ACTION waves\u0001" }
    }

    @Test
    fun aLongIndentedLineKeepsItsIndent() {
        val h = unpaced()
        h.join("#c", "me", "bob")
        val text = "    " + (1..150).joinToString(" ") { "word$it" }
        h.checkSplit(text) { it.joinToString(" ") }
    }

    @Test
    fun aFewLinesGoWithoutAsking() {
        val h = app()
        h.join("#c", "me", "bob")
        h.typeInBox("one\ntwo\nthree")
        assertEquals(listOf("one", "two", "three"), h.sentTexts("#c", 3))
        assertEquals(null, h.vm.state.value.pasteGuard)
    }
}
