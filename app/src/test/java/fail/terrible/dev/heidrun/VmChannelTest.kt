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

import org.junit.Assert.assertTrue
import org.junit.Test

/** What a channel shows: its topic, and the joins, parts, quits and nick changes the filters let through. */
class VmChannelTest : VmTest() {
    private fun VmHarness.said(text: String, where: String) = lines(where).any { text in it }

    @Test
    fun theTopicOnJoinAndWhenItChanges() {
        val h = app()
        h.join("#c", "me", "bob")
        h.hear(":srv 332 me #c :Welcome to c")
        h.waitFor { h.buffer("#c")?.topic == "Welcome to c" }
        h.hear(":bob!b@h TOPIC #c :A new topic")
        h.waitFor { h.buffer("#c")?.topic == "A new topic" }
        assertTrue(h.lines("#c").toString(), h.said("A new topic", "#c"))
        // Cleared, as an empty TOPIC does.
        h.hear(":bob!b@h TOPIC #c :")
        h.waitFor { h.buffer("#c")?.topic.isNullOrEmpty() }
    }

    @Test
    fun aTopicChangeFromHistoryLeavesTheTopicItHasNow() {
        // Load older, on a server that replays events, brings last week's change with it.
        val h = app(caps = "echo-message batch server-time message-tags draft/chathistory draft/event-playback")
        h.join("#c", "me", "bob")
        h.hear(":srv 332 me #c :The topic now")
        h.waitFor { h.buffer("#c")?.topic == "The topic now" }
        h.server.send(":srv BATCH +old chathistory #c")
        h.server.send("@batch=old;time=2026-11-01T10:00:00.000Z :bob!b@h TOPIC #c :Last week's topic")
        h.server.send("@batch=old;time=2026-11-01T10:00:01.000Z :bob!b@h PRIVMSG #c :said last week")
        h.hear(":srv BATCH -old")
        h.waitFor { h.said("said last week", "#c") }
        assertTrue(h.buffer("#c")?.topic.toString(), h.buffer("#c")?.topic == "The topic now")
        // A live change, even one the server stamps long ago, still replaces it.
        h.hear("@time=2026-11-01T10:00:02.000Z :bob!b@h TOPIC #c :Changed now")
        h.waitFor { h.buffer("#c")?.topic == "Changed now" }
    }

    @Test
    fun hiddenEventsStayOutOfTheChannel() {
        val h = app { copy(hideJoins = true, hideParts = true, hideQuits = true, hideNickChanges = true) }
        h.join("#c", "me", "bob", "carol")
        h.hear(":alice!a@h JOIN #c")
        h.hear(":bob!b@h PART #c :later")
        h.hear(":carol!c@h NICK :caroline")
        h.hear(":alice!a@h QUIT :gone away")
        h.hear(":caroline!c@h PRIVMSG #c :still here")
        val lines = h.lines("#c")
        assertTrue(lines.toString(), lines.none { "alice" in it || "later" in it || "caroline" in it && "still here" !in it })
        assertTrue(lines.toString(), lines.any { "still here" in it })
    }

    @Test
    fun yourOwnNickChangeShowsEvenWithNickChangesHidden() {
        val h = app { copy(hideNickChanges = true) }
        h.join("#c", "me", "bob")
        h.hear(":me!u@h NICK :newme")
        h.waitFor { h.said("newme", "#c") }
    }

    @Test
    fun yourOwnJoinShowsEvenWithJoinsHidden() {
        val h = app { copy(hideJoins = true) }
        h.join("#c", "bob")
        h.waitFor { h.said("Now talking on #c", "#c") }
    }

    @Test
    fun aChannelYouJoinOpensWithNothingUnread() {
        val h = app()
        h.join("#c", "bob")
        h.look("#c")
        h.join("#d", "bob")
        assertTrue(h.vm.state.value.selectedBuffer == h.vm.bufKey(h.netId, "#d"))
        assertTrue(h.buffer("#d")!!.unread.toString(), h.buffer("#d")!!.unread == 0)
    }

    @Test
    fun theSmartFilterShowsOnlyThoseWhoSpoke() {
        val h = app { copy(smartFilter = true) }
        h.join("#c", "me", "bob", "carol")
        h.hear(":bob!b@h PRIVMSG #c :hi all")
        h.hear(":carol!c@h PART #c :quiet one")
        h.hear(":bob!b@h PART #c :talker")
        val lines = h.lines("#c")
        assertTrue(lines.toString(), lines.none { "quiet one" in it })
        assertTrue(lines.toString(), lines.any { "talker" in it })
    }

