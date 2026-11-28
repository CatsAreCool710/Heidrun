/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenReaderSpeechTest {

    private fun line(
        from: String?,
        text: String,
        isAction: Boolean = false,
        order: SpeechOrder = SpeechOrder.NICK_FIRST,
        timePlace: SpeechTime = SpeechTime.OFF,
        template: String = "",
        nickStyle: NickStyle? = null,
        timeStyle: TimestampStyle? = null,
    ) = spokenLine(from, text, isAction, "14:05:12", order, timePlace, template, nickStyle, timeStyle)

    @Test
    fun messagesFollowTheOrder() {
        assertEquals("alice: hi", line("alice", "hi"))
        assertEquals("hi, alice", line("alice", "hi", order = SpeechOrder.MESSAGE_FIRST))
    }

    @Test
    fun timeGoesBeforeOrAfter() {
        assertEquals("14:05:12, alice: hi", line("alice", "hi", timePlace = SpeechTime.BEFORE))
        assertEquals("alice: hi, 14:05:12", line("alice", "hi", timePlace = SpeechTime.AFTER))
    }

    @Test
    fun actionsAndEventsKeepTheirShape() {
        assertEquals("alice waves", line("alice", "waves", isAction = true, order = SpeechOrder.MESSAGE_FIRST))
        assertEquals("bob has joined #chan", line(null, "* bob has joined #chan"))
        assertEquals("14:05:12, bob has joined #chan", line(null, "* bob has joined #chan", timePlace = SpeechTime.BEFORE))
        assertEquals("alice waves", line("alice", "waves", isAction = true, template = "{message} from {nick}"))
    }

    @Test
    fun keptBracketsReadLikeTheChat() {
        assertEquals("[14:05:12] <alice> hi",
            line("alice", "hi", timePlace = SpeechTime.BEFORE, nickStyle = NickStyle.ANGLE, timeStyle = TimestampStyle.SQUARE))
        assertEquals("hi, (alice)", line("alice", "hi", order = SpeechOrder.MESSAGE_FIRST, nickStyle = NickStyle.ROUND))
    }

    @Test
    fun templateLaysOutMessages() {
        assertEquals("alice says hi at 14:05:12", line("alice", "hi", template = "{nick} says {message} at {time}"))
        // The template wins over the pickers, and a message's own braces are read as written.
        assertEquals("{nick}, alice", line("alice", "{nick}", timePlace = SpeechTime.BEFORE, template = "{message}, {nick}"))
    }

    @Test
    fun connectionAlertsAreAlwaysRead() {
        val off = UiSettings(readMessagesAloud = false)
        val on = UiSettings(readMessagesAloud = true, readEventsAloud = false)
        assertEquals(true, readsAloud(off, from = null, isFromMe = false, isConnAlert = true))
        assertEquals(true, readsAloud(on, from = null, isFromMe = false, isConnAlert = true))
        // With events read too, it is still one decision, so one reading.
        assertEquals(true, readsAloud(on.copy(readEventsAloud = true), from = null, isFromMe = false, isConnAlert = true))
        // Other event lines still follow the settings.
        assertEquals(false, readsAloud(on, from = null, isFromMe = false, isConnAlert = false))
        assertEquals(false, readsAloud(off, from = "alice", isFromMe = false, isConnAlert = false))
        assertEquals(true, readsAloud(on, from = "alice", isFromMe = false, isConnAlert = false))
    }

    @Test
    fun serverAndServiceNoticesAreMessagesNotEvents() {
        val on = UiSettings(readMessagesAloud = true, readEventsAloud = false)
        // A NickServ or server notice has no sender, but is read as a message.
        assertEquals(true, readsAloud(on, from = null, isFromMe = false, isConnAlert = false, isEvent = false))
        // Joins, parts and the like wait for events to be read too.
        assertEquals(false, readsAloud(on, from = null, isFromMe = false, isConnAlert = false, isEvent = true))
        assertEquals(true, readsAloud(on.copy(readEventsAloud = true), from = null, isFromMe = false, isConnAlert = false, isEvent = true))
        // With reading aloud off, neither is read.
        assertEquals(false, readsAloud(on.copy(readMessagesAloud = false), from = null, isFromMe = false, isConnAlert = false, isEvent = false))
    }

    @Test
    fun repeatedEmojiAreCountedOrLeftOut() {
        val joy = "\uD83D\uDE02"
        val thumb = "\uD83D\uDC4D\uD83C\uDFFD"
        assertEquals("ha $joy", speakableSymbols("ha $joy", SpeechSymbols.COUNT))
        assertEquals("ha 3 $joy", speakableSymbols("ha $joy$joy$joy", SpeechSymbols.COUNT))
        assertEquals("ha 2 $joy", speakableSymbols("ha $joy $joy", SpeechSymbols.COUNT))
        assertEquals("ha", speakableSymbols("ha $joy$joy", SpeechSymbols.DROP))
        // A skin tone stays with its emoji.
        assertEquals("ok 2 $thumb", speakableSymbols("ok $thumb$thumb", SpeechSymbols.COUNT))
        assertEquals("ok $thumb $joy", speakableSymbols("ok $thumb $joy", SpeechSymbols.COUNT))
        assertEquals("ha $joy", speakableSymbols("ha $joy", SpeechSymbols.SCREEN_READER))
        assertEquals("plain text, unchanged", speakableSymbols("plain text, unchanged", SpeechSymbols.DROP))
    }
}
