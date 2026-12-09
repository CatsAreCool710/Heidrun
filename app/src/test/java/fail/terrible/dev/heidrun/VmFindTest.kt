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

import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Finding lines: Find in conversation, /lastlog; the links collected; and the notify list. */
class VmFindTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "*server*") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.said(text: String, where: String = "*server*") = lines(where).any { text in it }

    @Test
    fun findGoesToTheNewestMatchAndFindsNamesToo() {
        val h = app()
        h.join("#c", "me", "bob", "carol")
        h.hear(":bob!b@h PRIVMSG #c :I like Pizza")
        h.hear(":carol!c@h PRIVMSG #c :something else")
        h.hear(":bob!b@h PRIVMSG #c :more pizza please")
        val key = h.vm.bufKey(h.netId, "#c")
        h.vm.startFind(key, "PIZZA")
        h.waitFor { h.vm.state.value.findOverlay != null }
        val f = h.vm.state.value.findOverlay!!
        assertEquals(2, f.matchIds.size)
        assertEquals(f.matchIds.lastIndex, f.currentIndex)
        // A nick finds what they said.
        h.vm.startFind(key, "carol")
        h.waitFor { h.vm.state.value.findOverlay?.query == "carol" }
        assertEquals(1, h.vm.state.value.findOverlay!!.matchIds.size)
    }

    @Test
    fun steppingMovesAndPastTheNewestSaysSo() {
        val h = app()
        h.join("#c", "me", "bob")
        h.hear(":bob!b@h PRIVMSG #c :one pizza")
        h.hear(":bob!b@h PRIVMSG #c :two pizza")
        h.vm.startFind(h.vm.bufKey(h.netId, "#c"), "pizza")
        h.waitFor { h.vm.state.value.findOverlay?.matchIds?.size == 2 }
        val said = java.util.concurrent.CopyOnWriteArrayList<String>()
        val listening = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            h.vm.feedbackMessages.collect { said += it }
        }
        h.vm.findNavigate(-1)
        assertEquals(0, h.vm.state.value.findOverlay!!.currentIndex)
        h.vm.findNavigate(1)
        assertEquals(1, h.vm.state.value.findOverlay!!.currentIndex)
        h.vm.findNavigate(1)
        h.waitFor { h.ctx.getString(R.string.find_last_match) in said }
        assertEquals(1, h.vm.state.value.findOverlay!!.currentIndex)
        listening.cancel()
    }

    @Test
    fun findingNothingSaysSo() {
        val h = app()
        h.join("#c", "me", "bob")
        h.hear(":bob!b@h PRIVMSG #c :hello")
        h.vm.startFind(h.vm.bufKey(h.netId, "#c"), "zebra")
        h.waitFor { h.said("zebra", "#c") && h.lines("#c").last().startsWith("***") }
    }

    @Test
    fun anEmptyFindFindsMentions() {
        val h = app()
        h.join("#c", "me", "bob")
        h.hear(":bob!b@h PRIVMSG #c :me: are you there")
        h.hear(":bob!b@h PRIVMSG #c :not to you")
        h.vm.startFind(h.vm.bufKey(h.netId, "#c"), "")
        h.waitFor { h.vm.state.value.findOverlay != null }
        assertEquals(1, h.vm.state.value.findOverlay!!.matchIds.size)
    }

    @Test
    fun lastlogListsCountsAndLimits() {
        val h = app()
        h.join("#c", "me", "bob")
        for (i in 1..5) h.hear(":bob!b@h PRIVMSG #c :apple number $i")
        h.hear(":bob!b@h PRIVMSG #c :banana")
        h.type("/lastlog -count apple", "#c")
        h.waitFor { h.said("5", "#c") && h.lines("#c").last().startsWith("***") }
        h.type("/lastlog apple 2", "#c")
        h.waitFor { h.said("apple number 5", "#c") && h.lines("#c").count { "apple number 4" in it } == 2 }
        // Only the newest two were listed: the third from last isn't listed a second time.
        assertEquals(1, h.lines("#c").count { "apple number 3" in it })
        h.type("/lastlog", "#c")
        h.waitFor { h.lines("#c").last().startsWith("***") && h.lines("#c").size > 12 }
    }

    @Test
    fun lastlogDoesntFindItsOwnEarlierResults() {
        val h = app()
        h.join("#c", "me", "bob")
        h.hear(":bob!b@h PRIVMSG #c :apple pie")
        h.type("/lastlog apple", "#c")
        h.waitFor { h.lines("#c").count { "apple pie" in it } == 2 && h.lines("#c").last().startsWith("***") }
        val count = "*** " + h.ctx.getString(R.string.vm_lastlog_count, 1)
        h.type("/lastlog -count apple", "#c")
        // Its answer is the one line after the first's five.
        h.waitFor { h.lines("#c").size >= 6 }
        assertTrue(h.lines("#c").toString(), count in h.lines("#c"))
    }

    @Test
    fun lastlogWithLinesAround() {
        val h = app()
        h.join("#c", "me", "bob")
        h.hear(":bob!b@h PRIVMSG #c :before it")
        h.hear(":bob!b@h PRIVMSG #c :the needle")
        h.hear(":bob!b@h PRIVMSG #c :after it")
        h.type("/lastlog -before 1 -after 1 needle", "#c")
        h.waitFor { h.lines("#c").count { "before it" in it } == 2 && h.lines("#c").count { "after it" in it } == 2 }
    }

    @Test
    fun linksAreCollectedNewestLastAndOnce() {
        val h = app { copy(collectLinks = true) }
        h.join("#c", "me", "bob")
        h.hear(":bob!b@h PRIVMSG #c :see https://example.com/a and https://example.com/b")
        h.hear(":bob!b@h PRIVMSG #c :again https://example.com/a")
        val urls = h.vm.state.value.links.map { it.url }
        assertEquals(listOf("https://example.com/b", "https://example.com/a"), urls)
        assertEquals("https://example.com/a", nthNewestLink(h.vm.state.value.links, 1)?.url)
        assertEquals("https://example.com/b", nthNewestLink(h.vm.state.value.links, 2)?.url)
        assertEquals(null, nthNewestLink(h.vm.state.value.links, 3))
        h.type("/url clear", "#c")
        h.waitFor { h.vm.state.value.links.isEmpty() }
    }

    @Test
    fun linksArentCollectedUnlessAskedFor() {
        val h = app()
        h.join("#c", "me", "bob")
        h.hear(":bob!b@h PRIVMSG #c :see https://example.com/a")
        assertTrue(h.vm.state.value.links.isEmpty())
    }

    @Test
    fun theNotifyListAsksTheServerAndSaysWhosOn() {
        val h = app()
        // bob is on, so the server says so when asked.
        h.server.state.user("bob")
        h.type("/notify bob")
        h.waitFor { h.vm.notifyListFor(h.netId) == listOf("bob") }
        h.sent { (it.startsWith("ISON") || it.startsWith("MONITOR") || it.startsWith("WATCH")) && "bob" in it }
        h.waitFor { "bob" in h.vm.state.value.connections[h.netId]!!.watchOnline }
        h.type("/notify")
        h.waitFor { h.said("bob (") }
        h.type("/notify Bob")
        h.waitFor { h.lines("*server*").count { "Bob" in it || "bob" in it } >= 3 }
        assertEquals(listOf("bob"), h.vm.notifyListFor(h.netId))
        h.type("/unnotify BOB")
        h.waitFor { h.vm.notifyListFor(h.netId).isEmpty() }
        assertTrue(h.vm.state.value.connections[h.netId]!!.watchOnline.isEmpty())
    }
}
