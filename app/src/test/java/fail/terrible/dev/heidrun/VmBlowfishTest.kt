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

    /**
     * A "+OK" line that isn't one, from anyone: bad base64, an IV with nothing after it, a length
     * that isn't whole blocks, or characters outside fishlim's alphabet. It reads as nothing and
     * throws nothing.
     */
    @Test
    fun aDamagedLineReadsAsNothing() {
        val c = BlowfishCipher("sekrit key".toByteArray())
        fun b64(n: Int) = java.util.Base64.getEncoder().encodeToString(ByteArray(n) { it.toByte() })
        val bad = listOf(
            "+OK *", "+OK *!!!!", "+OK *" + b64(8), "+OK *" + b64(12), "+OK *" + b64(7), "+OK *" + b64(20),
            "+OK ", "+OK abc", "+OK " + "!".repeat(12), "+OK " + "a".repeat(11), "+OK " + "\u00e9".repeat(12),
        )
        for (line in bad) assertEquals(line, null, c.decrypt(line, "#c", allowRepeat = true, sender = "bob"))
    }

    /** With a key, a damaged line from someone is shown as they sent it, not taken for their words. */
    @Test
    fun aDamagedLineWithAKeyIsShownAsSent() {
        val h = app(network = { channel("#c", "bob") }, profile = { copy(autoJoin = listOf(fail.terrible.dev.heidrun.data.AutoJoinChannel("#c"))) })
        h.waitFor { h.buffer("#c") != null }
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "sekrit key")
        h.hear(":bob!b@h PRIVMSG #c :+OK *!!!!")
        h.waitFor { h.lines("#c").any { it == "+OK *!!!!" } }
    }

    /** FiSH has no check of its own on the key, so a wrong one reads as garbage: none of the words. */
    @Test
    fun aWrongKeyReadsNoneOfTheMessage() {
        val c = BlowfishCipher("other key".toByteArray())
        val got = c.decrypt(fishlimEcb("sekrit key", "secret plans"), "#c", allowRepeat = true, sender = "bob").orEmpty()
        assertFalse(got, "secret" in got || "plans" in got)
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

    /** A "+OK *" line as fishlim reads it: standard base64 of an IV and the CBC blocks, zero-padded. */
    private fun fishlimCbc(key: String, line: String): String {
        val raw = java.util.Base64.getDecoder().decode(line.substringAfter("+OK *"))
        val pt = Cipher.getInstance("Blowfish/CBC/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key.toByteArray(), "Blowfish"), javax.crypto.spec.IvParameterSpec(raw.copyOf(8)))
        }.doFinal(raw.copyOfRange(8, raw.size))
        return String(pt, Charsets.UTF_8).trimEnd('\u0000')
    }

    /**
     * A long message with a key is split before it's encrypted, so each piece, grown by the
     * encryption, still fits an IRC line as the server passes it on, and reads back whole.
     */
    @Test
    fun aLongMessageWithAKeyFitsTheLineOnceEncrypted() {
        val h = app(network = { channel("#c", "bob") }, profile = { copy(sendPace = SendPace.OFF, autoJoin = listOf(fail.terrible.dev.heidrun.data.AutoJoinChannel("#c"))) })
        h.waitFor { h.buffer("#c") != null }
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "sekrit key")
        // Words, then letters of two bytes each, so a cut could fall inside one.
        val text = (1..120).joinToString(" ") { "word$it" } + " " + "ü".repeat(400)
        h.vm.sendInput(text, h.vm.bufKey(h.netId, "#c"))
        fun pieces() = h.server.pending().filter { it.startsWith("PRIVMSG #c :+OK *") }
        fun unspaced(s: String) = s.replace(" ", "")
        // Every piece sent, once they add up to what was typed; a cut between words drops the space.
        h.waitFor { unspaced(pieces().joinToString("") { fishlimCbc("sekrit key", it.removePrefix("PRIVMSG #c :")) }).length >= unspaced(text).length }
        val lines = pieces()
        assertTrue("${lines.size} lines", lines.size >= 3)
        for (l in lines) assertTrue("${h.relayedBytes(l)} bytes relayed", h.relayedBytes(l) <= 512)
        assertEquals(emptyList<String>(), h.server.overlong)
        val read = lines.map { fishlimCbc("sekrit key", it.removePrefix("PRIVMSG #c :")) }
        assertFalse(read.toString(), read.any { '\uFFFD' in it })
        assertEquals(unspaced(text), unspaced(read.joinToString("")))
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
    fun anActionWithATabAfterTheCommandIsEncrypted() {
        // A tab after /me, as a paste or an input method may put there, is still /me, so the
        // key encrypts it, and the same holds for the core's own /me.
        val h = app(network = { channel("#c", "bob") }, profile = { copy(autoJoin = listOf(fail.terrible.dev.heidrun.data.AutoJoinChannel("#c"))) })
        h.waitFor { h.buffer("#c") != null }
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "sekrit key")
        h.vm.sendInput("/me\tsecret plan", h.vm.bufKey(h.netId, "#c"))
        // An action goes as fishlim sends one: the encrypted text inside the CTCP framing.
        val line = h.sent { it.startsWith("PRIVMSG #c :") }
        assertTrue(line, line.startsWith("PRIVMSG #c :\u0001ACTION +OK *"))
        assertTrue(h.server.pending().toString(), h.server.pending().none { "secret" in it })
        h.waitFor { h.buffer("#c")!!.messages.any { it.isAction && it.text == "secret plan" } }

        val client = h.vm.runtimes[h.netId]!!.client
        h.suspending { client.handleSlashCommand("me other plan", "#c") }
        h.waitFor { h.server.pending().count { it.startsWith("PRIVMSG #c :") } == 2 }
        val sent = h.server.pending().filter { it.startsWith("PRIVMSG #c :") }
        assertTrue(sent.toString(), sent.all { it.startsWith("PRIVMSG #c :\u0001ACTION +OK *") })
        assertTrue(h.server.pending().toString(), h.server.pending().none { "plan" in it })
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
}
