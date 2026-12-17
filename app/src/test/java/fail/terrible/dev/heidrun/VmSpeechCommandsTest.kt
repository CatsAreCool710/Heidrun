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

import fail.terrible.dev.heidrun.data.ChannelSpeech
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The speech commands, typed in a channel: what each changes, says and reads aloud. */
class VmSpeechCommandsTest : VmTest() {

    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))

    /** Waits for [text] as a line in [where]. */
    private fun VmHarness.shows(text: String, where: String = "#c") = waitFor { lines(where).any { text in it } }

    /** Waits for [text] to be read aloud, and gives everything read since the last look. */
    private fun VmHarness.reads(text: String): List<String> {
        val heard = mutableListOf<String>()
        waitFor { heard += newSpeech(); heard.any { text in it } }
        return heard
    }

    private fun inChannel(caps: String = "echo-message", vararg others: String): VmHarness {
        val h = app(caps = caps)
        h.join("#c", *others)
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.look("#c")
        h.newSpeech()
        return h
    }

    /** In #c with bob, with the app's Read aloud on or off as [app] says, and the network's choice [network]. */
    private fun withNetworkSpeech(network: ChannelSpeech?, app: Boolean): VmHarness {
        val h = app(profile = { copy(speech = network) }, settings = { copy(readMessagesAloud = app) })
        h.join("#c", "me", "bob")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.look("#c")
        h.newSpeech()
        return h
    }

    /** Sets #c's own Read aloud choice; null follows the network's. */
    private fun VmHarness.here(speech: ChannelSpeech?) {
        val key = vm.bufKey(netId, "#c")
        vm.setChannelPrefs(key, vm.channelPrefsFor(key).copy(speech = speech))
        waitFor { vm.channelPrefsFor(key).speech == speech }
    }

    /** Read aloud for a conversation: its own choice, else its network's, else the app's. */
    @Test
    fun aConversationsReadAloudBeatsItsNetworksWhichBeatsTheApps() {
        // The app's is off, the network's All: read.
        val h = withNetworkSpeech(ChannelSpeech.ALL, app = false)
        h.hear(":bob!b@h PRIVMSG #c :read for the network")
        h.reads("read for the network")
        // The conversation's Off wins over the network's All.
        h.here(ChannelSpeech.OFF)
        h.hear(":bob!b@h PRIVMSG #c :kept quiet here")
        h.here(null)
        h.hear(":bob!b@h PRIVMSG #c :the network's again")
        assertTrue(h.reads("the network's again").none { "kept quiet here" in it })

        // The app's is on, the network's Off: not read, until the conversation's All.
        val q = withNetworkSpeech(ChannelSpeech.OFF, app = true)
        q.hear(":bob!b@h PRIVMSG #c :quiet for the network")
        q.here(ChannelSpeech.ALL)
        q.hear(":bob!b@h PRIVMSG #c :read for the conversation")
        assertTrue(q.reads("read for the conversation").none { "quiet for the network" in it })

        // With neither choosing, the app's on reads it.
        val a = withNetworkSpeech(null, app = true)
        a.hear(":bob!b@h PRIVMSG #c :read for the app")
        a.reads("read for the app")
    }

    @Test
    fun fttsTurnsReadingAloudOnAndOffAndForOneBuffer() {
        val h = inChannel()
        val on = h.vm.state.value.settings.readMessagesAloud
        h.type("/ftts")
        h.waitFor { h.vm.state.value.settings.readMessagesAloud == !on }
        h.type("/ftts on")
        h.waitFor { h.vm.state.value.settings.readMessagesAloud }
        h.shows(h.ctx.getString(R.string.speech_ftts_on))
        h.type("/ftts off")
        h.waitFor { !h.vm.state.value.settings.readMessagesAloud }
        h.shows(h.ctx.getString(R.string.speech_ftts_off))
        val key = h.vm.bufKey(h.netId, "#c")
        h.type("/ftts here")
        h.waitFor { h.vm.channelPrefsFor(key).speech == ChannelSpeech.ALL }
        h.shows(h.ctx.getString(R.string.speech_ftts_here_all))
        h.type("/ftts here")
        h.waitFor { h.vm.channelPrefsFor(key).speech == null }
        h.shows(h.ctx.getString(R.string.speech_ftts_here_default))
        h.type("/ftts loudly")
        h.shows(h.ctx.getString(R.string.cmd_ftts))
    }

    @Test
    fun ttsChoosesTheVoiceAndItsSpeedAndPitch() {
        val h = inChannel()
        h.type("/tts voice")
        h.waitFor { h.vm.state.value.settings.speechEngine == SpeechEngine.TEXT_TO_SPEECH }
        h.type("/tts reader")
        h.waitFor { h.vm.state.value.settings.speechEngine == SpeechEngine.SCREEN_READER }
        h.type("/tts")
        h.shows(h.ctx.getString(R.string.speech_tts_usage))
        h.type("/ttsrate 1,5")
        h.waitFor { h.vm.state.value.settings.speech.rate == 1.5f }
        h.shows(h.ctx.getString(R.string.speech_rate_set, "1.5"))
        h.type("/ttsrate 9")
        h.shows(h.ctx.getString(R.string.speech_rate_usage))
        assertEquals(1.5f, h.vm.state.value.settings.speech.rate)
        h.type("/ttspitch 0.8")
        h.waitFor { h.vm.state.value.settings.speech.pitch == 0.8f }
        h.type("/ttspitch high")
        h.shows(h.ctx.getString(R.string.speech_pitch_usage))
    }

    /** /tts background on or off is the switch Read aloud when Heidrun isn't open; alone, it says which. */
    @Test
    fun ttsBackgroundTurnsReadingAloudWhenHeidrunIsntOpenOnAndOff() {
        val h = inChannel()
        val on = h.ctx.getString(R.string.speech_background_on)
        val off = h.ctx.getString(R.string.speech_background_off)
        h.type("/tts background")
        h.shows(off)
        h.type("/tts background on")
        h.waitFor { h.vm.state.value.settings.speech.inBackground }
        h.shows(on)
        h.type("/tts BACKGROUND")
        h.waitFor { h.lines("#c").count { on in it } == 2 }
        assertTrue(h.vm.state.value.settings.speech.inBackground)
        h.type("/tts background off")
        h.waitFor { !h.vm.state.value.settings.speech.inBackground }
        h.waitFor { h.lines("#c").count { off in it } == 2 }
        h.type("/tts background loudly")
        h.shows(h.ctx.getString(R.string.speech_tts_usage))
        assertEquals("*** " + h.ctx.getString(R.string.speech_tts_usage), h.lines("#c").last())
        // Speak with is left as it was.
        assertEquals(SpeechEngine.SCREEN_READER, h.vm.state.value.settings.speechEngine)
    }

    @Test
    fun speakAndStfu() {
        val h = inChannel()
        h.type("/speak hello there")
        h.reads("hello there")
        // Said, not shown.
        assertTrue(h.lines("#c").none { "hello there" in it })
        h.type("/speak")
        h.shows(h.ctx.getString(R.string.speech_speak_usage))
        val before = h.lines("#c").size
        h.type("/stfu")
        h.type("/speak after")
        h.reads("after")
        assertEquals(before, h.lines("#c").size)
    }

    @Test
    fun lastReadsALineBackHereOrInAnotherBuffer() {
        val h = inChannel("echo-message", "alice")
        h.join("#d", "bob")
        h.hear(":alice!a@h PRIVMSG #c :first")
        h.hear(":alice!a@h PRIVMSG #c :second")
        h.hear(":bob!b@h PRIVMSG #d :over there")
        h.newSpeech()
        h.type("/last")
        h.reads("second")
        h.type("/last 2")
        h.reads("first")
        h.type("/last #d")
        h.reads("over there")
        h.type("/last #nowhere")
        h.shows(h.ctx.getString(R.string.speech_nothing))
    }

    @Test
    fun lastReadsAnotherBuffersEncryptionAsThatBuffers() {
        // The label is the line's own, not the one on screen's.
        val h = inChannel("echo-message", "alice")
        h.join("#d", "bob")
        h.vm.append(h.vm.bufKey(h.netId, "#d"), "bob", "sealed", encryption = fail.terrible.dev.heidrun.crypto.E2eScheme.BLOWFISH)
        h.hear(":alice!a@h PRIVMSG me :hi")
        h.look("alice")
        h.newSpeech()
        h.type("/last #d", "alice")
        val heard = h.reads("sealed")
        val weak = h.ctx.getString(R.string.chat_enc_fish_prefix)
        assertTrue(heard.toString(), heard.any { weak in it })
    }

    @Test
    fun catchupReadsWhatCameWhileYouWereElsewhere() {
        val h = inChannel("echo-message", "alice")
        h.join("#d")
        // Joining shows #d; this one is read in #c.
        h.look("#c")
        h.hear(":alice!a@h PRIVMSG #c :seen already")
        h.look("#d")
        h.hear(":alice!a@h PRIVMSG #c :while away one")
        h.hear(":alice!a@h PRIVMSG #c :while away two")
        // Back in #c the count is cleared, but the divider still marks what's new.
        h.look("#c")
        h.newSpeech()
        h.type("/catchup")
        val heard = h.reads("while away two")
        assertTrue(heard.toString(), heard.any { "while away one" in it })
        assertTrue(heard.toString(), heard.none { "seen already" in it })
        // Oldest first.
        assertTrue(heard.indexOfFirst { "while away one" in it } < heard.indexOfFirst { "while away two" in it })
        h.type("/catchup 1", "#d")
        h.shows(h.ctx.getString(R.string.speech_no_unread), "#d")
    }

    @Test
    fun unreadReadsASummary() {
        val h = inChannel()
        h.type("/unread")
        h.waitFor { h.newSpeech().isNotEmpty() }
    }

    @Test
    fun speechIgnoreListsAddsAndRemoves() {
        val h = inChannel()
        h.type("/speechignore")
        h.shows(h.ctx.getString(R.string.speech_ignore_none).substringBefore('.'))
        h.type("/speechignore ChanServ")
        h.waitFor { "ChanServ" in h.vm.state.value.settings.speechIgnore }
        h.shows(h.ctx.getString(R.string.speech_ignored, "ChanServ"))
        // Once, whatever its case.
        h.type("/speechignore chanserv")
        h.waitFor { h.vm.state.value.settings.speechIgnore == listOf("chanserv") }
        h.type("/speechignore #busy")
        h.waitFor { h.vm.state.value.settings.speechIgnore.size == 2 }
        h.type("/speechignore")
        h.shows(h.ctx.getString(R.string.speech_ignore_list, "chanserv, #busy"))
        // Not a nick or channel: the list again, not that everything is read.
        val shown = h.lines("#c").size
        h.type("/speechignore bad name!")
        h.waitFor { h.lines("#c").size > shown }
        assertEquals("*** " + h.ctx.getString(R.string.speech_ignore_list, "chanserv, #busy"), h.lines("#c").last())
        h.type("/speechunignore CHANSERV")
        h.waitFor { h.vm.state.value.settings.speechIgnore == listOf("#busy") }
        h.shows(h.ctx.getString(R.string.speech_unignored, "CHANSERV"))
        // With no name, the list.
        val before = h.lines("#c").size
        h.type("/speechunignore")
        h.waitFor { h.lines("#c").size > before }
        assertEquals("*** " + h.ctx.getString(R.string.speech_ignore_list, "#busy"), h.lines("#c").last())
    }

    @Test
    fun countSaysWhoIsHere() {
        val h = inChannel("echo-message", "@alice", "+bob", "carol")
        h.waitFor { h.vm.state.value.nicklists[h.vm.bufKey(h.netId, "#c")].orEmpty().size == 4 }
        h.type("/count")
        h.shows(h.ctx.getString(R.string.speech_count, 4, 1, 1))
        h.type("/count", "*server*")
        h.shows(h.ctx.getString(R.string.speech_count_none), "*server*")
    }

    @Test
    fun lagSaysTheLastReading() {
        val h = inChannel()
        h.type("/lag")
        h.shows(h.ctx.getString(R.string.lag_not_measured))
        h.vm.handleEvent(h.netId, IrcEvent.LagUpdated(1500))
        h.waitFor { h.vm.state.value.connections[h.netId]?.lagMs == 1500L }
        h.type("/lag")
        h.shows(h.ctx.getString(R.string.lag_spoken, String.format(java.util.Locale.getDefault(), "%.1f", 1.5f)))
    }

    @Test
    fun lagAllSaysEachConnectedNetwork() {
        val h = inChannel()
        val name = h.vm.state.value.networks.first { it.id == h.netId }.name
        h.type("/lag all")
        h.shows(h.ctx.getString(R.string.vm_lag_unknown, name))
        h.vm.handleEvent(h.netId, IrcEvent.LagUpdated(1500))
        h.waitFor { h.vm.state.value.connections[h.netId]?.lagMs == 1500L }
        h.type("/lag ALL")
        h.shows(h.ctx.getString(R.string.vm_lag_line, name, 1500L))
    }

    @Test
    fun typingSaysWhoIsTyping() {
        val h = inChannel("echo-message message-tags", "bob")
        h.type("/typing")
        h.shows(h.ctx.getString(R.string.speech_typing_none))
        h.hear("@+typing=active :bob!b@h TAGMSG #c")
        h.waitFor { "bob" in h.vm.state.value.buffers[h.vm.bufKey(h.netId, "#c")]!!.typingNicks }
        h.type("/typing")
        h.shows(h.ctx.getString(R.string.speech_typing, "bob"))
    }

    @Test
    fun spellSpellsAWordOrTheLastToSpeak() {
        val h = inChannel("echo-message", "Zoe_9")
        h.type("/spell")
        h.shows(h.ctx.getString(R.string.speech_nothing))
        h.type("/spell abc")
        h.reads("a b c")
        h.hear(":Zoe_9!z@h PRIVMSG #c :hi")
        h.newSpeech()
        h.type("/spell")
        h.reads("Z o e _ 9")
    }
}
