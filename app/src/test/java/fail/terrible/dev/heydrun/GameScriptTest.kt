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

import fail.terrible.dev.heydrun.script.isGameScript
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A script's ; @game header. */
class GameScriptTest {
    @Test
    fun theHeaderMarksAGame() {
        assertTrue(isGameScript("; @game\n; Blackjack\non LOAD { }"))
        assertTrue(isGameScript("\n;; Dice\n;; @Game: a dice game\nalias roll { }"))
    }

    @Test
    fun anythingElseIsNot() {
        assertFalse(isGameScript("on LOAD { }\n; @game"))
        assertFalse(isGameScript("; @gamer\nalias x { }"))
        assertFalse(isGameScript(""))
    }
}
