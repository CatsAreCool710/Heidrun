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

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** What the phone can't draw is kept, so later launches don't ask about every emoji. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EmojiDrawCacheTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val all = listOf("😀", "👍", "🫩", "🫆")

    @Before
    fun clear() {
        File(ctx.cacheDir, "emoji-cant-draw.txt").delete()
    }

    /** Asks about [all] as the picker would, and returns what was asked of [phone] and what draws. */
    private fun run(phone: (String) -> Boolean): Pair<List<String>, List<String>> {
        val asked = mutableListOf<String>()
        val drawn = EmojiDrawCache.using(ctx, { e -> asked += e; phone(e) }) { draws -> all.filter(draws) }
        return asked to drawn
    }

    @Test
    fun theFirstTimeEveryEmojiIsAskedAbout() {
        val (asked, drawn) = run { it != "🫩" && it != "🫆" }
        assertEquals(all, asked)
        assertEquals(listOf("😀", "👍"), drawn)
    }

    @Test
    fun laterOnlyThoseItCouldntDrawAreAskedAbout() {
        run { it != "🫩" && it != "🫆" }
        val (asked, drawn) = run { it != "🫩" && it != "🫆" }
        assertEquals(listOf("🫩", "🫆"), asked)
        assertEquals(listOf("😀", "👍"), drawn)
    }

    @Test
    fun onceOneItCouldntDrawDrawsAllAreAskedAboutAgain() {
        run { it != "🫩" && it != "🫆" }
        val (asked, drawn) = run { it != "🫆" }
        assertEquals(listOf("🫩") + all, asked)
        assertEquals(listOf("😀", "👍", "🫩"), drawn)
        assertEquals(listOf("🫆"), run { it != "🫆" }.first)
    }
}
