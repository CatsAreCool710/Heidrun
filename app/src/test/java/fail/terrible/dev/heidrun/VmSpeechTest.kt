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
    fun readAloudSaysABotOnlyWhenAskedTo() {
        val off = app()
        val bot = off.ctx.getString(R.string.chat_bot_prefix).trim()
        off.join("#c", "helper")
        off.look("#c")
        off.newSpeech()
        off.hear("@bot :helper!h@h PRIVMSG #c :beep")
        val plain = off.newSpeech()
        assertTrue(plain.toString(), plain.any { "beep" in it } && plain.none { bot in it })
        off.close()

        val on = app { copy(readAloudExtras = true) }
        on.join("#c", "helper")
        on.look("#c")
        on.newSpeech()
        on.hear("@bot :helper!h@h PRIVMSG #c :beep")
        val said = on.newSpeech()
        assertTrue(said.toString(), said.any { it.startsWith(bot) && "beep" in it })
    }

    @Test
    fun readAloudLeavesOutWhatsUnticked() {
        val h = app { copy(readAloudExtras = true, speechExtras = SpeechExtra.entries.toSet() - SpeechExtra.BOT) }
        h.join("#c", "helper")
        h.look("#c")
        h.newSpeech()
        h.hear("@bot :helper!h@h PRIVMSG #c :beep")
        val said = h.newSpeech()
        val bot = h.ctx.getString(R.string.chat_bot_prefix).trim()
        assertTrue(said.toString(), said.any { "beep" in it } && said.none { bot in it })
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

    @Test
    fun aMutedChannelsMentionIsntAnnouncedFromAnother() {
        val h = app { copy(announceOtherConversations = true, appSoundsEnabled = true, appSoundsOff = emptySet()) }
        h.join("#busy", "alice")
        h.join("#d", "alice")
        val busy = h.vm.bufKey(h.netId, "#busy")
        h.vm.muteBufferUntil(busy, System.currentTimeMillis() + 3_600_000L)
        // Saved, and not undone by the settings read as Heidrun started.
        h.waitFor { h.vm.isBufferMuted(busy) }
        h.hear(":srv NOTICE me :settled")
        h.waitFor { h.vm.isBufferMuted(busy) }
        h.look("#d")
        h.newSpeech()
        h.clearSounds()
        h.hear(":alice!a@h PRIVMSG #busy :me: look")
        val said = h.newSpeech()
        assertTrue(said.toString(), said.none { "look" in it })
        assertFalse(h.played(AppSound.MENTION))
    }

    @Test
    fun aPrivateMessageFromSomeoneMutedIsntAnnouncedFromAnother() {
        // Mute highlights from: their messages never highlight or notify.
        val h = app(profile = { copy(highlightIgnoreMasks = listOf("bob")) }) {
            copy(readOtherPrivate = true, appSoundsEnabled = true, appSoundsOff = emptySet())
        }
        h.join("#d", "alice")
        h.look("#d")
        h.newSpeech()
        h.clearSounds()
        h.hear(":bob!b@h PRIVMSG me :psst")
        val said = h.newSpeech()
        assertTrue(said.toString(), said.none { "psst" in it })
        assertFalse(h.played(AppSound.PRIVATE))
    }

    @Test
    fun beingKickedIsSaidOnceWithKicksReadAndAnnounceMentionsOn() {
        val h = app { copy(announceOtherConversations = true, speechLevels = speechLevels + SpeechLevel.KICKS) }
        h.join("#c", "op")
        h.look("#c")
        h.newSpeech()
        h.hear(":op!o@h KICK #c me :out you go")
        val said = h.newSpeech().filter { "out you go" in it }
        assertEquals(said.toString(), 1, said.size)
    }
}
