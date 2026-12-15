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
 * Push through ZNC: finding how its push module is loaded, asking before loading it, and turning it
 * off. ZNC's side is played here in its own words: *status answers by PRIVMSG (CClient::PutStatus).
 */
class VmZncPushTest : VmTest() {
    private fun znc(autoLoad: Boolean = false) = app(
        profile = { copy(isBouncer = true) },
        settings = { copy(zncAutoLoadPush = autoLoad) },
    )

    private fun VmHarness.status(vararg lines: String) { for (l in lines) hear(":*status!znc@znc.in PRIVMSG me :$l") }
    private fun VmHarness.mode() = vm.state.value.networks.first { it.id == netId }.zncPushMode
    private fun VmHarness.prompts() = vm.state.value.zncLoadPrompts

    /** [ms] pass on Android's clock, with what was due meanwhile run. */
    private fun VmHarness.later(ms: Long) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
        hear(":srv NOTICE me :later")
    }

    @Test
    fun checkingFindsItLoadedForTheNetwork() {
        val h = znc()
        h.vm.checkZncPush(h.netId)
        h.sent { it == "ZNC *status ListMods" }
        h.status("Your user has no modules loaded.", "Network modules:", "\u0002push\u000f: x")
        // ZNC doesn't say the list has ended: it's done once *status goes quiet.
        h.later(2_500)
        h.waitFor { h.mode() == ZncPushMode.NETWORK }
    }

    @Test
    fun checkingFindsItForTheWholeAccount() {
        val h = znc()
        h.vm.checkZncPush(h.netId)
        h.sent { it == "ZNC *status ListMods" }
        h.status("User modules:", "\u0002push\u000f", "", "Network modules:", "\u0002simple_away\u000f")
        h.later(2_500)
        h.waitFor { h.mode() == ZncPushMode.USER }
    }

    @Test
    fun nothingIsLoadedWithoutAsking() {
        val h = znc()
        h.vm.startZncPushSetup(h.netId, ZncPushMode.NETWORK)
        h.sent { it == "ZNC *status ListMods" }
        h.status("Your user has no modules loaded.", "This network has no modules loaded.")
        h.waitFor { h.prompts().any { it.module == "push" && it.netId == h.netId } }
        assertTrue(h.server.pending().none { it.startsWith("ZNC *status LoadMod") })
        h.vm.answerZncLoad(h.prompts().single().id, allow = false, dontAsk = false)
        h.waitFor { h.prompts().isEmpty() }
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().none { it.startsWith("ZNC *status LoadMod") })
        assertEquals(ZncPushMode.NONE, h.mode())
    }

    @Test
    fun agreeingLoadsItAndCanStopTheAsking() {
        val h = znc()
        h.vm.startZncPushSetup(h.netId, ZncPushMode.NETWORK)
        h.sent { it == "ZNC *status ListMods" }
        h.status("Your user has no modules loaded.", "This network has no modules loaded.")
        h.waitFor { h.prompts().isNotEmpty() }
        h.vm.answerZncLoad(h.prompts().single().id, allow = true, dontAsk = true)
        h.sent { it == "ZNC *status LoadMod push" }
        h.waitFor { h.vm.state.value.settings.zncAutoLoadPush }
    }

    @Test
    fun forTheAccountItsLoadedAsTheUsers() {
        val h = znc(autoLoad = true)
        h.vm.startZncPushSetup(h.netId, ZncPushMode.USER)
        h.sent { it == "ZNC *status ListMods" }
        h.status("Your user has no modules loaded.", "This network has no modules loaded.")
        h.sent { it == "ZNC *status LoadMod --type=user push" }
        assertTrue(h.prompts().isEmpty())
    }

    @Test
    fun aFailedLoadIsntTakenForSuccess() {
        val h = znc(autoLoad = true)
        h.vm.startZncPushSetup(h.netId, ZncPushMode.NETWORK)
        h.sent { it == "ZNC *status ListMods" }
        h.status("Your user has no modules loaded.", "This network has no modules loaded.")
        h.sent { it == "ZNC *status LoadMod push" }
        h.status("Unable to load module [push]: Unable to find module [push]")
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().none { it.startsWith("ZNC *push set") })
        assertEquals(ZncPushMode.NONE, h.mode())
    }

    @Test
    fun turningItOffUnloadsItAsItWasLoaded() {
        val h = app(profile = { copy(isBouncer = true, zncPushMode = ZncPushMode.USER) })
        h.vm.turnOffZncPush(h.netId)
        h.sent { it == "ZNC *status UnloadMod --type=user push" }
        h.waitFor { h.mode() == ZncPushMode.NONE }
    }

    @Test
    fun aSilentZncIsGivenUpOn() {
        val h = znc()
        h.vm.startZncPushSetup(h.netId, ZncPushMode.NETWORK)
        h.sent { it == "ZNC *status ListMods" }
        h.later(16_000)
        assertTrue(h.prompts().isEmpty())
        assertTrue(h.server.pending().none { it.startsWith("ZNC *status LoadMod") })
    }

    @Test
    fun turningPushOffStopsZncPostingToTheOldAddress() {
        val h = app(profile = { copy(isBouncer = true, zncPushMode = ZncPushMode.NETWORK) }, settings = { copy(webPushEnabled = true) })
        // Set up by Heidrun, pointed at this phone's address.
        fail.terrible.dev.heidrun.push.WebPushManager.rememberZncUri(h.ctx, h.netId, "https://push.example/up1")
        h.vm.applyWebPushSetting(false)
        h.sent { it == "ZNC *status UnloadMod --type=network push" }
        h.waitFor { h.mode() == ZncPushMode.NONE }
    }

    @Test
    fun turningPushOffLeavesAZncPushHeidrunDidntSetUp() {
        // Loaded and pointed elsewhere by you, such as at Pushover.
        val h = app(profile = { copy(isBouncer = true, zncPushMode = ZncPushMode.NETWORK) }, settings = { copy(webPushEnabled = true) })
        h.vm.applyWebPushSetting(false)
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().none { it.startsWith("ZNC *status UnloadMod") })
        assertEquals(ZncPushMode.NETWORK, h.mode())
    }

    @Test
    fun aZncConnectingWithPushOffHasItsPushTurnedOff() {
        // Pointed at this phone by Heidrun, and push turned off while it wasn't connected.
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        fail.terrible.dev.heidrun.push.WebPushManager.rememberZncUri(ctx, "test", "https://push.example/up1")
        val h = app(profile = { copy(isBouncer = true, bouncerKind = BouncerKind.ZNC, zncPushMode = ZncPushMode.NETWORK) })
        assertEquals("test", h.netId)
        h.sent { it == "ZNC *status UnloadMod --type=network push" }
        h.waitFor { h.mode() == ZncPushMode.NONE }
    }
}
