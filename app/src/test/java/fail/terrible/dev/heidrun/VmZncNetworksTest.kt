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
 * Adding and deleting networks on your own ZNC account, and adding their servers: what's sent to
 * *status and controlpanel, asking before controlpanel is loaded, and the profiles imported from a
 * network deleted only once ZNC has deleted it. ZNC's side is played in its own words.
 */
class VmZncNetworksTest : VmTest() {
    private fun znc(autoLoad: Boolean = false) = app(
        profile = { copy(isBouncer = true, bouncerKind = BouncerKind.ZNC) },
        settings = { copy(zncAutoLoadControlpanel = autoLoad) },
    )

    private fun VmHarness.status(vararg lines: String) { for (l in lines) hear(":*status!znc@znc.in PRIVMSG me :$l") }
    private fun VmHarness.prompts() = vm.state.value.zncLoadPrompts
    private fun VmHarness.count(line: String) = server.pending().count { it == line }
    private fun VmHarness.settled() = hear(":srv NOTICE me :settled-${System.nanoTime()}")

    /** [ms] pass on Android's clock, with what was due meanwhile run. */
    private fun VmHarness.later(ms: Long) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
        settled()
    }

    private val addServer = "ZNC *controlpanel AddServer \$me oftc irc.oftc.net +6697"

    /** Adds network oftc with a TLS server and nick me2. */
    private fun VmHarness.addOftc() = vm.addZncNetwork(netId, "oftc", " irc.oftc.net ", null, true, null, "me2")

    @Test
    fun addingSendsTheNetworkItsServerAndNick() {
        val h = znc()
        h.addOftc()
        h.sent { it == "ZNC *status AddNetwork oftc" }
        h.sent { it == addServer }
        h.sent { it == "ZNC *controlpanel SetNetwork Nick \$me oftc me2" }
        // The list is asked for again once ZNC has had a moment.
        h.later(2_500)
        h.sent { it == "ZNC *status ListNetworks" }
    }

    @Test
    fun aServerHasItsPortAndPassword() {
        val h = znc()
        h.vm.addZncServer(h.netId, "oftc", "irc.oftc.net", 6668, false, "pw")
        h.sent { it == "ZNC *controlpanel AddServer \$me oftc irc.oftc.net 6668 pw" }
        h.vm.addZncServer(h.netId, "oftc", "irc.oftc.net", null, false, " ")
        h.sent { it == "ZNC *controlpanel AddServer \$me oftc irc.oftc.net 6667" }
    }

    @Test
    fun aNameOrHostZncWouldMisreadSendsNothing() {
        val h = znc()
        h.vm.addZncNetwork(h.netId, "my net", "irc.oftc.net", null, true, null, null)
        h.vm.addZncNetwork(h.netId, "oftc", "irc.oftc.net extra", null, true, null, null)
        h.vm.addZncServer(h.netId, "oftc", "", null, true, null)
        h.settled()
        assertTrue(h.server.pending().none { it.startsWith("ZNC ") })
    }

    @Test
    fun aNickWithASpaceIsLeftOut() {
        val h = znc()
        h.vm.addZncNetwork(h.netId, "oftc", "irc.oftc.net", null, true, null, "me two")
        h.sent { it == addServer }
        h.settled()
        assertTrue(h.server.pending().none { it.contains("SetNetwork") })
    }

    @Test
    fun withoutControlpanelItAsksThenSendsAgainOnceLoaded() {
        val h = znc()
        h.addOftc()
        h.sent { it == addServer }
        h.status("Network added. Use /znc JumpNetwork oftc, or connect to ZNC with username me/oftc (instead of just me) to connect to it.")
        h.status("No such module controlpanel")
        h.waitFor { h.prompts().any { it.module == "controlpanel" && it.netId == h.netId } }
        assertTrue(h.server.pending().none { it.startsWith("ZNC *status LoadMod") })
        h.vm.answerZncLoad(h.prompts().single().id, allow = true, dontAsk = false)
        h.sent { it == "ZNC *status LoadMod controlpanel" }
        assertTrue(!h.vm.state.value.settings.zncAutoLoadControlpanel)
        h.status("Loaded module controlpanel")
        h.waitFor { h.count(addServer) == 2 && h.count("ZNC *controlpanel SetNetwork Nick \$me oftc me2") == 2 }
    }

    @Test
    fun saidNoItLoadsNothingAndSaysWhatWasntSet() {
        val h = znc()
        h.addOftc()
        h.sent { it == addServer }
        h.status("No such module controlpanel")
        h.waitFor { h.prompts().isNotEmpty() }
        h.vm.answerZncLoad(h.prompts().single().id, allow = false, dontAsk = false)
        h.waitFor { h.prompts().isEmpty() }
        h.waitFor { h.lines("*server*").any { "controlpanel module isn't loaded" in it } }
        h.settled()
        assertTrue(h.server.pending().none { it.startsWith("ZNC *status LoadMod") })
        assertEquals(1, h.count(addServer))
    }

    @Test
    fun askedAgainOnlyTheLatestPromptStays() {
        val h = znc()
        h.addOftc()
        h.status("No such module controlpanel")
        h.waitFor { h.prompts().size == 1 }
        val first = h.prompts().single().id
        h.vm.addZncServer(h.netId, "oftc", "irc.oftc.net", 7000, true, null)
        h.status("No such module controlpanel")
        h.waitFor { h.prompts().size == 1 && h.prompts().single().id != first }
        // The first prompt's answer is too late to load anything.
        h.vm.answerZncLoad(first, allow = true, dontAsk = false)
        h.settled()
        assertTrue(h.server.pending().none { it.startsWith("ZNC *status LoadMod") })
    }

    @Test
    fun toldNotToAskItLoadsStraightAway() {
        val h = znc(autoLoad = true)
        h.addOftc()
        h.status("No such module controlpanel")
        h.sent { it == "ZNC *status LoadMod controlpanel" }
        assertTrue(h.prompts().isEmpty())
        h.status("Loaded module controlpanel")
        h.waitFor { h.count(addServer) == 2 }
    }

    @Test
    fun aFailedLoadIsSaidAndNothingIsSentAgain() {
        val h = znc(autoLoad = true)
        h.addOftc()
        h.status("No such module controlpanel")
        h.sent { it == "ZNC *status LoadMod controlpanel" }
        h.status("Unable to load module [controlpanel]: Unable to find module [controlpanel]")
        h.waitFor { h.lines("*server*").any { "couldn't load its controlpanel module" in it } }
        h.settled()
        assertEquals(1, h.count(addServer))
    }

    @Test
    fun aSilentLoadIsGivenUpOnAsControlpanel() {
        val h = znc(autoLoad = true)
        h.addOftc()
        h.status("No such module controlpanel")
        h.sent { it == "ZNC *status LoadMod controlpanel" }
        h.later(16_000)
        val said = h.lines("*server*").last { "ZNC" in it && "answer" in it }
        assertTrue(said, "controlpanel" in said)
        assertTrue(said, "Push" !in said)
        assertEquals(1, h.count(addServer))
    }

    /** Adds a server to oftc, which ZNC has already, and ZNC says controlpanel isn't loaded. */
    private fun VmHarness.addServerWithoutControlpanel() {
        vm.addZncServer(netId, "oftc", "irc.oftc.net", 7000, true, null)
        sent { it == "ZNC *controlpanel AddServer \$me oftc irc.oftc.net +7000" }
        status("No such module controlpanel")
    }

    /** What was last said about controlpanel: that the server wasn't added, with no network or nick. */
    private fun VmHarness.saidOfServer(): String {
        waitFor { lines("*server*").any { "controlpanel" in it && "server wasn't added" in it } }
        val said = lines("*server*").last { "controlpanel" in it }
        assertTrue(said, "network" !in said && "nick" !in said)
        return said
    }

    @Test
    fun aServerSaidNoToIsSaidNotAdded() {
        val h = znc()
        h.addServerWithoutControlpanel()
        h.waitFor { h.prompts().isNotEmpty() }
        h.vm.answerZncLoad(h.prompts().single().id, allow = false, dontAsk = false)
        assertTrue(h.saidOfServer().startsWith("*** The server wasn't added"))
    }

    @Test
    fun aServerWhoseLoadFailedIsSaidNotAdded() {
        val h = znc(autoLoad = true)
        h.addServerWithoutControlpanel()
        h.sent { it == "ZNC *status LoadMod controlpanel" }
        h.status("Unable to load module [controlpanel]: Unable to find module [controlpanel]")
        assertTrue(h.saidOfServer().endsWith("Unable to find module [controlpanel]"))
    }

    @Test
    fun aServerWhoseLoadGotNoAnswerIsSaidNotAdded() {
        val h = znc(autoLoad = true)
        h.addServerWithoutControlpanel()
        h.sent { it == "ZNC *status LoadMod controlpanel" }
        h.later(16_000)
        assertTrue(h.saidOfServer().contains("didn't answer"))
    }

    /** Imports ZNC network oftc as its own profile, and returns the profile's id. */
    private fun VmHarness.importOftc(): String {
        status("| oftc | No |  |  | 0 |")
        waitFor { vm.state.value.bouncerNetworks[netId]?.containsKey("oftc") == true }
        vm.cloneBouncerNetwork(netId, "oftc")
        waitFor { vm.state.value.networks.any { it.bouncerNetworkName == "oftc" } }
        return vm.state.value.networks.first { it.bouncerNetworkName == "oftc" }.id
    }

    private fun VmHarness.has(id: String) = vm.state.value.networks.any { it.id == id }

    @Test
    fun deletingTheNetworkDeletesItsProfileOnceZncHas() {
        val h = znc()
        val copy = h.importOftc()
        h.vm.deleteZncNetwork(h.netId, "oftc", deleteProfiles = true)
        h.sent { it == "ZNC *status DelNetwork oftc" }
        h.settled()
        assertTrue(h.has(copy))
        h.status("Network deleted")
        h.waitFor { !h.has(copy) }
        assertTrue(h.has(h.netId))
    }

    /** Deletes oftc, and ZNC answers [reply], then deletes another: the profile must stay. */
    private fun refusedKeeps(reply: String) {
        val h = znc()
        val copy = h.importOftc()
        h.vm.deleteZncNetwork(h.netId, "oftc", deleteProfiles = true)
        h.sent { it == "ZNC *status DelNetwork oftc" }
        h.status(reply)
        // A later "Network deleted" is no answer to this one.
        h.status("Network deleted")
        h.settled()
        assertTrue(reply, h.has(copy))
    }

    @Test
    fun aNetworkZncCantFindKeepsTheProfile() = refusedKeeps("Failed to delete network, perhaps this network doesn't exist")

    @Test
    fun aRefusedDeleteKeepsTheProfile() = refusedKeeps("Access denied!")

    @Test
    fun withoutDeletingProfilesTheyreKept() {
        val h = znc()
        val copy = h.importOftc()
        h.vm.deleteZncNetwork(h.netId, "oftc", deleteProfiles = false)
        h.sent { it == "ZNC *status DelNetwork oftc" }
        h.status("Network deleted")
        h.settled()
        assertTrue(h.has(copy))
    }

    @Test
    fun notConnectedItSaysSoAndSendsNothing() {
        val h = znc()
        h.vm.addZncNetwork("nowhere", "oftc", "irc.oftc.net", null, true, null, null)
        h.vm.addZncServer("nowhere", "oftc", "irc.oftc.net", null, true, null)
        h.vm.deleteZncNetwork("nowhere", "oftc", deleteProfiles = true)
        h.settled()
        assertTrue(h.server.pending().none { it.startsWith("ZNC ") })
    }
}
