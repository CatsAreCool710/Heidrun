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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * soju's networks (soju.im/bouncer-networks): what it reports, and adding, changing and deleting
 * them. soju's side is played here as its spec and code word it.
 */
class VmSojuNetworksTest : VmTest() {
    private fun soju() = app(
        caps = "echo-message batch soju.im/bouncer-networks soju.im/bouncer-networks-notify",
        profile = { copy(isBouncer = true, bouncerKind = BouncerKind.SOJU) },
    )

    private fun VmHarness.upstreams() = vm.state.value.bouncerNetworks[netId].orEmpty()
    private fun VmHarness.network(id: String, attrs: String) = hear(":srv BOUNCER NETWORK $id $attrs")
    private fun VmHarness.message() = vm.state.value.bouncerCloneMessage

    @Test
    fun reportedNetworksAreKeptAndTheirChangesSaid() {
        val h = soju()
        h.network("1", "name=Libera;host=irc.libera.chat;state=connecting")
        assertEquals("Libera", h.upstreams()["1"]?.name)
        assertTrue(h.lines("*server*").any { "Libera" in it && "connecting" in it })
        // Leaving out the marker each heard line is followed by.
        fun said() = h.lines("*server*").count { "sync-" !in it }
        val before = said()
        // A repeat of the same is said once only, as soju resends the list on each connect.
        h.network("1", "name=Libera;host=irc.libera.chat;state=connecting")
        assertEquals(before, said())
        h.network("1", "state=connected")
        assertTrue(h.lines("*server*").any { "Libera" in it && "connected" in it && "connecting" !in it })
    }

    @Test
    fun theListResentOnReconnectIsntNewsAgain() {
        val h = soju()
        h.network("1", "name=Libera;host=irc.libera.chat;state=connected")
        h.waitFor { h.upstreams()["1"] != null }
        fun told() = h.lines("*server*").count { "Libera" in it }
        val once = told()
        h.server.drop()
        h.waitFor(timeoutMs = 3 * TEST_TIMEOUT_MS) { h.server.connections == 2 && h.vm.state.value.connections[h.netId]?.connected == true }
        // soju sends the whole list again on each connect.
        h.network("1", "name=Libera;host=irc.libera.chat;state=connected")
        h.waitFor { h.upstreams()["1"] != null }
        assertEquals(once, told())
        // A change while away is still said.
        h.network("1", "state=disconnected")
        assertTrue(h.lines("*server*").any { "Libera" in it && "disconnected" in it })
    }

    @Test
    fun anAttributeLeftOutStaysAndOneSentEmptyGoes() {
        val h = soju()
        h.network("1", "name=Libera;host=irc.libera.chat;nickname=me;realname=Me")
        h.network("1", "realname=;nickname=me2")
        val u = h.upstreams()["1"]!!
        assertEquals("irc.libera.chat", u.host)
        assertEquals("me2", u.nickname)
        assertNull(u.realname)
    }

    @Test
    fun anUpstreamErrorIsSaidOnce() {
        val h = soju()
        h.network("1", "name=Libera;state=connected")
        h.network("1", "state=disconnected;error=Connection\\srefused")
        h.network("1", "state=disconnected;error=Connection\\srefused")
        assertEquals(1, h.lines("*server*").count { "Connection refused" in it })
    }

    @Test
    fun aRemovedNetworkGoes() {
        val h = soju()
        h.network("1", "name=Libera")
        h.network("1", "*")
        assertTrue(h.upstreams().isEmpty())
        assertTrue(h.lines("*server*").any { "Libera" in it })
    }

    @Test
    fun addingSendsOnlyWhatsFilledIn() {
        val h = soju()
        h.vm.addBouncerNetwork(h.netId, BouncerNetworkDraft(name = "OFTC", host = "irc.oftc.net", port = "6697", tls = true), importAfter = false)
        h.sent { it == "BOUNCER ADDNETWORK host=irc.oftc.net;port=6697;tls=1;name=OFTC" }
        h.network("2", "name=OFTC;host=irc.oftc.net;state=connecting")
        h.hear(":srv BOUNCER ADDNETWORK 2")
        h.waitFor { h.message()?.contains("OFTC") == true }
    }

    @Test
    fun aRefusalIsSaidWithTheAttribute() {
        val h = soju()
        h.vm.addBouncerNetwork(h.netId, BouncerNetworkDraft(host = "bad host"), importAfter = false)
        h.sent { it.startsWith("BOUNCER ADDNETWORK host=bad\\shost") }
        h.hear(":srv FAIL BOUNCER INVALID_ATTRIBUTE ADDNETWORK host :Invalid host")
        h.waitFor { h.message()?.let { "host" in it && "Invalid host" in it } == true }
    }

