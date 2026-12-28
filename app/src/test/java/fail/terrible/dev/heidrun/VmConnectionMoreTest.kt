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
import fail.terrible.dev.heidrun.connection.ConnectionConstants
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities

/** Connecting and staying connected: what holds a connect back, backing off, and quitting. */
class VmConnectionMoreTest : VmTest() {
    private fun VmHarness.registered() =
        vm.state.value.connections[netId]?.connected == true && vm.runtimes[netId]?.client?.registered == true

    private fun VmHarness.down() = waitFor { vm.state.value.connections[netId]?.connected != true }
    private fun VmHarness.backFor(n: Int) = waitFor { server.connections >= n && registered() }
    private fun VmHarness.status() = vm.state.value.connections[netId]?.status
    private fun VmHarness.profile() = vm.state.value.networks.first { it.id == netId }
    private fun VmHarness.say(id: Int, vararg args: Any) = ctx.getString(id, *args)

    private fun VmHarness.idle(ms: Long) {
        val until = System.currentTimeMillis() + ms
        waitFor(ms + TEST_TIMEOUT_MS) { System.currentTimeMillis() >= until }
    }

    /** The phone's network as Android reports it: a VPN, with internet or not, metered or not. */
    private fun VmHarness.network(internet: Boolean, unmetered: Boolean = true) {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addTransportType(NetworkCapabilities.TRANSPORT_VPN)
        if (internet) shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (unmetered) shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
    }

    @Test
    fun aPlaintextServerIsntDialledUntilAllowed() {
        val h = app(profile = { copy(allowInsecurePlaintext = false) }, registers = false)
        h.waitFor { h.vm.state.value.plaintextWarningNetworkId == h.netId }
        assertEquals(h.say(R.string.vm_status_plaintext_disabled), h.status())
        assertFalse(h.netId in h.vm.desiredConnected)
        h.idle(300)
        assertEquals(0, h.server.connections)
    }

    @Test
    fun aNetworkThatIsntThereIsSaidToBeNotConfigured() {
        val h = app()
        h.vm.connectNetwork("nowhere")
        h.waitFor { h.vm.state.value.connections["nowhere"]?.status == h.say(R.string.vm_status_not_configured) }
        assertFalse("nowhere" in h.vm.desiredConnected)
    }

    @Test
    fun whoWasTypingIsForgottenWhenTheConnectionGoes() {
        val h = app(caps = "echo-message message-tags")
        h.join("#c", "me", "bob")
        h.hear("@+typing=active :bob!b@h TAGMSG #c")
        h.waitFor { "bob" in h.buffer("#c")!!.typingNicks }
        h.server.drop()
        // Not still typing, as nothing would say otherwise now.
        h.waitFor(5_000) { h.buffer("#c")!!.typingNicks.isEmpty() }
    }

    @Test
    fun withNoNetworkItWaitsAndComesBackWhenOneReturns() {
        val h = app()
        h.network(internet = false)
        h.server.drop()
        h.waitFor { h.lines("*server*").any { it == "*** " + h.say(R.string.vm_turn_on_data) } }
        h.waitFor { h.status() == h.say(R.string.vm_status_waiting_network) }
        h.idle(300)
        assertEquals(1, h.server.connections)

        h.network(internet = true)
        val cm = h.ctx.getSystemService(ConnectivityManager::class.java)
        for (cb in shadowOf(cm).networkCallbacks) cb.onAvailable(cm.activeNetwork!!)
        h.backFor(2)
        assertTrue(h.lines("*server*").any { it == "*** " + h.say(R.string.status_network_available_reconnect) })
        // Said once, however often it looked.
        assertEquals(1, h.lines("*server*").count { it == "*** " + h.say(R.string.vm_turn_on_data) })
    }

    @Test
    fun startedAtBootItWaitsForWifiQuietly() {
        val h = app { copy(connectOnBootWifiOnly = true) }
        h.join("#c", "me")
        h.vm.bootWifiWait = true
        h.background()
        h.network(internet = true, unmetered = false)
        h.server.drop()
        h.waitFor { h.lines("*server*").any { it == "*** " + h.say(R.string.vm_waiting_for_wifi) } }
        h.waitFor { h.status() == h.say(R.string.vm_status_waiting_wifi) }
        // Waiting isn't failing: no backoff counting up, and nothing said in the channels.
        h.idle(1500)
        assertEquals(h.say(R.string.vm_status_waiting_wifi), h.status())
        assertFalse(h.lines("*server*").any { it.startsWith("*** Reconnecting in") })
        assertFalse(h.lines("#c").any { it.startsWith("*** Reconnecting in") })
        assertEquals(1, h.lines("*server*").count { it == "*** " + h.say(R.string.vm_waiting_for_wifi) })
        assertEquals(1, h.server.connections)
        // Wi-Fi comes, and it connects.
        h.network(internet = true, unmetered = true)
        h.backFor(2)
    }

    @Test
    fun openingHeidrunEndsTheWaitForWifi() {
        val h = app { copy(connectOnBootWifiOnly = true) }
        h.vm.bootWifiWait = true
        h.background()
        h.network(internet = true, unmetered = false)
        assertTrue(h.vm.waitingForWifi())
        // Opening Heidrun ends the wait for good: you can choose mobile data yourself.
        AppVisibility.isActivityStarted = true
        assertFalse(h.vm.waitingForWifi())
        AppVisibility.isActivityStarted = false
        assertFalse(h.vm.waitingForWifi())
    }

