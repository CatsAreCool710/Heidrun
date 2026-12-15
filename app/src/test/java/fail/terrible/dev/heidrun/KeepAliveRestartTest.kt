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

import android.app.Service
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Android starts the connection service again after the app was stopped, with nothing to say. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeepAliveRestartTest {
    private fun shown(service: KeepAliveService): String =
        shadowOf(service).lastForegroundNotification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString() +
            " | " + shadowOf(service).lastForegroundNotification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)

    @Test
    fun aRestartDoesntSayConnected() {
        val service = Robolectric.buildService(KeepAliveService::class.java).create().get()
        val before = shown(service)
        // As a sticky restart is: no intent at all.
        service.onStartCommand(null, Service.START_FLAG_RETRY, 1)
        assertEquals(before, shown(service))
        val connected = service.getString(R.string.vm_status_connected)
        assert(connected !in shown(service)) { shown(service) }
    }

    /**
     * After Android ended the process, the restarted service is all there is: it starts the app's
     * connections again, as nothing else will until Heidrun is opened.
     */
    @Test
    fun aRestartPicksUpTheConnections() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<HeidrunApp>()
        val service = Robolectric.buildService(KeepAliveService::class.java).create().get()
        assertNull(app.ircViewModelOrNull)
        service.onStartCommand(null, Service.START_FLAG_RETRY, 1)
        val vm = app.ircViewModelOrNull
        assertNotNull(vm)
        // Its coroutines and connections stop with the test, as an activity's store would stop them.
        androidx.lifecycle.ViewModelStore().apply { put("vm", vm!!) }.clear()
    }

    /**
     * A network connected when Android ended Heidrun, with its own Connect on app start off and
     * Connect when Heidrun starts off too, as the person left it: [start] builds the view model as
     * the process starts, and the result is whether it connected.
     */
    private fun leftConnectedComesBack(start: (HeidrunApp) -> Unit): Pair<Boolean, Set<String>> {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<HeidrunApp>()
        val server = FakeIrcServer("echo-message")
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addTransportType(android.net.NetworkCapabilities.TRANSPORT_VPN)
        for (c in listOf(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET, android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED, android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) {
            shadowOf(caps).addCapability(c)
        }
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
        FakeAndroidKeyStore.install()
        val net = fail.terrible.dev.heidrun.data.NetworkProfile(
            id = "left", name = "Left", host = "127.0.0.1", port = server.port,
            useTls = false, allowInsecurePlaintext = true, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "u", realname = "r",
            saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList(),
            autoClientCert = false, sendPace = SendPace.OFF, autoConnect = false,
        )
        kotlinx.coroutines.runBlocking {
            app.repo.upsertNetwork(net)
            app.repo.updateSettings { it.copy(connectOnStart = false, keepAliveInBackground = true, termsAccepted = true) }
            app.repo.setDesiredNetworkIds(setOf(net.id))
        }
        start(app)
        val vm = app.ircViewModelOrNull!!
        try {
            // Long enough for a connection on a busy machine; the one that shouldn't come stays down.
            val deadline = System.currentTimeMillis() + TEST_TIMEOUT_MS
            while (System.currentTimeMillis() < deadline && vm.state.value.connections[net.id]?.connected != true) {
                shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(10))
                Thread.sleep(5)
            }
            return (vm.state.value.connections[net.id]?.connected == true) to vm.desiredConnected.toSet()
        } finally {
            runCatching { vm.disconnectNetwork(net.id) }
            androidx.lifecycle.ViewModelStore().apply { put("vm", vm) }.clear()
            server.close()
        }
    }

    /**
     * Android restarting the service is the only sign that it ended Heidrun: what was connected
     * then comes back, whatever the network's own Connect on app start switch says.
     */
    @Test
    fun aRestartBringsBackANetworkWithConnectOnAppStartOff() {
        val (connected, wanted) = leftConnectedComesBack {
            val service = Robolectric.buildService(KeepAliveService::class.java).create().get()
            service.onStartCommand(null, Service.START_FLAG_RETRY, 1)
        }
        assertTrue("not connected; wanted=$wanted", connected)
    }

    /** Opening Heidrun, rather than Android restarting it, still goes by the switch. */
    @Test
    fun openingHeidrunDoesntBringBackANetworkWithConnectOnAppStartOff() {
        val (connected, wanted) = leftConnectedComesBack { it.ircViewModel }
        assertFalse(connected)
        assertFalse(wanted.toString(), "left" in wanted)
    }
}
