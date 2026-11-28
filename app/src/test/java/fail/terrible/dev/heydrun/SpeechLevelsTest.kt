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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechLevelsTest {

    @Test
    fun aFreshInstallReadsMessagesAndNoticesButNotEvents() {
        val d = DEFAULT_SPEECH_LEVELS
        for (l in listOf(SpeechLevel.PUBLIC, SpeechLevel.MSGS, SpeechLevel.NOTICES, SpeechLevel.PUBNOTICES,
                SpeechLevel.SNOTES, SpeechLevel.CRAP, SpeechLevel.CLIENTNOTICES)) assertTrue(l.name, l in d)
        for (l in EVENT_SPEECH_LEVELS + SpeechLevel.CLIENTCRAP) assertTrue(l.name, l !in d)
    }

    @Test
    fun irssiNamesAndSingularsAreUnderstood() {
        assertEquals(SpeechLevel.JOINS, speechLevelNamed("join"))
        assertEquals(SpeechLevel.JOINS, speechLevelNamed("JOINS"))
        assertEquals(SpeechLevel.DCC, speechLevelNamed("dccmsgs"))
        assertEquals(SpeechLevel.CLIENTNOTICES, speechLevelNamed("CLIENTERROR"))
        assertEquals(SpeechLevel.CLIENTNOTICES, speechLevelNamed("clientnotice"))
        assertNull(speechLevelNamed("nonsense"))
    }

    @Test
    fun levelsChangeAsIrssiChangesThem() {
        val d = DEFAULT_SPEECH_LEVELS
        assertEquals(d + SpeechLevel.JOINS - SpeechLevel.CRAP, changeSpeechLevels(d, "+JOINS -CRAP"))
        // Plain names say the whole set.
        assertEquals(setOf(SpeechLevel.PUBLIC, SpeechLevel.MSGS), changeSpeechLevels(d, "PUBLIC MSGS"))
        assertEquals(SpeechLevel.entries.toSet(), changeSpeechLevels(emptySet(), "ALL"))
        assertEquals(SpeechLevel.entries.toSet() - SpeechLevel.QUITS, changeSpeechLevels(emptySet(), "ALL -QUITS"))
        assertEquals(emptySet<SpeechLevel>(), changeSpeechLevels(d, "NONE"))
        assertEquals(d, changeSpeechLevels(emptySet(), "DEFAULT"))
        assertEquals(d + EVENT_SPEECH_LEVELS, changeSpeechLevels(d, "+events"))
        assertNull(changeSpeechLevels(d, "+JOINS -WHATEVER"))
        assertNull(changeSpeechLevels(d, ""))
    }

    @Test
    fun levelsAreSavedByNameAndReadBack() {
        assertEquals("NONE", speechLevelsText(emptySet()))
        assertEquals(emptySet<SpeechLevel>(), parseSpeechLevels("NONE"))
        assertEquals("PUBLIC JOINS", speechLevelsText(setOf(SpeechLevel.JOINS, SpeechLevel.PUBLIC)))
        assertEquals(DEFAULT_SPEECH_LEVELS, parseSpeechLevels(speechLevelsText(DEFAULT_SPEECH_LEVELS)))
        // A name this version doesn't know is left out, not a reason to lose the rest.
        assertEquals(setOf(SpeechLevel.PUBLIC), parseSpeechLevels("PUBLIC FUTURETHING"))
    }

    @Test
    fun theOldSwitchesBecomeLevels() {
        assertEquals(DEFAULT_SPEECH_LEVELS, legacySpeechLevels(false, emptySet(), true, true))
        val events = legacySpeechLevels(true, setOf("quit"), true, true)
        assertTrue(SpeechLevel.JOINS in events && SpeechLevel.CLIENTCRAP in events)
        assertTrue(SpeechLevel.QUITS !in events)
        val quiet = legacySpeechLevels(false, emptySet(), false, false)
        assertTrue(SpeechLevel.NOTICES !in quiet && SpeechLevel.PUBNOTICES !in quiet && SpeechLevel.SNOTES !in quiet)
    }

    @Test
    fun linesArePlacedByKindSenderAndBuffer() {
        fun of(kind: String? = null, from: String? = null, action: Boolean = false, buffer: String = "#chan",
               channel: Boolean = true, local: Boolean = false) = speechLevelOf(kind, from, action, buffer, channel, local)
        assertEquals(SpeechLevel.PUBLIC, of(from = "alice"))
        assertEquals(SpeechLevel.ACTIONS, of(from = "alice", action = true))
        assertEquals(SpeechLevel.MSGS, of(from = "alice", buffer = "alice", channel = false))
        assertEquals(SpeechLevel.DCC, of(from = "alice", buffer = "DCCCHAT:alice", channel = false))
        assertEquals(SpeechLevel.TOPICS, of(kind = "topicjoin"))
        assertEquals(SpeechLevel.PUBNOTICES, of(kind = "pubnotice"))
        assertEquals(SpeechLevel.CLIENTNOTICES, of(from = "ERROR", buffer = "*server*", channel = false))
        // Without a kind: the server's text, and Heydrun's notices or notes by where they land.
        assertEquals(SpeechLevel.CRAP, of(buffer = "*server*", channel = false))
        assertEquals(SpeechLevel.CLIENTNOTICES, of(buffer = "*server*", channel = false, local = true))
        assertEquals(SpeechLevel.CLIENTCRAP, of(local = true))
    }
}
