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
import fail.terrible.dev.heidrun.data.ChannelPrefs
import fail.terrible.dev.heidrun.data.ChannelPrefsCodec
import org.junit.Assert.assertEquals
import org.junit.Test

/** Say here when I go away: which channels are told, how often, and of what. */
class VmAwayToldTest : VmTest() {
    /** In #a, #b and #c, with #a on screen, those in [told] being told. */
    private fun inThree(vararg told: String, settings: UiSettings.() -> UiSettings = { this }): VmHarness {
        val h = app(settings = settings)
        for (c in listOf("#a", "#b", "#c")) h.join(c, "bob")
        for (c in told) h.vm.setChannelPrefs(h.vm.bufKey(h.netId, c), ChannelPrefs(tellAway = true))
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
    private fun later(minutes: Long) = org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMinutes(minutes))

    /** The actions sent, as "#a is away". */
    private fun VmHarness.told() = allSent().filter { "\u0001ACTION" in it }
        .map { it.substringAfter("PRIVMSG ").replace(":\u0001ACTION ", "").removeSuffix("\u0001") }

    @Test
    fun onlyTheChannelsYouChose() {
        val h = inThree("#b", "#c")
        // From any buffer, the one on screen included.
        h.away("/away lunch", "lunch", "*server*")
        h.waitFor { h.told().size == 2 }
        h.away("/away long lunch", "long lunch")
        assertEquals(setOf("#b is away: lunch", "#c is away: lunch"), h.told().toSet())
        // One you've left meanwhile isn't told you're back.
        h.hear(":me!u@h PART #c")
        h.vm.ownAwaySince[h.netId] = SystemClock.elapsedRealtime() - 25 * 60_000L
        h.back()
        h.waitFor { h.told().size == 3 }
        assertEquals("#b is back (away for 25 minutes)", h.told().last())
    }

    @Test
    fun notAgainUntilTheGapIsOver() {
        val h = inThree("#a")
        h.away("/away one", "one")
        h.back()
        h.waitFor { h.told().size == 2 }
        later(4)
        h.away("/away two", "two")
        // Not told you went, so not told you're back.
        h.back()
        assertEquals(listOf("#a is away: one", "#a is back"), h.told())
        later(2)
        h.away("/away three", "three")
        h.waitFor { h.told().size == 3 }
        assertEquals("#a is away: three", h.told().last())
    }

    @Test
    fun noGapWhenItsZero() {
        val h = inThree("#a") { copy(away = AwayChoices(toldGapMinutes = 0)) }
        h.away("/away one", "one")
        h.back()
        h.away("/away two", "two")
        h.waitFor { h.told().size == 3 }
        assertEquals(listOf("#a is away: one", "#a is back", "#a is away: two"), h.told())
    }

    @Test
    fun chosenWithTheCommand() {
        val h = inThree()
        fun prefs() = h.vm.channelPrefsFor(h.vm.bufKey(h.netId, "#a"))
        h.type("/awaytell list")
        h.waitFor { "*** No channel on this network is told when you go away." in h.lines("#a") }
        h.type("/awaytell")
        h.waitFor { prefs().tellAway }
        assertEquals(1, h.lines("#a").count { it == "*** #a is now told when you use /away and /back." })
        h.type("/awaytell on", "#c")
        h.waitFor { h.vm.channelPrefsFor(h.vm.bufKey(h.netId, "#c")).tellAway }
        h.type("/awaytell list")
        h.waitFor { "*** Channels told when you go away: #a, #c" in h.lines("#a") }
        h.type("/awaytell off")
        h.waitFor { !prefs().tellAway }
        h.type("/awaytell on", "*server*")
        h.waitFor { h.lines("*server*").any { it.startsWith("*** Usage: /awaytell") } }
    }

    @Test
    fun theChoiceIsSaved() {
        val all = mapOf("net::#a" to ChannelPrefs(tellAway = true))
        assertEquals(all, ChannelPrefsCodec.decode(ChannelPrefsCodec.encode(all)))
    }

    @Test
    fun talkingTellsThoseToldYoureBack() {
        val h = inThree("#a") { copy(away = AwayChoices(backWhenTalking = true)) }
        h.away("/away lunch", "lunch")
        h.type("hello", "#b")
        h.waitFor { h.told().size == 2 }
        assertEquals("#a is back", h.told().last())
        assertEquals(1, h.allSent().count { it == "AWAY" })
    }

    @Test
    fun scriptsAndDoNotDisturbTellNoOne() {
        val h = inThree("#a", "#b", "#c")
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
    fun noneUntilYouChoose() {
        val h = inThree()
        h.away("/away lunch", "lunch")
        h.back()
        assertEquals(emptyList<String>(), h.told())
    }
}
