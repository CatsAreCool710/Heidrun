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

    /** What's said as you type /join #new, and the server lets you in, with its topic and who set it. */
    private fun saidOnJoining(settings: UiSettings.() -> UiSettings = { this }): List<String> {
        // The server answers /join itself: the join, the topic, who set it, then who's there.
        val h = app(network = { channel("#new", "alice", topic = "Be kind").topicBy = "alice" }, settings = settings)
        h.join("#c", "alice")
        h.look("#c")
        h.newSpeech()
        h.vm.sendInput("/join #new")
        h.waitFor { h.buffer("#new")?.topic == "Be kind" && h.vm.state.value.nicklists[h.vm.bufKey(h.netId, "#new")].orEmpty().any { "alice" in it } }
        h.hear(":srv NOTICE me :settled")
        return h.newSpeech().filter { "settled" !in it }.also { h.close() }
    }

    @Test
    fun joiningAChannelSaysSoThenItsTopicThenWhoSetIt() {
        // As they start: joins and topic changes not read, which are other people's.
        val said = saidOnJoining()
        val joined = said.indexOfFirst { "Now talking on #new" in it }
        val topic = said.indexOfFirst { "Be kind" in it }
        val setBy = said.indexOfFirst { "set by alice" in it }
        assertTrue(said.toString(), joined >= 0 && joined < topic && topic < setBy)
    }

    @Test
    fun joiningAChannelSaysSoWithJoinsHidden() {
        val said = saidOnJoining { copy(hideJoins = true) }
        assertTrue(said.toString(), said.any { "Now talking on #new" in it })
    }

    @Test
    fun joiningAChannelSaysNothingWithReadingAloudOff() =
        assertEquals(emptyList<String>(), saidOnJoining { copy(readMessagesAloud = false) })

    @Test
    fun theTopicOnJoiningIsntReadWithItsSwitchOffOrHidden() {
        val off = saidOnJoining { copy(readTopicOnJoin = false) }
        assertTrue(off.toString(), off.any { "Now talking on #new" in it } && off.none { "Be kind" in it || "set by" in it })
        val hidden = saidOnJoining { copy(hideTopicOnEntry = true) }
        assertTrue(hidden.toString(), hidden.any { "Now talking on #new" in it } && hidden.none { "Be kind" in it || "set by" in it })
    }

    @Test
    fun someoneElsesJoinStillWaitsForItsSwitch() {
        val h = app()
        h.join("#c", "alice")
        h.look("#c")
        h.newSpeech()
        h.hear(":dave!d@h JOIN #c")
        val said = h.newSpeech()
        assertTrue(said.toString(), said.none { "dave" in it })
    }

    @Test
    fun aChannelJoinedForYouSaysSoButNotItsTopic() {
        // Joined by the network's own list or a bouncer: several can come at once.
        val h = app()
        h.join("#c", "alice")
        h.look("#c")
        h.newSpeech()
        h.join("#c")
        h.hear(":srv 332 me #c :A long topic")
        val said = h.newSpeech()
        assertTrue(said.toString(), said.any { "Now talking on #c" in it } && said.none { "A long topic" in it })
    }

    @Test
    fun channelsJoinedElsewhereArentReadFromEveryBuffer() {
        val h = app { copy(speechBuffers = BufferSounds.ALL) }
        h.join("#c", "alice")
        h.look("#c")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        // As after a reconnect, when a join you didn't ask for leaves the view where it is.
        h.vm.runtimes[h.netId]!!.suppressAutoJoinSwitchUntilMs = Long.MAX_VALUE
        h.newSpeech()
        h.join("#d")
        h.hear(":srv 332 me #d :Elsewhere")
        val said = h.newSpeech()
        assertTrue(said.toString(), said.none { "#d" in it })
    }

    @Test
    fun askingForTheTopicReadsItWithTheSwitchOffAndHiddenOnEntry() {
        val h = app { copy(readTopicOnJoin = false, hideTopicOnEntry = true) }
        h.join("#c", "alice")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.look("#c")
        h.vm.sendInput("/topic")
        h.sent { it == "TOPIC #c" }
        h.newSpeech()
        h.hear(":srv 332 me #c :Be kind")
        val said = h.newSpeech()
        assertTrue(said.toString(), said.any { "Be kind" in it })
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