    @Test
    fun changingSendsOnlyWhatChangedAndAnEmptiedFieldClears() {
        val h = soju()
        h.network("1", "name=Libera;host=irc.libera.chat;port=6697;tls=1;nickname=me;realname=Me")
        val draft = h.upstreams()["1"]!!.toDraft().copy(nickname = "me2", realname = "")
        h.vm.editBouncerNetwork(h.netId, "1", draft)
        h.sent { it == "BOUNCER CHANGENETWORK 1 nickname=me2;realname=" }
        h.hear(":srv BOUNCER CHANGENETWORK 1")
        h.waitFor { h.message()?.contains("Libera") == true }
    }

    @Test
    fun nothingChangedSendsNothing() {
        val h = soju()
        h.network("1", "name=Libera;host=irc.libera.chat;port=6697;tls=1")
        h.vm.editBouncerNetwork(h.netId, "1", h.upstreams()["1"]!!.toDraft())
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().none { it.startsWith("BOUNCER CHANGENETWORK") })
    }

    @Test
    fun deletingCanTakeTheImportedProfileWithIt() {
        val h = soju()
        h.network("1", "name=Libera;host=irc.libera.chat")
        val parent = h.vm.state.value.networks.first { it.id == h.netId }
        val imported = parent.copy(id = "imported", name = "Test – Libera", bouncerNetworkName = "Libera", bouncerNetworkId = "1")
        h.suspending { h.repo.upsertNetwork(imported) }
        h.waitFor { h.vm.state.value.networks.any { it.id == "imported" } }
        h.vm.deleteBouncerNetwork(h.netId, "1", deleteProfiles = true)
        h.sent { it == "BOUNCER DELNETWORK 1" }
        h.hear(":srv BOUNCER DELNETWORK 1")
        h.waitFor { h.vm.state.value.networks.none { it.id == "imported" } }
    }

    @Test
    fun deletingTakesTheImportedProfileWithTheTypeLeftOnDetect() {
        // The Server type on Detect, as it starts: soju is found, and the imported copy is saved
        // as soju.
        val h = app(caps = "echo-message batch soju.im/bouncer-networks soju.im/bouncer-networks-notify")
        h.waitFor { h.vm.state.value.connections[h.netId]?.detectedBouncer == "soju" }
        h.network("1", "name=Libera;host=irc.libera.chat")
        val parent = h.vm.state.value.networks.first { it.id == h.netId }
        assertEquals(BouncerKind.NONE, parent.bouncerKind)
        val imported = parent.copy(id = "imported", name = "Test – Libera", bouncerKind = BouncerKind.SOJU,
            bouncerNetworkName = "Libera", bouncerNetworkId = "1")
        h.suspending { h.repo.upsertNetwork(imported) }
        h.waitFor { h.vm.state.value.networks.any { it.id == "imported" } }
        h.vm.deleteBouncerNetwork(h.netId, "1", deleteProfiles = true)
        h.sent { it == "BOUNCER DELNETWORK 1" }
        h.hear(":srv BOUNCER DELNETWORK 1")
        h.waitFor { h.vm.state.value.networks.none { it.id == "imported" } }
    }

    @Test
    fun notThroughSojuNothingIsSent() {
        val h = app()
        h.vm.addBouncerNetwork(h.netId, BouncerNetworkDraft(host = "irc.oftc.net"), importAfter = false)
        h.waitFor { h.message() != null }
        assertTrue(h.server.pending().none { it.startsWith("BOUNCER ADDNETWORK") })
    }

    @Test
    fun whichNetworksAreTurnedOffIsReadFromBouncerServUnshown() {
        val h = soju()
        h.vm.refreshBouncerNetworks(h.netId)
        h.sent { it == "PRIVMSG BouncerServ :network status" }
        // As soju words each network (service.go, handleServiceNetworkStatus).
        val bs = ":BouncerServ!BouncerServ@BouncerServ PRIVMSG me :"
        h.hear("${bs}Libera (irc.libera.chat) [disabled]")
        h.hear("${bs}oftc [connected, current]: 4 channels")
        h.waitFor { h.vm.state.value.sojuNetworksOff[h.netId] == setOf("libera") }
        assertTrue(h.lines("BouncerServ").isEmpty())
        // Turned on again since.
        h.vm.refreshBouncerNetworks(h.netId)
        h.sent { it == "PRIVMSG BouncerServ :network status" }
        h.hear("${bs}Libera (irc.libera.chat) [connected as me_]: 2 channels")
        h.waitFor { h.vm.state.value.sojuNetworksOff[h.netId] == emptySet<String>() }
    }

}