    @Test
    fun aHeldJoinShowsWhenTheySpeak() {
        val h = app { copy(smartFilter = true) }
        h.join("#c", "me", "bob")
        h.hear(":dave!d@h JOIN #c")
        assertTrue(h.lines("#c").toString(), h.lines("#c").none { "dave" in it })
        h.hear(":dave!d@h PRIVMSG #c :hello")
        val lines = h.lines("#c")
        val joinAt = lines.indexOfFirst { "dave" in it && "hello" !in it }
        val saidAt = lines.indexOfFirst { "hello" in it }
        assertTrue(lines.toString(), joinAt >= 0)
        // The join is shown before what they said, as it came first.
        assertTrue(lines.toString(), joinAt < saidAt)
    }

    @Test
    fun theSmartFilterFollowsANickChange() {
        val h = app { copy(smartFilter = true) }
        h.join("#c", "me", "bob")
        h.hear(":bob!b@h PRIVMSG #c :hi")
        h.hear(":bob!b@h NICK :robert")
        h.waitFor { h.said("robert", "#c") }
        // Still known as a talker under the new nick.
        h.hear(":robert!b@h PART #c :off now")
        h.waitFor { h.said("off now", "#c") }
    }

    /** #a, which alice isn't in now, and #b, where she is; then her nick change in #a two days ago, replayed. */
    private fun replayedNickChangeIn(h: VmHarness) {
        h.server.send(":srv BATCH +old chathistory #a")
        h.server.send("@batch=old;time=2026-11-01T10:00:00.000Z :alice!a@h NICK :al")
        h.hear(":srv BATCH -old")
    }

    @Test
    fun aNickChangeFromHistoryGoesToTheChannelItWasIn() {
        val h = app(caps = "echo-message batch server-time message-tags draft/chathistory")
        h.join("#a", "me")
        h.join("#b", "me", "alice")
        h.hear(":srv 366 me #b :End of /NAMES list.")
        replayedNickChangeIn(h)
        assertTrue(h.lines("#a").toString(), h.said("alice is now known as al", "#a"))
        assertTrue(h.lines("#b").toString(), !h.said("alice is now known as al", "#b"))
    }

    @Test
    fun aNickChangeFromHistoryLeavesWhoIsTalkingNow() {
        val h = app(caps = "echo-message batch server-time message-tags draft/chathistory") { copy(smartFilter = true) }
        h.join("#a", "me")
        h.join("#b", "me", "alice")
        h.hear(":srv 366 me #b :End of /NAMES list.")
        h.hear(":alice!a@h PRIVMSG #b :hi all")
        replayedNickChangeIn(h)
        // She's still the alice who just spoke in #b, so her leaving it is shown.
        h.hear(":alice!a@h PART #b :off now")
        assertTrue(h.lines("#b").toString(), h.said("off now", "#b"))
    }

    @Test
    fun beingKickedShowsEvenWithKicksHidden() {
        val h = app { copy(hideKicks = true) }
        h.join("#c", "me", "bob")
        h.hear(":op!o@h KICK #c bob :not you")
        h.hear(":op!o@h KICK #c me :you this time")
        h.waitFor { h.said("you this time", "#c") }
        assertTrue(h.lines("#c").toString(), h.lines("#c").none { "not you" in it })
    }

    @Test
    fun aJoinRightAfterAnIrcuLoginIsAJoin() {
        val h = app(welcome = listOf(
            ":srv 001 me :Welcome",
            ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ WALLCHOPS :are supported",
            ":srv 376 me :End of MOTD",
        ))
        fun members(chan: String) = h.vm.state.value.nicklists[h.vm.bufKey(h.netId, chan)].orEmpty()
        for ((chan, who) in listOf("#a" to "alice", "#b" to "alice", "#c" to null)) {
            h.join(chan, *listOfNotNull("me", who).toTypedArray())
            h.hear(":srv 366 me $chan :End of /NAMES list.")
        }
        h.waitFor { "alice" in members("#a") && "alice" in members("#b") }
        // alice logs in, which ircu shows as a quit and her rejoin to #a and #b, then her client joins #c.
        h.hear(":alice!a@198.51.100.7 QUIT :Registered")
        h.hear(":alice!a@alice.users.undernet.org JOIN #a")
        h.hear(":alice!a@alice.users.undernet.org JOIN #b")
        h.hear(":alice!a@alice.users.undernet.org JOIN #c")
        h.waitFor { "alice" in members("#c") }
        assertTrue(members("#a").toString(), "alice" in members("#a") && "alice" in members("#b"))
        // The rejoin is shown as her new address, not as a join; the join to #c is one.
        assertTrue(h.lines("#b").toString(), h.lines("#b").count { "alice" in it } == 1)
        assertTrue(h.lines("#b").toString(), h.lines("#b").any { "alice is now a@alice.users.undernet.org" in it })
    }
}
