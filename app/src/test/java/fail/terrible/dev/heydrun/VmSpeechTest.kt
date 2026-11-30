/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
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

import org.junit.Assert.assertTrue
import org.junit.Test

/** What's read aloud: lines in view, not those elsewhere, and keeping the screen on while reading. */
class VmSpeechTest : VmTest() {
    @Test
    fun aLineInTheChannelInViewIsRead() {
        val h = app()
        h.join("#c", "alice")
        h.look("#c")
        h.newSpeech()
        h.hear(":alice!a@h PRIVMSG #c :hello everyone")
        val said = h.newSpeech()
        assertTrue(said.toString(), said.any { "hello everyone" in it })
    }

    @Test
    fun aLineElsewhereIsntReadWhenOnlyTheOneInViewIs() {
        val h = app { copy(speechBuffers = BufferSounds.ON_SCREEN) }
        h.join("#c", "alice")
        h.join("#d", "alice")
        h.look("#d")
        h.newSpeech()
        h.hear(":alice!a@h PRIVMSG #c :not here")
        val said = h.newSpeech()
        assertTrue(said.toString(), said.none { "not here" in it })
    }

    @Test
    fun withReadingAloudOffMessagesStayQuiet() {
        val h = app { copy(readMessagesAloud = false) }
        h.join("#c", "alice")
        h.look("#c")
        h.newSpeech()
        h.hear(":alice!a@h PRIVMSG #c :quiet please")
        val said = h.newSpeech()
        assertTrue(said.toString(), said.none { "quiet please" in it })
    }

    @Test
    fun readingKeepsTheScreenOnOnlyWhenAskedTo() {
        val off = app()
        off.join("#c", "alice")
        off.look("#c")
        off.hear(":alice!a@h PRIVMSG #c :a long line to read")
        assertTrue(off.vm.readingUntilMs.value == 0L)
        off.close()

        val on = app { copy(keepScreenOn = KeepScreenOn.WHILE_READING) }
        on.join("#c", "alice")
        on.look("#c")
        on.hear(":alice!a@h PRIVMSG #c :a long line to read")
        assertTrue(on.vm.readingUntilMs.value > System.currentTimeMillis())
    }
}
