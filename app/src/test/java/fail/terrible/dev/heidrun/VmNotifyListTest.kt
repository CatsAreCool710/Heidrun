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

/** The notify list: /notify, kept in the network's settings, and watched by MONITOR. */
class VmNotifyListTest : VmTest() {
    private val monitorWelcome = DEFAULT_WELCOME.map {
        if (" 005 " in it) ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ MONITOR=100 :are supported" else it
    }

    private fun watching(vararg listed: String, online: List<String> = emptyList()) = app(
        welcome = monitorWelcome,
        profile = { copy(notifyList = listed.toList()) },
        network = { online.forEach { user(it) } },
        settings = { copy(appSoundsEnabled = true) },
    )

    private fun VmHarness.listed() = vm.state.value.networks.first { it.id == netId }.notifyList
    private fun VmHarness.conn() = vm.state.value.connections[netId]!!
    private fun VmHarness.type(line: String) { vm.sendInput(line, vm.bufKey(netId, "*server*")) }

    @Test
    fun theSavedListIsWatchedOnConnecting() {
        val h = watching("bob", "carol", online = listOf("bob"))
        h.sent { it.startsWith("MONITOR + ") && "bob" in it && "carol" in it }
        h.waitFor { "bob" in h.conn().watchOnline && "carol" in h.conn().watchOffline }
        // Who's there as you connect is only noted, not announced as coming online.
        h.hear(":srv NOTICE me :settled")
        assertFalse(h.played(AppSound.NOTIFY_ONLINE))
        assertTrue(h.lines("*server*").none { "bob" in it && "online" in it.lowercase() })
    }

    @Test
    fun notifyAddsSavesAndWatches() {
        val h = watching()
        h.type("/notify bob")
        h.sent { it == "MONITOR + bob" }
        h.waitFor { h.listed() == listOf("bob") }
        h.waitFor { "bob" in h.conn().watchOffline }
        h.type("/notify")
        h.waitFor { h.lines("*server*").any { "bob" in it && "offline" in it.lowercase() } }
    }

    @Test
    fun comingOnlineAndLeavingAreSaidAndSounded() {
        val h = watching("bob")
        h.waitFor { "bob" in h.conn().watchOffline }
        h.hear(":srv 730 me :bob!b@host")
        h.waitFor { h.played(AppSound.NOTIFY_ONLINE) }
        assertTrue("bob" in h.conn().watchOnline)
        assertTrue(h.lines("*server*").any { "bob" in it })
        h.pastTheSoundGap()
        h.hear(":srv 731 me :bob")
        h.waitFor { h.played(AppSound.NOTIFY_OFFLINE) }
        assertTrue("bob" in h.conn().watchOffline)
    }

    @Test
    fun unnotifyRemovesAndStopsWatching() {
        val h = watching("bob")
        h.waitFor { "bob" in h.conn().watchOffline }
        h.type("/unnotify BOB")
        h.sent { it == "MONITOR - BOB" }
        h.waitFor { h.listed().isEmpty() }
        assertFalse("bob" in h.conn().watchOffline)
    }

    @Test
    fun notifyMinusRemovesToo() {
        val h = watching("bob")
        h.type("/notify -bob")
        h.waitFor { h.listed().isEmpty() }
    }

    @Test
    fun aNickListedTwiceOrNotAtAllIsSaidSo() {
        val h = watching("bob")
        h.type("/notify Bob")
        h.type("/unnotify carol")
        h.hear(":srv NOTICE me :settled")
        assertEquals(listOf("bob"), h.listed())
        assertTrue(h.server.pending().none { it == "MONITOR + Bob" || it.startsWith("MONITOR - ") })
        assertTrue(h.lines("*server*").any { "carol" in it })
    }

    @Test
    fun aNicksChannelPrefixAndBadNamesAreNotKept() {
        val h = watching()
        h.vm.addToNotifyList(h.netId, "@dave")
        h.vm.addToNotifyList(h.netId, "two words")
        h.vm.addToNotifyList(h.netId, "a,b")
        h.waitFor { h.listed() == listOf("dave") }
        h.hear(":srv NOTICE me :settled")
        assertEquals(listOf("dave"), h.listed())
    }

    @Test
    fun anEmptyListIsSaidSo() {
        val h = watching()
        h.type("/notify")
        h.waitFor { h.lines("*server*").any { it.startsWith("***") && "notify" in it.lowercase() } }
    }

    @Test
    fun namesBetweenCommasAreEachAdded() {
        val h = watching()
        h.type("/notify bob,carol")
        h.waitFor { h.listed() == listOf("bob", "carol") }
        h.waitFor { h.lines("*server*").any { it == "*** " + h.ctx.getString(R.string.vm_notify_added, "carol") } }
        h.type("/notify -bob,carol")
        h.waitFor { h.listed().isEmpty() }
    }
}
