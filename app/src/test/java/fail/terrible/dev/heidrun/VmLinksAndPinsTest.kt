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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Links list, filled from messages, with /urls and /url; and pinning conversations. */
class VmLinksAndPinsTest : VmTest() {
    private fun inC(collect: Boolean = true, own: Boolean = false) = app(
        network = { channel("#c", "bob"); channel("#d") },
        profile = { copy(autoJoin = listOf(AutoJoinChannel("#c"), AutoJoinChannel("#d"))) },
        settings = { copy(collectLinks = collect, collectOwnLinks = own) },
    ).also { h -> h.waitFor { h.buffer("#c") != null && h.buffer("#d") != null } }

    private fun VmHarness.links() = vm.state.value.links.map { it.url }
    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.said(text: String, where: String = "#c") = waitFor { lines(where).any { text in it } }

    @Test
    fun aLinkNothingOpensSaysSo() {
        val h = inC()
        // No browser on the phone: starting one fails, as it does on a TV without one.
        org.robolectric.Shadows.shadowOf(h.ctx).checkActivities(true)
        h.background()
        org.robolectric.shadows.ShadowToast.reset()
        h.vm.openListedLink("https://a.example/x")
        h.waitFor { org.robolectric.shadows.ShadowToast.shownToastCount() > 0 }
        assertEquals(h.ctx.getString(R.string.links_cant_open, "https://a.example/x"), org.robolectric.shadows.ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun linksArentKeptUnlessAskedFor() {
        val h = inC(collect = false)
        h.hear(":bob!b@h PRIVMSG #c :see https://a.example/x")
        assertEquals(emptyList<String>(), h.links())
        h.type("/urls")
        h.said("***")
        assertTrue(h.vm.state.value.screen != AppScreen.LINKS)
    }

    @Test
    fun eachLinkOnceTheNewestLast() {
        val h = inC()
        h.hear(":bob!b@h PRIVMSG #c :see https://a.example/x and https://b.example/y")
        h.hear(":bob!b@h PRIVMSG #d :again https://a.example/x")
        assertEquals(listOf("https://b.example/y", "https://a.example/x"), h.links())
        val a = h.vm.state.value.links.last()
        assertEquals(h.vm.bufKey(h.netId, "#d"), a.bufferKey)
        assertEquals("bob", a.from)
    }

    @Test
    fun yourOwnLinksOnlyWhenChosen() {
        val h = inC()
        h.type("mine: https://own.example/1")
        h.sent { it.startsWith("PRIVMSG #c :mine") }
        h.hear(":srv NOTICE me :settled")
        assertEquals(emptyList<String>(), h.links())
        val o = inC(own = true)
        o.type("mine: https://own.example/1")
        o.waitFor { o.links() == listOf("https://own.example/1") }
    }

    @Test
    fun urlsOpensTheListFiltered() {
        val h = inC()
        h.type("/urls bob")
        h.waitFor { h.vm.state.value.screen == AppScreen.LINKS }
        assertEquals("bob", h.vm.state.value.linksFilter)
    }

    @Test
    fun urlCopiesClearsAndSaysWhenThereIsNone() {
        val h = inC()
        h.hear(":bob!b@h PRIVMSG #c :https://a.example/1 https://b.example/2")
        h.type("/url copy 2")
        h.said("https://a.example/1")
        h.type("/url 9")
        h.waitFor { h.lines("#c").count { it.startsWith("***") } >= 2 }
        h.type("/url clear")
        h.waitFor { h.links().isEmpty() }
    }

    @Test
    fun oneLinkCanBeDismissed() {
        val h = inC()
        h.hear(":bob!b@h PRIVMSG #c :https://a.example/1 https://b.example/2")
        h.vm.dismissLink(h.vm.state.value.links.first())
        assertEquals(listOf("https://b.example/2"), h.links())
    }


    @Test
    fun pinsGoInTheOrderMadeAndMove() {
        val h = inC()
        val c = h.vm.bufKey(h.netId, "#c")
        val d = h.vm.bufKey(h.netId, "#d")
        h.vm.setBufferPinned(c, true)
        h.vm.setBufferPinned(d, true)
        h.waitFor { h.vm.state.value.openPins(h.netId).size == 2 }
        assertTrue(h.vm.state.value.openPins(h.netId).first().endsWith("#c"))
        h.vm.moveBufferPin(d, up = true)
        h.waitFor { h.vm.state.value.openPins(h.netId).first().endsWith("#d") }
        // Moving past the end does nothing.
        h.vm.moveBufferPin(d, up = true)
        assertTrue(h.vm.state.value.openPins(h.netId).first().endsWith("#d"))
        h.vm.setBufferPinned(d, false)
        h.waitFor { h.vm.state.value.openPins(h.netId).size == 1 }
        // Pinned again, it goes last, not where it was.
        h.vm.setBufferPinned(d, true)
        h.waitFor { h.vm.state.value.openPins(h.netId).size == 2 }
        assertTrue(h.vm.state.value.openPins(h.netId).last().endsWith("#d"))
    }

    @Test
    fun theServerBufferIsntPinned() {
        val h = inC()
        h.vm.setBufferPinned(h.vm.bufKey(h.netId, "*server*"), true)
        h.hear(":srv NOTICE me :settled")
        assertEquals(emptyList<String>(), h.vm.state.value.openPins(h.netId))
    }
}
