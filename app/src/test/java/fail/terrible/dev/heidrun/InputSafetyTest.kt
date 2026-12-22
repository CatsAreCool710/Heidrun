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

import fail.terrible.dev.heidrun.ui.messageChannels
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text from outside can't become a command, a second IRC parameter or a disguised name. */
class InputSafetyTest {

    @Test
    fun ircNamesAreOneWord() {
        for (ok in listOf("#rust", "&local", "alice", "*server*", "DCCCHAT:bob", "[m]x")) assertTrue(ok, isIrcName(ok))
        val bad = listOf("", "#a b", "#a\n/quit", "#a\r\nQUIT", "#a,0", ":x", "a\tb", "a\u0000b", "a\u202Eb", "#" + "x".repeat(200))
        for (b in bad) assertFalse(b, isIrcName(b))
    }

    @Test
    fun aServerTimeIsReadSafely() {
        assertEquals(1_766_397_600_123L, serverTimeTagMs(mapOf("time" to "2025-12-22T10:00:00.123Z")))
        // ZNC's older tag.
        assertEquals(1_766_397_600_000L, serverTimeTagMs(mapOf("t" to "2025-12-22T10:00:00Z")))
        val bad = listOf(null, "", "yesterday", "2025-12-22", "2025-12-22T10:00:00.123Z\r\nQUIT",
            "+1000000000-01-01T00:00:00Z", "2025-12-22T10:00:00." + "1".repeat(100) + "Z")
        for (b in bad) assertNull(b, serverTimeTagMs(mapOf("time" to b)))
        assertNull(serverTimeTagMs(emptyMap()))
    }

    @Test
    fun linkKeysAreOneWord() {
        assertTrue(isLinkKey("s3cret"))
        for (b in listOf("", "a b", "a\nb", "a,b", ":a")) assertFalse(b, isLinkKey(b))
    }

    @Test
    fun scriptCommandsAreOneLine() {
        assertEquals("say hello /quit", scriptCommandLine("say hello\n/quit"))
        assertEquals("join #a /quit", scriptCommandLine("join #a\r\n/quit\r"))
        assertFalse('\n' in scriptCommandLine("a\n\nb"))
    }

    @Test
    fun aFieldForOneLineKeepsItOne() {
        assertEquals("line one /quit now", oneLine("line one\n/quit now"))
        assertEquals("a b c", oneLine("\r\na\r\nb\rc\n"))
        // Spaces are kept as typed.
        assertEquals(" two  spaces ", oneLine(" two  spaces "))
    }

    @Test
    fun pastedLinksMustBeOneWebAddress() {
        assertEquals("https://paste.example/abc", pastedLink(" https://paste.example/abc\n"))
        assertNull(pastedLink("/quit"))
        assertNull(pastedLink("https://paste.example/a\n/quit"))
        assertNull(pastedLink("https://paste.example/a b"))
        assertNull(pastedLink("javascript:alert(1)"))
    }

    @Test
    fun offeredFileNamesLoseDisguises() {
        // U+202E would show "photo\u202Egpj.exe" as "photoexe.jpg".
        assertEquals("photogpj.exe", cleanOfferedFileName("photo\u202Egpj.exe"))
        assertEquals("ab.txt", cleanOfferedFileName("a\u0007b.txt"))
        assertEquals("", cleanOfferedFileName("\u200E\u200F"))
    }

    @Test
    fun dccOffersAreCleaned() {
        val o = parseDccSend("\u0001DCC SEND \"photo\u202Egpj.exe\" 3232235777 5000 1234\u0001")!!
        assertEquals("photogpj.exe", o.filename)
        assertNull(parseDccSend("\u0001DCC SEND \"\u202E\" 3232235777 5000 1234\u0001"))
    }

    @Test
    fun channelLinksEndAtAComma() {
        // JOIN 0 leaves every channel, so "#chat,0" must link #chat alone.
        assertEquals(listOf("#chat"), messageChannels("come to #chat,0 now"))
        assertEquals(listOf("#a", "#b"), messageChannels("#a,#b"))
    }

    private val harnesses = mutableListOf<IrcTestHarness>()

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    @Test
    fun rawLinesCarryNoLineBreaksOrNul() {
        val h = IrcTestHarness("echo-message").also { harnesses += it }
        h.run { h.client.sendRaw("PRIVMSG #a :x\u0000y\r\nQUIT :bye") }
        assertEquals("PRIVMSG #a :xy QUIT :bye", h.server.expect { it.startsWith("PRIVMSG #a") })
    }

    @Test
    fun ctcpRepliesAreCappedAcrossEveryone() {
        val h = IrcTestHarness("echo-message").also { harnesses += it }
        for (i in 1..6) h.server.send(":n$i!u@h PRIVMSG me :\u0001VERSION\u0001")
        for (i in 1..4) h.server.expect { it.startsWith("NOTICE n$i ") }
        h.sync("after the flood")
        assertFalse(h.allSent().any { it.startsWith("NOTICE n5 ") || it.startsWith("NOTICE n6 ") })
    }

    @Test
    fun errmsgEchoKeepsCtcpFraming() {
        val h = IrcTestHarness("echo-message").also { harnesses += it }
        h.server.send(":a!u@h PRIVMSG me :\u0001ERRMSG x\u0001y\u0001")
        val reply = h.server.expect { it.startsWith("NOTICE a ") }
        assertEquals(2, reply.count { it == '\u0001' })
    }
}
