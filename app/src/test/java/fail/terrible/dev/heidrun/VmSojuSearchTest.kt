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

/**
 * Searching your logs searches a soju that keeps history too (soju.im/search), as its spec
 * words it: one SEARCH per conversation, answered with a soju.im/search batch.
 */
class VmSojuSearchTest : VmTest() {
    private fun soju() = app(
        caps = "echo-message batch server-time message-tags soju.im/search soju.im/bouncer-networks",
        welcome = DEFAULT_WELCOME.map { if (" 005 " in it) ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ BOUNCER_NETID=1 :are supported" else it },
        profile = { copy(isBouncer = true, bouncerKind = BouncerKind.SOJU) },
    ).also { h ->
        h.hear(":me!u@h JOIN #c")
        h.waitFor { h.buffer("#c") != null }
    }

    @Test
    fun theBouncersHitsAreAddedWhenTheyMatchTheWholeSearch() {
        val h = soju()
        h.vm.searchLogs("greetings world", LogSearchScope.BUFFER, h.vm.bufKey(h.netId, "#c"))
        // soju matches one text, so it's sent the longest word, and each hit is checked here.
        val sent = h.sent { it.startsWith("SEARCH ") }
        assertTrue(sent, sent.startsWith("SEARCH in=#c;text=greetings"))
        h.server.send(":srv BATCH +s soju.im/search")
        h.server.send("@batch=s;time=2026-01-02T03:04:05.000Z;msgid=x1 :bob!b@h PRIVMSG #c :greetings, world")
        h.server.send("@batch=s;time=2026-01-02T03:04:06.000Z;msgid=x2 :bob!b@h PRIVMSG #c :greetings only")
        h.server.send(":srv BATCH -s")
        h.waitFor { h.vm.logSearch.value.serverSearched == 1 }
        val hits = h.vm.logSearch.value.hits
        assertEquals(hits.toString(), listOf("x1"), hits.map { it.msgId })
        assertTrue(hits.all { it.fromServer && "greetings, world" in it.line })
    }
}
