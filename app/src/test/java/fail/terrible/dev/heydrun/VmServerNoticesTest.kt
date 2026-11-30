/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** An operator's server notices: shown and read, shown only or hidden, and their sounds, as set. */
class VmServerNoticesTest : VmTest() {
    private val connect = ":srv NOTICE me :*** Notice -- Client connecting: alice (al@host.example) [192.0.2.4] {users} <alice> [Alice]"
    private val kill = ":srv NOTICE me :*** Local kill by oper: bob!b@bad.example (spam)"

    private fun VmHarness.server() = lines("*server*")

    @Test
    fun connectingIsShownButNotReadOrSoundedToStartWith() {
        val h = app { copy(appSoundsEnabled = true) }
        h.look("*server*")
        h.newSpeech(); h.clearSounds()
        h.hear(connect)
        assertTrue(h.server().toString(), h.server().any { "Client connecting: alice" in it })
        val said = h.newSpeech()
        assertTrue(said.toString(), said.none { "alice" in it })
        assertFalse(h.played(AppSound.SNOTE_CONNECT))
    }

    @Test
    fun showAndReadReadsItShort() {
        val h = app { copy(snoteRead = snoteRead + ServerNoteKind.CONNECT.key) }
        h.look("*server*")
        h.newSpeech()
        h.hear(connect)
        val said = h.newSpeech()
        assertTrue(said.toString(), said.any { "alice" in it })
        assertTrue(said.toString(), said.none { "*** Notice" in it })
    }

    @Test
    fun hiddenIsNeitherShownNorSounded() {
        val h = app { copy(appSoundsEnabled = true, snoteHidden = setOf(ServerNoteKind.KILL.key)) }
        h.look("*server*")
        h.clearSounds()
        h.hear(kill)
        assertTrue(h.server().toString(), h.server().none { "Local kill" in it })
        assertFalse(h.played(AppSound.SNOTE_ALERT))
    }

    @Test
    fun aKillSoundsAsAnAlertToStartWith() {
        val h = app { copy(appSoundsEnabled = true) }
        h.look("*server*")
        h.clearSounds()
        h.hear(kill)
        assertTrue(h.played(AppSound.SNOTE_ALERT))
    }

    @Test
    fun showOnlyCanStillSound() {
        val h = app { copy(appSoundsEnabled = true, snoteSound = snoteSound + ServerNoteKind.CONNECT.key) }
        h.look("*server*")
        h.newSpeech(); h.clearSounds()
        h.hear(connect)
        assertTrue(h.played(AppSound.SNOTE_CONNECT))
        val said = h.newSpeech()
        assertTrue(said.toString(), said.none { "alice" in it })
    }
}
