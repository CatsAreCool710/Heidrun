/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pieces every line and login goes through: reading an IRC line and its tags, SASLprep for
 * passwords, and matching a server's name to its certificate. Many cases are from the IRCv3
 * parser tests and RFC 4013's examples.
 */
class WireBasicsTest {
    private val p = IrcParser()
    private fun parse(line: String) = p.parse(line) ?: error("didn't parse: $line")

    @Test
    fun commandAndParameters() {
        val m = parse("foo bar baz asdf")
        assertEquals("foo", m.command)
        assertEquals(listOf("bar", "baz", "asdf"), m.params)
        assertNull(m.trailing)
        assertNull(m.prefix)
    }

    @Test
    fun theTrailingParameter() {
        assertEquals("asdf quux", parse(":coolguy foo bar baz :asdf quux").trailing)
        assertEquals("", parse(":coolguy foo bar baz :").trailing)
        assertEquals(":asdf", parse(":coolguy foo bar baz ::asdf").trailing)
        // The last parameter, sent either way, is the same parameter.
        assertEquals(listOf("#chan"), parse(":src JOIN #chan").allParams)
        assertEquals(listOf("#chan"), parse(":src JOIN :#chan").allParams)
        assertEquals(listOf("bar", "baz", "a b"), parse("foo bar baz :a b").allParams)
    }

    @Test
    fun thePrefixAndItsNick() {
        val m = parse(":nick!user@host PRIVMSG #c :hi")
        assertEquals("nick!user@host", m.prefix)
        assertEquals("nick", m.prefixNick())
        assertEquals("irc.example.com", parse(":irc.example.com 001 me :hi").prefixNick())
    }

    @Test
    fun tagsWithAndWithoutValues() {
        val m = parse("@a=b;c=32;k;rt=ql7 foo")
        assertEquals("b", m.tags["a"])
        assertEquals("32", m.tags["c"])
        assertTrue(m.tags.containsKey("k"))
        assertNull(m.tags["k"])
        assertEquals("ql7", m.tags["rt"])
        // An empty value is the same as none.
        val e = parse("@c;h=;a=b :quux ab cd")
        assertTrue(e.tags.containsKey("h"))
        assertNull(e.tags["h"])
        assertEquals("b", e.tags["a"])
        assertEquals("quux", e.prefix)
        assertEquals("ab", e.command)
        assertEquals(listOf("cd"), e.params)
    }

    @Test
    fun vendorTagsAndAFullLine() {
        val m = parse("@tag1=value1;tag2;vendor1/tag3=value2;vendor2/tag4= :irc.example.com COMMAND param1 param2 :param3 param3")
        assertEquals("value1", m.tags["tag1"])
        assertEquals("value2", m.tags["vendor1/tag3"])
        assertTrue(m.tags.containsKey("vendor2/tag4"))
        assertEquals("irc.example.com", m.prefix)
        assertEquals("COMMAND", m.command)
        assertEquals(listOf("param1", "param2"), m.params)
        assertEquals("param3 param3", m.trailing)
    }

    @Test
    fun tagEscapes() {
        val m = parse("@a=b\\\\and\\nk;c=72\\s45;d=gh\\:764 foo")
        assertEquals("b\\and\nk", m.tags["a"])
        assertEquals("72 45", m.tags["c"])
        assertEquals("gh;764", m.tags["d"])
        // An unknown escape is the character; a lone backslash at the end is dropped.
        assertEquals("ab", unescapeIrcTagValue("\\ab"))
        assertEquals("x", unescapeIrcTagValue("x\\"))
        assertEquals("\\;\\s \r\n", unescapeIrcTagValue("\\\\\\:\\\\s\\s\\r\\n"))
    }

    @Test
    fun escapingTagsRoundTrips() {
        for (s in listOf("", "plain", "a;b c\\d\r\ne", ";;  \\\\", "emoji 🦋 and ünïcode")) {
            assertEquals(s, unescapeIrcTagValue(escapeIrcTagValue(s)))
            assertFalse(escapeIrcTagValue(s).any { it == ' ' || it == ';' || it == '\r' || it == '\n' })
        }
    }

    @Test
    fun extraSpacesAreForgiven() {
        val m = parse(":src  PRIVMSG   #c  :hi there")
        assertEquals("PRIVMSG", m.command)
        assertEquals(listOf("#c"), m.params)
        assertEquals("hi there", m.trailing)
        // Between the tags and the prefix too.
        val t = parse("@time=x  :nick!u@h PRIVMSG #c :hi")
        assertEquals("nick!u@h", t.prefix)
        assertEquals("PRIVMSG", t.command)
    }

    @Test
    fun linesThatArentIrc() {
        assertNull(p.parse(""))
        assertNull(p.parse("@onlytags"))
        assertNull(p.parse(":onlyprefix"))
        assertNull(p.parse(":prefix "))
    }

    @Test
    fun saslPrepLeavesPlainPasswordsAlone() {
        assertEquals("", SaslPrep.prepare(""))
        assertEquals("user", SaslPrep.prepare("user"))
        assertEquals("USER", SaslPrep.prepare("USER"))
        assertEquals("pass word!", SaslPrep.prepare("pass word!"))
    }

    @Test
    fun saslPrepMapsAsRfc4013Shows() {
        // Soft hyphen is mapped to nothing; ª and Ⅸ are normalised.
        assertEquals("IX", SaslPrep.prepare("I­X"))
        assertEquals("a", SaslPrep.prepare("ª"))
        assertEquals("IX", SaslPrep.prepare("Ⅸ"))
        // A non-ASCII space is a space.
        assertEquals("a b", SaslPrep.prepare("a b"))
        // Already normal non-ASCII is kept.
        assertEquals("pässwörd", SaslPrep.prepare("pässwörd"))
    }

    @Test
    fun saslPrepRefusesWhatsProhibited() {
        assertThrows(SaslPrepException::class.java) { SaslPrep.prepare("\u0007") }
        assertThrows(SaslPrepException::class.java) { SaslPrep.prepare("a\u007Fb") }
        assertThrows(SaslPrepException::class.java) { SaslPrep.prepare("ü\u0007") }
        // Right-to-left mixed with left-to-right, and right-to-left not at both ends.
        assertThrows(SaslPrepException::class.java) { SaslPrep.prepare("اa") }
        assertThrows(SaslPrepException::class.java) { SaslPrep.prepare("ا1") }
        assertEquals("ا1ب", SaslPrep.prepare("ا1ب"))
    }

    @Test
    fun certificateNamesMatchExactlyOrOneLabelWildcard() {
        assertTrue(dnsNameMatches("irc.example.com", "irc.example.com"))
        assertTrue(dnsNameMatches("irc.example.com", "*.example.com"))
        assertFalse(dnsNameMatches("example.com", "*.example.com"))
        assertFalse(dnsNameMatches("a.b.example.com", "*.example.com"))
        assertFalse(dnsNameMatches("irc.example.com.evil.net", "*.example.com"))
        assertFalse(dnsNameMatches("evilexample.com", "*.example.com"))
        assertFalse(dnsNameMatches("irc.example.org", "irc.example.com"))
        // Only the leftmost label may be a wildcard.
        assertFalse(dnsNameMatches("irc.example.com", "irc.*.com"))
    }
}
