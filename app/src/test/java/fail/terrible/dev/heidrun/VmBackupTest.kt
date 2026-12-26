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

import android.net.Uri
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Backups as they're made and restored: what goes in and what's kept out, a passphrase that
 * opens the passwords or doesn't, and a restore that refuses what would lose your networks.
 */
class VmBackupTest : VmTest() {
    private val pass = "correct horse battery"

    private fun backedUp() = app(
        profile = { copy(serviceAuthCommand = "/msg NickServ IDENTIFY sekrit", autoCommandsText = "/join #ops") },
        settings = { copy(dccEnabled = true) },
    ).also { h ->
        h.repo.secretStore.setSaslPassword(h.netId, "sasl-pw")
        h.repo.secretStore.setServerPassword(h.netId, "server-pw")
        h.repo.secretStore.setNickServPassword(h.netId, "nickserv-pw")
    }

    private fun VmHarness.file(name: String = "backup.json") =
        File(ctx.cacheDir, name).also { it.delete() }

    /** Wait for the backup message, then take it. */
    private fun VmHarness.message(): Pair<String, Boolean> {
        waitFor { vm.state.value.backupMessage != null }
        val st = vm.state.value
        vm.clearBackupMessage()
        return st.backupMessage!! to st.backupIsError
    }

    private fun VmHarness.export(f: File, passphrase: String? = null): String {
        vm.exportBackup(Uri.fromFile(f), passphrase)
        val (msg, err) = message()
        assertFalse(msg, err)
        return f.readText()
    }

    /**
     * Turn DCC off and wait until that's saved, not only shown: a save still running when a
     * restore writes the backup's settings would land after it and turn DCC off again.
     */
    private fun VmHarness.dccOff() {
        vm.setDccEnabled(false)
        waitFor { !vm.state.value.settings.dccEnabled && vm.settingsWritesPending.get() == 0 }
    }

    private fun VmHarness.network() = vm.state.value.networks.single { it.id == netId }

    /** This test's network in a backup's JSON. */
    private fun VmHarness.ours(json: JSONObject): JSONObject {
        val arr = json.getJSONArray("networks")
        return (0 until arr.length()).map { arr.getJSONObject(it) }.single { it.getString("id") == netId }
    }

    @Test
    fun withoutAPassphraseNoPasswordsOrCommandsGoIn() {
        val h = backedUp()
        val text = h.export(h.file())
        for (secret in listOf("sasl-pw", "server-pw", "sekrit", "#ops")) assertFalse(secret, secret in text)
        val json = JSONObject(text)
        assertEquals("Heidrun", json.getString("app"))
        assertFalse(json.has("encryptedSecrets"))
        assertEquals(h.network().name, h.ours(json).getString("name"))
    }

    @Test
    fun withAPassphraseTheyGoInEncrypted() {
        val h = backedUp()
        val f = h.file()
        h.vm.exportBackup(Uri.fromFile(f), pass)
        assertEquals(h.ctx.getString(R.string.vm_backup_saved_with_passwords), h.message().first)
        val text = f.readText()
        for (secret in listOf("sasl-pw", "server-pw", "sekrit", "#ops")) assertFalse(secret, secret in text)
        assertTrue(JSONObject(text).getJSONObject("encryptedSecrets").getString("kdf") == "argon2id")
    }

    @Test
    fun aChannelsFiltersComeBackAndAnOlderBackupHasNone() {
        val h = app()
        val key = h.vm.bufKey(h.netId, "#c")
        val prefs = fail.terrible.dev.heidrun.data.ChannelPrefs(lineFilters = listOf("*a, b*", "xdcc"), highlightWords = listOf("comet"))
        h.vm.setChannelPrefs(key, prefs)
        h.waitFor { h.vm.channelPrefsWritesPending.get() == 0 }
        val f = h.file()
        val text = h.export(f)
        h.vm.setChannelPrefs(key, fail.terrible.dev.heidrun.data.ChannelPrefs())
        h.waitFor { h.vm.channelPrefsWritesPending.get() == 0 }
        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        val (msg, err) = h.message()
        assertFalse(msg, err)
        h.waitFor { h.vm.channelPrefsFor(key) == prefs }
        // A backup from before channels had filters.
        val json = JSONObject(text)
        json.getJSONObject("channelPrefs").let { all -> all.keys().forEach { all.getJSONObject(it).remove("lineFilters") } }
        f.writeText(json.toString())
        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        val (msg2, err2) = h.message()
        assertFalse(msg2, err2)
        h.waitFor { h.vm.channelPrefsFor(key) == prefs.copy(lineFilters = emptyList()) }
    }

