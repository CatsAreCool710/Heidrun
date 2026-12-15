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

/** Heidrun's Do not disturb: what it holds back, who it lets through, going away, and ending. */
class VmDndTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))

    /** In #c, on screen, with sounds on and nothing said or played yet. */
    private fun inChannel(settings: UiSettings.() -> UiSettings = { this }): VmHarness {
        val h = app { copy(appSoundsEnabled = true).settings() }
        h.join("#c", "alice", "bob")
        h.look("#c")
        h.newSpeech()
        h.clearSounds()
        return h
    }

    private fun VmHarness.dndOn() = vm.state.value.settings.dndUntilMs != 0L

    @Test
    fun itHoldsBackReadingAndSounds() {
        val h = inChannel()
        h.type("/dnd")
        h.waitFor { h.dndOn() }
        h.newSpeech()
        h.clearSounds()
        h.hear(":alice!a@h PRIVMSG #c :are you there")
        assertTrue(h.newSpeech().none { "are you there" in it })
        assertFalse(h.played(AppSound.MESSAGE))
        // The line is still shown.
        assertTrue(h.lines("#c").any { "are you there" in it })

        h.type("/dnd off")
        h.waitFor { !h.dndOn() }
        h.hear(":alice!a@h PRIVMSG #c :now?")
        assertTrue(h.newSpeech().any { "now?" in it })
        assertTrue(h.played(AppSound.MESSAGE))
    }

    @Test
    fun someoneLetThroughIsReadAndOthersArent() {
        val h = inChannel()
        h.type("/dnd allow alice")
        h.waitFor { h.vm.state.value.settings.dndAllowNicks == listOf("alice") }
        h.type("/dnd")
        h.waitFor { h.dndOn() }
        h.newSpeech()
        h.hear(":Alice!a@h PRIVMSG #c :from alice")
        h.hear(":bob!b@h PRIVMSG #c :from bob")
        val said = h.newSpeech()
        assertTrue(said.toString(), said.any { "from alice" in it })
        assertTrue(said.toString(), said.none { "from bob" in it })
    }

    @Test
    fun withAwayItGoesAwayAndComesBack() {
        val h = inChannel()
        h.type("/dnd -a")
        h.sent { it == "AWAY :Do not disturb" }
        h.hear(":srv 306 me :You have been marked as being away")
        h.type("/dnd off")
        h.sent { it == "AWAY" }
    }

    @Test
    fun beingAwayAlreadyIsLeftAlone() {
        val h = inChannel()
        h.type("/away out to lunch")
        h.sent { it == "AWAY :out to lunch" }
        h.hear(":srv 306 me :You have been marked as being away")
        h.type("/dnd -a")
        h.waitFor { h.dndOn() }
        h.type("/dnd off")
        h.waitFor { !h.dndOn() }
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().toString(), h.server.pending().none { it == "AWAY :Do not disturb" || it == "AWAY" })
    }

    @Test
    fun aTimedOneEndsOnItsOwnAndSaysSo() {
        val h = inChannel()
        h.vm.setDnd(System.currentTimeMillis() + 1500)
        h.waitFor { h.dndOn() }
        h.newSpeech()
        h.waitFor { !h.dndOn() }
        h.waitFor { h.newSpeech().any { "Do not disturb is off" in it } }
    }

    @Test
    fun aTimedOneEndsByTheClockWithThePhoneAsleep() {
        // A wake-up alarm, as a coroutine's wait counts only the time the phone is awake.
        val h = inChannel()
        h.vm.setDnd(System.currentTimeMillis() + 3_600_000L)
        h.waitFor { h.dndOn() }
        val am = org.robolectric.Shadows.shadowOf(h.ctx.getSystemService(android.app.AlarmManager::class.java))
        assertTrue(am.scheduledAlarms.toString(), am.scheduledAlarms.any {
            it.type == android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP && it.onAlarmListener != null
        })
    }

    @Test
    fun aTimedOneEndingWhileHeidrunIsntOpenIsntSaid() {
        val h = inChannel()
        h.vm.setDnd(System.currentTimeMillis() + 1500)
        h.waitFor { h.dndOn() }
        h.background()
        h.newSpeech()
        h.waitFor { !h.dndOn() }
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.newSpeech().none { "Do not disturb is off" in it })
    }

    @Test
    fun aNetworkThatConnectsMeanwhileGoesAwayToo() {
        val h = app { copy(dndUntilMs = DND_UNTIL_OFF, dndAwayNow = true) }
        h.sent { it == "AWAY :Do not disturb" }
        assertEquals(1, h.server.pending().count { it.startsWith("AWAY") })
    }
}
