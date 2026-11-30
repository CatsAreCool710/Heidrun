/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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

import fail.terrible.dev.heydrun.script.scriptCategories
import org.junit.Assert.assertEquals
import org.junit.Test

/** What a script's header says it is, from its ; @category lines. */
class ScriptCategoriesTest {
    @Test
    fun theHeaderSaysWhatItIs() {
        assertEquals(listOf("games"), scriptCategories("; @name blackjack\n; @category games\non LOAD { }"))
        assertEquals(listOf("fun", "text"), scriptCategories("\n;; @Category Fun Text\n;; @category fun\nalias x { }"))
    }

    @Test
    fun onlyTheCommentsItStartsWith() {
        assertEquals(emptyList<String>(), scriptCategories("on LOAD { }\n; @category games"))
        assertEquals(emptyList<String>(), scriptCategories("; @categoryx games\nalias x { }"))
        assertEquals(emptyList<String>(), scriptCategories(""))
    }
}
