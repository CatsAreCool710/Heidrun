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
import android.os.Looper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.data.ChannelPrefs
import fail.terrible.dev.heidrun.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/**
 * What's saved, when a read of it fails for a moment: kept, not taken for nothing saved and then
 * written over.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VmSavedReadTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val real = PreferenceDataStoreFactory.create(scope = scope) {
        File(ctx.filesDir, "saved_read_${System.nanoTime()}.preferences_pb")
    }

    /** Reads begun while this is on fail, as storage can for a moment; those already reading go on. */
    @Volatile private var failing = false
    /** Reads begun while this is on give nothing saved at first, as one beside a write can. */
    @Volatile private var behind = false
    private val flaky = object : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow {
            if (failing) throw IOException("storage busy")
            if (behind) emit(androidx.datastore.preferences.core.emptyPreferences())
            emitAll(real.data)
        }
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences) = real.updateData(transform)
    }
    private val repo = SettingsRepository(ctx, flaky).also { FakeAndroidKeyStore.install() }
    private val vmStore = ViewModelStore()
    /** Started once what's saved is there, as when Heidrun starts. */
    private val vm by lazy { IrcViewModel(repo, ctx).also { vmStore.put("vm", it) } }

    @After
    fun tearDown() {
        runCatching { shadowOf(Looper.getMainLooper()).idle() }
        runCatching { vmStore.clear() }
        scope.cancel()
    }

    private fun waitFor(what: () -> Boolean) {
        val until = System.currentTimeMillis() + 10_000
        while (!what()) {
            check(System.currentTimeMillis() < until) { "timed out waiting" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
    }

    /** The app started, and its own reads done, before any read fails. */
    private fun started() = waitFor { vm.state.value.settingsLoaded }

    @Test
    fun heidrunStartsWhenItsSettingsCantBeReadAndWereAlreadyTried() {
        // Something read the settings first, as the keep-alive service can, and that read failed;
        // then the app's view model is made. Its first write is refused at once and the defaults
        // come at once, so it reads them while it's still being made.
        failing = true
        val tried = java.util.concurrent.CountDownLatch(1)
        scope.launch { repo.settingsFlow.collect { tried.countDown() } }
        assertTrue(tried.await(10, java.util.concurrent.TimeUnit.SECONDS))
        // On a phone an error escaping on the main thread ends Heidrun; here it's caught to see.
        val escaped = java.util.concurrent.atomic.AtomicReference<Throwable>()
        val main = Thread.currentThread()
        val before = main.uncaughtExceptionHandler
        main.setUncaughtExceptionHandler { _, e -> escaped.compareAndSet(null, e) }
        try {
            val made = IrcViewModel(repo, ctx).also { vmStore.put("vm", it) }
            waitFor { made.state.value.settingsLoaded }
            shadowOf(Looper.getMainLooper()).idle()
        } finally {
            main.uncaughtExceptionHandler = before
        }
        assertEquals(null, escaped.get())
    }

    @Test
    fun aChangeJustSavedIsntUndoneByAReadFromBeforeIt() {
        started()
        waitFor { vm.channelPrefsLoaded && vm.state.value.networks.isNotEmpty() }
        val net = vm.state.value.networks.first().id
        behind = true
        vm.setChannelPrefs("$net::#c", ChannelPrefs(lineFilters = listOf("*xdcc*")))
        vm.saveNetworkNow(net) { it.copy(name = "Renamed") }
        waitFor { vm.channelPrefsWritesPending.get() == 0 && vm.networkWritesPending.get() == 0 }
        // Then what's saved is read in, a moment after.
        repeat(10) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }
        assertEquals(listOf("*xdcc*"), vm.channelPrefsFor("$net::#c").lineFilters)
        assertEquals("Renamed", vm.state.value.networks.firstOrNull { it.id == net }?.name)
    }

    @Test
    fun stsPoliciesThatCantBeReadArentWrittenOver() {
        val far = System.currentTimeMillis() + 3_600_000
        runBlocking { repo.writeStsPolicies(mapOf("irc.example.org" to StsPolicyEntry(6697, far, 3600))) }
        started()
        // As when the read at start is the one that fails.
        waitFor { vm.stsPoliciesLoaded }
        vm.stsPoliciesLoaded = false
        vm.stsPolicies.clear()
        failing = true
        runBlocking { vm.ensureStsPoliciesLoaded() }
        failing = false
        // A policy learned now is saved with the one stored, not in its place.
        vm.stsPolicies["new.example.org"] = StsPolicyEntry(6697, far, 3600)
        vm.persistStsPolicies()
        waitFor { runBlocking { repo.readStsPolicies() }.containsKey("new.example.org") }
        assertEquals(setOf("irc.example.org", "new.example.org"), runBlocking { repo.readStsPolicies() }.keys)
    }

    @Test
    fun ownMetadataThatCantBeReadIsntWrittenOver() {
        runBlocking { repo.writeOwnMetadata(mapOf("n1" to mapOf("avatar" to "https://example.org/a.png"))) }
        started()
        failing = true
        vm.setOwnMetadata("n2", "pronouns", "they")
        waitFor { vm.ownMetadataStore["n2"]?.get("pronouns") == "they" }
        failing = false
        vm.setOwnMetadata("n2", "color", "blue")
        waitFor { runBlocking { repo.readOwnMetadata() }["n2"]?.get("color") == "blue" }
        assertEquals(
            mapOf("n1" to mapOf("avatar" to "https://example.org/a.png"), "n2" to mapOf("pronouns" to "they", "color" to "blue")),
            runBlocking { repo.readOwnMetadata() },
        )
    }

    @Test
    fun aChangeThatCantBeSavedIsSaidNotACrash() {
        // What reaches the main thread uncaught, which would close Heidrun.
        val crashes = java.util.concurrent.CopyOnWriteArrayList<Throwable>()
        val main = Looper.getMainLooper().thread
        val was = main.uncaughtExceptionHandler
        main.uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { _, e -> crashes += e }
        val wasForeground = AppVisibility.isForeground
        AppVisibility.isForeground = true
        // Nothing can be read from the start, so every write is refused.
        failing = true
        val said = java.util.concurrent.CopyOnWriteArrayList<String>()
        try {
            waitFor { (vm.state.value.settingsLoaded && vm.state.value.networks.size >= 2) || crashes.isNotEmpty() }
            assertEquals(emptyList<Throwable>(), crashes.toList())
            val listening = CoroutineScope(Dispatchers.Unconfined).launch { vm.feedbackMessages.collect { said += it } }
            val notSaved = ctx.getString(R.string.vm_not_saved)
            // Moving a network in the list.
            vm.reorderNetworks(0, 1)
            waitFor { notSaved in said || crashes.isNotEmpty() }
            assertEquals(emptyList<Throwable>(), crashes.toList())
            // Finishing the welcome screen, which puts the nick chosen on each network too.
            said.clear()
            vm.completeWelcome(null, "alice")
            waitFor { said.count { it == notSaved } >= 2 || crashes.isNotEmpty() }
            assertEquals(emptyList<Throwable>(), crashes.toList())
            // What was chosen stays on screen.
            assertTrue(vm.state.value.settings.welcomeCompleted)
            listening.cancel()
        } finally {
            failing = false
            main.uncaughtExceptionHandler = was
            AppVisibility.isForeground = wasForeground
        }
    }

    @Test
    fun aNetworkChangeThatCantBeSavedIsSaid() {
        val wasForeground = AppVisibility.isForeground
        AppVisibility.isForeground = true
        // Nothing can be read from the start, so every write is refused.
        failing = true
        val said = java.util.concurrent.CopyOnWriteArrayList<String>()
        try {
            waitFor { vm.state.value.settingsLoaded && vm.state.value.networks.isNotEmpty() }
            val netId = vm.state.value.networks.first().id
            val listening = CoroutineScope(Dispatchers.Unconfined).launch { vm.feedbackMessages.collect { said += it } }
            val notSaved = ctx.getString(R.string.vm_not_saved)
            // Each is said once its write is refused.
            val changes = listOf<Pair<String, () -> Unit>>(
                "the notify list" to { vm.addToNotifyList(netId, "bob") },
                "the ignore list" to { vm.ignoreNick(netId, "carol") },
                "the encoding" to { vm.charsetCommand(serverKey(netId), "UTF-8") },
                "SASL after registering" to { vm.saveSaslCredentialsAfterRegister(netId, "dave", "hunter2") },
            )
            for ((what, change) in changes) {
                said.clear()
                change()
                val until = System.currentTimeMillis() + 5_000
                while (notSaved !in said && System.currentTimeMillis() < until) {
                    shadowOf(Looper.getMainLooper()).idle()
                    Thread.sleep(20)
                }
                assertTrue("$what: $said", notSaved in said)
            }
            listening.cancel()
        } finally {
            failing = false
            AppVisibility.isForeground = wasForeground
        }
    }
    /** A client certificate file from test resources, as the picker gives it. */
    private fun certFile(vararg names: String): android.net.Uri {
        val out = File(ctx.cacheDir, names.joinToString("+")).apply { delete() }
        for (n in names) out.appendBytes(javaClass.getResourceAsStream("/client_certs/$n")!!.readBytes())
        return android.net.Uri.fromFile(out)
    }

    @Test
    fun aCertificateIsKeptWhenTheNetworkCantBeSaved() {
        // Nothing can be read from the start, so every write is refused.
        failing = true
        try {
            waitFor { vm.state.value.settingsLoaded && vm.state.value.networks.isNotEmpty() }
            val net = vm.state.value.networks.first()
            val draft = ClientCertDraft(ClientCertFormat.PEM_BUNDLE, certFile("rsa.crt", "rsa.key"))
            val old = repo.secretStore.importClientCert(net.id, draft)
            val profile = net.copy(tlsClientCertId = old.certId, tlsClientCertLabel = old.label)
            val notSaved = ctx.getString(R.string.vm_not_saved)
            val certs = File(ctx.filesDir, "client_certs")

            // Removing it, when the network then can't be saved, leaves the one it still uses.
            vm.saveEditingNetwork(profile, null, true)
            waitFor { vm.state.value.networkEditError == notSaved }
            assertTrue(repo.secretStore.loadTlsClientCert(net.id, old.certId) != null)

            // Replacing it, likewise; and the new one isn't left behind unused.
            vm.cancelEditNetwork()
            val before = certs.list().orEmpty().toSet()
            vm.saveEditingNetwork(profile, draft, false)
            waitFor { vm.state.value.networkEditError == notSaved }
            assertTrue(repo.secretStore.loadTlsClientCert(net.id, old.certId) != null)
            assertEquals(before, certs.list().orEmpty().toSet())
        } finally {
            failing = false
        }
    }
}