    @Test
    fun wifiEndsTheWaitToo() {
        val h = app { copy(connectOnBootWifiOnly = true) }
        h.vm.bootWifiWait = true
        h.background()
        h.network(internet = true, unmetered = false)
        assertTrue(h.vm.waitingForWifi())
        h.network(internet = true, unmetered = true)
        assertFalse(h.vm.waitingForWifi())
        h.network(internet = true, unmetered = false)
        assertFalse(h.vm.waitingForWifi())
    }

    @Test
    fun threeTimeoutsPauseReconnectingUntilYouReconnect() {
        val h = app { copy(autoReconnectEnabled = false) }
        repeat(3) { h.vm.handleEvent(h.netId, IrcEvent.Disconnected("Read timed out", DisconnectCode.READ_TIMEOUT)) }
        assertTrue(h.netId in h.vm.flapPaused)
        assertTrue(h.lines("*server*").any { it.startsWith("*** ⚠ Connection is unstable: 3 ping timeouts in the last 15 minutes") })
        assertEquals(h.say(R.string.vm_status_unstable_reconnect), h.status())
        h.waitFor { h.suspending { h.repo.readFlapPaused() }.containsKey(h.netId) }

        h.vm.reconnectNetwork(h.netId)
        h.backFor(2)
        assertFalse(h.netId in h.vm.flapPaused)
        h.waitFor { !h.suspending { h.repo.readFlapPaused() }.containsKey(h.netId) }
    }

    @Test
    fun aConnectionFailureIsntCountedAsUnstable() {
        val h = app { copy(autoReconnectEnabled = false) }
        repeat(3) { h.vm.handleEvent(h.netId, IrcEvent.Disconnected("Connection refused", DisconnectCode.HOST_UNREACHABLE)) }
        assertFalse(h.netId in h.vm.flapPaused)
    }

    @Test
    fun whenThePauseEndsItReconnects() {
        val h = app()
        h.vm.markFlapPaused(h.netId)
        h.server.drop()
        h.down()
        h.waitFor { h.status() == h.say(R.string.vm_status_unstable_reconnect) }
        h.idle(500)
        assertEquals(1, h.server.connections)
        h.vm.scheduleFlapResume(h.netId, 0)
        h.backFor(2)
        assertTrue(h.lines("*server*").any { it == "*** " + h.say(R.string.status_cooldown_over) })
        assertFalse(h.netId in h.vm.flapPaused)
    }

    @Test
    fun aStoredPauseOutlivesARestartButNotItsTime() {
        val h = app()
        val now = System.currentTimeMillis()
        val window = ConnectionConstants.FLAP_WINDOW_MS
        // Under the app's own lock, as connecting also rewrites the store.
        h.suspending { h.vm.flapPausedLock.withLock { h.repo.writeFlapPaused(mapOf("long ago" to now - 2 * window - 60_000, "lately" to now - 60_000)) } }
        h.vm.flapPaused.clear()
        h.vm.flapPausedLoaded = false
        h.suspending { h.vm.ensureFlapPausedLoaded() }
        assertEquals(setOf("lately"), h.vm.flapPaused.toSet())
        // Its end is timed in this run too, and the old one is dropped from the store.
        assertTrue("lately" in h.vm.flapResumeJobs)
        assertEquals(setOf("lately"), h.suspending { h.repo.readFlapPaused() }.keys)
    }

    /**
     * Heidrun started again on a network that connects on app start, during its pause for being
     * unstable: it says so and waits, and connects when the pause ends.
     */
    private fun startedDuringAPause(keepAlive: Boolean) {
        val h = app(profile = { copy(autoConnect = true) }) { copy(connectOnStart = true, keepAliveInBackground = keepAlive) }
        h.vm.markFlapPaused(h.netId)
        h.server.drop()
        h.down()
        h.waitFor { h.netId in h.suspending { h.repo.readFlapPaused() } }
        val again = IrcViewModel(h.repo, h.ctx)
        val store = androidx.lifecycle.ViewModelStore().also { it.put("again", again) }
        try {
            h.waitFor { again.autoConnectAttempted && again.desiredNetworkIdsApplied }
            h.waitFor { again.state.value.connections[h.netId]?.status == h.say(R.string.vm_status_unstable_reconnect) }
            h.idle(500)
            assertEquals(1, h.server.connections)
            assertTrue(h.netId in again.flapPaused)
            again.scheduleFlapResume(h.netId, 0)
            h.waitFor { again.state.value.connections[h.netId]?.connected == true }
        } finally {
            store.clear()
        }
    }

    @Test
    fun connectOnAppStartWaitsOutAPause() = startedDuringAPause(keepAlive = true)

    @Test
    fun connectOnAppStartWaitsOutAPauseWithKeepAliveOff() = startedDuringAPause(keepAlive = false)

