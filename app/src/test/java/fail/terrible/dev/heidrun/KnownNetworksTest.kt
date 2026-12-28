/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.connection.ProxyType
import fail.terrible.dev.heidrun.data.KnownNetworks
import fail.terrible.dev.heidrun.data.NetworkProfile
import fail.terrible.dev.heidrun.data.SettingsJson
import fail.terrible.dev.heidrun.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** The networks Heidrun comes with and those Add network offers, and the three that had TLS they can't use. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KnownNetworksTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val store = PreferenceDataStoreFactory.create(scope = scope) {
        File(ctx.filesDir, "known_networks_${System.nanoTime()}.preferences_pb")
    }
    private val repo = SettingsRepository(ctx, store).also { FakeAndroidKeyStore.install() }
    private val key = stringPreferencesKey("networks_json")

    @After
    fun tearDown() = scope.cancel()

    private val three = setOf("Undernet", "EFnet", "QuakeNet")
    private val defaults = SettingsJson.defaultNetworks()

    /** [n] as Heidrun came with it before: TLS on 6697. */
    private fun before(n: NetworkProfile) = n.copy(useTls = true, port = 6697)
    private val efnet = before(defaults.first { it.name == "EFnet" })

    private fun save(nets: List<NetworkProfile>) =
        runBlocking { store.edit { it[key] = SettingsJson.toNetworksJson(nets).toString() } }
    private fun stored() = runBlocking { repo.networksFlow.first() }

    @Test
    fun onlyTheThreeWithNoUsableTlsComeWithoutIt() {
        assertEquals(three, defaults.filter { !it.useTls }.map { it.name }.toSet())
        for (n in defaults) assertEquals(n.name, if (n.useTls) 6697 else 6667, n.port)
        // Not allowed on anyone's behalf: Heidrun asks before the first connection without TLS.
        assertTrue(defaults.none { it.allowInsecurePlaintext })
    }

    @Test
    fun theKnownNetworksAgreeWithThoseHeidrunComesWith() {
        val known = KnownNetworks.all
        assertEquals(known.size, known.map { it.host.lowercase() }.toSet().size)
        assertEquals(known.size, known.map { it.name.lowercase() }.toSet().size)
        assertEquals(known.sortedBy { it.name.lowercase() }, known)
        assertTrue(known.none { it.host != it.host.trim() || '.' !in it.host })
        for (d in defaults) {
            val k = known.first { it.host == d.host }
            assertEquals(d.name, listOf(d.name, d.port, d.useTls), listOf(k.name, k.port, k.tls))
        }
    }

    @Test
    fun theThreeAreChangedOnceInAListAlreadySaved() {
        save(defaults.map(::before))
        runBlocking { repo.turnOffUnusableTlsOnce() }
        assertEquals(defaults, stored())
        // Turned back on, TLS stays on.
        save(listOf(efnet))
        runBlocking { repo.turnOffUnusableTlsOnce() }
        assertEquals(listOf(efnet), stored())
    }

    @Test
    fun oneYouChangedIsLeftAsItIs() {
        val yours = listOf(
            efnet.copy(allowInvalidCerts = true),
            efnet.copy(tlsTofuFingerprint = "AA:BB"),
            efnet.copy(tlsTofuFingerprints = setOf("AA:BB")),
            efnet.copy(autoConnect = true),
            efnet.copy(saslEnabled = true),
            efnet.copy(proxyType = ProxyType.SOCKS5),
            efnet.copy(port = 9999),
            efnet.copy(host = "irc.choopa.net"),
        )
        for (n in yours) assertEquals(n, KnownNetworks.withoutUnusableTls(n))
        // A nick of your own, as setup gives them all, doesn't keep it from connecting.
        assertFalse(KnownNetworks.withoutUnusableTls(efnet.copy(nick = "alice")).useTls)
    }

    @Test
    fun aListNeverSavedStaysUnsaved() {
        runBlocking { repo.turnOffUnusableTlsOnce() }
        assertEquals(null, runBlocking { store.data.first()[key] })
        assertEquals(defaults, stored())
    }

    @Test
    fun aBackupFromBeforeBringsThemBackWithoutTls() {
        save(listOf(efnet, before(defaults.first { it.name == "DALnet" })))
        val backup = repo.exportBackupJson(stored(), UiSettings())
        runBlocking { repo.importBackup(backup) }
        assertEquals(listOf("EFnet" to 6667, "DALnet" to 6697), stored().map { it.name to it.port })
    }

    @Test
    fun theSearchLeavesOutNetworksYouHaveAndPutsNamesThatStartWithItFirst() {
        assertEquals(KnownNetworks.all, KnownNetworks.offered(emptyList(), " "))
        val left = KnownNetworks.offered(defaults, "")
        assertEquals(KnownNetworks.all.size - defaults.size, left.size)
        assertTrue(left.none { it.name in three })
        // By its address or its name: one of its other servers under the same name is yours too.
        assertTrue(KnownNetworks.offered(listOf(efnet.copy(name = "Mine", host = "IRC.OFTC.net")), "oftc").isEmpty())
        assertTrue(KnownNetworks.offered(listOf(efnet.copy(name = "oftc", host = "irc.eu.example")), "oftc").isEmpty())
        assertEquals("tilde.chat", KnownNetworks.offered(emptyList(), "TILDE").first().name)
        val chat = KnownNetworks.offered(emptyList(), "chat").map { it.name }
        assertEquals(listOf("Chat4all", "ChatJunkies", "ChatSpike"), chat.take(3))
        assertTrue("Libera.Chat" in chat && "AlphaChat" in chat)
        assertTrue(KnownNetworks.offered(emptyList(), "no such network").isEmpty())
    }
}
