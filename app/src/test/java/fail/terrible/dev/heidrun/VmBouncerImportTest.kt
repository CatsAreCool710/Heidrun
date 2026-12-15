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
import fail.terrible.dev.heidrun.data.NetworkProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Importing a bouncer's networks as profiles of their own: what each copy takes from the one it
 * came through, how its login is made from the password there, and what's refused.
 */
class VmBouncerImportTest : VmTest() {
    private fun soju(edit: NetworkProfile.() -> NetworkProfile = { this }) = app(
        caps = "echo-message batch soju.im/bouncer-networks soju.im/bouncer-networks-notify",
        profile = {
            copy(isBouncer = true, bouncerKind = BouncerKind.SOJU, autoConnect = true,
                autoJoin = listOf(AutoJoinChannel("#home"))).edit()
        },
    )

    private fun VmHarness.network(id: String, attrs: String) = hear(":srv BOUNCER NETWORK $id $attrs")
    private fun VmHarness.message() = vm.state.value.bouncerCloneMessage
    /** The profiles imported, apart from the networks the app starts with. */
    private fun VmHarness.copies() = vm.state.value.networks.filter { it.id != netId && it.bouncerNetworkName != null }
    private fun VmHarness.copy(name: String) = copies().first { it.bouncerNetworkName == name }

    /** Imports [name] and waits for its message. */
    private fun VmHarness.import(name: String, id: String? = null): String {
        vm.clearBouncerCloneMessage()
        vm.cloneBouncerNetwork(netId, name, id)
        waitFor { message() != null }
        return message()!!
    }

    @Test
    fun aCopyIsItsOwnProfileThatWaitsToBeTurnedOn() {
        val h = soju()
        h.network("7", "name=OFTC;host=irc.oftc.net")
        h.import("OFTC", "7")
        h.waitFor { h.copies().isNotEmpty() }
        val c = h.copy("OFTC")
        val parent = h.vm.state.value.networks.first { it.id == h.netId }
        assertEquals("${parent.name} – OFTC", c.name)
        assertEquals("7", c.bouncerNetworkId)
        assertTrue(c.isBouncer)
        assertFalse(c.autoConnect)
        assertTrue(c.autoJoin.isEmpty())
        assertEquals(parent.host, c.host)
        assertEquals(parent.bouncerClientId, c.bouncerClientId)
    }

    @Test
    fun theParentsSaslLoginIsCopied() {
        val h = soju { copy(saslEnabled = true, saslMechanism = SaslMechanism.PLAIN, saslAuthcid = "alice") }
        h.suspending { h.repo.secretStore.setSaslPassword(h.netId, "sasl-pw") }
        assertEquals("Imported \"OFTC\". Enable auto-connect to use it.", h.import("OFTC"))
        val c = h.copy("OFTC")
        assertTrue(c.saslEnabled)
        assertEquals("alice", c.saslAuthcid)
        assertEquals("sasl-pw", h.repo.secretStore.getSaslPassword(c.id))
        assertNull(c.saslPassword)
    }

    @Test
    fun aServerPasswordBecomesASaslLogin() {
        val h = soju()
        h.suspending { h.repo.secretStore.setServerPassword(h.netId, "server-pw") }
        assertTrue(h.import("OFTC").contains("SASL PLAIN"))
        val c = h.copy("OFTC")
        assertTrue(c.saslEnabled)
        assertEquals(SaslMechanism.PLAIN, c.saslMechanism)
        assertEquals("server-pw", h.repo.secretStore.getSaslPassword(c.id))
        assertNull(h.repo.secretStore.getServerPassword(c.id))
    }

    @Test
    fun aPasswordWrittenForTheBouncerIsCopiedAsItIs() {
        val h = soju()
        h.suspending { h.repo.secretStore.setServerPassword(h.netId, "alice/libera:pw") }
        assertTrue(h.import("OFTC").contains("review"))
        val c = h.copy("OFTC")
        assertFalse(c.saslEnabled)
        assertEquals("alice/libera:pw", h.repo.secretStore.getServerPassword(c.id))
        assertNull(h.repo.secretStore.getSaslPassword(c.id))
    }

    @Test
    fun withNoPasswordItSaysToSetOne() {
        val h = soju()
        assertTrue(h.import("OFTC").contains("Set credentials"))
        assertFalse(h.copy("OFTC").saslEnabled)
    }

    @Test
    fun oneAlreadyImportedOrWithoutANameIsntImportedAgain() {
        val h = soju()
        h.network("7", "name=OFTC;host=irc.oftc.net")
        h.import("OFTC", "7")
        h.waitFor { h.copies().size == 1 }
        assertTrue(h.import("oftc").startsWith("Already imported as"))
        assertEquals("This bouncer network has no name yet. Try refreshing.", h.import("  "))
        h.hear(":srv NOTICE me :settled")
        assertEquals(1, h.copies().size)
    }

    @Test
    fun onlyThroughSojuOrZnc() {
        val h = app()
        assertEquals("Discover-and-clone is only available for soju and ZNC.", h.import("OFTC"))
        assertTrue(h.copies().isEmpty())
    }

