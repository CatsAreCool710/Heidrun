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

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.data.NetworkProfile
import fail.terrible.dev.heidrun.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.File

/**
 * The real view model, on Robolectric, connected to a [FakeIrcServer]: what the server says goes
 * through the whole app, and the test reads the state the screens would show. The main looper is
 * run while waiting, as the app's main thread would run it.
 */
internal class VmHarness(
    caps: String = "echo-message",
    welcome: List<String> = DEFAULT_WELCOME,
    /** Settings to start with, before connecting. */
    settings: UiSettings.() -> UiSettings = { this },
    profile: NetworkProfile.() -> NetworkProfile = { this },
    /** The network as it is before the app connects: its services, accounts and people. */
    network: FakeIrcState.() -> Unit = {},
    /** Whether the app gets as far as the welcome; false when it's meant to quit before. */
    registers: Boolean = true,
    /** The server echoes as echo-message has it; off for a test that answers each send itself. */
    echoes: Boolean = true,
) {
    val server = FakeIrcServer(caps, welcome, echoes).also { it.state.network() }
    // A new process's sound gate, as a test's clock starts again: nothing held from the last test.
    init { SoundGate.shared.reset() }
    val ctx: Application = ApplicationProvider.getApplicationContext()
    // A settings store of this test's own, in its own folder, so what one test saves never
    // reaches the next, and one left mid-write can't hold the next up. Closed with the test.
    private val prefsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val prefsStore = PreferenceDataStoreFactory.create(scope = prefsScope) {
        File(ctx.filesDir, "heidrun_prefs_${System.nanoTime()}.preferences_pb")
    }
    val repo = SettingsRepository(ctx, prefsStore)
    val vm = IrcViewModel(repo, ctx)
    // Held as an activity would hold it, so closing clears it: its coroutines, connection and
    // script threads stop, rather than piling up over a run until the shared threads run out.
    private val store = ViewModelStore().also { it.put("vm", vm) }
    val netId = "test"

    init {
        online(ctx)
        // Heidrun on screen, with a screen reader on, so what it reads is announced.
        AppVisibility.isForeground = true
        AppVisibility.isActivityStarted = true
        // Robolectric never creates a service it's asked to start, so a keep-alive start an
        // earlier test in this process asked for would still look pending, and the connection
        // notification would wait for that service to go before showing.
        KeepAliveService.isRunning = false
        KeepAliveService.startRequested = false
        // Alarms go off as the clock is moved on, as on a phone.
        org.robolectric.shadows.ShadowAlarmManager.setAutoSchedule(true)
        shadowOf(ctx.getSystemService(AccessibilityManager::class.java)).setEnabled(true)
        val net = NetworkProfile(
            id = netId, name = "Test", host = "127.0.0.1", port = server.port,
            useTls = false, allowInsecurePlaintext = true, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "u", realname = "r",
            saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList(),
            autoClientCert = false,
            // Unpaced, so a test sending more than the burst doesn't wait seconds a line and time
            // out on a busy machine; a test of pacing sets a pace.
            sendPace = SendPace.OFF,
        ).profile()
        // Passwords are kept in the secret store, as the network's settings save them.
        FakeAndroidKeyStore.install()
        net.saslPassword?.let { repo.secretStore.setSaslPassword(netId, it) } ?: repo.secretStore.clearSaslPassword(netId)
        net.serverPassword?.let { repo.secretStore.setServerPassword(netId, it) } ?: repo.secretStore.clearServerPassword(netId)
        net.nickServPassword?.let { repo.secretStore.setNickServPassword(netId, it) } ?: repo.secretStore.clearNickServPassword(netId)
        suspending { repo.upsertNetwork(net.copy(saslPassword = null, serverPassword = null)) }
        waitFor { vm.state.value.settingsLoaded && vm.state.value.networks.any { it.id == netId } }
        // Terms of use agreed to, as by anyone who has sent before; tests of asking turn it off.
        vm.updateSettings { UiSettings(termsAccepted = true).settings() }
        vm.connectNetwork(netId)
        // Connected is said as the socket opens; registered comes after the capabilities are
        // settled. Waiting only for the first let a slow machine join before history was offered.
        if (registers) waitFor { vm.state.value.connections[netId]?.let { it.connected && it.registered } == true && vm.runtimes[netId]?.client?.registered == true }
        // Not to the welcome: only as far as starting, as it may be a server other than this one.
        else waitFor { vm.state.value.connections[netId] != null }
        soundsLoaded()
    }

    /** The sound player, with every sound loaded, as Robolectric never finishes loading one itself. */
    private fun soundsLoaded() {
        val pool = shadowOf(vm.appSoundsFor(vm.state.value.settings.appSoundStream).pool)
        for (sound in AppSound.entries) pool.notifyResourceLoaded(sound.res, true)
    }

    /** True when [sound] has played since the last [clearSounds]. */
    fun played(sound: AppSound): Boolean =
        shadowOf(vm.appSoundsFor(vm.state.value.settings.appSoundStream).pool).wasResourcePlayed(sound.res)

    fun clearSounds() = shadowOf(vm.appSoundsFor(vm.state.value.settings.appSoundStream).pool).clearPlayed()

    /**
     * Past the 250 ms before a sound plays again: the same sound's own wait goes by the real
     * clock (see AppSounds), the sound gate's by Android's, which the main looper moves on.
     */
    fun pastTheSoundGap() {
        Thread.sleep(300)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300))
    }

    private var speechSeen = 0

    /** What was read aloud since the last call. */
    fun newSpeech(): List<String> {
        val all = shadowOf(ctx.getSystemService(AccessibilityManager::class.java)).sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .map { it.text.joinToString(" ") }
        return all.drop(speechSeen).also { speechSeen = all.size }
    }

    /**
     * The first line the app has sent that matches [pred], once it has, without taking it. The
     * main looper runs meanwhile, as what the app sends often starts there.
     */
    fun sent(pred: (String) -> Boolean): String {
        waitFor { server.pending().any(pred) }
        return server.pending().first(pred)
    }

    /**
     * The bytes of [line], sent by the app, as the server passes it on to others: with CRLF, and
     * from the longest nick!user@host it could give, a user name of 10 and a host of 63, as
     * Solanum, UnrealIRCd and ircu allow. Tags don't count: they have a limit of their own.
     */
    fun relayedBytes(line: String): Int {
        val untagged = if (line.startsWith("@")) line.substringAfter(' ') else line
        val from = ":${vm.runtimes[netId]!!.myNick}!${"u".repeat(10)}@${"h".repeat(63)} "
        return (from + untagged + "\r\n").toByteArray(Charsets.UTF_8).size
    }

    /**
     * Every line the app has sent, once all it had queued has reached the server, for a test that
     * something wasn't sent: waiting for what the app has read can't show that. A marker goes last,
     * in the lane that waits for every other, and is waited for, as lines go out in order.
     */
    fun allSent(): List<String> {
        shadowOf(Looper.getMainLooper()).idle()
        val marker = "MARKER sent-${System.nanoTime()}"
        suspending { vm.runtimes[netId]!!.client.sendBackground(marker) }
        waitFor { server.pending().any { it == marker } }
        return server.pending().filter { !it.startsWith("MARKER sent-") }
    }

    /** The notifications posted now, each as its title and text. */
    fun notifications(): List<String> =
        shadowOf(ctx.getSystemService(android.app.NotificationManager::class.java)).allNotifications.map { n ->
            val e = n.extras
            listOfNotNull(e.getCharSequence("android.title"), e.getCharSequence("android.text"), e.getCharSequence("android.bigText"))
                .joinToString(" ") + " " + (e.getParcelableArray("android.messages")?.joinToString(" ") { (it as android.os.Bundle).getCharSequence("text").toString() } ?: "")
        }

    /** Heidrun gone to the background, as when you switch away from it. */
    fun background() {
        AppVisibility.isForeground = false
        AppVisibility.isActivityStarted = false
    }

    /**
     * Holds the log writer, as slow storage would, until what's returned is called: lines to be
     * logged wait their turn behind it.
     */
    fun holdLogs(): () -> Unit {
        val held = java.util.concurrent.CountDownLatch(1)
        val go = java.util.concurrent.CountDownLatch(1)
        CoroutineScope(vm.logLane).launch {
            held.countDown()
            go.await(4 * TEST_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
        }
        waitFor { held.count == 0L }
        return { go.countDown() }
    }

    /** The lines of [buffer]'s log on [network], once every line before has been written. */
    fun logged(buffer: String, network: String = "Test"): List<String> =
        suspending { withContext(vm.logLane) { vm.logs.readTail(network, buffer, 50, null) } }

    /** Opens [name] on screen, as tapping it would. */
    fun look(name: String) {
        val key = vm.bufKey(netId, name)
        vm.openBuffer(key)
        waitFor { vm.state.value.selectedBuffer == key && vm.state.value.screen == AppScreen.CHAT }
    }

    /**
     * Robolectric's network carries nothing, and the app waits for one with internet. A VPN, as
     * the app doesn't pin its connection to one, so it reaches the server by plain Java.
     */
    private fun online(ctx: Application) {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addTransportType(NetworkCapabilities.TRANSPORT_VPN)
        for (c in listOf(NetworkCapabilities.NET_CAPABILITY_INTERNET, NetworkCapabilities.NET_CAPABILITY_VALIDATED, NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) {
            shadowOf(caps).addCapability(c)
        }
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
    }

    /** Runs the main looper until [cond] holds. */
    fun waitFor(timeoutMs: Long = TEST_TIMEOUT_MS, cond: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            // Android's clock moves with ours, so what the app schedules for later comes due.
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(10))
            if (cond()) return
            check(System.currentTimeMillis() < deadline) { "timed out waiting; " + describe() + threadDump() }
            Thread.sleep(5)
        }
    }

    /**
     * Runs [block] off the main thread, running the main looper meanwhile: the view model's own
     * coroutines run there, and a write of ours may wait behind theirs. Given longer than a wait
     * for the app, as setting up hundreds of kept lines is slow while every test runs at once.
     */
    fun <T> suspending(timeoutMs: Long = 4 * TEST_TIMEOUT_MS, block: suspend () -> T): T {
        val result = java.util.concurrent.atomic.AtomicReference<Result<T>?>(null)
        kotlin.concurrent.thread(isDaemon = true) { result.set(runCatching { runBlocking { block() } }) }
        waitFor(timeoutMs) { result.get() != null }
        return result.get()!!.getOrThrow()
    }

    /**
     * Every thread, grouped by where it is, for a test that timed out. A stall seen only on CI,
     * where one test's wait for the settings store hung and so did every test after it in that
     * process, couldn't be made to happen elsewhere; this says where each thread was stuck.
     */
    private fun threadDump(): String {
        val all = Thread.getAllStackTraces()
        val groups = all.entries.groupBy { (t, st) ->
            t.name.replace(Regex("\\d+"), "N") + " @ " + st.take(8).joinToString(" < ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
        }
        return " THREADS(${all.size}): " + groups.entries.sortedByDescending { it.value.size }
            .joinToString(" || ") { "${it.value.size}x ${it.key}" }
    }

    /** What the app looks like now, for a test that timed out. */
    fun describe(): String {
        val st = vm.state.value
        return "connection=${st.connections[netId]} plaintextWarning=${st.plaintextWarningNetworkId} " +
            "localNetworkWarning=${st.localNetworkWarningNetworkId} server=${lines("*server*").takeLast(10)} " +
            "fromClient=${server.pending()} " +
            // What each conversation has, so a wait for its history says what came instead.
            "buffers=${st.buffers.map { (k, b) -> "${k.substringAfter("::")}:${b.messages.size}:${b.messages.lastOrNull()?.text?.take(40)}" }} " +
            "keepHistory=${st.settings.keepHistory} logging=${st.settings.loggingEnabled} logFolder=${st.settings.logFolderUri}"
    }

    /** A line from the server, then everything it set off on the main thread. */
    fun hear(line: String) {
        server.send(line)
        // A NOTICE after it, waited for, so everything before it has been handled.
        val marker = "sync-${System.nanoTime()}"
        server.send(":srv NOTICE me :$marker")
        waitFor { vm.state.value.buffers.values.any { b -> b.messages.any { marker in it.text } } }
    }

    fun buffer(name: String): UiBuffer? = vm.state.value.buffers[vm.bufKey(netId, name)]

    /** The text of each line in [name], formatting and markers as shown. */
    fun lines(name: String): List<String> = buffer(name)?.messages?.map { it.text }.orEmpty()

    /** Joins [channel], as the server says we did. */
    fun join(channel: String, vararg others: String) {
        hear(":me!u@h JOIN $channel")
        if (others.isNotEmpty()) hear(":srv 353 me = $channel :me ${others.joinToString(" ")}")
    }


    fun close() {
        // Settings the test changed are written on the main thread, then by the store. A write
        // left half done holds up the next test's, so both are finished first: the looper run,
        // then a write of nothing, which the store does after any before it.
        runCatching {
            shadowOf(Looper.getMainLooper()).idle()
            suspending { repo.updateSettings { it } }
        }
        runCatching { vm.disconnectNetwork(netId) }
        runCatching { store.clear() }
        prefsScope.cancel()
        server.close()
        AppVisibility.isForeground = false
        AppVisibility.isActivityStarted = false
    }
}