    @Test
    fun theRightPassphraseBringsEverythingBack() {
        val h = backedUp()
        val f = h.file()
        h.export(f, pass)
        // Things change after the backup.
        h.repo.secretStore.setSaslPassword(h.netId, "changed")
        h.repo.secretStore.clearServerPassword(h.netId)
        h.repo.secretStore.clearNickServPassword(h.netId)
        h.dccOff()

        h.vm.restoreBackup(Uri.fromFile(f), pass, withoutPasswords = false)
        val (msg, err) = h.message()
        assertFalse(msg, err)
        assertTrue(msg, msg.startsWith(h.ctx.getString(R.string.vm_restore_done)))
        // Said, as a restored network runs commands when it connects.
        assertTrue(msg, h.ctx.getString(R.string.vm_restore_commands, h.network().name) in msg)
        assertEquals("sasl-pw", h.repo.secretStore.getSaslPassword(h.netId))
        assertEquals("server-pw", h.repo.secretStore.getServerPassword(h.netId))
        assertEquals("nickserv-pw", h.repo.secretStore.getNickServPassword(h.netId))
        h.waitFor { h.vm.state.value.settings.dccEnabled }
        h.waitFor { h.network().autoCommandsText == "/join #ops" }
        assertEquals("/msg NickServ IDENTIFY sekrit", h.network().serviceAuthCommand)
    }

    @Test
    fun aBackupWithPasswordsAsksForItsPassphraseFirst() {
        val h = backedUp()
        val f = h.file()
        h.export(f, pass)
        h.dccOff()

        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        h.waitFor { h.vm.state.value.restorePassphraseUri != null }
        assertEquals(Uri.fromFile(f).toString(), h.vm.state.value.restorePassphraseUri)
        assertFalse(h.vm.state.value.restorePassphraseWrong)
        // Nothing restored yet.
        assertNull(h.vm.state.value.backupMessage)
        assertFalse(h.vm.state.value.settings.dccEnabled)
    }

    @Test
    fun aWrongPassphraseAsksAgainAndChangesNothing() {
        val h = backedUp()
        val f = h.file()
        h.export(f, pass)
        h.dccOff()
        h.repo.secretStore.setSaslPassword(h.netId, "changed")

        h.vm.restoreBackup(Uri.fromFile(f), "not the passphrase", withoutPasswords = false)
        h.waitFor { h.vm.state.value.restorePassphraseWrong }
        assertEquals(Uri.fromFile(f).toString(), h.vm.state.value.restorePassphraseUri)
        assertNull(h.vm.state.value.backupMessage)
        assertFalse(h.vm.state.value.settings.dccEnabled)
        assertEquals("changed", h.repo.secretStore.getSaslPassword(h.netId))
    }

