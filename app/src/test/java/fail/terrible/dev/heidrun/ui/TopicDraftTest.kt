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

import org.junit.Assert.assertEquals
import org.junit.Test

/** A topic being written keeps what's typed when the channel's topic changes meanwhile. */
class TopicDraftTest {
    @Test
    fun whatsTypedSurvivesANewTopic() {
        val d = TopicDraft("old")
        // Not yet edited: it follows the channel's.
        d.follow("new")
        assertEquals("new", d.text)
        d.text = "mine"
        d.follow("newer")
        assertEquals("mine", d.text)
        // Typed back to the one shown: following again.
        d.text = "newer"
        d.follow("newest")
        assertEquals("newest", d.text)
    }
}
