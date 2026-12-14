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

import fail.terrible.dev.heidrun.crypto.AesGcmCipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * /notice to an encrypted conversation never goes in the clear: encrypted where the scheme
 * carries a notice, otherwise refused, and said so where it was typed.
 */
class VmEncryptedNoticeTest : VmTest() {
    private val keyBytes = ByteArray(32) { it.toByte() }

    @Test
    fun aNoticeToAnAgmChannelGoesEncrypted() {
        val h = app()
        h.join("#c", "bob")
        h.vm.sendInput("/agm-key set #c " + java.util.Base64.getEncoder().encodeToString(keyBytes), h.vm.bufKey(h.netId, "#c"))
        h.waitFor { h.lines("#c").any { "AGM key installed for #c" in it } }
        h.vm.sendInput("/notice #c the secret", h.vm.bufKey(h.netId, "#c"))
        val line = h.sent { it.startsWith("NOTICE #c :") }
        val wire = line.substringAfter(" :")
        assertTrue(line, wire.startsWith("+AGM "))
        assertEquals("the secret", AesGcmCipher(keyBytes).decrypt(wire, "#c", allowRepeat = false, sender = "me", claimedAtMs = null))
        // Shown as sent, and as encrypted.
        h.waitFor { h.buffer("#c")?.messages?.any { ">#c< the secret" in it.text && it.encryption != null } == true }
    }

    @Test
    fun aNoticeToSeveralGoesPlainOnlyToThePlainOnes() {
        val h = app()
        h.join("#c", "alice")
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "a long enough passphrase")
        h.vm.sendInput("/notice bob,#c hi", serverKey(h.netId))
        h.sent { it == "NOTICE bob :hi" }
        val keyed = h.sent { it.startsWith("NOTICE #c :") }
        assertTrue(keyed, keyed.startsWith("NOTICE #c :+OK ") && "hi" !in keyed.substringAfter(" :"))
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("NOTICE bob,#c") })
    }
}
