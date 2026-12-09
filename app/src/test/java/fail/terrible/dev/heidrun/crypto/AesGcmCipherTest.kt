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

package fail.terrible.dev.heidrun.crypto

import android.util.Base64
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.charset.StandardCharsets

/** +AGM version 2: bound to the conversation and the sender, and timed so an old one isn't taken as new. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AesGcmCipherTest {
    private val key = ByteArray(32) { (it * 7).toByte() }
    private fun cipher() = AesGcmCipher(key)

    @After fun clock() { AesGcmCipher.now = { System.currentTimeMillis() } }

    @Test
    fun readByItsConversationAndSenderOnly() {
        val line = cipher().encrypt("hi there", "#chan", sender = "Alice")
        assertEquals("hi there", cipher().decrypt(line, "#chan", sender = "alice"))
        // Passed off as someone else's, or put in another channel, it doesn't open.
        assertNull(cipher().decrypt(line, "#chan", sender = "mallory"))
        assertNull(cipher().decrypt(line, "#other", sender = "alice"))
    }

    @Test
    fun aRepeatOrAnOldOneIsntTakenAsNew() {
        val c = cipher()
        val line = c.encrypt("once", "#chan", sender = "alice")
        assertEquals("once", c.decrypt(line, "#chan", sender = "alice"))
        assertNull(c.decrypt(line, "#chan", sender = "alice"))
        // After a restart the cache is empty, but a message an hour old is still refused live.
        AesGcmCipher.now = { System.currentTimeMillis() - 60 * 60_000L }
        val old = cipher().encrypt("old", "#chan", sender = "alice")
        AesGcmCipher.now = { System.currentTimeMillis() }
        assertNull(cipher().decrypt(old, "#chan", sender = "alice"))
        // History playback brings old ones back, and they're read.
        assertEquals("old", cipher().decrypt(old, "#chan", allowRepeat = true, sender = "alice"))
    }

    @Test
    fun versionOneIsntRead() {
        // Neither its time nor its sender is sealed in, so it isn't read, live or as history.
        val nonce = ByteArray(12) { 1 }
        val ct = AesGcm.seal(key, nonce, "before".toByteArray(StandardCharsets.UTF_8), "#chan".toByteArray(StandardCharsets.UTF_8))
        val raw = byteArrayOf(0x01) + nonce + ct
        val line = "+AGM " + Base64.encodeToString(raw, Base64.NO_WRAP or Base64.NO_PADDING)
        assertNull(cipher().decrypt(line, "#chan", sender = "alice"))
        assertNull(cipher().decrypt(line, "#chan", allowRepeat = true, sender = "alice"))
    }
}
