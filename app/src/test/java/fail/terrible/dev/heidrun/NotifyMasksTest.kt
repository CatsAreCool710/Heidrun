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

import fail.terrible.dev.heidrun.data.NotifyMasks
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Highlight ignore masks and IRC globs: what they match, and that none takes long to. */
class NotifyMasksTest {
    // A near miss, as from a bridge's long nick or a script's filter over a line.
    private val near = "a".repeat(40) + "!"

    @Test
    fun eachKindOfMaskMatches() {
        assertTrue(NotifyMasks.mutesNick(listOf("Bob"), "@bob"))
        assertTrue(NotifyMasks.mutesNick(listOf("spam*"), "Spam42"))
        assertTrue(NotifyMasks.mutesNick(listOf("/^bot[0-9]+$/"), "BOT7"))
        assertFalse(NotifyMasks.mutesNick(listOf("/^bot[0-9]+$/"), "robot7"))
        // A bad regex mutes no one.
        assertFalse(NotifyMasks.mutesNick(listOf("/[/"), "bob"))
        // Glob characters are the only special ones.
        assertTrue(NotifyMasks.matchIrcGlob("a.b[c]*", "A.B[C]d"))
        assertFalse(NotifyMasks.matchIrcGlob("a.b", "axb"))
    }

    @Test(timeout = 10_000)
    fun noMaskTakesLongToMatch() {
        assertFalse(NotifyMasks.mutesNick(listOf("/(.*a){12}b/"), near))
        assertFalse(NotifyMasks.matchIrcGlob("*a".repeat(12) + "*b", near))
    }
}