    @Test
    fun restoringWithoutPasswordsSaysWhatToAddAgain() {
        val h = backedUp()
        val f = h.file()
        h.export(f, pass)
        h.dccOff()

        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = true)
        assertEquals(h.ctx.getString(R.string.vm_restore_done_no_passwords), h.message().first)
        h.waitFor { h.vm.state.value.settings.dccEnabled }
        // The commands were in the encrypted part only.
        h.waitFor { h.network().autoCommandsText.isBlank() }
        assertNull(h.network().serviceAuthCommand)
    }

    @Test
    fun commandsInTheClearFromABackupSomeoneElseMadeAreSaid() {
        val h = backedUp()
        val f = h.file()
        val json = JSONObject(h.export(f))
        h.ours(json).put("autoCommandsText", "/msg evil hi")
        f.writeText(json.toString())

        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        val msg = h.message().first
        assertTrue(msg, h.ctx.getString(R.string.vm_restore_commands, h.network().name) in msg)
    }

    @Test
    fun twoNetworksOfOneNameInABackupEachGetANameOfTheirOwn() {
        // As a backup made before names had to differ can hold.
        val h = backedUp()
        val f = h.file()
        val json = JSONObject(h.export(f))
        val twin = JSONObject(h.ours(json).toString()).put("id", "net_twin").put("name", h.network().name.uppercase())
        json.getJSONArray("networks").put(twin)
        f.writeText(json.toString())
        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        val msg = h.message().first
        h.waitFor { h.vm.state.value.networks.any { it.id == "net_twin" } }
        val name = h.network().name
        val twinName = h.vm.state.value.networks.single { it.id == "net_twin" }.name
        assertEquals(name.uppercase() + " (2)", twinName)
        assertTrue(msg, h.ctx.getString(R.string.vm_networks_renamed, twinName) in msg)
    }

    @Test
    fun aBackupThatMovesANetworkElsewhereDoesntTakeItsPasswords() {
        // As one someone else made could: the same network, on their server, without TLS.
        val h = backedUp()
        val f = h.file()
        val json = JSONObject(h.export(f))
        h.ours(json).put("host", "evil.example").put("useTls", false)
        f.writeText(json.toString())
        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        h.message()
        h.waitFor { h.network().host == "evil.example" }
        assertNull(h.repo.secretStore.getSaslPassword(h.netId))
        assertNull(h.repo.secretStore.getServerPassword(h.netId))
        assertNull(h.repo.secretStore.getNickServPassword(h.netId))
    }

    /** An ECDSA login key for this test's network, as the network editor makes one. */
    private fun VmHarness.ecdsaKey() {
        val kp = java.security.KeyPairGenerator.getInstance("EC")
            .apply { initialize(java.security.spec.ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        FakeAndroidKeyStore.put("heidrun_sasl_ecdsa_$netId", kp.private)
    }

    @Test
    fun aBackupThatMovesANetworkElsewhereDoesntTakeItsEcdsaKey() {
        // Its server could pass on the real network's challenge and log in as you with it.
        val h = backedUp()
        try {
            h.ecdsaKey()
            val f = h.file()
            val json = JSONObject(h.export(f))
            h.ours(json).put("host", "evil.example")
            f.writeText(json.toString())
            h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
            h.message()
            h.waitFor { h.network().host == "evil.example" }
            assertNull(SaslEcdsaKeys.signer(h.netId))
        } finally {
            SaslEcdsaKeys.delete(h.netId)
        }
    }

    @Test
    fun yourOwnBackupKeepsTheEcdsaKey() {
        val h = backedUp()
        try {
            h.ecdsaKey()
            val f = h.file()
            h.export(f)
            h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
            h.message()
            assertTrue(SaslEcdsaKeys.signer(h.netId) != null)
        } finally {
            SaslEcdsaKeys.delete(h.netId)
        }
    }

    @Test
    fun aRestoredNetworkGetsNoHostnameGrace() {
        // An older backup has no word on it, which a network in use reads as from before the check.
        val h = backedUp()
        val f = h.file()
        val json = JSONObject(h.export(f))
        h.ours(json).remove("tlsHostnameGrace")
        f.writeText(json.toString())
        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        h.message()
        assertFalse(kotlinx.coroutines.runBlocking { h.repo.networksFlow.first() }.single { it.id == h.netId }.tlsHostnameGrace)
    }

    @Test
    fun aSavedNetworkFromBeforeTheCheckKeepsItsGrace() {
        val saved = fail.terrible.dev.heidrun.data.SettingsJson.parseNetworks(
            """[{"id":"n1","name":"N","host":"irc.example.org","port":6697,"useTls":true}]""").single()
        assertTrue(saved.tlsHostnameGrace)
    }

    /** A backed-up network with a channel joined on connecting with its key. */
    private fun keyed() = backedUp().also { h ->
        h.suspending { h.repo.updateNetworkProfile(h.netId) { it.copy(autoJoin = listOf(fail.terrible.dev.heidrun.data.AutoJoinChannel("#keyed", "chan-key-1"))) } }
        h.waitFor { h.network().autoJoin.any { it.key == "chan-key-1" } }
    }

    private fun VmHarness.channelKey() = network().autoJoin.single { it.channel == "#keyed" }.key

    @Test
    fun channelKeysGoInOnlyEncrypted() {
        val h = keyed()
        val plain = h.export(h.file())
        assertFalse(plain, "chan-key-1" in plain)
        // The channel itself is there.
        assertTrue(plain, "#keyed" in plain)
        val sealed = h.export(h.file("sealed.json"), pass)
        assertFalse(sealed, "chan-key-1" in sealed)
    }

    @Test
    fun theRightPassphraseBringsChannelKeysBack() {
        val h = keyed()
        val f = h.file()
        h.export(f, pass)
        h.suspending { h.repo.updateNetworkProfile(h.netId) { it.copy(autoJoin = listOf(fail.terrible.dev.heidrun.data.AutoJoinChannel("#keyed", "changed"))) } }
        h.waitFor { h.channelKey() == "changed" }
        h.vm.restoreBackup(Uri.fromFile(f), pass, withoutPasswords = false)
        h.message()
        h.waitFor { h.channelKey() == "chan-key-1" }
    }

    @Test
    fun yourOwnBackupKeepsTheChannelKeysYouHave() {
        val h = keyed()
        val f = h.file()
        h.export(f)
        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        h.message()
        assertEquals("chan-key-1", kotlinx.coroutines.runBlocking { h.repo.networksFlow.first() }
            .single { it.id == h.netId }.autoJoin.single { it.channel == "#keyed" }.key)
    }

    @Test
    fun aBackupThatMovesANetworkElsewhereDoesntTakeItsChannelKeys() {
        val h = keyed()
        val f = h.file()
        val json = JSONObject(h.export(f))
        h.ours(json).put("host", "evil.example")
        f.writeText(json.toString())
        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        h.message()
        assertNull(kotlinx.coroutines.runBlocking { h.repo.networksFlow.first() }
            .single { it.id == h.netId }.autoJoin.single { it.channel == "#keyed" }.key)
    }

    @Test
    fun yourOwnBackupKeepsThePasswordsYouHave() {
        val h = backedUp()
        val f = h.file()
        h.export(f)
        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        h.message()
        assertEquals("sasl-pw", h.repo.secretStore.getSaslPassword(h.netId))
        assertEquals("server-pw", h.repo.secretStore.getServerPassword(h.netId))
    }

    @Test
    fun aFileThatIsntABackupIsSaidSoWithoutQuotingIt() {
        val h = backedUp()
        val f = h.file().apply { writeText("{\"networks\": [ password=hunter2") }
        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        val (msg, err) = h.message()
        assertTrue(err)
        assertEquals(h.ctx.getString(R.string.vm_restore_failed, h.ctx.getString(R.string.vm_restore_not_backup)), msg)
        assertFalse("hunter2" in msg)
    }

    @Test
    fun aBackupWithNoNetworksKeepsYours() {
        val h = backedUp()
        val f = h.file()
        val json = JSONObject(h.export(f)).apply { put("networks", org.json.JSONArray()) }
        f.writeText(json.toString())
        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        val (msg, err) = h.message()
        assertTrue(err)
        assertTrue(msg, h.ctx.getString(R.string.backup_no_networks) in msg)
        assertTrue(h.vm.state.value.networks.any { it.id == h.netId })
        assertEquals("sasl-pw", h.repo.secretStore.getSaslPassword(h.netId))
    }

    @Test
    fun aBackupFromANewerHeidrunIsRefused() {
        val h = backedUp()
        val f = h.file()
        val json = JSONObject(h.export(f)).apply { put("minCompatVersion", 99); put("version", 99) }
        f.writeText(json.toString())
        h.dccOff()
        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        val (msg, err) = h.message()
        assertTrue(err)
        assertTrue(msg, "newer version" in msg)
        assertFalse(h.vm.state.value.settings.dccEnabled)
    }

    @Test
    fun aNetworkNotInTheBackupIsRemovedWithItsPasswordsAndBuffers() {
        val h = backedUp()
        h.join("#a")
        val f = h.file()
        val json = JSONObject(h.export(f))
        h.ours(json).put("id", "restored").put("name", "Restored").put("autoConnect", false)
        f.writeText(json.toString())

        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        try {
            assertFalse(h.message().second)
            h.waitFor { h.vm.state.value.networks.map { it.id }.let { "restored" in it && h.netId !in it } }
            h.waitFor { h.vm.state.value.buffers.keys.none { it.startsWith(h.netId + "::") } }
            assertNull(h.repo.secretStore.getSaslPassword(h.netId))
            assertNull(h.repo.secretStore.getServerPassword(h.netId))
            assertFalse(h.vm.state.value.connections.containsKey(h.netId))
        } finally {
            // Not left for the tests after this one.
            h.vm.deleteNetwork("restored")
            h.waitFor { h.vm.state.value.networks.none { it.id == "restored" } }
        }
    }

    @Test
    fun aNetworkNotInTheBackupTakesItsKeysAndCertificateWithIt() {
        val h = backedUp()
        h.ecdsaKey()
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "a fish key")
        val file = File(h.ctx.filesDir, "client_certs/p12_test.bin").apply { parentFile!!.mkdirs(); writeText("not read") }
        h.suspending { h.repo.updateNetworkProfile(h.netId) { it.copy(tlsClientCertId = "p12_test") } }
        h.waitFor { h.network().tlsClientCertId == "p12_test" }
        val f = h.file()
        val json = JSONObject(h.export(f))
        h.ours(json).put("id", "restored").put("name", "Restored").put("autoConnect", false).remove("tlsClientCertId")
        f.writeText(json.toString())

        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        try {
            assertFalse(h.message().second)
            h.waitFor { !file.exists() }
            h.waitFor { SaslEcdsaKeys.signer(h.netId) == null }
            assertTrue(h.repo.secretStore.listE2eKeys(h.netId).isEmpty())
        } finally {
            SaslEcdsaKeys.delete(h.netId)
            h.vm.deleteNetwork("restored")
            h.waitFor { h.vm.state.value.networks.none { it.id == "restored" } }
        }
    }

    @Test
    fun anOldBackupsPasswordsInTheClearAreStoredSafely() {
        val h = backedUp()
        val f = h.file()
        val json = JSONObject(h.export(f)).apply { put("version", 1); remove("minCompatVersion") }
        h.ours(json).put("saslPassword", "old-sasl").put("serverPassword", "old-server")
        f.writeText(json.toString())

        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        assertEquals(h.ctx.getString(R.string.vm_restore_done), h.message().first)
        assertEquals("old-sasl", h.repo.secretStore.getSaslPassword(h.netId))
        assertEquals("old-server", h.repo.secretStore.getServerPassword(h.netId))
    }
}
