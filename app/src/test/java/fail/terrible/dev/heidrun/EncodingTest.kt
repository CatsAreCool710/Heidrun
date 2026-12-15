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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

/** Text in older encodings, as some IRC networks still send it: detected, kept, and read right. */
class EncodingTest {
    private val russian = listOf("Привет, как дела?", "Всё хорошо, спасибо.", "Где ты сейчас живёшь?",
        "Сегодня очень холодно.", "Пойдём гулять вечером.", "Это наш новый канал.")

    private fun stream(lines: List<ByteArray>): ByteArrayInputStream =
        ByteArrayInputStream(lines.fold(ByteArray(0)) { acc, l -> acc + l + "\r\n".toByteArray() })

    @Test
    fun plainAsciiAndUtf8AreUtf8() {
        assertEquals("UTF-8", EncodingHelper.detectEncoding("hello world".toByteArray()))
        assertEquals("UTF-8", EncodingHelper.detectEncoding("Привет 🎉 café".toByteArray(Charsets.UTF_8)))
        assertEquals("UTF-8", EncodingHelper.detectEncoding(ByteArray(0)))
    }

    @Test
    fun legacyEncodingsAreRecognised() {
        val cp1251 = charset("windows-1251")
        assertEquals("windows-1251", EncodingHelper.detectEncoding(russian.joinToString(" ").toByteArray(cp1251)))
        val arabic = "مرحبا بالعالم، كيف حالك اليوم؟ نحن بخير والحمد لله"
        assertEquals("windows-1256", EncodingHelper.detectEncoding(arabic.toByteArray(charset("windows-1256"))))
        // KOI8-R's letters are windows-1251's with the case swapped.
        assertEquals("KOI8-R", EncodingHelper.detectEncoding(russian.joinToString(" ").toByteArray(charset("KOI8-R"))))
    }

    @Test
    fun decodingAndEncodingByName() {
        val bytes = "Привет".toByteArray(charset("windows-1251"))
        assertEquals("Привет" to "windows-1251", EncodingHelper.decode(bytes, "windows-1251"))
        assertEquals("Привет", EncodingHelper.decode(bytes, "auto").first)
        assertEquals("café", String(EncodingHelper.encode("café", "auto"), Charsets.UTF_8))
        assertEquals(4, EncodingHelper.encode("café", "ISO-8859-1").size)
        // An unknown name falls back to UTF-8 rather than failing.
        assertEquals(Charsets.UTF_8, EncodingHelper.getCharset("no-such-charset"))
    }

    @Test
    fun westernEuropeanTextInLatin1IsReadAsLatinNotCyrillic() {
        // Each accented letter of Latin-1 is a Cyrillic letter in windows-1251, "schцn".
        for (text in listOf("schön", "café au lait", "señor, ¿qué tal?", "Ich muß größer werden, schöne Grüße")) {
            val line = ":alice!a@host PRIVMSG #chan :$text"
            assertEquals(line, EncodingHelper.decode(line.toByteArray(Charsets.ISO_8859_1), "auto").first)
        }
    }

    @Test
    fun aConnectionInLatin1LocksOntoALatinEncoding() {
        val lines = listOf("schön", "café", "señor", "Grüße", "à bientôt").map { ":alice!a@host PRIVMSG #chan :$it" }
        val reader = EncodingLineReader(stream(lines.map { it.toByteArray(Charsets.ISO_8859_1) }))
        assertEquals(lines, List(lines.size) { reader.readLine() })
        assertEquals("windows-1252", reader.encoding)
        // What you send then keeps its accents, where windows-1251 had sent "sch?n".
        assertEquals("schön", String(EncodingHelper.encode("schön", reader.encoding), Charsets.ISO_8859_1))
    }

