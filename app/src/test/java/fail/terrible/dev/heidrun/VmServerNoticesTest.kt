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
import org.junit.Assert.assertTrue
import org.junit.Test

/** An operator's server notices: shown and read, shown only or hidden, where they show, and their sounds, as set. */
class VmServerNoticesTest : VmTest() {
    private val connect = ":srv NOTICE me :*** Notice -- Client connecting: alice (al@host.example) [192.0.2.4] {users} <alice> [Alice]"
    private val kill = ":srv NOTICE me :*** Local kill by oper: bob!b@bad.example (spam)"
    private val connectKey = ServerNoteKind.CONNECT.key

    private fun VmHarness.server() = lines("*server*")

    /** UnrealIRCd 6's own form, as stormux sends it, with the connect and exit sounds turned on. */
    @Test
    fun unrealircdConnectsAndExitsSoundWhenTurnedOn() {
        val h = app { copy(appSoundsEnabled = true, snoteSound = snoteSound + connectKey + ServerNoteKind.EXIT.key) }
        h.look("*server*")
        h.clearSounds()
        h.hear(":yggdrasil.stormux.org NOTICE me :connect.LOCAL_CLIENT_CONNECT [info] Client connecting: Miss_Goat_ (Miss_Goat@208-107-83-91-dynamic.midco.net) [208.107.83.91] [vhost: BlackOps-5372A010.midco.net] [class: clients] [reputation: 100]")
        assertTrue(h.server().toString(), h.server().any { "Client connecting: Miss_Goat_" in it })
        assertTrue("connect sound", h.played(AppSound.SNOTE_CONNECT))
        h.clearSounds()
        h.pastTheSoundGap()
        h.hear(":yggdrasil.stormux.org NOTICE me :connect.LOCAL_CLIENT_DISCONNECT [info] Client exiting: Caitybug (caitybug@74.244.91.242) [74.244.91.242] (Ping timeout: 180 seconds)")
        assertTrue("exit sound", h.played(AppSound.SNOTE_EXIT))
    }

    /** Through a bouncer, a server whose clock is behind the phone's still has its live notices sounded. */
    @Test
    fun aServerClockBehindTheBouncersStillSounds() {
        val h = app { copy(appSoundsEnabled = true, snoteSound = snoteSound + connectKey) }
        h.look("*server*")
        h.clearSounds()
        val behind = java.time.Instant.ofEpochMilli(System.currentTimeMillis() - 104_000L).toString()
        h.hear("@time=$behind :yggdrasil.stormux.org NOTICE me :\u000314connect.LOCAL_CLIENT_CONNECT\u000F \u000303[info]\u000F Client connecting: Miss_Goat_ (Miss_Goat@208-107-83-91-dynamic.midco.net) [208.107.83.91]")
        assertTrue("connect sound", h.played(AppSound.SNOTE_CONNECT))
    }

    @Test
    fun connectingIsShownAndReadButNotSoundedToStartWith() {
        val h = app { copy(appSoundsEnabled = true) }
        h.look("*server*")
        h.newSpeech(); h.clearSounds()
        h.hear(connect)
        assertTrue(h.server().toString(), h.server().any { "Client connecting: alice" in it })
        val said = h.newSpeech()
        assertTrue(said.toString(), said.any { "alice" in it })
        assertFalse(h.played(AppSound.SNOTE_CONNECT))
    }

    @Test
    fun itsReadAsSentUnlessShortened() {
        val h = app()
        h.look("*server*")
        h.newSpeech()
        h.hear(connect)
        val said = h.newSpeech()
        assertTrue(said.toString(), said.any { "Client connecting: alice" in it && "192.0.2.4" in it })

        h.vm.updateSettings { copy(snoteShort = true) }
        h.hear(connect)
        val short = h.newSpeech()
        assertTrue(short.toString(), short.any { "alice" in it })
        assertTrue(short.toString(), short.none { "*** Notice" in it || "192.0.2.4" in it })
    }

    @Test
    fun showOnlyShowsWithoutReading() {
        val h = app { copy(snoteRead = snoteRead - connectKey) }
        h.look("*server*")
        h.newSpeech()
        h.hear(connect)
        assertTrue(h.server().any { "Client connecting: alice" in it })
        val said = h.newSpeech()
        assertTrue(said.toString(), said.none { "alice" in it })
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
        val h = app { copy(appSoundsEnabled = true, snoteRead = snoteRead - connectKey, snoteSound = snoteSound + connectKey) }
        h.look("*server*")
        h.newSpeech(); h.clearSounds()
        h.hear(connect)
        assertTrue(h.played(AppSound.SNOTE_CONNECT))
        val said = h.newSpeech()
        assertTrue(said.toString(), said.none { "alice" in it })
    }

    @Test
    fun toStartWithItStaysInTheServerBuffer() {
        val h = app()
        h.join("#c", "bob")
        h.look("#c")
        h.newSpeech()
        h.hear(connect)
        assertTrue(h.server().any { "Client connecting: alice" in it })
        assertTrue(h.lines("#c").none { "Client connecting" in it })
        val said = h.newSpeech()
        assertTrue(said.toString(), said.none { "alice" in it })
    }

    @Test
    fun inTheBufferYoureInItShowsThereTooAndIsReadOnce() {
        val h = app { copy(snoteHere = setOf(connectKey), speechBuffers = BufferSounds.ALL) }
        h.join("#c", "bob")
        h.join("#d", "bob")
        h.look("#c")
        val unread = h.buffer("#c")!!.unread
        h.newSpeech()
        h.hear(connect)
        assertTrue(h.server().any { "Client connecting: alice" in it })
        assertTrue(h.lines("#c").toString(), h.lines("#c").any { "Client connecting: alice" in it })
        assertTrue(h.lines("#d").none { "Client connecting" in it })
        assertEquals(unread, h.buffer("#c")!!.unread)
        val said = h.newSpeech().filter { "alice" in it }
        assertEquals(said.toString(), 1, said.size)
    }

    @Test
    fun inEveryBufferItShowsInEachAndIsReadOnce() {
        val h = app { copy(snoteEverywhere = setOf(connectKey), speechBuffers = BufferSounds.ALL) }
        h.join("#c", "bob")
        h.join("#d", "bob")
        h.look("#c")
        val unreadD = h.buffer("#d")!!.unread
        h.newSpeech()
        h.hear(connect)
        for (b in listOf("*server*", "#c", "#d")) assertTrue(b, h.lines(b).any { "Client connecting: alice" in it })
        assertEquals(unreadD, h.buffer("#d")!!.unread)
        val said = h.newSpeech().filter { "alice" in it }
        assertEquals(said.toString(), 1, said.size)
    }

    @Test
    fun wallopsStayInTheServerBufferOrGoEverywhere() {
        val wallops = ":oper!o@h WALLOPS :hello opers"
        val h = app()
        h.join("#c", "bob")
        h.look("#c")
        h.hear(wallops)
        assertTrue(h.server().any { "hello opers" in it })
        assertTrue(h.lines("#c").none { "hello opers" in it })

        val every = app { copy(wallopsShown = ShownWhere.EVERYWHERE) }
        every.join("#c", "bob")
        every.join("#d", "bob")
        every.look("#c")
        every.hear(wallops)
        for (b in listOf("*server*", "#c", "#d")) assertTrue(b, every.lines(b).any { "hello opers" in it })
    }
}
