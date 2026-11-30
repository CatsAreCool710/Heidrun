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
        // Read as shown, the star too: the screen reader's punctuation setting decides if it's said.
        assertEquals("* bob has joined #chan", line(null, "* bob has joined #chan"))
        assertEquals("14:05:12, * bob has joined #chan", line(null, "* bob has joined #chan", timePlace = SpeechTime.BEFORE))
        // A notice's sender loses its brackets with Strip brackets on, as a nick does, and keeps them off.
        assertEquals("NickServ: hi", line(null, "<NickServ> hi"))
        assertEquals("* NickServ: hi", line(null, "* <NickServ> hi"))
        assertEquals("<NickServ> hi", line(null, "<NickServ> hi", nickStyle = NickStyle.ANGLE))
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
        val on = UiSettings(readMessagesAloud = true)
        assertEquals(true, readsAloud(off, isFromMe = false, isConnAlert = true, levelRead = false))
        assertEquals(true, readsAloud(on, isFromMe = false, isConnAlert = true, levelRead = false))
        // Other lines follow the settings.
        assertEquals(false, readsAloud(on, isFromMe = false, isConnAlert = false, levelRead = false))
        assertEquals(false, readsAloud(off, isFromMe = false, isConnAlert = false, levelRead = true))
        assertEquals(true, readsAloud(on, isFromMe = false, isConnAlert = false, levelRead = true))
    }

    @Test
    fun ownMessagesWaitForTheirSwitch() {
        val on = UiSettings(readMessagesAloud = true)
        assertEquals(false, readsAloud(on, isFromMe = true, isConnAlert = false, levelRead = true))
        assertEquals(true, readsAloud(on.copy(readOwnMessagesAloud = true), isFromMe = true, isConnAlert = false, levelRead = true))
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
        // Only the emoji and a space beside it go; symbols that aren't emoji, and the rest of the
        // line's spacing, stay as written.
        assertEquals("a b", speakableSymbols("a $joy b", SpeechSymbols.DROP))
        assertEquals("wow thanks", speakableSymbols("wow ❤️ thanks", SpeechSymbols.DROP))
        assertEquals("done ✓", speakableSymbols("done ✓", SpeechSymbols.DROP))
        assertEquals("★ star ⌘", speakableSymbols("★ star ⌘", SpeechSymbols.DROP))
        assertEquals("two  spaces stay $joy", speakableSymbols("two  spaces stay $joy", SpeechSymbols.COUNT))
        assertEquals("hi", speakableSymbols("$joy hi", SpeechSymbols.DROP))
    }
}