    @Test
    fun aConnectionInCyrillicLocksOntoIt() {
        val cp1251 = charset("windows-1251")
        val reader = EncodingLineReader(stream(listOf("PING :ascii".toByteArray()) + russian.map { it.toByteArray(cp1251) }))
        assertEquals("PING :ascii", reader.readLine())
        val read = russian.map { reader.readLine() }
        assertEquals(russian, read)
        assertEquals("windows-1251", reader.encoding)
        assertTrue(reader.hasDetectedNonUtf8())
        assertNull(reader.readLine())
    }

    @Test
    fun onceLockedUtf8LinesStillReadAsUtf8() {
        val cp1251 = charset("windows-1251")
        val lines = russian.map { it.toByteArray(cp1251) } + "Здравствуй 🎉".toByteArray(Charsets.UTF_8)
        val reader = EncodingLineReader(stream(lines))
        repeat(russian.size) { reader.readLine() }
        assertEquals("Здравствуй 🎉", reader.readLine())
    }

    @Test
    fun onceSettledOnUtf8ALineThatIsntReadsAsWindows1252() {
        // As irssi's recode_fallback: someone on an old client still reads as written, not as "caf?".
        val lines = listOf("PING :ascii".toByteArray(), "café".toByteArray(java.nio.charset.Charset.forName("windows-1252")), "日本語".toByteArray(Charsets.UTF_8))
        val reader = EncodingLineReader(stream(lines), detectionTimeoutMs = -1)
        assertEquals("PING :ascii", reader.readLine())
        assertEquals("UTF-8", reader.encoding)
        assertEquals("café", reader.readLine())
        assertEquals("日本語", reader.readLine())
    }

    @Test
    fun aUtf8ConnectionStaysUtf8() {
        val reader = EncodingLineReader(stream(listOf("café ☕", "naïve", "日本語", "plain").map { it.toByteArray(Charsets.UTF_8) }))
        assertEquals(listOf("café ☕", "naïve", "日本語", "plain"), List(4) { reader.readLine() })
        assertEquals("UTF-8", reader.encoding)
        assertFalse(reader.hasDetectedNonUtf8())
    }

    @Test
    fun aChosenEncodingIsUsedWithoutGuessing() {
        val reader = EncodingLineReader(stream(listOf("café".toByteArray(Charsets.ISO_8859_1))), "ISO-8859-1")
        assertEquals("café", reader.readLine())
        assertEquals("ISO-8859-1", reader.encoding)
    }

    @Test
    fun aChosenEncodingStillReadsUtf8LinesAsUtf8() {
        // Others on a Cyrillic network may send UTF-8; their lines read as written, not as "Р—РґСЂР°".
        val cp1251 = charset("windows-1251")
        val lines = listOf("Здравствуй 🎉".toByteArray(Charsets.UTF_8), "Привет".toByteArray(cp1251), "plain".toByteArray())
        val reader = EncodingLineReader(stream(lines), "windows-1251")
        assertEquals(listOf("Здравствуй 🎉", "Привет", "plain"), List(3) { reader.readLine() })
        assertEquals("windows-1251", reader.encoding)
        // ISO-2022-JP is written in ASCII bytes, which are valid UTF-8 too: they keep the chosen encoding.
        val jis = charset("ISO-2022-JP")
        val japanese = EncodingLineReader(stream(listOf("こんにちは".toByteArray(jis))), "ISO-2022-JP")
        assertEquals("こんにちは", japanese.readLine())
    }

    @Test
    fun lineEndingsAndTheLastLine() {
        val reader = EncodingLineReader(ByteArrayInputStream("one\r\ntwo\nthree".toByteArray()))
        assertEquals(listOf("one", "two", "three"), List(3) { reader.readLine() })
        assertNull(reader.readLine())
    }

    @Test
    fun anOverlongLineIsDroppedAndReadingGoesOn() {
        val huge = ByteArray(40_000) { 'x'.code.toByte() }
        val reader = EncodingLineReader(stream(listOf(huge, "after".toByteArray())))
        assertEquals("", reader.readLine())
        assertEquals(1, reader.truncatedLineCount)
        assertEquals("after", reader.readLine())
    }
}
