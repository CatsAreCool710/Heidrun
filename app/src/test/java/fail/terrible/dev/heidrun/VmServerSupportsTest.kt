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

import fail.terrible.dev.heidrun.data.SettingsJson
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the server supports, its 005 lines: shown as it sends them, as irssi shows them, when asked for. */
class VmServerSupportsTest : VmTest() {
    @Test
    fun withTheSettingOnTheyAreShownAsSent() {
        val h = app(settings = { copy(showServerSupports = true) })
        // From the welcome: :srv 005 me CHANTYPES=# PREFIX=(ov)@+ :are supported
        h.waitFor { "CHANTYPES=# PREFIX=(ov)@+ are supported" in h.lines("*server*") }
        // A server may send them without the words at the end.
        h.hear(":srv 005 me AWAYLEN=200 NICKLEN=30")
        h.waitFor { "AWAYLEN=200 NICKLEN=30" in h.lines("*server*") }
    }

    @Test
    fun otherwiseTheyArentShown() {
        val h = app()
        h.hear(":srv NOTICE me :settled")
        h.waitFor { h.lines("*server*").any { "settled" in it } }
        assertFalse(h.lines("*server*").any { "CHANTYPES" in it })
    }

    @Test
    fun theSettingIsKept() {
        val saved = SettingsJson.toSettingsJson(UiSettings(showServerSupports = true)).toString()
        assertTrue(SettingsJson.parseSettings(saved).showServerSupports)
        assertFalse(SettingsJson.parseSettings("{}").showServerSupports)
    }
}
