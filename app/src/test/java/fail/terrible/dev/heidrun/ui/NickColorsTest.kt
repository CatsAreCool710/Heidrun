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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Nick colours and the Bot label are text, so they keep the contrast the theme holds text to. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NickColorsTest {
    private val nicks = (0 until 400).map { "nick$it" } + listOf("alice", "bob", "Carol", "dave", "ChanServ")

    private fun ratio(c: Color, bgLum: Float): Float {
        val l = c.luminance()
        return (maxOf(l, bgLum) + 0.05f) / (minOf(l, bgLum) + 0.05f)
    }

    private fun assertAtLeast(min: Float, bgLum: Float, colours: List<Color>) {
        for ((nick, c) in nicks.zip(colours)) {
            val r = ratio(c, bgLum)
            assertTrue("$nick at ${"%.2f".format(r)}:1 on luminance $bgLum", r >= min - 0.001f)
        }
    }

    @Test
    fun everyNickIsReadable() {
        for (bg in listOf(0f, 0.006f, 0.9f, 1f)) {
            assertAtLeast(4.5f, bg, nicks.map { NickColors.colorForNick(it, bg) })
        }
    }

    @Test
    fun inHighContrastEveryNickIsAtSevenToOne() {
        // The high contrast themes' backgrounds: black and white.
        for (bg in listOf(0f, 1f)) {
            assertAtLeast(7f, bg, nicks.map { NickColors.colorForNick(it, bg, NickColors.HIGH_CONTRAST) })
            assertAtLeast(7f, bg, NickColors.nicklistColors(nicks.sorted(), bg, NickColors.HIGH_CONTRAST).let { c -> nicks.map { n -> c[nicks.sorted().indexOf(n)] } })
        }
    }

    @Test
    fun inHighContrastTheBotLabelIsAtSevenToOne() {
        assertTrue(ratio(botLabelColour(light = true, highContrast = true), Color.White.luminance()) >= 7f)
        assertTrue(ratio(botLabelColour(light = false, highContrast = true), Color.Black.luminance()) >= 7f)
    }
}
