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
import org.junit.Assert.assertNull
import org.junit.Test

/** A link's preview: its page's title, description and site name, read from the HTML. */
class LinkTitleParserTest {
    private fun parse(html: String) = LinkTitleParser.parse(html)

    @Test
    fun theTitleTagIsTheTitle() {
        val t = parse("<html><head><title>  A   page\n title </title></head></html>")!!
        assertEquals("A page title", t.title)
        assertNull(t.description)
        assertNull(t.siteName)
    }

    @Test
    fun openGraphComesFirstThenTwitterThenTheTag() {
        val html = """
            <title>Tag title</title>
            <meta name="twitter:title" content="Twitter title">
            <meta property="og:title" content="OG title">
            <meta name="description" content="Plain description">
            <meta property="og:description" content='OG description'>
            <meta property="og:site_name" content=Example>
        """
        val t = parse(html)!!
        assertEquals("OG title", t.title)
        assertEquals("OG description", t.description)
        assertEquals("Example", t.siteName)
        assertEquals("Twitter title", parse("<title>Tag</title><meta name=\"twitter:title\" content=\"Twitter title\">")!!.title)
    }

    @Test
    fun attributesInAnyOrderAndCase() {
        val t = parse("<META CONTENT=\"Shouted\" PROPERTY=\"OG:TITLE\">")!!
        assertEquals("Shouted", t.title)
    }

    @Test
    fun theFirstOfARepeatedTagWins() {
        assertEquals("First", parse("<meta property=\"og:title\" content=\"First\"><meta property=\"og:title\" content=\"Second\">")!!.title)
    }

    @Test
    fun noTitleIsNoPreview() {
        assertNull(parse("<html><body>No head</body></html>"))
        assertNull(parse("<title>   </title>"))
        assertNull(parse("<meta property=\"og:title\" content=\"\">"))
        assertNull(parse(""))
    }

    @Test
    fun anEmptyOpenGraphTitleFallsBackToTheTag() {
        assertEquals("Tag", parse("<meta property=\"og:title\" content=\" \"><title>Tag</title>")!!.title)
    }

    @Test
    fun entitiesAreDecoded() {
        assertEquals("Tom & Jerry — “quoted” <b> é é 😀",
            parse("<title>Tom &amp; Jerry &mdash; &ldquo;quoted&rdquo; &lt;b&gt; &#233; &#xE9; &#x1F600;</title>")!!.title)
        // Decoded once, not twice.
        assertEquals("&lt;", parse("<title>&amp;lt;</title>")!!.title)
        // Unknown names stay as written; numbers that aren't characters go.
        assertEquals("&bogus; ab", parse("<title>&bogus; a&#xD800;b&#0;&#x110000;</title>")!!.title)
    }

    @Test
    fun tagsInsideATitleAreDropped() {
        assertEquals("Bold title", parse("<title><b>Bold</b> title</title>")!!.title)
    }

    @Test
    fun controlCharactersAreDropped() {
        // C0, DEL and C1 controls: none of them shows as anything.
        assertEquals("ab c d e", parse("<title>a\u0001b\u0007 c\u007f d\u0085\u009b e</title>")!!.title)
        assertEquals("tab kept", parse("<title>tab\tkept</title>")!!.title)
    }

    @Test
    fun longTextIsCut() {
        val t = parse("<title>${"t".repeat(500)}</title><meta name=\"description\" content=\"${"d".repeat(500)}\"><meta property=\"og:site_name\" content=\"${"s".repeat(500)}\">")!!
        assertEquals(200, t.title.length)
        assertEquals(300, t.description!!.length)
        assertEquals(80, t.siteName!!.length)
    }

    @Test
    fun aDescriptionOrSiteNameThatRepeatsTheTitleIsLeftOut() {
        val t = parse("<title>Same</title><meta name=\"description\" content=\"Same\"><meta property=\"og:site_name\" content=\"Same\">")!!
        assertNull(t.description)
        assertNull(t.siteName)
    }

    @Test
    fun theDeclaredCharsetIsFound() {
        assertEquals("windows-1252", LinkTitleParser.declaredCharset("<meta charset=\"windows-1252\">"))
        assertEquals("ISO-8859-1", LinkTitleParser.declaredCharset("<meta http-equiv=\"Content-Type\" content=\"text/html; charset=ISO-8859-1\">"))
        assertEquals("utf-8", LinkTitleParser.declaredCharset("<META CHARSET=utf-8>"))
        assertNull(LinkTitleParser.declaredCharset("<title>none</title>"))
    }
}
