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

    @Test
    fun everySoundIsInExactlyOneSet() {
        val added = SoundSet.entries.flatMap { it.adds }
        assertEquals("a sound in two sets", added.size, added.toSet().size)
        assertEquals("a sound in no set", AppSound.entries.toSet(), added.toSet())
    }

    @Test
    fun eachSetHasEverySoundOfTheOneBefore() {
        assertEquals(listOf(0, 10, 25, 38, 44, AppSound.entries.size), SoundSet.entries.map { it.sounds.size })
        for ((smaller, larger) in SoundSet.entries.zipWithNext()) assertTrue(larger.sounds.containsAll(smaller.sounds))
    }

    @Test
    fun eachSetTurnsOnItsSoundsAndNoOthers() {
        for (set in SoundSet.entries.drop(1)) {
            // From every sound on, so each set has to turn off what it doesn't want.
            val s = UiSettings().copy(appSoundsOff = emptySet()).withSoundSet(set)
            assertTrue(s.appSoundsEnabled)
            for (a in AppSound.entries) assertEquals("$set ${a.name}", a in set.sounds, a.toggle !in s.appSoundsOff)
            assertEquals(set, s.soundSet())
        }
    }

    @Test
    fun noSoundsTurnsOffSoundsAndVibration() {
        val s = UiSettings().withSoundSet(SoundSet.EVERY).withVibration(true).withSoundSet(SoundSet.NONE)
        assertFalse(s.appSoundsEnabled || s.appHapticsEnabled)
        assertEquals(SoundSet.NONE, s.soundSet())
        assertEquals(SoundSet.NONE, UiSettings().soundSet())
    }

    @Test
    fun vibrationsFollowTheSoundsOn() {
        val s = UiSettings().withSoundSet(SoundSet.ESSENTIALS).withVibration(true)
        assertTrue(s.appHapticsEnabled)
        assertEquals(s.appSoundsOff, s.appHapticsOff)
        // A larger set chosen afterwards brings its vibrations too.
        val more = s.withSoundSet(SoundSet.EVERY)
        assertEquals(more.appSoundsOff, more.appHapticsOff)
        assertFalse(s.withVibration(false).appHapticsEnabled)
    }

    @Test
    fun soundsChangedOneByOneShowNoSetChosen() {
        val s = UiSettings().withSoundSet(SoundSet.ESSENTIALS)
        assertNull(s.copy(appSoundsOff = s.appSoundsOff + AppSound.MENTION.toggle).soundSet())
    }
}
