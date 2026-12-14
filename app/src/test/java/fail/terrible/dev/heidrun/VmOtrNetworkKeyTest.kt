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
import fail.terrible.dev.heidrun.crypto.OtrAnswer
import fail.terrible.dev.heidrun.crypto.OtrBridge
import fail.terrible.dev.heidrun.crypto.OtrBridge.State
import fail.terrible.dev.heidrun.crypto.OtrKeyStore
import fail.terrible.dev.heidrun.crypto.OtrSecretKeyStore
import fail.terrible.dev.heidrun.data.AutoJoinChannel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.KeyPairGenerator

/** A network's own Off-the-Record key: made new on request, and marked so a backup keeps it its own. */
class VmOtrNetworkKeyTest : VmTest() {
    private class Keys : OtrKeyStore {
        private val kp = KeyPairGenerator.getInstance("DSA").apply { initialize(1024) }.generateKeyPair()
        override fun keyPair() = kp
        override fun isTrusted(networkId: String, nick: String, fingerprint: String) = false
        override fun setTrusted(networkId: String, nick: String, fingerprint: String, trusted: Boolean) {}
        override fun knows(networkId: String, nick: String) = false
    }

    private fun withBob(fromBefore: Boolean = false): VmHarness = app(
        network = { channel("#c", "bob") },
        // Unpaced, as the key exchange's long lines would otherwise wait their turn for seconds.
        profile = {
            copy(autoJoin = listOf(AutoJoinChannel("#c")), sendPace = SendPace.OFF)
                .let { if (fromBefore) it.copy(otrOwnKey = false) else it }
        },
        settings = { copy(encryption = encryption.copy(otrAnswer = OtrAnswer.AUTO)) },
    ).also { h -> h.waitFor { h.buffer("#c") != null } }

    private fun VmHarness.network() = vm.state.value.networks.single { it.id == netId }

    @Test
    fun aNewKeyEndsItsConversationsAndChangesItsFingerprint() {
        val h = withBob(fromBefore = true)
        val toApp = ArrayDeque<String>()
        val bob = OtrBridge("theirs", Keys(), answer = { OtrAnswer.AUTO }, events = {}) { _, line -> toApp += line }
        var relayed = 0
        fun pump(until: () -> Boolean) = h.waitFor {
            val fromApp = h.server.pending().filter { it.startsWith("PRIVMSG bob :") }
            fromApp.drop(relayed).forEach { bob.receive("me", it.substringAfter(" :")) }
            relayed = fromApp.size
            while (toApp.isNotEmpty()) h.server.send(":bob!b@h PRIVMSG me :${toApp.removeFirst()}")
            until()
        }
        bob.start("me")
        pump { h.vm.otrState(h.netId, "bob") == State.ENCRYPTED && bob.state("me") == State.ENCRYPTED }
        val before = bob.theirFingerprint("me")

        h.vm.otrNewKey(h.netId)
        // Bob is told it ended, so he sends nothing more in it.
        pump { bob.state("me") == State.FINISHED }
        h.waitFor { h.network().otrOwnKey }
        val now = h.vm.otrOurFingerprints[h.netId]
        assertNotEquals(before, now)
        // Said, with the new fingerprint, and kept in the server buffer.
        h.waitFor { h.vm.state.value.buffers[serverKey(h.netId)]?.messages.orEmpty().any { now!! in it.text } }

        // Started again, he sees the new fingerprint.
        bob.start("me")
        pump { bob.state("me") == State.ENCRYPTED && h.vm.otrState(h.netId, "bob") == State.ENCRYPTED }
        assertEquals(now, bob.theirFingerprint("me"))
        // Kept on this phone as the network's own.
        assertTrue(h.repo.secretStore.hasOtrBlob(OtrSecretKeyStore.ownName(h.netId)))
    }

    @Test
    fun theOwnKeyMarkIsBackedUpAndTheKeyIsNot() {
        val h = withBob(fromBefore = true)
        h.vm.otrNewKey(h.netId)
        h.waitFor { h.network().otrOwnKey && h.vm.otrOurFingerprints[h.netId] != null }
        val f = File(h.ctx.cacheDir, "otr-backup.json").also { it.delete() }
        h.vm.exportBackup(Uri.fromFile(f), null)
        h.waitFor { h.vm.state.value.backupMessage != null }
        assertFalse(h.vm.state.value.backupIsError)
        h.vm.clearBackupMessage()
        val text = f.readText()
        val arr = JSONObject(text).getJSONArray("networks")
        val ours = (0 until arr.length()).map { arr.getJSONObject(it) }.single { it.getString("id") == h.netId }
        assertTrue(ours.getBoolean("otrOwnKey"))
        // The key stays on the phone, as the shared one always has.
        val stored = h.ctx.getSharedPreferences("heidrun_secrets", android.content.Context.MODE_PRIVATE)
            .getString("otr:" + OtrSecretKeyStore.ownName(h.netId), null)!!
        assertFalse(stored in text)
        assertFalse(text.contains("otr:"))

        // Restored over the network, it still has a key of its own, the same one.
        val fp = h.vm.otrOurFingerprints[h.netId]
        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        h.waitFor { h.vm.state.value.backupMessage != null }
        assertFalse(h.vm.state.value.backupIsError)
        h.waitFor { h.network().otrOwnKey }
        assertTrue(h.repo.secretStore.hasOtrBlob(OtrSecretKeyStore.ownName(h.netId)))
        assertEquals(fp, h.vm.otrOurFingerprints[h.netId])
    }
}