    @Test
    fun aRepeatedStatusLineIsCountedNotRepeated() {
        val h = app()
        h.join("#c", "me")
        assertTrue(h.vm.appendConnStatus(h.netId, "*** Trouble", broadcast = true))
        assertFalse(h.vm.appendConnStatus(h.netId, "*** Trouble", broadcast = true))
        assertFalse(h.vm.appendConnStatus(h.netId, "*** Trouble", broadcast = true))
        val server = h.lines("*server*").filter { it.startsWith("*** Trouble") }
        assertEquals(listOf("*** Trouble (×3)"), server)
        // The channel has it once, as it was first said.
        assertEquals(listOf("*** Trouble"), h.lines("#c").filter { it.startsWith("*** Trouble") })
        // Another line in between still lets the count go on.
        h.vm.appendConnStatus(h.netId, "*** Other")
        h.vm.appendConnStatus(h.netId, "*** Other")
        assertEquals(listOf("*** Trouble (×3)", "*** Other (×2)"), h.lines("*server*").filter { it.startsWith("*** Trouble") || it.startsWith("*** Other") })
        // Once registered again, the same trouble is a new line.
        h.vm.resetConnStatusDedup(h.netId)
        assertTrue(h.vm.appendConnStatus(h.netId, "*** Other"))
        assertEquals(2, h.lines("*server*").count { it.startsWith("*** Other") })
    }

    @Test
    fun aFailedRetryWaitsLongerEachTime() {
        val h = app { copy(autoReconnectDelaySec = 5) }
        // The server is gone: the first try fails at once, so the second waits.
        h.server.close()
        h.server.drop()
        val wait = Regex("""\*\*\* Reconnecting in (\d+)s \(attempt 2\)…""")
        h.waitFor { h.lines("*server*").any { wait.matches(it) } }
        val secs = h.lines("*server*").firstNotNullOf { wait.matchEntire(it) }.groupValues[1].toInt()
        // The delay you set, give or take a tenth.
        assertTrue("$secs", secs in 4..6)
        assertTrue(h.status()!!, h.status()!!.startsWith("Reconnecting in"))
        // A server you were on is only down for now, so it's tried again rather than given up on.
        assertFalse(h.netId in h.vm.authBlockedReconnect)
    }

    /** Dropped twice, so it's counting down to its next try. */
    private fun waitingToReconnect(): VmHarness {
        val h = app { copy(autoReconnectDelaySec = 5) }
        h.server.drop()
        h.backFor(2)
        h.server.drop()
        h.waitFor { h.status()!!.startsWith("Reconnecting in") }
        return h
    }

    /** It says it's disconnected, and nothing is left that would try again. */
    private fun VmHarness.stopped() {
        waitFor { status() == say(R.string.vm_status_disconnected) && netId !in vm.autoReconnectJobs }
        assertEquals(2, server.connections)
        // Still wanted, so turning it back on and coming back to Heidrun reconnects it.
        assertTrue(netId in vm.desiredConnected)
    }

    @Test
    fun turningAutoReconnectOffEndsTheWaitToReconnect() {
        val h = waitingToReconnect()
        h.vm.updateSettings { copy(autoReconnectEnabled = false) }
        h.stopped()
    }

    @Test
    fun turningANetworksAutoReconnectOffEndsItsWaitToReconnect() {
        val h = waitingToReconnect()
        h.suspending { h.repo.updateNetworkProfile(h.netId) { it.copy(autoReconnect = false) } }
        h.stopped()
    }

    /** Past every wait, about to dial, a retry still looks at whether it's meant to. */
    @Test
    fun aRetryAboutToDialDoesntOnceAutoReconnectIsOff() {
        val h = app()
        val lock = h.vm.netLock(h.netId)
        h.suspending { lock.lock() }
        h.server.drop()
        h.waitFor { h.status() == h.say(R.string.vm_status_retrying) }
        // Changed in the state alone, so nothing but the retry's own check can stop it.
        h.vm._state.update { it.copy(settings = it.settings.copy(autoReconnectEnabled = false)) }
        lock.unlock()
        h.waitFor { h.netId !in h.vm.autoReconnectJobs }
        h.waitFor { h.status() == h.say(R.string.vm_status_disconnected) }
        assertEquals(1, h.server.connections)
    }

    /** A Connect of yours that waits for the phone's network isn't a retry, so it still goes ahead. */
    @Test
    fun aConnectWaitingForTheNetworkStillGoesAheadWithAutoReconnectTurnedOff() {
        val h = app()
        h.disconnected()
        h.network(internet = false)
        h.vm.connectNetwork(h.netId)
        h.waitFor { h.status() == h.say(R.string.vm_status_waiting_network) }
        h.vm.updateSettings { copy(autoReconnectEnabled = false) }
        h.idle(300)
        assertEquals(h.say(R.string.vm_status_waiting_network), h.status())
        h.network(internet = true)
        val cm = h.ctx.getSystemService(ConnectivityManager::class.java)
        for (cb in shadowOf(cm).networkCallbacks) cb.onAvailable(cm.activeNetwork!!)
        h.backFor(2)
    }

    /** Past the second try: twice the wait before each time, up to 3 minutes, or the interval if it's longer. */
    @Test
    fun theWaitDoublesUpToThreeMinutes() {
        assertEquals(listOf(5L, 10L, 20L, 40L, 80L, 160L, 180L, 180L), (1..8).map { reconnectWaitSec(it, 5) })
        assertEquals(listOf(30L, 60L, 120L, 180L, 180L), (1..5).map { reconnectWaitSec(it, 30) })
        // However many tries, never past the ceiling, nor overflowing.
        assertEquals(180L, reconnectWaitSec(30, 5))
        assertEquals(180L, reconnectWaitSec(Int.MAX_VALUE, ConnectionConstants.RECONNECT_BASE_DELAY_MIN_SEC))
        // An interval longer than 3 minutes is the wait each time.
        assertEquals(listOf(300L, 300L, 300L), (1..3).map { reconnectWaitSec(it, 300) })
    }

