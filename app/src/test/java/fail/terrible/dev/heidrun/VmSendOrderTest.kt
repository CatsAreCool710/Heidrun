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

import org.junit.Assert.assertTrue
import org.junit.Test

/** What's sent, in what order, once flood pacing holds lines back. */
class VmSendOrderTest : VmTest() {
    @Test
    fun whatYouTypeGoesBeforeAScriptsBacklog() {
        // Paced, so the script's lines are still waiting when you type.
        val h = app(profile = { copy(sendPace = SendPace.USUAL) })
        h.join("#c", "bob")
        val key = h.vm.bufKey(h.netId, "#c")
        h.vm.scriptManager.install("chatty.hex", "alias chatty { msg \$chan one | msg \$chan two | msg \$chan three | msg \$chan four | msg \$chan five | msg \$chan six | msg \$chan seven | msg \$chan eight }")
        h.vm.sendInput("/script load chatty", serverKey(h.netId))
        h.waitFor { h.vm.scriptManager.list().first { it.name == "chatty.hex" }.enabled }
        h.vm.sendInput("/chatty", key)
        // The burst goes at once; the rest wait their turn.
        h.waitFor { h.server.pending().any { it == "PRIVMSG #c :one" } }
        h.vm.sendInput("mine", key)
        h.waitFor(40_000) { h.server.pending().any { it == "PRIVMSG #c :eight" } }
        val sent = h.server.pending().filter { it.startsWith("PRIVMSG #c :") }.map { it.substringAfter(":") }
        // Yours goes as soon as pacing lets one go, ahead of the script's lines still waiting.
        assertTrue(sent.toString(), sent.indexOf("mine") < sent.indexOf("seven"))
    }

    @Test
    fun withSendingPaceOffNothingWaits() {
        val h = app(profile = { copy(sendPace = SendPace.OFF) })
        h.join("#c", "bob")
        val key = h.vm.bufKey(h.netId, "#c")
        h.vm.scriptManager.install("chatty.hex", "alias chatty { msg \$chan 1 | msg \$chan 2 | msg \$chan 3 | msg \$chan 4 | msg \$chan 5 | msg \$chan 6 | msg \$chan 7 | msg \$chan 8 }")
        h.vm.sendInput("/script load chatty", serverKey(h.netId))
        h.waitFor { h.vm.scriptManager.list().first { it.name == "chatty.hex" }.enabled }
        val start = System.currentTimeMillis()
        h.vm.sendInput("/chatty", key)
        h.waitFor { h.server.pending().any { it == "PRIVMSG #c :8" } }
        // Paced, the last would wait about 10 seconds.
        assertTrue(System.currentTimeMillis() - start < 5_000)
    }
}
