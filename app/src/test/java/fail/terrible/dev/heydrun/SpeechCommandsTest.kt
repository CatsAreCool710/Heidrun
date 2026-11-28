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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The speech commands' parsing and filters. */
class SpeechCommandsTest {

    @Test
    fun speechIgnoreLeavesOutNicksAndChannels() {
        val list = listOf("ChanServ", "#busy")
        assertTrue(speechIgnores(list, "chanserv", "#rust"))
        assertTrue(speechIgnores(list, "alice", "#BUSY"))
        assertFalse(speechIgnores(list, "alice", "#rust"))
        // A line with no sender, such as a connection alert, always reads.
        assertFalse(speechIgnores(list, null, "#busy"))
    }

    @Test
    fun spellingIsOneCharacterAtATime() {
        assertEquals("b o b _ 2", spellOut("bob_2"))
        assertEquals("", spellOut(""))
    }

    @Test
    fun lastTakesABufferAndACount() {
        assertEquals(null to 1, parseLastArgs(""))
        assertEquals(null to 3, parseLastArgs("3"))
        assertEquals("#rust" to 2, parseLastArgs("#rust 2"))
        assertEquals("#rust" to 100, parseLastArgs("#rust 500"))
    }

    @Test
    fun voiceValuesStayInRange() {
        assertEquals(1.5f, parseVoiceValue("1.5", 0.5f..3f))
        assertEquals(1.5f, parseVoiceValue("1,5", 0.5f..3f))
        assertNull(parseVoiceValue("4", 0.5f..3f))
        assertNull(parseVoiceValue("fast", 0.5f..3f))
    }

    @Test
    fun scriptsNameHeydrunsSounds() {
        assertEquals(AppSound.MENTION, scriptSoundNamed("mention"))
        assertEquals(AppSound.DCC_OFFER, scriptSoundNamed("DCC"))
        assertNull(scriptSoundNamed("explosion"))
    }
}
