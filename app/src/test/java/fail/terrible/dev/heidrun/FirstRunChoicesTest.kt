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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What each choice on the setup screens sets. */
class FirstRunChoicesTest {

    /** Everything a joins choice touches, on, so each choice has to turn off what it doesn't want. */
    private val allOn = UiSettings().copy(groupPresence = true, smartFilter = true, hideJoins = true, hideParts = true, hideQuits = true)

    @Test
    fun showEachOneTurnsOffGroupingFilteringAndHiding() {
        val s = allOn.withPresence(PresenceChoice.EACH)
        assertFalse(s.groupPresence || s.smartFilter || s.hideJoins || s.hideParts || s.hideQuits)
    }

    @Test
    fun groupThemOnlyGroups() {
        val s = allOn.withPresence(PresenceChoice.GROUP)
        assertTrue(s.groupPresence)
        assertFalse(s.smartFilter || s.hideJoins || s.hideParts || s.hideQuits)
    }

    @Test
    fun onlyForPeopleWhoSpokeRecentlyIsTheSmartFilterAtItsTenMinutes() {
        val s = allOn.withPresence(PresenceChoice.RECENT)
        assertTrue(s.smartFilter)
        assertEquals(10, s.smartFilterMinutes)
        assertFalse(s.groupPresence || s.hideJoins || s.hideParts || s.hideQuits)
    }

    @Test
    fun hideThemHidesJoinsPartsAndQuitsButNotKicksOrNickChanges() {
        val s = UiSettings().withPresence(PresenceChoice.HIDE)
        assertTrue(s.hideJoins && s.hideParts && s.hideQuits)
        assertFalse(s.hideKicks || s.hideNickChanges || s.groupPresence || s.smartFilter)
    }

    @Test
    fun theChoiceShownIsTheOneTheSettingsAre() {
        assertEquals(PresenceChoice.EACH, UiSettings().presence())
        for (p in PresenceChoice.entries) assertEquals(p, allOn.withPresence(p).presence())
        // A mix none of the choices makes, such as joins alone hidden, shows none chosen.
        assertNull(UiSettings().copy(hideJoins = true).presence())
    }
}