    @Test
    fun importingAllTakesOnlyTheNewOnes() {
        val h = soju()
        h.network("1", "name=Libera;host=irc.libera.chat")
        h.network("2", "name=OFTC;host=irc.oftc.net")
        h.network("3", "name=Rizon;host=irc.rizon.net")
        h.import("OFTC", "2")
        h.waitFor { h.copies().size == 1 }
        h.vm.clearBouncerCloneMessage()
        h.vm.importAllBouncerNetworks(h.netId)
        h.waitFor { h.message() != null }
        assertEquals("Imported bouncer networks: 2. Turn on auto-connect for the ones you want to use.", h.message())
        h.waitFor { h.copies().size == 3 }
        assertEquals(setOf("Libera", "OFTC", "Rizon"), h.copies().map { it.bouncerNetworkName }.toSet())
        // Each its own place in the list.
        assertEquals(3, h.copies().map { it.sortOrder }.toSet().size)

        h.vm.clearBouncerCloneMessage()
        h.vm.importAllBouncerNetworks(h.netId)
        h.waitFor { h.message() != null }
        assertEquals("Every bouncer network is already imported.", h.message())
    }

    @Test
    fun aCopyGetsANameNoOtherNetworkHas() {
        val h = soju()
        val parent = h.vm.state.value.networks.first { it.id == h.netId }
        // A network of yours already has the name the copy would get.
        h.suspending { h.repo.upsertNetwork(parent.copy(id = "net_mine", name = "${parent.name} – OFTC", isBouncer = false,
            bouncerKind = BouncerKind.NONE, host = "irc.oftc.net", sortOrder = 50)) }
        h.waitFor { h.vm.state.value.networks.any { it.id == "net_mine" } }
        val msg = h.import("OFTC")
        val c = h.copy("OFTC")
        assertEquals("${parent.name} – OFTC (2)", c.name)
        assertTrue(msg, h.ctx.getString(R.string.vm_networks_renamed, c.name) in msg)
    }

    @Test
    fun importingAllGivesEachANameOfItsOwn() {
        val h = soju()
        // Two names that differ only in capitals share one log folder.
        h.network("1", "name=OFTC;host=irc.oftc.net")
        h.network("2", "name=oftc;host=irc.oftc.net")
        h.vm.importAllBouncerNetworks(h.netId)
        h.waitFor { h.message() != null }
        h.waitFor { h.copies().size == 2 }
        val names = h.copies().map { it.name }
        assertEquals(2, names.map { it.lowercase() }.toSet().size)
        val renamed = names.single { it.endsWith(" (2)") }
        assertTrue(h.message()!!, h.ctx.getString(R.string.vm_networks_renamed, renamed) in h.message()!!)
    }

    /** A profile imported from this soju for [name], bound to soju's [netid] when given. */
    private fun VmHarness.imported(id: String, display: String, name: String, netid: String?) {
        val parent = vm.state.value.networks.first { it.id == netId }
        suspending { repo.upsertNetwork(parent.copy(id = id, name = display, bouncerNetworkName = name, bouncerNetworkId = netid, autoConnect = false)) }
        waitFor { vm.state.value.networks.any { it.id == id } }
    }
    private fun VmHarness.profile(id: String) = vm.state.value.networks.first { it.id == id }

    @Test
    fun aProfileBoundByNameLearnsSojusId() {
        val h = soju()
        h.imported("p", "Test – Libera", "Libera", netid = null)
        h.network("1", "name=libera;host=irc.libera.chat")
        h.waitFor { h.profile("p").bouncerNetworkId == "1" }
        assertEquals("Libera", h.profile("p").bouncerNetworkName)
    }

    @Test
    fun aRenameOnTheBouncerIsFollowed() {
        val h = soju()
        h.imported("p", "Test – Libera", "Libera", netid = "1")
        h.network("1", "name=LiberaChat;host=irc.libera.chat")
        h.waitFor { h.profile("p").bouncerNetworkName == "LiberaChat" }
        assertEquals("Test – LiberaChat", h.profile("p").name)
        h.waitFor { h.lines("*server*").any { "Libera was renamed to LiberaChat" in it && "Test – LiberaChat" in it } }
    }

    @Test
    fun aNameYouGaveItIsKeptThroughARename() {
        val h = soju()
        h.imported("p", "Work chat", "Libera", netid = "1")
        h.network("1", "name=LiberaChat;host=irc.libera.chat")
        h.waitFor { h.profile("p").bouncerNetworkName == "LiberaChat" }
        assertEquals("Work chat", h.profile("p").name)
    }

    @Test
    fun anotherNetworksProfileIsLeftAlone() {
        val h = soju()
        h.imported("p", "Test – OFTC", "OFTC", netid = "2")
        h.network("1", "name=LiberaChat;host=irc.libera.chat")
        h.hear(":srv NOTICE me :settled")
        assertEquals("OFTC", h.profile("p").bouncerNetworkName)
        assertEquals("2", h.profile("p").bouncerNetworkId)
    }
}
