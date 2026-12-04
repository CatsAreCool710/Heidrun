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

package fail.terrible.dev.heidrun.ui.kit

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Delete in a keyboard's-place panel takes the character before the cursor whole, as it's seen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeleteBeforeCursorTest {
    private fun atEnd(text: String) = TextFieldValue(text, TextRange(text.length))

    private fun delete(value: TextFieldValue): Pair<String, String>? =
        deleteBeforeCursor(value)?.let { (left, gone) -> left.text to gone }

    @Test
    fun anEmojiWithASkinToneGoesWhole() {
        assertEquals("hi " to "👍🏽", delete(atEnd("hi 👍🏽")))
    }

    @Test
    fun anEmojiOfSeveralJoinedGoesWhole() {
        assertEquals("a" to "👨‍👩‍👧", delete(atEnd("a👨‍👩‍👧")))
    }

    @Test
    fun aFlagGoesWhole() {
        assertEquals("" to "🇳🇴", delete(atEnd("🇳🇴")))
    }

    @Test
    fun itTakesWhatsBeforeTheCursorNotTheEnd() {
        val (left, gone) = deleteBeforeCursor(TextFieldValue("ab😀cd", TextRange(4)))!!
        assertEquals("abcd", left.text)
        assertEquals(TextRange(2), left.selection)
        assertEquals("😀", gone)
    }

    @Test
    fun aSelectionGoesAsAWhole() {
        assertEquals("ad" to "bc", delete(TextFieldValue("abcd", TextRange(1, 3))))
    }

    @Test
    fun nothingBeforeTheCursorIsNothingToDelete() {
        assertNull(deleteBeforeCursor(TextFieldValue("abc", TextRange(0))))
        assertNull(deleteBeforeCursor(TextFieldValue("")))
    }
}
