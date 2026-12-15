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

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** Quit, part and CTCP messages reach the server, their variables filled in. */
class QuitPartMessageTest {

    private val harnesses = mutableListOf<IrcTestHarness>()

    @After
    fun closeAll() = harnesses.forEach { it.close() }

    private fun harness(configure: (IrcConfig) -> IrcConfig = { it }) =
        IrcTestHarness("echo-message", configure = configure).also {
            it.client.deviceVars = { name -> if (name == "model") "SM-F776U1" else null }
            harnesses += it
        }

    @Test
    fun theQuitMessageIsSentWithItsVariables() {
        val h = harness()
        h.run { h.client.disconnect("Heidrun v\$J on a \$model") }
        assertEquals("QUIT :Heidrun v${BuildConfig.VERSION_NAME} on a SM-F776U1", h.server.expect { it.startsWith("QUIT") })
    }

    @Test
    fun theQuitGoesAheadOfLinesWaitingOutTheirPace() {
        val h = harness { it.copy(isBouncer = false, sendPace = SendPace.CAREFUL) }
        // The first goes at once; the rest wait seconds for their turn.
        h.run { for (n in 1..3) h.client.sendRaw("PRIVMSG #c :line $n") }
        h.server.expect { it == "PRIVMSG #c :line 1" }
        h.run { h.client.disconnect("bye") }
        assertEquals("QUIT :bye", h.server.expect { it.startsWith("QUIT") })
    }

    @Test
    fun aQuitAloneIsBareEvenWithLinesWaiting() {
        val h = harness { it.copy(isBouncer = false, sendPace = SendPace.CAREFUL) }
        h.run { for (n in 1..3) h.client.sendRaw("PRIVMSG #c :line $n") }
        h.server.expect { it == "PRIVMSG #c :line 1" }
        h.run { h.client.handleSlashCommand("quit", "*server*") }
        assertEquals("QUIT", h.server.expect { it.startsWith("QUIT") })
    }

    @Test
    fun aQuitTypedWithAReasonSendsItAsTyped() {
        val h = harness()
        h.run { h.client.handleSlashCommand("quit off to bed, \$N", "*server*") }
        assertEquals("QUIT :off to bed, \$N", h.server.expect { it.startsWith("QUIT") })
    }

    @Test
    fun partWithoutAReasonSendsThePartMessage() {
        val h = harness { it.copy(partMessage = "Leaving from a \$model") }
        h.run { h.client.handleSlashCommand("part #a", "#a") }
        assertEquals("PART #a :Leaving from a SM-F776U1", h.server.expect { it.startsWith("PART") })
        h.run { h.client.handleSlashCommand("part #b see you", "#b") }
        assertEquals("PART #b :see you", h.server.expect { it.startsWith("PART #b") })
    }

    @Test
    fun aVersionReplyHasItsVariablesFilledIn() {
        val h = harness { it.copy(ctcpVersionReply = "Heidrun v\$J on a \$model") }
        h.server.send(":bob!u@h PRIVMSG me :\u0001VERSION\u0001")
        assertEquals(
            "NOTICE bob :\u0001VERSION Heidrun v${BuildConfig.VERSION_NAME} on a SM-F776U1\u0001",
            h.server.expect { it.startsWith("NOTICE bob") },
        )
    }
}
