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

import fail.terrible.dev.heidrun.crypto.AesGcm
import fail.terrible.dev.heidrun.crypto.AesGcmCipher
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.time.Instant

/**
 * A server marks what it sends with a time of its own choosing. An +AGM message it sends again
 * with a time that's nearly now isn't read as new; history with its own time still is.
 */
class VmAgmReplayTest : VmTest() {
    private val keyBytes = ByteArray(32) { it.toByte() }

    @After fun clock() { AesGcmCipher.now = { System.currentTimeMillis() } }

    private fun inChannelWithAKey(): VmHarness {
        val h = app()
        h.join("#c", "bob")
        h.vm.sendInput("/agm-key set #c " + java.util.Base64.getEncoder().encodeToString(keyBytes), h.vm.bufKey(h.netId, "#c"))
        h.waitFor { h.lines("#c").any { "AGM key installed for #c" in it } }
        return h
    }

    /** What bob sent at [at], as it went out then. */
    private fun sentBy(at: Instant, text: String): String {
        AesGcmCipher.now = { at.toEpochMilli() }
        return AesGcmCipher(keyBytes).encrypt(text, "#c", sender = "bob").also { AesGcmCipher.now = { System.currentTimeMillis() } }
    }

    private fun VmHarness.shows(text: String) = waitFor { lines("#c").any { text in it } }

    @Test
    fun anOldMessageGivenANewTimeIsntRead() {
        val h = inChannelWithAKey()
        val hourAgo = Instant.now().minusSeconds(3600)
        val line = sentBy(hourAgo, "stale news")
        h.hear("@time=${Instant.now().minusSeconds(20)} :bob!b@h PRIVMSG #c :$line")
        h.hear(":bob!b@h PRIVMSG #c :marker")
        h.shows("marker")
        assertFalse(h.lines("#c").toString(), h.lines("#c").any { "stale news" in it })
        // With its own time, it's history, and read.
        h.hear("@time=$hourAgo :bob!b@h PRIVMSG #c :$line")
        h.shows("stale news")
    }

    @Test
    fun aFirstVersionMessageIsntReadWithOnlyAnOldTime() {
        // Version 1 says nothing of who sent it, so only history may bring it.
        val h = inChannelWithAKey()
        val nonce = ByteArray(12) { 7 }
        val ct = AesGcm.seal(keyBytes, nonce, "pinned on bob".toByteArray(StandardCharsets.UTF_8), "#c".toByteArray(StandardCharsets.UTF_8))
        val line = "+AGM " + android.util.Base64.encodeToString(byteArrayOf(0x01) + nonce + ct, android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
        h.hear("@time=${Instant.now().minusSeconds(20)} :bob!b@h PRIVMSG #c :$line")
        h.hear(":bob!b@h PRIVMSG #c :marker")
        h.shows("marker")
        assertFalse(h.lines("#c").toString(), h.lines("#c").any { "pinned on bob" in it })
    }
}