    @Test
    fun anIntervalLongerThanThreeMinutesIsKept() {
        val h = app { copy(autoReconnectDelaySec = 300) }
        h.server.close()
        h.server.drop()
        val wait = Regex("""\*\*\* Reconnecting in (\d+)s \(attempt 2\)…""")
        h.waitFor { h.lines("*server*").any { wait.matches(it) } }
        val secs = h.lines("*server*").firstNotNullOf { wait.matchEntire(it) }.groupValues[1].toInt()
        // More than 3 minutes, as it's the interval you set, give or take a tenth.
        assertTrue("$secs", secs in 270..330)
    }

    /** A port nothing listens on, so connecting is refused. */
    private fun closedPort() = java.net.ServerSocket(0).use { it.localPort }

    @Test
    fun aHostNeverReachedHaltsReconnecting() {
        val h = app(profile = { copy(port = closedPort()) }, registers = false)
        h.waitFor { h.lines("*server*").any { it == "*** " + h.say(R.string.vm_halted_unreachable) } }
        assertTrue(h.netId in h.vm.authBlockedReconnect)
    }

    @Test
    fun aHostConnectedToBeforeIsTriedAgainAfterARestart() {
        // Saved as having connected before the app was last closed, and down as it starts.
        val h = app(profile = { copy(port = closedPort(), hasConnected = true) }, registers = false)
        val wait = Regex("""\*\*\* Reconnecting in (\d+)s \(attempt \d+\)…""")
        h.waitFor { h.lines("*server*").any { wait.matches(it) } }
        assertFalse(h.netId in h.vm.authBlockedReconnect)
        assertFalse(h.lines("*server*").any { it == "*** " + h.say(R.string.vm_halted_unreachable) })
    }

    @Test
    fun aProxyNotRunningIsSaidAndTriedAgain() {
        // As Orbot not started yet: nothing on its port.
        val port = closedPort()
        val h = app(profile = { copy(proxyType = fail.terrible.dev.heidrun.connection.ProxyType.SOCKS5, proxyHost = "127.0.0.1", proxyPort = port) },
            registers = false)
        val said = h.say(R.string.core_err_proxy_unreachable, "127.0.0.1:$port")
        h.waitFor { h.lines("*server*").any { said in it } }
        val wait = Regex("""\*\*\* Reconnecting in (\d+)s \(attempt \d+\)…""")
        h.waitFor { h.lines("*server*").any { wait.matches(it) } }
        // Not taken for a wrong address, though it was never connected.
        assertFalse(h.netId in h.vm.authBlockedReconnect)
    }

    @Test
    fun connectingIsRememberedUntilTheHostOrPortChanges() {
        val h = app()
        h.waitFor { h.profile().hasConnected }
        // Renaming it is still the same server.
        h.vm.saveEditingNetwork(h.profile().copy(name = "Renamed"), null, false)
        h.waitFor { h.profile().name == "Renamed" }
        assertTrue(h.profile().hasConnected)
        val port = closedPort()
        h.vm.saveEditingNetwork(h.profile().copy(port = port), null, false)
        h.waitFor { h.profile().port == port }
        assertFalse(h.profile().hasConnected)
    }

