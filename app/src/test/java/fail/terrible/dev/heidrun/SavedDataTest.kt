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
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.data.SettingsRepository
import fail.terrible.dev.heidrun.data.settingsFileDamaged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Saved data read back: what's damaged is dropped, what's good kept, and old passwords moved. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SavedDataTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val store = PreferenceDataStoreFactory.create(scope = scope) {
        File(ctx.filesDir, "saved_data_${System.nanoTime()}.preferences_pb")
    }
    private val repo = SettingsRepository(ctx, store).also { FakeAndroidKeyStore.install() }

    @After
    fun tearDown() = scope.cancel()

    /** Saves [json] under [key] as an older or damaged copy might have left it. */
    private fun saved(key: String, json: String) = runBlocking { store.edit { it[stringPreferencesKey(key)] = json } }

    private fun <T> read(block: suspend () -> T): T = runBlocking { block() }

    @Test
    fun whatCantBeReadIsReadAsNothing() {
        for (key in listOf("desired_network_ids_json", "metadata_own_v1_json", "sts_policies_v1_json")) saved(key, "{not json")
        assertEquals(emptySet<String>(), read { repo.desiredNetworkIdsFlow.first() })
        assertEquals(emptyMap<String, Any>(), read { repo.readOwnMetadata() })
        assertEquals(emptyMap<String, Any>(), read { repo.readStsPolicies() })
    }

    @Test
    fun goodEntriesAmongDamagedOnesAreKept() {
        saved("desired_network_ids_json", """["a", "", "b"]""")
        assertEquals(setOf("a", "b"), read { repo.desiredNetworkIdsFlow.first() })

        saved("metadata_own_v1_json", """{"n1": {"avatar": "x", "blank": ""}, "n2": {}, "n3": "x"}""")
        assertEquals(mapOf("n1" to mapOf("avatar" to "x")), read { repo.readOwnMetadata() })

        val later = System.currentTimeMillis() + 60_000
        saved("sts_policies_v1_json", """{
            "good": {"p": 6697, "e": $later, "d": 3600},
            "no end": {"p": 6697},
            "no port": {"p": 70000, "e": $later, "d": -5},
            "not one": 5
        }""")
        val sts = read { repo.readStsPolicies() }
        assertEquals(setOf("good", "no port"), sts.keys)
        assertEquals(StsPolicyEntry(port = 6697, expiresAtMs = later, durationSec = 3600), sts["good"])
        assertEquals(StsPolicyEntry(port = null, expiresAtMs = later, durationSec = 0), sts["no port"])
    }

    @Test
    fun whatsWrittenIsReadBackAsItWas() {
        val later = System.currentTimeMillis() + 60_000
        val sts = mapOf(
            "irc.example" to StsPolicyEntry(port = 6697, expiresAtMs = later, durationSec = 3600),
            "tls.example" to StsPolicyEntry(port = null, expiresAtMs = later, durationSec = 0),
        )
        read { repo.writeStsPolicies(sts) }
        assertEquals(sts, read { repo.readStsPolicies() })
        // A network with nothing set isn't kept.
        read { repo.writeOwnMetadata(mapOf("n1" to mapOf("avatar" to "x"), "n2" to emptyMap())) }
        assertEquals(mapOf("n1" to mapOf("avatar" to "x")), read { repo.readOwnMetadata() })
        read { repo.setDesiredNetworkIds(setOf("b", "a")) }
        assertEquals(setOf("a", "b"), read { repo.desiredNetworkIdsFlow.first() })
    }

    @Test
    fun passwordsSavedInPlainTextAreMovedOutOnce() {
        saved("networks_json", """[
            {"id": "n1", "name": "One", "host": "irc.example", "saslPassword": "sasl secret", "serverPassword": "server secret"},
            {"id": "", "saslPassword": "no network"},
            "not one"
        ]""")
        read { repo.migrateLegacySecretsIfNeeded() }
        assertEquals("sasl secret", repo.secretStore.getSaslPassword("n1"))
        assertEquals("server secret", repo.secretStore.getServerPassword("n1"))
        val left = read { store.data.first()[stringPreferencesKey("networks_json")]!! }
        assertFalse(left, "secret" in left)
        assertTrue(left, "irc.example" in left)

        // Done once, it isn't looked for again.
        saved("networks_json", JSONArray().put(org.json.JSONObject().put("id", "n2").put("saslPassword", "later")).toString())
        read { repo.migrateLegacySecretsIfNeeded() }
        assertEquals(null, repo.secretStore.getSaslPassword("n2"))
    }

    @Test
    fun damagedNetworksDontStopTheMoveBeingDone() {
        saved("networks_json", "[{not json")
        read { repo.migrateLegacySecretsIfNeeded() }
        val prefs = read { store.data.first() }
        assertEquals(true, prefs[booleanPreferencesKey("secrets_migrated_v1")])
        assertEquals(true, prefs[booleanPreferencesKey("secrets_migrated_v2")])
        assertEquals("[{not json", prefs[stringPreferencesKey("networks_json")])
    }

    @Test
    fun aDamagedSettingsFileStartsAfreshRatherThanFailingEveryStart() {
        val file = File(ctx.filesDir, "damaged_${System.nanoTime()}.preferences_pb")
        file.writeBytes(byteArrayOf(0x7f, 0x7f, 0x7f, 0x7f, 0x01, 0x02))
        val damaged = PreferenceDataStoreFactory.create(corruptionHandler = settingsFileDamaged { file }, scope = scope) { file }
        val read = read { SettingsRepository(ctx, damaged).settingsFlow.first() }
        assertEquals(UiSettings(), read)
        // What couldn't be read is kept beside it.
        assertTrue(File(file.path + ".damaged").exists())
    }

    @Test
    fun aSettingsFileThatCantBeReadGivesDefaultsNotACrash() {
        val unreadable = object : androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
            override val data = kotlinx.coroutines.flow.flow<androidx.datastore.preferences.core.Preferences> { throw java.io.IOException("unreadable") }
            override suspend fun updateData(transform: suspend (androidx.datastore.preferences.core.Preferences) -> androidx.datastore.preferences.core.Preferences) =
                throw java.io.IOException("unreadable")
        }
        val r = SettingsRepository(ctx, unreadable)
        assertEquals(UiSettings(), read { r.settingsFlow.first() })
        // The networks of a first start, as with nothing saved.
        assertEquals(read { repo.networksFlow.first() }.map { it.id }, read { r.networksFlow.first() }.map { it.id })
    }

    private fun waitUntil(what: () -> Boolean) {
        val until = System.currentTimeMillis() + 15_000
        while (!what()) {
            check(System.currentTimeMillis() < until) { "timed out waiting" }
            Thread.sleep(20)
        }
    }

    @Test
    fun aChangeMadeAfterAFailedReadDoesntReplaceWhatsSaved() {
        read { repo.updateSettings { it.copy(dccEnabled = true) } }
        // The first read fails, as storage can for a moment; the file's fine after.
        var failures = 1
        val flaky = object : androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
            override val data = kotlinx.coroutines.flow.flow<androidx.datastore.preferences.core.Preferences> {
                if (failures-- > 0) throw java.io.IOException("busy")
                emitAll(store.data)
            }
            override suspend fun updateData(transform: suspend (androidx.datastore.preferences.core.Preferences) -> androidx.datastore.preferences.core.Preferences) =
                store.updateData(transform)
        }
        val r = SettingsRepository(ctx, flaky)
        val shown = java.util.concurrent.CopyOnWriteArrayList<UiSettings>()
        val job = scope.launch { r.settingsFlow.collect { shown += it } }
        try {
            waitUntil { shown.isNotEmpty() }
            // The defaults, as nothing could be read.
            assertEquals(UiSettings(), shown.first())
            // A change made from what's shown, as /set makes one, isn't saved over what's there.
            runCatching { read { r.updateSettings { shown.first().copy(ctcpRepliesEnabled = !shown.first().ctcpRepliesEnabled) } } }
            assertTrue(read { repo.settingsFlow.first() }.dccEnabled)
            // What's saved comes through once it can be read, and changes are saved again.
            waitUntil { shown.last().dccEnabled }
            read { r.updateSettings { it.copy(dccEnabled = false) } }
            assertFalse(read { repo.settingsFlow.first() }.dccEnabled)
        } finally {
            job.cancel()
        }
    }
}
