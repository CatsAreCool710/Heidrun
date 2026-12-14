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
import org.junit.Assert.assertTrue
import org.junit.Test

/** /msg to several targets at once. */
class VmMsgTargetsTest : VmTest() {

    @Test
    fun anEncryptedTargetAmongSeveralGetsNoPlaintext() {
        val h = app()
        h.join("#c", "alice")
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "a long enough passphrase")
        h.vm.sendInput("/msg bob,#c hi", serverKey(h.netId))
        // The plain one still gets it; the keyed one gets it encrypted.
        h.sent { it == "PRIVMSG bob :hi" }
        h.sent { it.startsWith("PRIVMSG #c :+OK ") }
        val sent = h.server.pending()
        assertTrue(sent.toString(), sent.none { it.startsWith("PRIVMSG bob,#c") || it.startsWith("PRIVMSG #c,bob") || it == "PRIVMSG #c :hi" })
    }

    @Test
    fun plainTargetsStillGoTogether() {
        val h = app()
        h.vm.sendInput("/msg bob,carol hi", serverKey(h.netId))
        h.sent { it == "PRIVMSG bob,carol :hi" }
    }

    private val longText = (1..150).joinToString(" ") { "word$it" }

    /** The texts sent with [prefix], once they add up to as much as [longText]. */
    private fun VmHarness.pieces(prefix: String): List<String> {
        fun all() = server.pending().filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }
        waitFor { all().joinToString(" ").length >= longText.length }
        return all()
    }

    private fun VmHarness.checkPieces(prefix: String, target: String) {
        val parts = pieces(prefix)
        assertTrue("${parts.size} parts", parts.size >= 2)
        for (p in parts) assertTrue("${p.toByteArray().size} bytes", p.toByteArray(Charsets.UTF_8).size <= vm.outgoingByteBudget(netId, target))
        assertEquals(longText, parts.joinToString(" "))
    }

    @Test
    fun aLongMsgIsSplitToFitALine() {
        val h = app(profile = { copy(sendPace = SendPace.OFF) })
        h.vm.sendInput("/msg bob $longText", serverKey(h.netId))
        h.checkPieces("PRIVMSG bob :", "bob")
    }

    @Test
    fun aLongNoticeIsSplitToFitALine() {
        val h = app(profile = { copy(sendPace = SendPace.OFF) })
        h.vm.sendInput("/notice bob $longText", serverKey(h.netId))
        h.checkPieces("NOTICE bob :", "bob")
    }

    @Test
    fun aLongAmsgIsSplitToFitALine() {
        val h = app(profile = { copy(sendPace = SendPace.OFF) })
        h.join("#c", "alice")
        h.vm.sendInput("/amsg $longText", serverKey(h.netId))
        h.checkPieces("PRIVMSG #c :", "#c")
    }

    @Test
    fun aLongMsgWithAKeyIsSplitSoEachPieceStillFits() {
        val h = app(profile = { copy(sendPace = SendPace.OFF) })
        h.join("#c", "alice")
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "a long enough passphrase")
        h.vm.sendInput("/msg #c $longText", serverKey(h.netId))
        // Each piece encrypted on its own, and short enough that the server, adding our prefix,
        // passes it on whole: a cut ciphertext doesn't decrypt at all.
        h.waitFor { h.server.pending().count { it.startsWith("PRIVMSG #c :+OK ") } >= 2 }
        val nick = h.vm.state.value.connections[h.netId]?.myNick.orEmpty()
        val prefix = 1 + nick.length + 1 + 10 + 1 + 63 + 1
        for (line in h.server.pending().filter { it.startsWith("PRIVMSG #c :") }) {
            assertTrue(line, line.startsWith("PRIVMSG #c :+OK "))
            assertTrue("${line.length} long", prefix + line.toByteArray(Charsets.UTF_8).size + 2 <= 512)
        }
    }
}
