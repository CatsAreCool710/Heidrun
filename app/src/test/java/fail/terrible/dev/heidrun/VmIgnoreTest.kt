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

import fail.terrible.dev.heidrun.crypto.AgeIdent
import fail.terrible.dev.heidrun.crypto.AgeIdentity
import fail.terrible.dev.heidrun.crypto.BouncyCastleAgePrimitives
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** /ignore by mask and by kind: what each hides, and what it leaves. */
class VmIgnoreTest : VmTest() {
    @Test
    fun throughABouncerIgnoringSomeoneIsntSilencedOnTheServer() {
        val welcome = listOf(":srv 001 me :Welcome", ":srv 005 me CHANTYPES=# SILENCE=15 :are supported", ":srv 376 me :End of MOTD")
        val direct = app(welcome = welcome)
        direct.vm.sendInput("/ignore troll", serverKey(direct.netId))
        direct.sent { it == "SILENCE +troll!*@*" }
        val bouncer = app(welcome = welcome, profile = { copy(isBouncer = true) })
        bouncer.vm.sendInput("/ignore troll", serverKey(bouncer.netId))
        bouncer.vm.sendInput("/raw ISON marker", serverKey(bouncer.netId))
        bouncer.sent { it == "ISON marker" }
        assertTrue(bouncer.server.pending().none { it.startsWith("SILENCE") })
    }

    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.ignored(): List<String> = vm.state.value.networks.first { it.id == netId }.ignoredNicks
    private fun VmHarness.shows(text: String, where: String = "#c") = lines(where).any { text in it }

    private fun ignoring(vararg entry: String): VmHarness {
        val h = app()
        h.join("#c", "me", "bob", "carol")
        h.type("/ignore ${entry.joinToString(" ")}")
        h.waitFor { h.ignored().isNotEmpty() }
        return h
    }

    @Test
    fun someoneIgnoredNeitherTypesNorReacts() {
        // As their messages don't come, neither does their typing or a reaction, nor its sound.
        val h = app(caps = "echo-message message-tags")
        h.join("#c", "me", "bob", "carol")
        h.type("/ignore bob")
        h.waitFor { h.ignored().isNotEmpty() }
        h.hear("@msgid=m1 :me!u@h PRIVMSG #c :hello")
        h.hear("@+typing=active :bob!b@h TAGMSG #c")
        h.hear("@+draft/react=👍;+draft/reply=m1 :bob!b@h TAGMSG #c")
        h.hear("@+typing=active :carol!c@h TAGMSG #c")
        h.hear("@+draft/react=👋;+draft/reply=m1 :carol!c@h TAGMSG #c")
        val c = h.buffer("#c")!!
        assertTrue(c.typingNicks.toString(), "carol" in c.typingNicks && "bob" !in c.typingNicks)
        assertTrue(c.messages.last { it.msgId == "m1" }.reactions == mapOf("👋" to setOf("carol")))
    }

    @Test
    fun aHostMaskHidesEveryoneFromThere() {
        val h = ignoring("*!*@bad.example")
        h.hear(":troll!t@bad.example PRIVMSG #c :spam")
        h.hear(":other!o@bad.example PRIVMSG #c :more spam")
        h.hear(":carol!c@good.example PRIVMSG #c :fine")
        assertTrue(h.lines("#c").toString(), !h.shows("spam"))
        assertTrue(h.shows("fine"))
    }

    @Test
    fun aNickGlobHidesThoseItMatches() {
        val h = ignoring("bob*")
        h.hear(":bobby!b@h PRIVMSG #c :from bobby")
        h.hear(":rob!r@h PRIVMSG #c :from rob")
        assertTrue(!h.shows("from bobby"))
        assertTrue(h.shows("from rob"))
    }

    @Test
    fun onlyPrivateMessagesLeavesTheChannel() {
        val h = ignoring("bob", "msgs")
        h.hear(":bob!b@h PRIVMSG #c :in the channel")
        h.hear(":bob!b@h PRIVMSG me :just to you")
        assertTrue(h.shows("in the channel"))
        assertNull(h.buffer("bob"))
    }

    @Test
    fun eventsHidesComingAndGoingButNotWhatTheySay() {
        val h = ignoring("bob", "events")
        h.hear(":bob!b@h PART #c :bye")
        h.hear(":bob!b@h JOIN #c")
        h.hear(":bob!b@h PRIVMSG #c :I'm back")
        assertTrue(h.shows("I'm back"))
        assertTrue(h.lines("#c").toString(), h.lines("#c").none { "bob" in it && ("join" in it.lowercase() || "left" in it.lowercase() || "bye" in it) })
    }

