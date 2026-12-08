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
import org.junit.Test

/** Dropping lines still waiting to go out, as a closed game's backlog is. */
class IrcOutboundPurgeTest {
    @Test
    fun aLineWaitingOutItsPaceIsDroppedToo() {
        val t = IrcTestHarness("echo-message", configure = { it.copy(isBouncer = false, sendPace = SendPace.CAREFUL) })
        try {
            t.run { for (n in 1..3) t.client.sendRaw("PRIVMSG #g :AGE MSG $n") }
            // The first goes at once; the writer then holds the second while it waits out its pace.
            t.server.expect { it == "PRIVMSG #g :AGE MSG 1" }
            Thread.sleep(200)
            t.client.purgeOutbound { it.startsWith("PRIVMSG #g :") }
            t.run { t.client.sendRaw("PRIVMSG #c :after") }
            // Every line up to it, as expect takes the ones it passes.
            val sent = mutableListOf<String>()
            t.server.expect { sent += it; it == "PRIVMSG #c :after" }
            assertFalse(sent.toString(), "PRIVMSG #g :AGE MSG 2" in sent || "PRIVMSG #g :AGE MSG 3" in sent)
        } finally {
            t.close()
        }
    }

    @Test
    fun whatMatchesIsDroppedAndTheRestGoesInOrder() {
        // Paced, so most of what's queued is still waiting when it's purged: the slowest pace, so
        // even a test thread held up for seconds purges before the 7th line's turn.
        val t = IrcTestHarness("echo-message batch", configure = { it.copy(isBouncer = false, sendPace = SendPace.CAREFUL) })
        try {
            t.run {
                for (n in 1..6) t.client.sendRaw("PRIVMSG #g :AGE MSG $n")
                t.client.sendRaw("PRIVMSG #h :AGE MSG keep")
                // A batch goes whole or not at all.
                t.client.sendRawAtomic(listOf("PRIVMSG #g :AGE MSG in a batch", "PRIVMSG #h :AGE MSG in a batch"))
                for (n in 7..8) t.client.sendRaw("PRIVMSG #g :AGE MSG $n")
                t.client.sendBackground("PRIVMSG #g :AGE MSG later")
            }
            t.client.purgeOutbound { it.startsWith("PRIVMSG #g :") }
            t.run {
                t.client.sendRaw("PRIVMSG #c :after")
                t.client.sendBackground("PRIVMSG #z :end")
            }
            val deadline = System.currentTimeMillis() + 4 * TEST_TIMEOUT_MS
            while ("PRIVMSG #z :end" !in t.server.pending()) {
                check(System.currentTimeMillis() < deadline) { t.server.pending().toString() }
                Thread.sleep(20)
            }
            val sent = t.server.pending().filter { it.startsWith("PRIVMSG") }
            for (gone in listOf("PRIVMSG #g :AGE MSG 7", "PRIVMSG #g :AGE MSG 8", "PRIVMSG #g :AGE MSG later")) {
                assertFalse(sent.toString(), gone in sent)
            }
            assertEquals(
                listOf("PRIVMSG #h :AGE MSG keep", "PRIVMSG #g :AGE MSG in a batch", "PRIVMSG #h :AGE MSG in a batch", "PRIVMSG #c :after", "PRIVMSG #z :end"),
                sent.filterNot { it.startsWith("PRIVMSG #g :AGE MSG ") && it.last().isDigit() },
            )
        } finally {
            t.close()
        }
    }
}
