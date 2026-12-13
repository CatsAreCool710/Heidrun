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

import fail.terrible.dev.heidrun.push.WebPushManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Push through ZNC once the phone has a push address: what znc-push is told, for one network or
 * the whole account, the commands to type instead, checking, testing, and the account's other
 * networks. ZNC's side is played here in its own words, as in [VmZncPushTest].
 */
class VmZncPushSetupTest : VmTest() {
    private val endpoint = "https://push.example.org/up/abc"

    /** A ZNC network, with the phone given a push address for ZNC. */
    private fun znc(
        mode: ZncPushMode = ZncPushMode.NONE,
        more: UiSettings.() -> UiSettings = { this },
    ): VmHarness {
        val h = app(
            profile = { copy(isBouncer = true, bouncerKind = BouncerKind.ZNC, zncPushMode = mode) },
            settings = { copy(webPushEnabled = true).more() },
        )
        WebPushManager.storeSubscription(h.ctx, endpoint, "auth", "key", instance = WebPushManager.ZNC_INSTANCE)
        return h
    }

    /** ListMods has no last line: ZNC is taken to be done once *status has been quiet a while. */
    private fun VmHarness.quiet() =
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(2_500))

    private fun VmHarness.status(vararg lines: String) { for (l in lines) hear(":*status!znc@znc.in PRIVMSG me :$l") }
    private fun VmHarness.modeOf(id: String) = vm.state.value.networks.first { it.id == id }.zncPushMode
    private fun VmHarness.says(res: Int, vararg args: Any) = ctx.getString(res, *args).let { said ->
        waitFor { lines("*server*").any { said in it } }
    }

    /** What the server got from [from] on, past what was there before. */
    private fun VmHarness.sentSince(from: Int) = server.pending().drop(from)

    /** Another network on the same ZNC account, as importing its networks adds them. */
    private fun VmHarness.another(id: String, mode: ZncPushMode) {
        val base = vm.state.value.networks.single { it.id == netId }
        suspending { repo.upsertNetwork(base.copy(id = id, name = id.replaceFirstChar { it.uppercase() }, bouncerNetworkName = id, zncPushMode = mode)) }
        waitFor { vm.state.value.networks.any { it.id == id } }
    }

    private fun VmHarness.uri(withText: Boolean = false, forAccount: Boolean = false) =
        zncPushUri(endpoint, WebPushManager.zncSecret(ctx), netId, withText = withText, zncNetwork = forAccount)

    @Test
    fun loadedForTheNetworkItsToldWhereToPushServiceLast() {
        val h = znc()
        h.vm.startZncPushSetup(h.netId, ZncPushMode.NETWORK)
        h.sent { it == "ZNC *status ListMods" }
        val before = h.server.pending().size
        h.status("Your user has no modules loaded.", "Network modules:", "\u0002push\u000f")
        h.quiet()
        h.sent { it == "ZNC *push set service url" }
        assertEquals(listOf(
            "ZNC *push set message_uri ${h.uri()}",
            "ZNC *push set message_uri_post yes",
            "ZNC *push set client_count_less_than 1",
            "ZNC *push set service url",
        ), h.sentSince(before).filter { it.startsWith("ZNC *push") })
        // Not the message: nothing encrypts it on the way.
        assertFalse("{message}" in h.uri())
        h.says(R.string.push_znc_sent)
        h.waitFor { h.modeOf(h.netId) == ZncPushMode.NETWORK }
    }

    @Test
    fun withTheTextItAsksForItCutToTheLengthChosen() {
        val h = znc { copy(zncPushText = true, zncPushTextLength = 5000) }
        h.vm.startZncPushSetup(h.netId, ZncPushMode.NETWORK)
        h.sent { it == "ZNC *status ListMods" }
        h.status("Your user has no modules loaded.", "Network modules:", "\u0002push\u000f")
        h.quiet()
        h.sent { it == "ZNC *push set message_uri ${h.uri(withText = true)}" }
        assertTrue(h.uri(withText = true).endsWith("&m={message}"))
        // As long as znc-push is let send.
        h.sent { it == "ZNC *push set message_length 1000" }
    }

    @Test
    fun loadedForTheWholeAccountItIsntChangedFromOneNetwork() {
        val h = znc()
        h.vm.startZncPushSetup(h.netId, ZncPushMode.NETWORK)
        h.sent { it == "ZNC *status ListMods" }
        h.status("User modules:", "\u0002push\u000f", "This network has no modules loaded.")
        h.says(R.string.push_znc_user_wide)
        assertTrue(h.server.pending().none { it.startsWith("ZNC *push") })
    }

    @Test
    fun forTheAccountTheNetworksCopiesGoOnceItsOwnIsSet() {
        val h = znc()
        h.another("oftc", ZncPushMode.NONE)
        h.vm.startZncPushSetup(h.netId, ZncPushMode.USER)
        h.sent { it == "ZNC *status ListMods" }
        h.status("User modules:", "\u0002push\u000f", "", "Network modules:", "\u0002push\u000f")
        h.quiet()
        h.sent { it == "ZNC *push set service url" }
        // ZNC's network goes with each push, to tell the account's networks apart.
        h.sent { it == "ZNC *push set message_uri ${h.uri(forAccount = true)}" }
        assertTrue(h.uri(forAccount = true).contains("&zn={network}"))
        h.sent { it == "ZNC *status UnloadMod --type=network push" }
        h.says(R.string.push_znc_sent_user)
        // The account's other networks are covered too.
        h.waitFor { h.modeOf(h.netId) == ZncPushMode.USER && h.modeOf("oftc") == ZncPushMode.USER }
    }

    @Test
    fun aNetworkNotConnectedThatHadItsOwnCopyIsNamed() {
        val h = znc()
        h.another("oftc", ZncPushMode.NETWORK)
        h.vm.startZncPushSetup(h.netId, ZncPushMode.USER)
        h.sent { it == "ZNC *status ListMods" }
        h.status("User modules:", "\u0002push\u000f", "This network has no modules loaded.")
        h.says(R.string.push_znc_unload_elsewhere, "Oftc")
    }

    @Test
    fun theCommandsToTypeAreShownInOrder() {
        val h = znc { copy(zncPushText = true) }
        val forNetwork = h.vm.zncPushCommands(h.netId, ZncPushMode.NETWORK)!!
        assertEquals(listOf(
            "/msg *status loadmod push",
            "/msg *push set message_uri ${h.uri(withText = true)}",
            "/msg *push set message_uri_post yes",
            "/msg *push set client_count_less_than 1",
            "/msg *push set message_length 300",
            "/msg *push set service url",
        ), forNetwork)
        val forAccount = h.vm.zncPushCommands(h.netId, ZncPushMode.USER)!!
        assertEquals(listOf("/msg *status unloadmod --type=network push", "/msg *status loadmod --type=user push"), forAccount.take(2))

        // What connecting said is in first, so the commands come last.
        h.hear(":srv NOTICE me :settled")
        h.vm.showZncPushCommands(h.netId, ZncPushMode.NETWORK)
        h.says(R.string.push_znc_commands_intro)
        h.waitFor { h.lines("*server*").takeLast(forNetwork.size) == forNetwork }
        // Shown, not sent.
        assertTrue(h.server.pending().none { it.startsWith("ZNC *push") })
    }

    @Test
    fun withoutAPushAddressThereAreNoCommandsYet() {
        val h = app(profile = { copy(isBouncer = true) })
        assertNull(h.vm.zncPushCommands(h.netId, ZncPushMode.NETWORK))
    }

    @Test
    fun checkingFindsNothingAndSaysSo() {
        val h = znc(ZncPushMode.NETWORK)
        h.vm.checkZncPush(h.netId)
        h.sent { it == "ZNC *status ListMods" }
        h.status("Your user has no modules loaded.", "This network has no modules loaded.")
        h.says(R.string.push_znc_check_none)
        h.waitFor { h.modeOf(h.netId) == ZncPushMode.NONE }
    }

    @Test
    fun aTestPushIsAskedOfZnc() {
        val h = znc(ZncPushMode.NETWORK)
        h.vm.testZncPush(h.netId)
        h.sent { it == "ZNC *push send test" }
        h.says(R.string.push_znc_test_sent)
    }

    @Test
    fun aNewAddressRepointsEachNetworkItsSetUpOn() {
        val h = znc(ZncPushMode.NETWORK)
        h.vm.repointZncPush()
        h.sent { it == "ZNC *push set message_uri ${h.uri()}" }
    }

    @Test
    fun anotherNetworkSetUpForTheAccountCoversThisOne() {
        val h = znc()
        h.another("oftc", ZncPushMode.USER)
        h.vm.checkZncPushCoverage(h.netId)
        h.waitFor { h.modeOf(h.netId) == ZncPushMode.USER }
    }

    @Test
    fun setUpOnlyNetworkByNetworkThisOneIsSaidNotToBeOnce() {
        val h = znc()
        h.another("oftc", ZncPushMode.NETWORK)
        val said = h.ctx.getString(R.string.push_znc_not_here, "Oftc")
        h.vm.checkZncPushCoverage(h.netId)
        h.waitFor { h.lines("*server*").any { said in it } }
        h.vm.checkZncPushCoverage(h.netId)
        h.hear(":srv NOTICE me :settled")
        assertEquals(1, h.lines("*server*").count { said in it })
        assertEquals(ZncPushMode.NONE, h.modeOf(h.netId))
    }

    @Test
    fun anAddressGivenWhileANetworkWasOfflineReachesItWhenItConnects() {
        // The push app gave a new address while this network wasn't connected: nothing could be
        // sent then, and ZNC would go on posting to the old one.
        val h = znc(ZncPushMode.NETWORK)
        val told = "ZNC *push set message_uri ${h.uri()}"
        h.vm.connectNetwork(h.netId, force = true)
        h.waitFor { h.server.connections == 2 }
        h.waitFor { h.server.pending().count { it == told } == 1 }
        // Told once: the next connect has nothing new to say.
        h.vm.connectNetwork(h.netId, force = true)
        h.waitFor { h.server.connections == 3 }
        h.waitFor { h.vm.runtimes[h.netId]?.client?.registered == true }
        h.hear(":srv NOTICE me :settled")
        h.waitFor { h.lines("*server*").any { "settled" in it } }
        assertEquals(1, h.server.pending().count { it == told })
    }

    @Test
    fun aNetworkNotSetUpForPushIsToldNothingWhenItConnects() {
        val h = znc(ZncPushMode.NONE)
        h.vm.connectNetwork(h.netId, force = true)
        h.waitFor { h.server.connections == 2 }
        h.waitFor { h.vm.runtimes[h.netId]?.client?.registered == true }
        h.hear(":srv NOTICE me :settled")
        h.waitFor { h.lines("*server*").any { "settled" in it } }
        assertTrue(h.server.pending().none { "message_uri" in it })
    }
}
