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

package fail.terrible.dev.heidrun.ui

import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Links and channels found in a message, and mIRC colours and styles shown as text styles. */
class ChatTextRenderingTest {
    @Test
    fun linksLeaveSentencePunctuationBehind() {
        assertEquals(listOf("https://example.com/a"), messageUrls("see https://example.com/a.").toList())
        assertEquals(listOf("https://x.org"), messageUrls("(https://x.org)").toList())
        assertEquals(listOf("https://en.wikipedia.org/wiki/Foo_(bar)"), messageUrls("https://en.wikipedia.org/wiki/Foo_(bar)").toList())
        assertEquals(listOf("http://a.b/c?d=1", "https://e.f"), messageUrls("http://a.b/c?d=1, then https://e.f!").toList())
        assertEquals(emptyList<String>(), messageUrls("no links, just https:// alone").toList())
    }

    @Test
    fun aColouredLinkIsFoundWithoutItsColours() {
        assertEquals(listOf("https://x.org"), messageUrls("\u000304https://x.org\u0003 here").toList())
    }

    @Test
    fun channelsOutsideLinks() {
        assertEquals(listOf("#a", "#b"), messageChannels("join #a, #b and see https://x.org/#frag"))
        // A comma ends a channel name, so "#a,0" can't become JOIN 0.
        assertEquals(listOf("#a"), messageChannels("#a,0"))
        assertEquals(listOf("#heidrun"), messageChannels("come to #heidrun."))
    }

    private val link = SpanStyle()

    @Test
    fun mircStylesBecomeTextStylesAndCodesGo() {
        val s = buildAnnotatedString {
            appendIrcStyledLinkified("\u0002bold\u0002 \u000304red\u0003 plain https://x.org", link, mircColorsEnabled = true)
        }
        assertEquals("bold red plain https://x.org", s.text)
        val bold = s.spanStyles.single { it.item.fontWeight == FontWeight.Bold }
        assertEquals("bold", s.text.substring(bold.start, bold.end))
        val red = s.spanStyles.single { it.item.color == mircColor(4) }
        assertEquals("red", s.text.substring(red.start, red.end))
        val url = s.getLinkAnnotations(0, s.length).single()
        assertEquals("https://x.org", (url.item as LinkAnnotation.Url).url)
        assertEquals("https://x.org", s.text.substring(url.start, url.end))
    }

    @Test
    fun withColoursOffTheTextIsPlainButLinksStay() {
        val s = buildAnnotatedString {
            appendIrcStyledLinkified("\u000304red\u0003 #chan", link, mircColorsEnabled = false)
        }
        assertEquals("red #chan", s.text)
        assertEquals(emptyList<Any>(), s.spanStyles.filter { it.item.color == mircColor(4) })
        assertEquals("#chan", s.getStringAnnotations(ANN_CHAN, 0, s.length).single().item)
    }

    @Test
    fun thePaletteHasNinetyNineColours() {
        assertEquals(androidx.compose.ui.graphics.Color.White, mircColor(0))
        assertNull(mircColor(MIRC_COLOR_COUNT))
    }
}
