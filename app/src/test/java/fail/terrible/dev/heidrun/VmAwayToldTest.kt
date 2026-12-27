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

import android.os.SystemClock
import org.junit.Assert.assertEquals
import org.junit.Test

/** Tell channels when I go away: which are told, and of what. */
class VmAwayToldTest : VmTest() {
    /** In #a, #b and #c, with #a on screen. */
    private fun inThree(settings: UiSettings.() -> UiSettings): VmHarness {
        val h = app(settings = settings)
        for (c in listOf("#a", "#b", "#c")) h.join(c, "bob")
        h.look("#a")
        return h
    }

    private fun VmHarness.type(line: String, where: String = "#a") = vm.sendUserInput(line, vm.bufKey(netId, where))
    private fun VmHarness.away(line: String, message: String, where: String = "#a") {
        type(line, where)
        waitFor { vm.awayMessages[netId] == message }
    }
    private fun VmHarness.back() {
        type("/back")
        waitFor { netId !in vm.awayMessages }
    }

    /** The actions sent, as "#a is away". */
    private fun VmHarness.told() = allSent().filter { "\u0001ACTION" in it }
        .map { it.substringAfter("PRIVMSG ").replace(":\u0001ACTION ", "").removeSuffix("\u0001") }

    @Test
    fun theChannelYoureIn() {
        val h = inThree { copy(away = AwayChoices(told = AwayTold.HERE)) }
        h.away("/away lunch", "lunch")
        h.away("/away long lunch", "long lunch")
        assertEquals(listOf("#a is away: lunch"), h.told())
        h.vm.ownAwaySince[h.netId] = SystemClock.elapsedRealtime() - 25 * 60_000L
        // Whichever is on screen, the one that was told hears you're back.
        h.look("#b")
        h.type("/back", "#b")
        h.waitFor { h.told().size == 2 }
        assertEquals("#a is back (away for 25 minutes)", h.told().last())
        // From the server buffer, there's no channel you're in.
        h.away("/away tea", "tea", "*server*")
        h.back()
        assertEquals(2, h.told().size)
    }

    @Test
    fun everyChannelButSome() {
        val h = inThree { copy(away = AwayChoices(told = AwayTold.ALL, notTold = "#B, #elsewhere")) }
        h.away("/away", "Away")
        h.waitFor { h.told().size == 2 }
        assertEquals(setOf("#a is away", "#c is away"), h.told().toSet())
        // One you've left meanwhile isn't told.
        h.hear(":me!u@h PART #c")
        h.back()
        h.waitFor { h.told().size == 3 }
        assertEquals("#a is back", h.told().last())
    }

    @Test
    fun talkingTellsThoseToldYoureBack() {
        val h = inThree { copy(away = AwayChoices(told = AwayTold.HERE, backWhenTalking = true)) }
        h.away("/away lunch", "lunch")
        h.type("hello")
        h.waitFor { h.told().size == 2 }
        assertEquals("#a is back", h.told().last())
        assertEquals(1, h.allSent().count { it == "AWAY" })
    }

    @Test
    fun scriptsAndDoNotDisturbTellNoOne() {
        val h = inThree { copy(away = AwayChoices(told = AwayTold.ALL)) }
        h.vm.sendInputInternal("/away busy", 0, h.vm.bufKey(h.netId, "#a"), automatic = true)
        h.waitFor { h.vm.awayMessages[h.netId] == "busy" }
        h.back()
        h.vm.setDnd(DND_UNTIL_OFF, away = true)
        h.waitFor { h.netId in h.vm.awayMessages }
        h.vm.setDnd(null)
        h.waitFor { h.netId !in h.vm.awayMessages }
        assertEquals(emptyList<String>(), h.told())
    }

    @Test
    fun offByDefault() {
        val h = inThree { this }
        h.away("/away lunch", "lunch")
        h.back()
        assertEquals(emptyList<String>(), h.told())
    }
}