    @Test
    fun rmreconnsStopsAWaitingReconnectAndLeavesItDisconnected() {
        val h = app { copy(autoReconnectDelaySec = 5) }
        h.server.drop()
        h.down()
        h.waitFor { h.netId in h.vm.desiredConnected && h.status() != h.say(R.string.vm_status_connected) }
        h.vm.sendInput("/rmreconns", h.vm.bufKey(h.netId, "*server*"))
        val name = h.vm.state.value.networks.first { it.id == h.netId }.name
        h.waitFor { h.lines("*server*").any { it == "*** " + h.say(R.string.vm_rmreconns_done, name) } }
        h.waitFor { h.status() == h.say(R.string.vm_status_disconnected) }
        assertFalse(h.netId in h.vm.desiredConnected)
        // The first try comes at once, so one may have been on its way: the server counts it late.
        h.idle(300)
        val tries = h.server.connections
        // Past where it would have tried again: nothing does.
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(60))
        h.idle(300)
        assertEquals(tries, h.server.connections)
        assertTrue(h.vm.state.value.connections[h.netId]?.connected != true)
    }

    @Test
    fun rmreconnsLeavesAConnectedNetworkAlone() {
        val h = app()
        h.vm.sendInput("/rmreconns", h.vm.bufKey(h.netId, "*server*"))
        h.waitFor { h.lines("*server*").any { it == "*** " + h.say(R.string.vm_rmreconns_none) } }
        assertTrue(h.registered())
        assertTrue(h.netId in h.vm.desiredConnected)
    }

    @Test
    fun inTheBackgroundTheWaitToReconnectWakesThePhone() {
        val h = app()
        h.background()
        // The server gone: the first try at once fails, and a wait of seconds follows.
        h.server.close()
        h.server.drop()
        val am = shadowOf(h.ctx.getSystemService(android.app.AlarmManager::class.java))
        // Counted by the clock, the time asleep included, as an alarm that wakes the phone.
        h.waitFor { am.scheduledAlarms.any { it.tag == RECONNECT_ALARM_TAG && it.type == android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP } }
        val retry = "*** " + h.say(R.string.status_retry_connect, "2")
        assertFalse(retry in h.lines("*server*"))
        am.fireAlarm(am.scheduledAlarms.first { it.tag == RECONNECT_ALARM_TAG })
        h.waitFor { retry in h.lines("*server*") }
    }

    @Test
    fun batterySaverHoldsReconnectingInTheBackground() {
        val h = app()
        h.background()
        shadowOf(h.ctx.getSystemService(android.os.PowerManager::class.java)).setIsPowerSaveMode(true)
        h.server.drop()
        h.waitFor { h.lines("*server*").any { it == "*** " + h.say(R.string.status_battery_saver_paused) } }
        h.waitFor { h.status() == h.say(R.string.vm_status_paused_battery) }
        h.idle(300)
        assertEquals(1, h.server.connections)
    }

    @Test
    fun swipedAwayWithoutStayingConnectedItEndsAsExitDoes() {
        val h = app { copy(keepAliveInBackground = false, loggingEnabled = true, quitMessage = "off now") }
        org.robolectric.shadows.ShadowProcess.clearKilledProcesses()
        h.join("#c", "bob")
        h.hear(":bob!b@h PRIVMSG #c :last words")
        h.waitFor { "last words" in h.lines("#c") }
        val log = java.io.File(java.io.File(java.io.File(h.ctx.filesDir, "logs"), h.vm.logs.networkDirName("Test")), "#c.txt")
        assertTrue(h.vm.onSwipedAway())
        h.server.expect { it == "QUIT :off now" }
        // Nothing left running: the process ends, the log written out first.
        h.waitFor { org.robolectric.shadows.ShadowProcess.wasKilled(android.os.Process.myPid()) }
        assertTrue("last words" in log.readText())
        assertTrue(h.vm.desiredConnected.isEmpty())
        assertEquals(emptyList<String>(), h.notifications())
    }

    @Test
    fun swipedAwayWithoutStayingConnectedAndNothingConnectedItStillEnds() {
        val h = app { copy(keepAliveInBackground = false) }
        org.robolectric.shadows.ShadowProcess.clearKilledProcesses()
        h.vm.disconnectNetwork(h.netId)
        h.waitFor { h.vm.runtimes.isEmpty() }
        assertTrue(h.vm.onSwipedAway())
        h.waitFor { org.robolectric.shadows.ShadowProcess.wasKilled(android.os.Process.myPid()) }
    }

    @Test
    fun swipedAwayWhileStayingConnectedChangesNothing() {
        val h = app { copy(keepAliveInBackground = true) }
        assertFalse(h.vm.onSwipedAway())
        assertTrue(h.registered())
        assertFalse(h.vm.exiting.get())
    }

    @Test
    fun exitQuitsThenRunsWhatComesAfter() {
        val h = app { copy(quitMessage = "bye") }
        var after = false
        h.vm.exitApp { after = true }
        h.server.expect { it == "QUIT :bye" }
        h.waitFor { after }
        assertTrue(h.vm.desiredConnected.isEmpty())
        h.idle(500)
        assertEquals(1, h.server.connections)
    }

    @Test
    fun exitWritesOutTheLogsFirst() {
        val h = app { copy(loggingEnabled = true) }
        h.join("#c", "bob")
        // Lines in quick succession wait in memory to be written out together.
        h.hear(":bob!b@h PRIVMSG #c :first")
        h.hear(":bob!b@h PRIVMSG #c :second")
        h.waitFor { "second" in h.lines("#c") }
        val log = java.io.File(java.io.File(java.io.File(h.ctx.filesDir, "logs"), h.vm.logs.networkDirName("Test")), "#c.txt")
        var atExit: String? = null
        // What comes after, as ending the process does, finds them written.
        h.vm.exitApp { atExit = if (log.exists()) log.readText() else "" }
        h.waitFor { atExit != null }
        assertTrue(atExit, "second" in atExit!!)
    }

    @Test
    fun exitWritesOutKeptHistoryFirst() {
        val h = app { copy(keepHistory = true) }
        h.join("#c", "bob")
        // The history's lane busy for a moment, as while its limits are applied.
        val busy = h.vm.appScope.launch(h.vm.historyLane) { Thread.sleep(1_500) }
        h.hear(":bob!b@h PRIVMSG #c :kept at exit")
        var atExit: List<String>? = null
        h.vm.exitApp { atExit = h.vm.history.lines(h.netId, "#c", 50, { 0L }).map { it.text } }
        h.waitFor { atExit != null }
        assertTrue(atExit.toString(), "kept at exit" in atExit!!)
        busy.cancel()
    }

    @Test
    fun aSecondExitWhileOneIsUnderWayIsLeftAlone() {
        val h = app { copy(quitMessage = "bye") }
        val ends = java.util.concurrent.atomic.AtomicInteger()
        h.vm.exitApp { ends.incrementAndGet() }
        h.vm.exitApp { ends.incrementAndGet() }
        h.server.expect { it == "QUIT :bye" }
        h.waitFor { ends.get() > 0 }
        h.idle(500)
        assertEquals(1, ends.get())
    }

    @Test
    fun exitStaysUnderWayWhenHeidrunComesToTheFront() {
        val h = app()
        var ended = false
        h.vm.exitApp { ended = true }
        // Exit on the notification opens Heidrun's window to do it, which then comes to the front.
        h.vm.onAppForegrounded()
        assertTrue(h.vm.appExitRequested)
        h.waitFor { ended }
        assertFalse(h.vm.autoReconnectAllowed(h.netId))
    }

    @Test
    fun exitTakesDownWhatWasShownWhileItQuit() {
        val h = app()
        h.background()
        // The network's lock held for a moment, as by a connect under way, so its quit waits.
        val holder = h.vm.appScope.launch { h.vm.withNetLock(h.netId) { kotlinx.coroutines.delay(1_000) } }
        h.waitFor { holder.isActive }
        var shown: List<String>? = null
        h.vm.exitApp { shown = h.notifications() }
        h.hear(":bob!b@h PRIVMSG me :still there?")
        h.waitFor { shown != null }
        assertEquals(emptyList<String>(), shown)
    }

    @Test
    fun exitIsntHeldUpByAConnectionThatWontQuit() {
        val h = app()
        // The network's lock held for good, as by a connect stuck on a network that has gone.
        val holder = h.vm.appScope.launch { h.vm.withNetLock(h.netId) { kotlinx.coroutines.awaitCancellation() } }
        try {
            var ended = false
            val started = System.currentTimeMillis()
            h.vm.exitApp { ended = true }
            h.waitFor(10_000) { ended }
            assertTrue(System.currentTimeMillis() - started < 8_000)
        } finally {
            holder.cancel()
        }
    }

    @Test
    fun exitEndsHeidrunAndRemovesItFromRecents() {
        val h = app()
        org.robolectric.shadows.ShadowProcess.clearKilledProcesses()
        val task = org.robolectric.shadows.ShadowAppTask.newInstance()
        shadowOf(h.ctx.getSystemService(android.app.ActivityManager::class.java)).setAppTasks(listOf(task))
        // Whichever window asked for it, or none, as when Heidrun is swiped away.
        h.vm.exitApp()
        h.waitFor { org.robolectric.shadows.ShadowProcess.wasKilled(android.os.Process.myPid()) }
        assertTrue(org.robolectric.shadow.api.Shadow.extract<org.robolectric.shadows.ShadowAppTask>(task).isFinishedAndRemoved)
        assertEquals(emptyList<String>(), h.notifications())
    }

    @Test
    fun typingExitEndsHeidrunAsExitDoes() {
        val h = app { copy(quitMessage = "bye") }
        org.robolectric.shadows.ShadowProcess.clearKilledProcesses()
        val task = org.robolectric.shadows.ShadowAppTask.newInstance()
        shadowOf(h.ctx.getSystemService(android.app.ActivityManager::class.java)).setAppTasks(listOf(task))
        h.vm.sendInput("/exit", h.vm.bufKey(h.netId, "*server*"))
        h.server.expect { it == "QUIT :bye" }
        h.waitFor { org.robolectric.shadows.ShadowProcess.wasKilled(android.os.Process.myPid()) }
        assertTrue(org.robolectric.shadow.api.Shadow.extract<org.robolectric.shadows.ShadowAppTask>(task).isFinishedAndRemoved)
        assertTrue(h.vm.desiredConnected.isEmpty())
        assertEquals(emptyList<String>(), h.notifications())
    }

    @Test
    fun aReasonTypedAfterExitIsTheQuitMessage() {
        val h = app { copy(quitMessage = "bye") }
        org.robolectric.shadows.ShadowProcess.clearKilledProcesses()
        h.vm.sendInput("/exit Back after the \$weekend", h.vm.bufKey(h.netId, "*server*"))
        // Sent as typed, as /quit sends it.
        h.server.expect { it == "QUIT :Back after the \$weekend" }
        h.waitFor { org.robolectric.shadows.ShadowProcess.wasKilled(android.os.Process.myPid()) }
    }

    @Test
    fun anExitAliasOfYourOwnRunsInstead() {
        val h = app { copy(commandAliases = commandAliases + ("exit" to "/echo not yet")) }
        org.robolectric.shadows.ShadowProcess.clearKilledProcesses()
        h.vm.sendInput("/exit", h.vm.bufKey(h.netId, "*server*"))
        h.waitFor { h.lines("*server*").any { "not yet" in it } }
        h.idle(500)
        assertFalse(h.vm.exiting.get())
        assertFalse(org.robolectric.shadows.ShadowProcess.wasKilled(android.os.Process.myPid()))
        assertTrue(h.registered())
    }

    @Test
    fun whatCountsAsTheLocalNetwork() {
        val h = app()
        for (lan in listOf("192.168.1.5", "10.0.0.1", "172.16.4.4", "[fe80::1%wlan0]", "fd00::1", "printer.local", "printer.local."))
            assertTrue(lan, h.vm.reachesLocalNetwork(lan))
        for (not in listOf("127.0.0.1", "::1", "localhost", "", "8.8.8.8", "2001:db8::1"))
            assertFalse(not, h.vm.reachesLocalNetwork(not))
        assertNull(h.vm.state.value.localNetworkWarningNetworkId)
    }

    @Test
    fun allowingPlaintextSavesItAndConnects() {
        val h = app(profile = { copy(allowInsecurePlaintext = false) }, registers = false)
        h.waitFor { h.vm.state.value.plaintextWarningNetworkId == h.netId }
        h.vm.allowPlaintextAndConnect(h.netId)
        h.backFor(1)
        assertNull(h.vm.state.value.plaintextWarningNetworkId)
        assertTrue(h.profile().allowInsecurePlaintext)
        val saved = h.suspending { h.repo.networksFlow.first() }
        assertTrue(saved.first { it.id == h.netId }.allowInsecurePlaintext)
        // From the Connect button, so its server buffer opens as that does.
        assertEquals(h.vm.bufKey(h.netId, "*server*"), h.vm.state.value.selectedBuffer)
    }

    @Test
    fun reconnectingStartsAFreshConnection() {
        val h = app()
        h.vm.setActiveNetwork(h.netId)
        h.vm.reconnectActive()
        h.backFor(2)
        assertTrue(h.server.pending().toString(), "QUIT :Reconnecting" in h.server.pending())
    }

    @Test
    fun reconnectingWhileDisconnectedConnects() {
        val h = app()
        h.vm.setActiveNetwork(h.netId)
        h.vm.disconnectActive()
        h.down()
        h.waitFor { h.vm.runtimes[h.netId] == null }
        h.vm.reconnectActive()
        h.backFor(2)
        assertTrue(h.netId in h.vm.desiredConnected)
    }

    /** Disconnected by hand, and the connection gone, ready to be connected again. */
    private fun VmHarness.disconnected() {
        vm.setActiveNetwork(netId)
        vm.disconnectActive()
        down()
        waitFor { vm.runtimes[netId] == null }
    }

    @Test
    fun connectingWithNoNetworkWaitsForOne() {
        val h = app()
        h.disconnected()
        h.network(internet = false)
        h.vm.connectNetwork(h.netId)
        h.waitFor { h.status() == h.say(R.string.vm_status_waiting_network) }
        assertEquals(1, h.lines("*server*").count { it == "*** " + h.say(R.string.vm_turn_on_data) })
        assertEquals(1, h.server.connections)
    }

    @Test
    fun connectingStartedAtBootOnMobileDataWaitsForWifi() {
        val h = app { copy(connectOnBootWifiOnly = true) }
        h.disconnected()
        h.vm.bootWifiWait = true
        h.background()
        h.network(internet = true, unmetered = false)
        h.vm.connectNetwork(h.netId)
        h.waitFor { h.status() == h.say(R.string.vm_status_waiting_wifi) }
        assertEquals(1, h.lines("*server*").count { it == "*** " + h.say(R.string.vm_waiting_for_wifi) })
        assertEquals(1, h.server.connections)
    }

    @Test
    fun aNetworkConnectedWhenHeidrunStoppedConnectsAgainWhenItStarts() {
        // Not connected on start for itself: only because it was connected before.
        val h = app(profile = { copy(autoConnect = true) }, settings = { copy(connectOnStart = false) })
        h.waitFor { h.netId in h.suspending { h.repo.desiredNetworkIdsFlow.first() } }
        val again = IrcViewModel(h.repo, h.ctx)
        val store = androidx.lifecycle.ViewModelStore().also { it.put("again", again) }
        try {
            h.waitFor { again.state.value.connections[h.netId]?.connected == true }
        } finally {
            store.clear()
        }
    }

    @Test
    fun quitStopsANetworkThatIsWaitingToReconnect() {
        val h = app { copy(autoReconnectDelaySec = 5) }
        h.server.drop()
        h.down()
        h.waitFor { h.netId in h.vm.desiredConnected && h.status() != h.say(R.string.vm_status_connected) }
        // The connection notification's Quit.
        h.vm.disconnectAll()
        h.waitFor { h.status() == h.say(R.string.vm_status_disconnected) }
        assertFalse(h.netId in h.vm.desiredConnected)
        val tries = h.server.connections
        // Past where it would have tried again: nothing does.
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(60))
        h.idle(300)
        assertEquals(tries, h.server.connections)
    }

    @Test
    fun withKeepAliveOffWhatWasConnectedLastTimeIsntBroughtBack() {
        val h = app { copy(keepAliveInBackground = false) }
        // As at a start: the saved set holds a network connected when the process last ended.
        h.vm.desiredConnected.add("left-connected")
        h.vm.desiredNetworkIdsApplied = false
        h.vm.maybeRestoreDesiredConnections()
        // It's forgotten, so a change of network or a return to the app doesn't connect it; the
        // one connected in this run stays.
        assertEquals(setOf(h.netId), h.vm.desiredConnected.toSet())
    }

    /** Past every wait before an automatic connect. */
    private fun VmHarness.pastTheWaits() {
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(5))
        idle(300)
    }

    /** Another network, on a server of its own, connected as [netId] is unless it's [down]. */
    private fun VmHarness.another(id: String, other: FakeIrcServer, down: Boolean = false) {
        suspending { repo.upsertNetwork(profile().copy(id = id, name = id, port = other.port)) }
        waitFor { vm.state.value.networks.any { it.id == id } }
        if (down) return
        vm.connectNetwork(id)
        waitFor { vm.state.value.connections[id]?.let { it.connected && it.registered } == true }
    }

    @Test
    fun aDisconnectWhileComingBackToHeidrunStays() {
        val h = app { copy(autoReconnectEnabled = false) }
        h.server.drop()
        h.down()
        h.vm.updateSettings { copy(autoReconnectEnabled = true) }
        h.vm.resyncConnectionsOnResume()
        // In the half second it waits before connecting.
        val job = h.vm.disconnectNetwork(h.netId)
        h.waitFor { job.isCompleted }
        h.pastTheWaits()
        assertEquals(1, h.server.connections)
        assertFalse(h.netId in h.vm.desiredConnected)
        assertEquals(h.say(R.string.vm_status_disconnected), h.status())
    }

    /** Networks brought back as the phone's own returns are spaced out: one disconnected before its turn stays so. */
    @Test
    fun aDisconnectBeforeItsTurnToReconnectStays() {
        val h = app { copy(autoReconnectEnabled = false) }
        val servers = mapOf(h.netId to h.server) + listOf("second", "third").associateWith { FakeIrcServer("echo-message") }
        try {
            for ((id, server) in servers) if (id != h.netId) h.another(id, server)
            servers.values.forEach { it.drop() }
            h.waitFor { servers.keys.all { h.vm.state.value.connections[it]?.connected == false } }
            h.vm.updateSettings { copy(autoReconnectEnabled = true) }
            h.vm.reconnectDesiredDisconnected()
            // The first is back; the other two wait their turns, and are disconnected meanwhile.
            h.waitFor { servers.values.count { it.connections == 2 } == 1 }
            val rest = servers.filterValues { it.connections == 1 }
            val jobs = rest.keys.map { h.vm.disconnectNetwork(it) }
            h.waitFor { jobs.all { it.isCompleted } }
            h.pastTheWaits()
            assertEquals(listOf(1, 1), rest.values.map { it.connections })
            assertTrue(rest.keys.none { it in h.vm.desiredConnected })
        } finally {
            servers.values.forEach { it.close() }
        }
    }

    /** So does one waiting its turn as Heidrun starts, disconnected by itself or by Quit. */
    private fun disconnectedBeforeItsTurnAtStart(disconnect: IrcViewModel.(String) -> Unit) {
        val h = app(profile = { copy(autoConnect = true) }) { copy(connectOnStart = true, keepAliveInBackground = false) }
        val second = FakeIrcServer("echo-message")
        h.another("second", second, down = true)
        val again = IrcViewModel(h.repo, h.ctx)
        val store = androidx.lifecycle.ViewModelStore().also { it.put("again", again) }
        try {
            // The first is on its way, the second half a second behind it.
            h.waitFor { again.state.value.connections[h.netId]?.let { it.connecting || it.connected } == true }
            assertEquals(0, second.connections)
            again.disconnect("second")
            h.pastTheWaits()
            assertEquals(0, second.connections)
            assertFalse("second" in again.desiredConnected)
        } finally {
            store.clear()
            second.close()
        }
    }

    @Test
    fun aDisconnectBeforeItsTurnAtStartStays() = disconnectedBeforeItsTurnAtStart { disconnectNetwork(it) }

    @Test
    fun quittingAllBeforeItsTurnAtStartStays() = disconnectedBeforeItsTurnAtStart { disconnectAll() }

    @Test
    fun aPausedNetworkWaitsOutItsPauseWhenTheNetworkComesBack() {
        val h = app { copy(autoReconnectDelaySec = 5) }
        h.vm.markFlapPaused(h.netId)
        h.server.drop()
        h.down()
        h.idle(300)
        val tries = h.server.connections
        // As a network becoming available does, and as coming back to the app does.
        h.vm.reconnectDesiredDisconnected()
        h.vm.resyncConnectionsOnResume()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(10))
        h.idle(500)
        assertEquals(tries, h.server.connections)
        assertTrue(h.netId in h.vm.flapPaused)
    }

    @Test
    fun connectingByHandEndsThePause() {
        val h = app { copy(autoReconnectDelaySec = 5) }
        h.vm.markFlapPaused(h.netId)
        h.server.drop()
        h.down()
        // As Connect in the network list does.
        h.vm.connectNetwork(h.netId, openServerBuffer = true)
        h.backFor(2)
        // Its next drop is an ordinary one, reconnected as usual.
        assertFalse(h.netId in h.vm.flapPaused)
    }

    @Test
    fun aStoredPauseReadsAsWrittenWhileTheStoreIsBeingWritten() {
        val h = app()
        val stored = mapOf("lately" to System.currentTimeMillis())
        h.suspending { h.repo.writeFlapPaused(stored) }
        // Read again and again while it's written again and again: every read is what was stored.
        val wrong = h.suspending {
            kotlinx.coroutines.coroutineScope {
                val writer = launch(kotlinx.coroutines.Dispatchers.IO) { repeat(500) { h.repo.writeFlapPaused(stored) } }
                var bad = 0
                repeat(1500) { if (runCatching { h.repo.readFlapPaused() }.getOrNull() != stored) bad++ }
                writer.join()
                bad
            }
        }
        assertEquals(0, wrong)
    }

    @Test
    fun theConnectWakeLockIsLetGoOnceRegistered() {
        val h = app()
        h.waitFor { h.vm.runtimes[h.netId]?.client?.registered == true }
        h.hear(":srv NOTICE me :settled")
        val lock = h.vm.connectWakeLocks[h.netId]
        // Held for the handshake only, not for as long as the connection lasts.
        assertTrue(lock != null)
        assertFalse(lock!!.isHeld)
    }
}
