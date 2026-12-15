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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** DCC offers as they arrive: shown, sounded, ignored, limited, refused and accepted. */
class VmDccTest : VmTest() {
    private fun dcc(enabled: Boolean = true) = app(settings = { copy(dccEnabled = enabled, appSoundsEnabled = true) })

    /** [from] offering [file] of [size] bytes from 127.0.0.1:5000, as a CTCP DCC SEND. */
    private fun VmHarness.offer(file: String = "notes.txt", from: String = "bob", size: Long = 100, account: String? = null) =
        hear((account?.let { "@account=$it " } ?: "") + ":$from!b@host PRIVMSG me :\u0001DCC SEND $file 2130706433 5000 $size\u0001")

    private fun VmHarness.offers() = vm.state.value.dccOffers
    private fun VmHarness.chatOffers() = vm.state.value.dccChatOffers

    @Test
    fun anOfferIsListedSaidAndSounded() {
        val h = dcc()
        h.offer()
        assertEquals(1, h.offers().size)
        val o = h.offers().single()
        assertEquals("bob", o.from)
        assertEquals("notes.txt", o.filename)
        assertEquals(100L, o.size)
        assertEquals(h.netId, o.netId)
        assertTrue(h.played(AppSound.DCC_OFFER))
        assertTrue(h.lines("*server*").any { "bob" in it && "notes.txt" in it })
        // The CTCP itself isn't shown as a message.
        assertTrue(h.lines("bob").none { "DCC SEND" in it })
    }

    @Test
    fun anOfferToAWholeChannelIsNoOfferToYou() {
        val h = dcc()
        h.join("#c", "me", "bob")
        h.clearSounds()
        h.hear(":bob!b@host PRIVMSG #c :\u0001DCC SEND notes.txt 2130706433 5000 100\u0001")
        h.hear(":bob!b@host PRIVMSG #c :\u0001DCC CHAT chat 2130706433 5001\u0001")
        assertTrue(h.offers().isEmpty())
        assertTrue(h.chatOffers().isEmpty())
        assertFalse(h.played(AppSound.DCC_OFFER))
        assertTrue(h.notifications().toString(), h.notifications().isEmpty())
        // Nor shown as a message with its control characters.
        assertTrue(h.lines("#c").none { "\u0001" in it })
    }

    @Test
    fun anIgnoredSendersOffersAreDropped() {
        val h = app(
            profile = { copy(ignoredNicks = listOf("bob")) },
            settings = { copy(dccEnabled = true) },
        )
        h.offer()
        h.offer(from = "carol")
        assertEquals(listOf("carol"), h.offers().map { it.from })
    }

    @Test
    fun aFloodOfOffersFromOneSenderIsCut() {
        val h = dcc()
        repeat(DCC_OFFERS_PER_SENDER + 3) { h.offer(file = "f$it.txt") }
        assertEquals(DCC_OFFERS_PER_SENDER, h.offers().size)
        assertTrue(h.lines("*server*").any { "bob" in it && it.startsWith("***") && "f0.txt" !in it })
        // Someone else's still come through.
        h.offer(from = "carol")
        assertTrue(h.offers().any { it.from == "carol" })
    }

    @Test
    fun rejectingDropsTheOfferAndSaysSo() {
        val h = dcc()
        h.offer()
        h.vm.rejectDcc(h.offers().single())
        h.waitFor { h.offers().isEmpty() }
        assertTrue(h.lines("*server*").any { "notes.txt" in it })
        assertTrue(h.vm.state.value.dccTransfers.isEmpty())
    }

    @Test
    fun rejectingKeepsWhatWasReceivedButDoesntResumeIt() {
        // As irssi and HexChat: a partial file is yours, and may be all you have of it.
        val h = dcc()
        val part = java.io.File.createTempFile("notes", ".txt").apply { writeText("half"); deleteOnExit() }
        h.vm.dccPartials.put(PartialTransfer("bob", "notes.txt", 100, part.path, 4))
        h.offer()
        h.vm.rejectDcc(h.offers().single())
        h.waitFor { h.offers().isEmpty() }
        assertTrue(part.exists())
        assertNull(h.vm.dccPartials.get("bob", "notes.txt", 100))
    }

    @Test
    fun withDccOffAFileIsntAccepted() {
        val h = dcc(enabled = false)
        h.offer()
        h.vm.acceptDcc(h.offers().single())
        h.hear(":srv NOTICE me :settled")
        // Nothing is fetched, and the offer waits for DCC to be turned on.
        assertTrue(h.vm.state.value.dccTransfers.isEmpty())
        assertEquals(1, h.offers().size)
        assertTrue(h.lines("*server*").any { "disabled" in it.lowercase() })
    }

    @Test
    fun withDccOffAChatIsntAcceptedEither() {
        val h = dcc(enabled = false)
        h.hear(":bob!b@host PRIVMSG me :\u0001DCC CHAT chat 2130706433 5001\u0001")
        assertEquals(1, h.chatOffers().size)
        h.vm.acceptDccChat(h.chatOffers().single())
        h.hear(":srv NOTICE me :settled")
        assertEquals(1, h.chatOffers().size)
    }

    @Test
    fun aTrustedNickNotLoggedInAsItIsAskedAboutNotAccepted() {
        val h = dcc()
        h.vm.setDccAutoAccept(h.netId, "bob", true)
        h.waitFor { h.vm.isDccAutoAccepted(h.netId, "bob") }
        h.offer()
        assertEquals(1, h.offers().size)
        assertTrue(h.vm.state.value.dccTransfers.isEmpty())
        assertTrue(h.lines("*server*").any { "bob" in it && it.startsWith("***") })
    }

    @Test
    fun aTrustedNicksOfferOverTheLimitWaits() {
        val h = dcc()
        h.vm.setDccAutoAccept(h.netId, "bob", true)
        h.waitFor { h.vm.isDccAutoAccepted(h.netId, "bob") }
        h.offer(size = DCC_AUTO_ACCEPT_MAX_BYTES + 1, account = "bob")
        assertEquals(1, h.offers().size)
        assertTrue(h.vm.state.value.dccTransfers.isEmpty())
    }

    @Test
    fun aChatOfferIsListedOnceAndCanBeRejected() {
        val h = dcc()
        val line = ":bob!b@host PRIVMSG me :\u0001DCC CHAT chat 2130706433 5001\u0001"
        h.hear(line)
        h.hear(line)
        assertEquals(1, h.chatOffers().size)
        h.vm.rejectDccChat(h.chatOffers().single())
        h.waitFor { h.chatOffers().isEmpty() }
        assertTrue(h.lines("*server*").any { "bob" in it })
    }

    @Test
    fun yourOwnOfferEchoedBackIsntOfferedToYou() {
        val h = dcc()
        h.offer(from = "me")
        assertFalse(h.offers().any { it.from == "me" })
    }
}
