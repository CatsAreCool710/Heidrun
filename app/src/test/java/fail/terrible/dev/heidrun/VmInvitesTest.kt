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
import org.junit.Assert.assertTrue
import org.junit.Test

/** Invites: where they show, read once, and asking to join. */
class VmInvitesTest : VmTest() {
    private val invite = ":alice!a@h INVITE me #secret"

    /** On #d, with #e open too. */
    private fun inD(settings: UiSettings.() -> UiSettings = { this }) = app(settings = settings).also { h ->
        h.join("#d", "bob")
        h.join("#e", "bob")
        h.look("#d")
    }

    private fun VmHarness.invited(buffer: String) = lines(buffer).any { "alice" in it && "#secret" in it }

    @Test
    fun toStartWithItShowsInTheServerBufferAndTheOneYoureIn() {
        val h = inD()
        h.hear(invite)
        assertTrue(h.invited("*server*"))
        assertTrue(h.lines("#d").toString(), h.invited("#d"))
        assertTrue(!h.invited("#e"))
    }

    @Test
    fun serverBufferOnly() {
        val h = inD { copy(invitesShown = ShownWhere.SERVER) }
        h.hear(invite)
        assertTrue(h.invited("*server*"))
        assertTrue(!h.invited("#d") && !h.invited("#e"))
    }

    @Test
    fun everyBufferWithoutMakingThemUnreadAndReadOnce() {
        val h = inD { copy(invitesShown = ShownWhere.EVERYWHERE, speechBuffers = BufferSounds.ALL) }
        val unreadE = h.buffer("#e")!!.unread
        h.newSpeech()
        h.hear(invite)
        assertTrue(h.invited("*server*") && h.invited("#d") && h.invited("#e"))
        assertEquals(unreadE, h.buffer("#e")!!.unread)
        val said = h.newSpeech().filter { "#secret" in it }
        // The line in view, and the alert said while Heidrun is open, at most: never once per buffer.
        assertTrue(said.toString(), said.size in 1..2)
    }

    @Test
    fun aReplayedInviteIsntANewOne() {
        // A server that keeps invites in history plays an old one back.
        val h = app(caps = "echo-message batch server-time message-tags draft/chathistory") { copy(askInvites = true) }
        h.join("#d", "bob")
        h.look("#d")
        val highlights = h.buffer("*server*")!!.highlights
        h.background()
        h.server.send(":srv BATCH +old chathistory alice")
        h.server.send("@batch=old;time=2026-11-01T10:00:00.000Z $invite")
        h.hear(":srv BATCH -old")
        // Kept where it was, as an old line.
        assertTrue(h.lines("*server*").toString(), h.invited("*server*"))
        assertEquals(highlights, h.buffer("*server*")!!.highlights)
        assertTrue(h.notifications().toString(), h.notifications().none { "#secret" in it })
        assertTrue(h.lines("#d").toString(), !h.invited("#d"))
        assertTrue(h.vm.state.value.invitePrompts.isEmpty())
    }

    @Test
    fun withoutAskToJoinNothingAsks() {
        val h = inD()
        h.hear(invite)
        assertTrue(h.vm.state.value.invitePrompts.isEmpty())
    }

    @Test
    fun askToJoinAsksOnceAndJoins() {
        val h = inD { copy(askInvites = true) }
        h.hear(invite)
        h.hear(invite)
        assertEquals(listOf(InvitePrompt(h.netId, "alice", "#secret")), h.vm.state.value.invitePrompts)
        h.vm.answerInvite(true)
        h.sent { it == "JOIN #secret" }
        assertTrue(h.vm.state.value.invitePrompts.isEmpty())
    }

    @Test
    fun ignoringFurtherInvitesIgnoresOnlyTheirInvites() {
        val h = inD { copy(askInvites = true) }
        h.hear(invite)
        h.vm.answerInvite(false, ignoreMore = true)
        val net = h.vm.state.value.networks.first { it.id == h.netId }
        assertEquals(listOf("alice"), net.ignoredNicks)
        assertEquals(setOf(fail.terrible.dev.heidrun.data.IgnoreType.INVITES), net.ignoreLevels["alice"])
        // Another invite from alice is dropped; her messages still come through.
        h.hear(":alice!a@h INVITE me #other")
        assertTrue(h.lines("*server*").none { "#other" in it })
        assertTrue(h.vm.state.value.invitePrompts.isEmpty())
        h.hear(":alice!a@h PRIVMSG #d :still here")
        assertTrue(h.lines("#d").any { "still here" in it })
    }

    @Test
    fun autoJoinJoinsWithoutAsking() {
        val h = inD { copy(autoJoinInvites = true, askInvites = true) }
        h.hear(invite)
        h.sent { it == "JOIN #secret" }
        assertTrue(h.vm.state.value.invitePrompts.isEmpty())
    }

    @Test
    fun autoJoinDoesntJoinForAnIgnoredInviter() {
        val h = inD { copy(autoJoinInvites = true) }
        h.vm.ignoreInvitesFrom(h.netId, "alice")
        h.hear(invite)
        h.vm.sendInput("/raw ISON marker", serverKey(h.netId))
        h.sent { "ISON marker" in it }
        assertTrue(h.server.pending().toString(), h.server.pending().none { "JOIN #secret" in it })
    }

    @Test
    fun ignoreOnlyCloses() {
        val h = inD { copy(askInvites = true) }
        h.hear(invite)
        h.vm.answerInvite(false)
        assertTrue(h.vm.state.value.invitePrompts.isEmpty())
        // Nothing is sent: no JOIN goes out before a line sent after it.
        h.vm.sendInput("/raw ISON marker", serverKey(h.netId))
        h.sent { "ISON marker" in it }
        assertTrue(h.server.pending().toString(), h.server.pending().none { "JOIN #secret" in it })
    }

    @Test
    fun withAnnounceMentionsOnAnInviteIsSaidOnce() {
        val h = inD { copy(announceOtherConversations = true) }
        h.newSpeech()
        h.hear(invite)
        // Its line in #d, or the alert, not both.
        val said = h.newSpeech().filter { "#secret" in it }
        assertEquals(said.toString(), 1, said.size)
    }
}
