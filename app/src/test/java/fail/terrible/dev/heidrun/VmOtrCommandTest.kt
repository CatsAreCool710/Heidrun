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

import fail.terrible.dev.heidrun.data.AutoJoinChannel
import org.junit.Assert.assertTrue
import org.junit.Test

/** /otr: only in a private conversation, and what each of its words does there. */
class VmOtrCommandTest : VmTest() {
    private fun withBob() = app(
        network = { channel("#c", "bob") },
        profile = { copy(autoJoin = listOf(AutoJoinChannel("#c"))) },
    ).also { h ->
        h.waitFor { h.buffer("#c") != null }
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.waitFor { h.buffer("bob") != null }
    }

    private fun VmHarness.type(line: String, where: String = "bob") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.newLine(where: String = "bob", after: Int, pred: (String) -> Boolean) =
        waitFor { lines(where).drop(after).any(pred) }

    @Test
    fun notInAChannelOrTheServerBuffer() {
        val h = withBob()
        h.type("/otr start", "#c")
        h.type("/otr start", "*server*")
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.lines("#c").any { it.startsWith("***") })
        assertTrue(h.server.pending().none { "?OTR" in it })
    }

    @Test
    fun startAsksThemForAnOtrConversation() {
        val h = withBob()
        h.type("/otr start")
        h.sent { it.startsWith("PRIVMSG bob :?OTR") }
    }

    @Test
    fun statusGivesYourFingerprint() {
        val h = withBob()
        val before = h.lines("bob").size
        h.type("/otr")
        // OTR fingerprints are 40 hex digits, written in groups of 8.
        h.newLine(after = before) { Regex("[0-9A-Fa-f]{8}( [0-9A-Fa-f]{8}){4}").containsMatchIn(it) }
    }

    @Test
    fun trustingWithNoKeyYetSaysSo() {
        val h = withBob()
        val before = h.lines("bob").size
        h.type("/otr trust")
        h.newLine(after = before) { it.startsWith("***") && "bob" in it }
    }

    @Test
    fun wrongWordsGetTheUsage() {
        val h = withBob()
        for (cmd in listOf("/otr nonsense", "/otr auth", "/otr authq no question mark")) {
            val before = h.lines("bob").size
            h.type(cmd)
            h.newLine(after = before) { it.startsWith("***") && "/otr" in it }
        }
        assertTrue(h.server.pending().none { "?OTR" in it })
    }
}
