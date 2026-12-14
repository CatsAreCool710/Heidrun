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

import fail.terrible.dev.heidrun.crypto.BlowfishCipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Blowfish (FiSH) with fishlim, HexChat's plugin: its ECB lines read, and a channel's key used to
 * send and read messages.
 */
class VmBlowfishTest : VmTest() {
    /**
     * A line as fishlim writes it (plugins/fishlim/fish.c): zero-padded to 8 bytes, Blowfish ECB,
     * each block as its right then left big-endian word, 6 bits at a time, lowest first.
     */
    private fun fishlimEcb(key: String, text: String): String {
        val alphabet = "./0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
        val plain = text.toByteArray(Charsets.UTF_8).let { it.copyOf((it.size + 7) / 8 * 8) }
        val ct = Cipher.getInstance("Blowfish/ECB/NoPadding")
            .apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(key.toByteArray(), "Blowfish")) }
            .doFinal(plain)
        val out = StringBuilder("+OK ")
        for (b in ct.indices step 8) {
            fun word(at: Int) = (0 until 4).fold(0L) { w, i -> (w shl 8) or (ct[at + i].toLong() and 0xff) }
            for (w in listOf(word(b + 4), word(b))) {
                var v = w
                repeat(6) { out.append(alphabet[(v and 0x3f).toInt()]); v = v shr 6 }
            }
        }
        return out.toString()
    }

    @Test
    fun fishlimsEcbLinesAreRead() {
        val c = BlowfishCipher("sekrit key".toByteArray())
        for (text in listOf("hi", "exactly8", "a longer line, past one block, with ünïcödé")) {
            assertEquals(text, c.decrypt(fishlimEcb("sekrit key", text), "#c", allowRepeat = true, sender = "bob"))
        }
    }

    @Test
    fun aWrongKeyReadsNothingUseful() {
        val c = BlowfishCipher("other key".toByteArray())
        val got = c.decrypt(fishlimEcb("sekrit key", "secret plans"), "#c", allowRepeat = true, sender = "bob")
        assertTrue(got != "secret plans")
    }

    @Test
    fun aChannelsKeyEncryptsWhatsSentAndReadsWhatComes() {
        val h = app(network = { channel("#c", "bob") }, profile = { copy(autoJoin = listOf(fail.terrible.dev.heidrun.data.AutoJoinChannel("#c"))) })
        h.sent { it == "JOIN #c" }
        h.waitFor { h.buffer("#c") != null }
        val set = h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "sekrit key")
        assertTrue(set.toString(), set is IrcViewModel.E2eImportResult.Success)

        h.vm.sendInput("meet at noon", h.vm.bufKey(h.netId, "#c"))
        val line = h.sent { it.startsWith("PRIVMSG #c :") }
        assertTrue(line, line.startsWith("PRIVMSG #c :+OK *"))
        assertTrue(line, "noon" !in line)

        // fishlim's older ECB isn't read unless chosen, and says how to.
        h.hear(":bob!b@h PRIVMSG #c :" + fishlimEcb("sekrit key", "see you there"))
        assertTrue(h.lines("#c").none { "see you there" in it })
        assertTrue(h.lines("#c").any { "ECB" in it })
    }

    @Test
    fun aNoticeIsSentEncryptedAsAMessageIs() {
        // A key encrypts /notice as it does /msg, and both lines are marked encrypted.
        val h = app(network = { channel("#c", "bob") }, profile = { copy(autoJoin = listOf(fail.terrible.dev.heidrun.data.AutoJoinChannel("#c"))) })
        h.waitFor { h.buffer("#c") != null }
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "sekrit key")
        val key = h.vm.bufKey(h.netId, "#c")
        h.vm.sendInput("/notice #c hidden notice", key)
        h.vm.sendInput("/msg #c hidden words", key)
        h.sent { it.startsWith("NOTICE #c :+OK ") }
        assertTrue(h.server.pending().toString(), h.server.pending().none { "hidden" in it })
        h.waitFor { h.buffer("#c")!!.messages.count { it.text.startsWith("* >#c<") } == 2 }
        val echoes = h.buffer("#c")!!.messages.filter { it.text.startsWith("* >#c<") }.associate { it.text to it.encryption }
        assertTrue(echoes.toString(), echoes["* >#c< hidden notice"] != null)
        assertTrue(echoes.toString(), echoes["* >#c< hidden words"] != null)
    }

    @Test
    fun ecbIsReadOnceChosen() {
        val h = app(
            network = { channel("#c", "bob") },
            profile = { copy(autoJoin = listOf(fail.terrible.dev.heidrun.data.AutoJoinChannel("#c"))) },
            settings = { copy(encryption = encryption.copy(acceptFishEcb = true)) },
        )
        h.waitFor { h.buffer("#c") != null }
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "sekrit key")
        h.hear(":bob!b@h PRIVMSG #c :" + fishlimEcb("sekrit key", "see you there"))
        h.waitFor { h.lines("#c").any { "see you there" in it } }
    }

    @Test
    fun passphrasesOutOfRangeAreRefused() {
        val h = app()
        assertTrue(h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "") is IrcViewModel.E2eImportResult.Failure)
        assertTrue(h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "abc") is IrcViewModel.E2eImportResult.Failure)
        assertTrue(h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "x".repeat(57)) is IrcViewModel.E2eImportResult.Failure)
        assertTrue(h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "x".repeat(56)) is IrcViewModel.E2eImportResult.Success)
    }

    @Test
    fun anAesKeyRoundTripsAndBadImportsAreRefused() {
        val h = app()
        val made = h.vm.generateE2eKey(h.netId, "#c")
        assertEquals(made.fingerprint, h.vm.getE2eKeyInfo(h.netId, "#c")?.fingerprint)
        val again = h.vm.importE2eKey(h.netId, "#d", made.keyB64)
        assertTrue(again is IrcViewModel.E2eImportResult.Success)
        assertEquals(made.fingerprint, (again as IrcViewModel.E2eImportResult.Success).info.fingerprint)
        assertTrue(h.vm.importE2eKey(h.netId, "#d", "") is IrcViewModel.E2eImportResult.Failure)
        assertTrue(h.vm.importE2eKey(h.netId, "#d", "not base64!!") is IrcViewModel.E2eImportResult.Failure)
        assertTrue(h.vm.importE2eKey(h.netId, "#d", "AAAA") is IrcViewModel.E2eImportResult.Failure)
        h.vm.clearE2eKeyForTarget(h.netId, "#c")
        assertEquals(null, h.vm.getE2eKeyInfo(h.netId, "#c"))
    }

    @Test
    fun aKeyFollowsSomeoneWhoChangesNick() {
        val h = app()
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.waitFor { h.buffer("bob") != null }
        assertTrue(h.vm.setE2eBlowfishPassphrase(h.netId, "bob", "sekrit key") is IrcViewModel.E2eImportResult.Success)
        h.hear(":bob!b@h NICK robert")
        h.waitFor { h.buffer("robert") != null }
        // What's typed next still goes encrypted, to the nick they have now.
        h.vm.sendInput("meet at noon", h.vm.bufKey(h.netId, "robert"))
        val line = h.sent { it.startsWith("PRIVMSG robert :") }
        assertTrue(line, line.startsWith("PRIVMSG robert :+OK "))
        // The nick they left has no key: whoever takes it isn't them.
        assertEquals(null, h.vm.e2eKeyStore.get(h.netId, "bob"))
    }

    @Test
    fun ageStaysOnForSomeoneWhoChangesNick() {
        val h = app()
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.waitFor { h.buffer("bob") != null }
        h.vm.enableAge(h.netId, "bob")
        h.hear(":bob!b@h NICK robert")
        h.waitFor { h.buffer("robert") != null }
        assertTrue(h.vm.isEncryptedConversation(h.netId, "robert"))
        assertFalse(h.vm.isEncryptedConversation(h.netId, "bob"))
    }
}
