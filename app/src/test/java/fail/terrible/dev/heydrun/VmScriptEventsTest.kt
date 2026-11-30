/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The events scripts hear from the app: going away, accounts, wallops, a new conversation, and unloading. */
class VmScriptEventsTest : VmTest() {
    private val watcher = """
        on AWAY { echo -s away §nick §away §text }
        on ACCOUNT { echo -s account §nick §account }
        on WALLOPS { echo -s wallops §text }
        on OPEN { echo -s open §nick §text }
        on UNLOAD { echo -s unloading }
    """.trimIndent().replace('§', '$')

    private fun watched() = app().also { h -> h.vm.scriptManager.install("watch.hex", watcher); h.vm.scriptManager.setEnabled("watch.hex", true) }

    private fun VmHarness.said(line: String) = lines("*server*").any { line in it }

    @Test
    fun goingAwayAndComingBack() {
        val h = watched()
        h.vm.sendInput("/away lunch", h.vm.bufKey(h.netId, "*server*"))
        h.waitFor { h.said("away me true lunch") }
        h.hear(":alice!a@h AWAY :brb")
        assertTrue(h.lines("*server*").toString(), h.said("away alice true brb"))
        h.hear(":alice!a@h AWAY")
        assertTrue(h.said("away alice false"))
    }

    @Test
    fun accountsAndWallops() {
        val h = watched()
        h.hear(":alice!a@h ACCOUNT alicea")
        assertTrue(h.lines("*server*").toString(), h.said("account alice alicea"))
        h.hear(":oper!o@h WALLOPS :hello opers")
        assertTrue(h.lines("*server*").toString(), h.said("wallops") && h.said("hello opers"))
    }

    @Test
    fun aConversationOpensOnce() {
        val h = watched()
        h.hear(":bob!b@h PRIVMSG me :hi there")
        h.hear(":bob!b@h PRIVMSG me :again")
        assertEquals(h.lines("*server*").toString(), 1, h.lines("*server*").count { "open bob" in it })
        assertTrue(h.said("open bob hi there"))
    }

    @Test
    fun unloadingBeforeAReload() {
        val h = watched()
        // UNLOAD belongs to no network, so its echo -s goes to the network on screen.
        h.look("*server*")
        h.vm.reloadScripts()
        h.waitFor { h.said("unloading") }
    }
}
