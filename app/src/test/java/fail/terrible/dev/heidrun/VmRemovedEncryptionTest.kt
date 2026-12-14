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

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.data.SecretStore
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * +AGE and +AGM removed: on the first start after the update what they kept is deleted, and each
 * conversation that had one on says once, when it's shown, that it's no longer encrypted. Nothing
 * sent there is held back.
 */
class VmRemovedEncryptionTest : VmTest() {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val secrets get() = ctx.getSharedPreferences("heidrun_secrets", Context.MODE_PRIVATE)
    private val ageOn get() = ctx.getSharedPreferences("heidrun_age_enabled", Context.MODE_PRIVATE)
    private val ageSeq get() = ctx.getSharedPreferences("age_seq", Context.MODE_PRIVATE)

    /**
     * What +AGE and +AGM kept, as an install from before has it: +AGE on with bob, in #fish, which
     * also has a FiSH key, and in #old; an +AGM key for #agm; +AGE's identity, pinned keys, held
     * messages and counters.
     */
    private fun keptFromBefore() {
        FakeAndroidKeyStore.install()
        SecretStore(ctx).setE2eKey("test", "#fish", "BLOWFISH", "fishy secret".toByteArray())
        secrets.edit()
            .putString("age:identity", "sealed").putString("age:pins", "sealed").putString("age:pmoutbox:test", "sealed")
            .putString("e2e:test:#agm:key", "sealed").putString("e2e:test:#agm:scheme", "AGM")
            .commit()
        ageOn.edit().putBoolean("test\u0000bob", true).putBoolean("test\u0000#fish", true).putBoolean("test\u0000#old", true).commit()
        ageSeq.edit().putInt("test|#old", 7).putInt("test|#old|seen|ab", 3).commit()
    }

    private fun VmHarness.removed(scheme: String, target: String) = ctx.getString(R.string.vm_encryption_removed, scheme, target)
    private fun VmHarness.count(name: String, text: String) = lines(name).count { text in it }

    @Test
    fun whatTheyKeptIsDeleted() {
        keptFromBefore()
        val h = app()
        assertEquals(emptyList<String>(), secrets.all.keys.filter { it.startsWith("age:") || it.startsWith("e2e:test:#agm:") })
        assertTrue(ageOn.all.toString(), ageOn.all.isEmpty())
        assertTrue(ageSeq.all.toString(), ageSeq.all.isEmpty())
        assertNull(h.vm.e2eKeyStore.get(h.netId, "#agm"))
        // FiSH's key is kept.
        assertEquals("BLOWFISH", h.vm.e2eKeyStore.get(h.netId, "#fish")?.scheme?.name)
        // Done once: the next start finds it done and the conversations still to be told.
        assertTrue(RemovedEncryption(ctx, h.repo.secretStore).migrate())
        assertEquals("+AGE", h.vm.removedEncryption.pending(h.netId, "Bob"))
        assertEquals("+AGM", h.vm.removedEncryption.pending(h.netId, "#AGM"))
    }

    @Test
    fun aConversationThatHadItSaysSoOnceWhenShown() {
        keptFromBefore()
        val h = app()
        h.join("#old", "alice")
        h.look("#old")
        h.waitFor { h.count("#old", h.removed("+AGE", "#old")) == 1 }
        h.join("#agm", "alice")
        h.look("#agm")
        h.waitFor { h.count("#agm", h.removed("+AGM", "#agm")) == 1 }
        h.look("#old")
        h.vm.sendInput("now in the clear", h.vm.bufKey(h.netId, "#old"))
        h.sent { it == "PRIVMSG #old :now in the clear" }
        assertEquals(1, h.count("#old", h.removed("+AGE", "#old")))
        assertNull(h.vm.removedEncryption.pending(h.netId, "#old"))
    }

    @Test
    fun aMessageSentThereFromElsewhereGoesOut() {
        keptFromBefore()
        val h = app()
        h.vm.sendInput("/msg bob the secret", serverKey(h.netId))
        h.sent { it == "PRIVMSG bob :the secret" }
        h.vm.sendInput("/notice #old a notice", serverKey(h.netId))
        h.sent { it == "NOTICE #old :a notice" }
        h.vm.scriptSendMessage(h.netId, "#agm", "from a script")
        h.sent { it == "PRIVMSG #agm :from a script" }
        assertEquals(1, h.server.pending().count { "the secret" in it })
        // Each still says so once, when it's shown.
        assertEquals("+AGE", h.vm.removedEncryption.pending(h.netId, "bob"))
        assertEquals("+AGE", h.vm.removedEncryption.pending(h.netId, "#old"))
        assertEquals("+AGM", h.vm.removedEncryption.pending(h.netId, "#agm"))
    }

    @Test
    fun aConversationFishStillEncryptsIsntTold() {
        keptFromBefore()
        val h = app()
        h.join("#fish", "alice")
        h.look("#fish")
        h.vm.sendInput("still secret", h.vm.bufKey(h.netId, "#fish"))
        val line = h.sent { it.startsWith("PRIVMSG #fish :") }
        assertTrue(line, line.startsWith("PRIVMSG #fish :+OK ") && "still secret" !in line)
        assertFalse(h.lines("#fish").toString(), h.lines("#fish").any { "+AGE" in it })
    }

    @Test
    fun aBackupWithThemInRestoresWithoutThem() {
        val h = app()
        h.vm.exportBackup(Uri.fromFile(File(ctx.cacheDir, "backup.json").also { it.delete() }), null)
        h.waitFor { h.vm.state.value.backupMessage != null }
        h.vm.clearBackupMessage()
        val f = File(ctx.cacheDir, "backup.json")
        // Fields such as an older version or another client might have written.
        val json = JSONObject(f.readText())
        json.getJSONObject("settings").put("ageEnabled", true).put("agmKeys", JSONObject().put("#c", "c2VjcmV0"))
        json.getJSONArray("networks").getJSONObject(0).put("ageEnabled", JSONArray().put("bob"))
        json.put("age", JSONObject().put("identity", "c2VjcmV0").put("pins", "c2VjcmV0"))
        json.put("e2eKeys", JSONArray().put(JSONObject().put("network", h.netId).put("target", "#c").put("scheme", "AGM").put("key", "c2VjcmV0")))
        f.writeText(json.toString())
        h.vm.restoreBackup(Uri.fromFile(f), null, withoutPasswords = false)
        h.waitFor { h.vm.state.value.backupMessage != null }
        assertFalse(h.vm.state.value.backupMessage, h.vm.state.value.backupIsError)
        assertTrue(ageOn.all.toString(), ageOn.all.isEmpty())
        assertEquals(emptyList<String>(), secrets.all.keys.filter { it.startsWith("age:") || it.startsWith("e2e:") })
        assertNull(h.vm.e2eKeyStore.get(h.netId, "#c"))
        assertNull(h.vm.removedEncryption.pending(h.netId, "bob"))
    }
}
