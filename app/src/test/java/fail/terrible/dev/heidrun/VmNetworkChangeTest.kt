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

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities

/**
 * The phone's own connection coming and going: what's dropped at once, what comes back when the
 * internet does, a connection too unstable to keep retrying, and exiting.
 */
class VmNetworkChangeTest : VmTest() {
    private val VmHarness.cm get() = ctx.getSystemService(ConnectivityManager::class.java)
    private fun VmHarness.callbacks() = shadowOf(cm).networkCallbacks.toList()

    /** The phone's network, with internet or with none. */
    private fun VmHarness.internet(on: Boolean, validated: Boolean = on) {
        val caps = ShadowNetworkCapabilities.newInstance()
        if (on) {
            shadowOf(caps).addTransportType(NetworkCapabilities.TRANSPORT_VPN)
            shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        if (validated) shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
    }

    private fun VmHarness.lost() { internet(false); callbacks().forEach { it.onLost(cm.activeNetwork!!) } }
    private fun VmHarness.available() { internet(true); callbacks().forEach { it.onAvailable(cm.activeNetwork!!) } }

    private fun VmHarness.connected() = vm.state.value.connections[netId]?.connected == true
    private fun VmHarness.registered() = connected() && vm.runtimes[netId]?.client?.registered == true

    private fun VmHarness.idle(ms: Long) {
        val until = System.currentTimeMillis() + ms
        waitFor(ms + TEST_TIMEOUT_MS) { System.currentTimeMillis() >= until }
    }

    private fun VmHarness.says(text: String) = waitFor { lines("*server*").any { text in it } }

    @Test
    fun losingTheInternetDropsTheConnectionAtOnceAndItComesBackWithIt() {
        val h = app()
        h.join("#c", "me")
        h.lost()
        h.waitFor { !h.connected() }
        h.says(h.ctx.getString(R.string.status_network_lost))
        // Nothing is tried while there's no internet to try it on.
        h.idle(1500)
        assertEquals(1, h.server.connections)

        h.available()
        h.says(h.ctx.getString(R.string.status_network_available_reconnect))
        h.waitFor { h.server.connections >= 2 && h.registered() }
        h.sent { it == "JOIN #c" }
    }

    @Test
    fun reconnectingYourselfRejoinsTheChannelsYouJoined() {
        val h = app()
        h.vm.sendInput("/join #mine", h.vm.bufKey(h.netId, "*server*"))
        h.sent { it == "JOIN #mine" }
        h.hear(":me!u@h JOIN #mine")
        h.vm.sendInput("/reconnect", h.vm.bufKey(h.netId, "*server*"))
        h.waitFor { h.server.connections >= 2 && h.registered() }
        h.waitFor { h.server.pending().count { it == "JOIN #mine" } >= 2 }
    }

    /** Wi-Fi and mobile data coming up together each say so: the network is still dialled once. */
    @Test
    fun twoNetworksComingBackTogetherConnectOnce() {
        val h = app()
        h.lost()
        h.waitFor { !h.connected() }
        h.internet(true)
        h.callbacks().forEach { it.onAvailable(h.cm.activeNetwork!!) }
        h.callbacks().forEach { it.onAvailable(h.cm.activeNetwork!!) }
        h.waitFor { h.server.connections >= 2 && h.registered() }
        h.idle(2500)
        assertEquals(2, h.server.connections)
        assertTrue(h.registered())
    }

    @Test
    fun withAutoReconnectOffItSaysDisconnectedAndStaysDown() {
        val h = app { copy(autoReconnectEnabled = false) }
        h.lost()
        h.waitFor { !h.connected() }
        h.says("*** " + h.ctx.getString(R.string.status_disconnected))
        h.available()
        h.idle(2000)
        assertEquals(1, h.server.connections)
    }

    @Test
    fun aNetworkThatComesBackOnlineWithoutDroppingReconnects() {
        val h = app()
        h.lost()
        h.waitFor { !h.connected() }
        // Wi-Fi stays joined while the router restarts: it only stops and starts being validated.
        h.internet(true, validated = false)
        h.callbacks().forEach { it.onCapabilitiesChanged(h.cm.activeNetwork!!, h.cm.getNetworkCapabilities(h.cm.activeNetwork)!!) }
        h.internet(true)
        h.callbacks().forEach { it.onCapabilitiesChanged(h.cm.activeNetwork!!, h.cm.getNetworkCapabilities(h.cm.activeNetwork)!!) }
        h.waitFor { h.server.connections >= 2 && h.registered() }
    }

    @Test
    fun aDisconnectedNetworkIsntBroughtBackByTheInternet() {
        val h = app()
        h.vm.sendInput("/disconnect", h.vm.bufKey(h.netId, "*server*"))
        h.waitFor { !h.connected() }
        h.lost()
        h.available()
        h.idle(2000)
        assertEquals(1, h.server.connections)
    }

    @Test
    fun anUnstableConnectionWaitsOutItsCooldownThenComesBack() {
        val h = app()
        h.vm.markFlapPaused(h.netId)
        h.server.drop()
        h.waitFor { !h.connected() }
        h.idle(2000)
        assertEquals(1, h.server.connections)

        h.vm.scheduleFlapResume(h.netId, 1000)
        h.says(h.ctx.getString(R.string.status_cooldown_over))
        h.waitFor { h.server.connections >= 2 && h.registered() }
    }

    @Test
    fun exitingQuitsAndNothingComesBack() {
        val h = app()
        h.vm.exitApp()
        h.sent { it.startsWith("QUIT") }
        h.server.drop()
        h.waitFor { !h.connected() }
        h.available()
        h.idle(2000)
        assertEquals(1, h.server.connections)
        assertTrue(h.vm.desiredConnected.isEmpty())
        assertFalse(h.vm.autoReconnectAllowed(h.netId))
    }
}
