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
import org.junit.Test

/** Answer private messages while I'm away: who is told, how often, and what. */
class VmAwayReplyTest : VmTest() {
    private fun awayApp(command: String = "/away lunch", settings: UiSettings.() -> UiSettings = { copy(away = AwayChoices(reply = true)) }): VmHarness {
        val h = app(caps = "echo-message server-time message-tags batch", settings = settings)
        h.join("#c", "bob")
        h.away(command)
        return h
    }

    private fun VmHarness.away(command: String) {
        vm.sendInput(command, vm.bufKey(netId, "*server*"))
        waitFor { netId in vm.awayMessages }
    }

    private fun VmHarness.notices() = allSent().map { "NOTICE" + it.substringAfter("NOTICE", "") }.filter { it != "NOTICE" }

    @Test
    fun eachPersonIsToldOnceUntilYoureBack() {
        val h = awayApp()
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.hear(":bob!b@h PRIVMSG me :there?")
        h.hear(":BOB!b@h PRIVMSG me :\u0001ACTION waves\u0001")
        h.hear(":carol!c@h PRIVMSG me :hi")
        assertEquals(listOf("NOTICE bob :I'm away: lunch", "NOTICE carol :I'm away: lunch"), h.notices())
        assertEquals(1, h.lines("bob").count { it == "*** Told bob you're away." })
        h.vm.sendInput("/back", h.vm.bufKey(h.netId, "*server*"))
        h.waitFor { h.netId !in h.vm.awayMessages }
        h.hear(":bob!b@h PRIVMSG me :welcome back")
        assertEquals(2, h.notices().size)
        h.away("/away")
        h.hear(":bob!b@h PRIVMSG me :hi")
        assertEquals("NOTICE bob :I'm away.", h.notices().last())
    }

    @Test
    fun onlyPeopleWritingToYouNowAreTold() {
        val h = awayApp()
        h.hear(":bob!b@h PRIVMSG #c :me: hi")
        h.hear(":bob!b@h NOTICE me :hi")
        h.hear(":NickServ!s@services PRIVMSG me :hi")
        h.hear(":irc.example.org PRIVMSG me :hi")
        h.hear("@bot :helper!h@h PRIVMSG me :hi")
        h.hear("@draft/relaymsg=relay :ann/d!r@h PRIVMSG me :hi")
        h.hear(":srv BATCH +b chathistory dave")
        h.hear("@batch=b;time=2026-01-01T00:00:00.000Z :dave!d@h PRIVMSG me :hi")
        h.hear(":srv BATCH -b")
        h.vm.ignoreNick(h.netId, "eve")
        h.hear(":eve!e@h PRIVMSG me :hi")
        assertEquals(emptyList<String>(), h.notices())
    }

    @Test
    fun aFloodOfPeopleIsntAnswered() {
        val h = awayApp()
        for (i in 1..9) h.hear(":p$i!p@h PRIVMSG me :hi")
        assertEquals(listOf("p1", "p2", "p3", "p4").map { "NOTICE $it :I'm away: lunch" }, h.notices())
        // Later, one who had no answer gets it.
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(11))
        h.hear(":p9!p@h PRIVMSG me :still there?")
        assertEquals("NOTICE p9 :I'm away: lunch", h.notices().last())
    }

    private fun later(seconds: Long) = org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(seconds))

    @Test
    fun theLimitsAreYours() {
        val h = awayApp { copy(away = AwayChoices(reply = true, replyAgainMinutes = 30, replyMax = 2, replySeconds = 60)) }
        for (n in listOf("bob", "carol", "dave")) h.hear(":$n!u@h PRIVMSG me :hi")
        assertEquals(2, h.notices().size)
        later(50)
        h.hear(":dave!u@h PRIVMSG me :hi")
        assertEquals(2, h.notices().size)
        later(11)
        h.hear(":dave!u@h PRIVMSG me :hi")
        h.hear(":bob!u@h PRIVMSG me :still away?")
        assertEquals(listOf("NOTICE dave :I'm away: lunch"), h.notices().drop(2))
        later(30 * 60)
        h.hear(":bob!u@h PRIVMSG me :and now?")
        assertEquals("NOTICE bob :I'm away: lunch", h.notices().last())
    }

    @Test
    fun anOldMessageIsntAnswered() {
        val h = awayApp()
        fun sent(minutesAgo: Long) = java.time.Instant.ofEpochMilli(System.currentTimeMillis() - minutesAgo * 60_000L).toString()
        h.hear("@time=${sent(8)} :bob!b@h PRIVMSG me :hi")
        assertEquals(emptyList<String>(), h.notices())
        h.hear("@time=${sent(3)} :bob!b@h PRIVMSG me :hi")
        assertEquals(listOf("NOTICE bob :I'm away: lunch"), h.notices())
    }

    @Test
    fun offByDefaultAndSilentWhenYoureHere() {
        val off = awayApp { this }
        off.hear(":bob!b@h PRIVMSG me :hi")
        assertEquals(emptyList<String>(), off.notices())
        val here = app { copy(away = AwayChoices(reply = true)) }
        here.hear(":bob!b@h PRIVMSG me :hi")
        assertEquals(emptyList<String>(), here.notices())
    }
}
