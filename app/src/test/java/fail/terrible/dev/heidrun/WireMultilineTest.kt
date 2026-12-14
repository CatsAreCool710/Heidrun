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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * draft/multiline batches as sent and read back, splitting by UTF-8 bytes, soju's BOUNCER network
 * attributes, and ISUPPORT's escapes.
 */
class WireMultilineTest {
    private val concat = "draft/multiline-concat"

    private fun build(
        lines: List<String>,
        limits: MultilineLimits = MultilineLimits(4096, 24),
        perLine: Int = 400,
        tags: List<String> = emptyList(),
    ): List<String> {
        var n = 0
        return buildMultilineWireLines("#c", lines, limits, perLine, "draft/multiline", concat, { "b${++n}" }, { tags })
    }

    @Test
    fun limitsAreReadWithSaneOnesInPlaceOfWild() {
        assertEquals(MultilineLimits(4096, 24), parseMultilineLimits("max-bytes=4096,max-lines=24"))
        assertEquals(MultilineLimits(40000, 100), parseMultilineLimits("max-lines=100,max-bytes=40000"))
        assertEquals(MultilineLimits(4096, 24), parseMultilineLimits(null))
        assertEquals(MultilineLimits(4096, 24), parseMultilineLimits("max-bytes=0,max-lines=-1"))
        assertEquals(MultilineLimits(4096, 24), parseMultilineLimits("max-bytes=99999999,max-lines=5000"))
        assertEquals(MultilineLimits(512, 24), parseMultilineLimits("max-bytes=512,max-lines=lots"))
    }

    @Test
    fun aMessageIsOneBatchAndReadsBackTheSame() {
        val wire = build(listOf("first", "", "third"))
        assertEquals("BATCH +b1 draft/multiline #c", wire.first())
        assertEquals("BATCH -b1", wire.last())
        assertEquals(listOf("@batch=b1 PRIVMSG #c :first", "@batch=b1 PRIVMSG #c :", "@batch=b1 PRIVMSG #c :third"), wire.subList(1, 4))
        assertEquals(listOf(null to "first\n\nthird"), multilineBatchTexts(wire))
    }

    @Test
    fun aLongLineIsSplitWithTheConcatTagAndJoinedWithoutABreak() {
        val long = "x".repeat(25)
        val wire = build(listOf(long), perLine = 10)
        assertEquals(listOf(
            "BATCH +b1 draft/multiline #c",
            "@batch=b1 PRIVMSG #c :xxxxxxxxxx",
            "@batch=b1;$concat PRIVMSG #c :xxxxxxxxxx",
            "@batch=b1;$concat PRIVMSG #c :xxxxx",
            "BATCH -b1",
        ), wire)
        assertEquals(long, multilineBatchTexts(wire).single().second)
    }

    @Test
    fun overTheLinesLimitItBecomesSeveralBatchesEachLabelled() {
        var label = 0
        var n = 0
        val wire = buildMultilineWireLines("#c", (1..5).map { "l$it" }, MultilineLimits(4096, 2), 400,
            "draft/multiline", concat, { "b${++n}" }, { listOf("label=L${++label}") })
        val batches = multilineBatchTexts(wire)
        assertEquals(listOf("l1\nl2", "l3\nl4", "l5"), batches.map { it.second })
        // Each batch is a labeled response of its own, so its echo can be matched.
        assertEquals(listOf("L1", "L2", "L3"), batches.map { it.first })
    }

    @Test
    fun overTheBytesLimitToo() {
        val wire = build(listOf("aaaa", "bbbb", "cccc"), MultilineLimits(9, 24))
        assertEquals(listOf("aaaa\nbbbb", "cccc"), multilineBatchTexts(wire).map { it.second })
    }

    @Test
    fun aSplitLineIsntCutAcrossBatches() {
        // Two lines' room: the split line goes whole to the next batch, as its first part can't carry the tag.
        val wire = build(listOf("a", "x".repeat(15)), MultilineLimits(4096, 2), perLine = 10)
        val batches = multilineBatchTexts(wire)
        assertEquals(listOf("a", "x".repeat(15)), batches.map { it.second })
    }

    @Test
    fun blankEdgesCarryNothingAndOnlyBlanksSendNothing() {
        assertEquals(listOf(null to "hi"), multilineBatchTexts(build(listOf("", "hi", "", ""))))
        assertEquals(emptyList<String>(), build(listOf("", "", "")))
        assertEquals(emptyList<String>(), build(emptyList()))
    }

    @Test
    fun lineBreaksInsideALineCantStartAnother() {
        val wire = build(listOf("one\r\nQUIT"))
        assertTrue(wire.none { it.startsWith("QUIT") })
        assertEquals("oneQUIT", multilineBatchTexts(wire).single().second)
    }

    @Test
    fun utf8IsNeverCutInsideACharacter() {
        val text = "héllo wörld ✓✓✓ 😀😀"
        for (max in 3..12) {
            val pieces = splitByUtf8Bytes(text, max)
            assertEquals("max $max", text, pieces.joinToString(""))
            // Within the limit, but for a character longer than it, which goes whole.
            assertTrue("max $max: $pieces", pieces.all { it.toByteArray(Charsets.UTF_8).size <= max || it.codePointCount(0, it.length) == 1 })
            assertFalse(pieces.any { '�' in it })
        }
        assertEquals(listOf("short"), splitByUtf8Bytes("short", 100))
    }

    @Test
    fun anEmojiOfSeveralCharactersIsNeverSplit() {
        // A family joined by zero-width joiners, a flag, and a letter with an accent of its own.
        for (g in listOf("\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67", "\uD83C\uDDF3\uD83C\uDDFF", "e\u0301")) {
            val text = g.repeat(20)
            for (max in 20..40) {
                val pieces = splitByUtf8Bytes(text, max)
                assertEquals(text, pieces.joinToString(""))
                for (p in pieces) {
                    assertTrue("$max: $p", p.toByteArray(Charsets.UTF_8).size <= max)
                    assertEquals("$max: $p", 0, p.length % g.length)
                }
            }
        }
    }

    @Test
    fun bouncerNetworkAttributesRoundTrip() {
        val attrs = linkedMapOf("name" to "Libera Chat", "host" to "irc.libera.chat", "realname" to "a;b\\c")
        val encoded = encodeBouncerNetworkAttrs(attrs)
        assertFalse(' ' in encoded)
        val back = parseBouncerNetworkAttrs("7", encoded.split(';'))
        assertEquals("7", back.networkId)
        assertEquals(attrs, back.attrs)
    }

    @Test
    fun bouncerNetworkRemovedOrClearedOrRepeated() {
        assertTrue(parseBouncerNetworkAttrs("7", listOf("*")).removed)
        val n = parseBouncerNetworkAttrs("7", listOf("NAME=a", "name=b", "pass=", "nick"))
        assertEquals(mapOf("name" to "a"), n.attrs)
        assertEquals(setOf("pass", "nick"), n.clearedKeys)
    }

    @Test
    fun isupportEscapesAreDecoded() {
        assertEquals("Libera Chat", unescapeIsupportValue("Libera\\x20Chat"))
        assertEquals("a=b\\c", unescapeIsupportValue("a\\x3Db\\x5Cc"))
        assertEquals("end ", unescapeIsupportValue("end\\x20"))
        assertEquals("bad\\xZZ", unescapeIsupportValue("bad\\xZZ"))
        assertEquals("cut\\x2", unescapeIsupportValue("cut\\x2"))
        assertEquals("plain", unescapeIsupportValue("plain"))
    }
}
