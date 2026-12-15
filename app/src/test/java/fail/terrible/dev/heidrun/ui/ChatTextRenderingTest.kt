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
import org.junit.Assert.assertTrue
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

    @Test
    fun aRowsLinksAndChannelsShareTheRoomItsOwnActionsLeave() {
        // All of them while they fit.
        assertEquals(3 to 4, rowActionShare(own = 5, links = 3, channels = 4))
        assertEquals(10 to 9, rowActionShare(own = 5, links = 10, channels = 9))
        // More than fit: a share each, and never more in all than the limit.
        assertEquals(9 to 10, rowActionShare(own = 5, links = 40, channels = 40))
        assertEquals(1 to 18, rowActionShare(own = 5, links = 1, channels = 200))
        assertEquals(18 to 1, rowActionShare(own = 5, links = 200, channels = 1))
        assertEquals(0 to 21, rowActionShare(own = 3, links = 0, channels = 28))
        for (own in 0..6) for (links in 0..70 step 7) for (channels in 0..70 step 7) {
            val (l, c) = rowActionShare(own, links, channels)
            assertTrue("$own $links $channels", l in 0..links && c in 0..channels)
            assertTrue("$own $links $channels", own + l + c <= MAX_MESSAGE_ROW_ACTIONS)
            // Nothing is left out while there's room for it.
            if (l < links || c < channels) assertEquals(MAX_MESSAGE_ROW_ACTIONS, own + l + c)
        }
        // Compose stops the app at 32 actions on one item.
        assertTrue(MAX_MESSAGE_ROW_ACTIONS < 32)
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
    fun struckOutAndMonospaceTextIsDrawnSo() {
        val s = buildAnnotatedString {
            appendIrcStyledLinkified("\u001ETuesday\u001E Wednesday, run \u0011ls -l\u0011", link, mircColorsEnabled = true)
        }
        assertEquals("Tuesday Wednesday, run ls -l", s.text)
        val struck = s.spanStyles.single { it.item.textDecoration == androidx.compose.ui.text.style.TextDecoration.LineThrough }
        assertEquals("Tuesday", s.text.substring(struck.start, struck.end))
        val mono = s.spanStyles.single { it.item.fontFamily == androidx.compose.ui.text.font.FontFamily.Monospace }
        assertEquals("ls -l", s.text.substring(mono.start, mono.end))
    }

    @Test
    fun aHexColourOfFewerThanSixDigitsTakesNoneOfTheText() {
        val s = buildAnnotatedString {
            appendIrcStyledLinkified("\u0004ff0000[\u0004bad\u0004ff0000]", link, mircColorsEnabled = true)
        }
        assertEquals("[bad]", s.text)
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