    @Test
    fun aNoticeIsHidden() {
        val h = ignoring("bob", "notices")
        h.hear(":bob!b@h NOTICE me :psst")
        h.hear(":bob!b@h PRIVMSG #c :said aloud")
        assertTrue(h.vm.state.value.buffers.values.none { b -> b.messages.any { "psst" in it.text } })
        assertTrue(h.shows("said aloud"))
    }

    @Test
    fun anIgnoredCtcpGetsNoReply() {
        val h = ignoring("bob")
        h.hear(":bob!b@h PRIVMSG me :\u0001VERSION\u0001")
        h.hear(":carol!c@h PRIVMSG me :\u0001VERSION\u0001")
        h.sent { it.startsWith("NOTICE carol :\u0001VERSION") }
        assertTrue(h.server.pending().none { it.startsWith("NOTICE bob") })
    }

    @Test
    fun theListSaysWhatEachHides() {
        val h = ignoring("bob", "msgs", "notices")
        h.type("/ignore carol")
        h.waitFor { h.ignored().size == 2 }
        h.type("/ignore list")
        h.waitFor { h.lines("#c").any { "bob [MSGS NOTICES]" in it && "carol" in it && "carol [" !in it } }
    }

    @Test
    fun aMaskCanBeUnignored() {
        val h = ignoring("*!*@bad.example")
        h.type("/unignore *!*@bad.example")
        h.waitFor { h.ignored().isEmpty() }
        val seen = mutableListOf<List<String>>()
        val until = System.currentTimeMillis() + 1000
        h.waitFor { seen += h.ignored(); System.currentTimeMillis() > until }
        assertTrue(seen.distinct().toString(), seen.all { it.isEmpty() })
        h.hear(":troll!t@bad.example PRIVMSG #c :heard now")
        assertTrue("ignored=${h.ignored()}", h.shows("heard now"))
    }

    private val ageP = BouncyCastleAgePrimitives()
    /** A +AGE announce of an identity made for it, as a line someone sends. */
    private fun announce() = AgeIdent.announce(ageP, AgeIdentity.generate(ageP), System.currentTimeMillis())

    @Test
    fun someoneIgnoredInPrivateHasNoAgeIdentityKept() {
        val h = ignoring("troll")
        h.hear(":troll!t@h PRIVMSG me :${announce()}")
        // Nothing of theirs is remembered, and no conversation opens to ask about +AGE with them.
        assertNull(h.vm.ageStore!!.fingerprintForNick("troll"))
        assertNull(h.buffer("troll"))
        // Someone not ignored is remembered and asked about, as before.
        h.hear(":bob!b@h PRIVMSG me :${announce()}")
        assertNotNull(h.vm.ageStore!!.fingerprintForNick("bob"))
        assertNotNull(h.buffer("bob"))
    }

    @Test
    fun someoneIgnoredInAChannelSetsOffNoKeyWarning() {
        val h = app()
        h.join("#c", "me", "troll")
        h.hear(":troll!t@h PRIVMSG #c :${announce()}")
        assertNotNull(h.vm.ageStore!!.fingerprintForNick("troll"))
        h.type("/ignore troll")
        h.waitFor { h.ignored().isNotEmpty() }
        h.background()
        val before = h.lines("#c")
        // Another key under their nick. It's held for a decision, as anyone's is, and nothing says so.
        h.hear(":troll!t@h PRIVMSG #c :${announce()}")
        assertEquals(listOf("troll"), h.vm.ageBridgeFor(h.netId)!!.pendingIdentNicks())
        assertEquals(before, h.lines("#c"))
        assertTrue(h.notifications().toString(), h.notifications().none { "troll" in it })
    }

    @Test
    fun anEncryptedMessageFromSomeoneIgnoredIsntShown() {
        val h = ignoring("troll")
        // As +AGE hands over a message it has decrypted.
        h.vm.appendIncomingAgeChat("#c", "troll", "you can read this", h.netId)
        h.vm.appendIncomingAgeChat("#c", "bob", "and this", h.netId)
        h.vm.appendIncomingAgeChat("troll", "troll", "or this", h.netId)
        assertTrue(h.shows("and this"))
        assertFalse(h.shows("you can read this"))
        assertNull(h.buffer("troll"))
    }

    @Test
    fun someoneWhoseNotificationsAreIgnoredDoesntNotifyByNoticeEither() {
        val h = app()
        h.vm.ignoreNotifications(h.netId, "bob")
        h.background()
        h.hear(":bob!b@h NOTICE me :psst")
        assertTrue(h.vm.state.value.buffers.values.any { b -> b.messages.any { "psst" in it.text } })
        assertTrue(h.notifications().toString(), h.notifications().none { "psst" in it })
    }
}
