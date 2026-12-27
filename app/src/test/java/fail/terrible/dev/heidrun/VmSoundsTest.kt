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
import org.robolectric.Shadows.shadowOf

/** Which sound each event plays, and the switches that keep them quiet. */
class VmSoundsTest : VmTest() {
    private fun soundsOn() = app { copy(appSoundsEnabled = true) }

    @Test
    fun aMessageInViewSoundsAsAMessage() {
        val h = soundsOn()
        h.join("#c", "alice")
        h.look("#c")
        h.clearSounds()
        h.hear(":alice!a@h PRIVMSG #c :hi")
        assertTrue(h.played(AppSound.MESSAGE))
    }

    @Test
    fun someoneElsesKickAndYoursSoundDifferently() {
        val h = soundsOn()
        h.join("#c", "alice", "bob", "carol")
        h.look("#c")
        h.clearSounds()
        h.hear(":alice!a@h KICK #c bob :bye")
        assertTrue(h.played(AppSound.KICK))
        assertFalse(h.played(AppSound.OWN_KICK))
        h.clearSounds()
        h.hear(":me!u@h KICK #c carol :out")
        assertTrue(h.played(AppSound.OWN_KICK))
        assertFalse(h.played(AppSound.KICK))
    }

    @Test
    fun aSoundSwitchedOffDoesntPlay() {
        val h = app { copy(appSoundsEnabled = true, appSoundsOff = setOf(AppSound.KICK.toggle)) }
        h.join("#c", "alice", "bob")
        h.look("#c")
        h.clearSounds()
        h.hear(":alice!a@h KICK #c bob")
        assertFalse(h.played(AppSound.KICK))
    }

    @Test
    fun wallopsSoundOnceSwitchedOn() {
        // Off to start with, as a sound added since 1.9.7.
        val h = soundsOn()
        h.hear(":oper!o@h WALLOPS :rehashing")
        assertFalse(h.played(AppSound.WALLOPS))
        h.vm.updateSettings { copy(appSoundsOff = appSoundsOff - AppSound.WALLOPS.toggle) }
        h.hear(":oper!o@h WALLOPS :rehashing again")
        assertTrue(h.played(AppSound.WALLOPS))
    }

    @Test
    fun aFailedConnectSoundsOnceNotForEachRetry() {
        val h = app { copy(appSoundsEnabled = true, appSoundsOff = emptySet(), autoReconnectEnabled = false) }
        h.vm.handleEvent(h.netId, IrcEvent.Disconnected("Read timed out", DisconnectCode.READ_TIMEOUT))
        assertTrue(h.played(AppSound.DISCONNECTED))
        assertFalse(h.played(AppSound.CONNECT_FAILED))
        h.vm.handleEvent(h.netId, IrcEvent.Disconnected("Connection refused", DisconnectCode.HOST_UNREACHABLE))
        assertTrue(h.played(AppSound.CONNECT_FAILED))
        h.clearSounds()
        // Past the 250 ms a sound waits before it plays again.
        h.pastTheSoundGap()
        h.vm.handleEvent(h.netId, IrcEvent.Disconnected("Connection refused", DisconnectCode.HOST_UNREACHABLE))
        assertFalse(h.played(AppSound.CONNECT_FAILED))
    }

    /** A server that takes the connection and then refuses the login: the connect failed. */
    @Test
    fun aConnectionTurnedAwayBeforeTheWelcomeSoundsAsAFailedConnect() {
        val h = app(welcome = emptyList(), registers = false) {
            copy(appSoundsEnabled = true, appSoundsOff = emptySet(), autoReconnectEnabled = false)
        }
        h.waitFor { h.server.pending().any { it.startsWith("USER ") } }
        h.server.send("ERROR :Closing Link: me (Server is full)")
        h.server.drop()
        h.waitFor { h.vm.state.value.connections[h.netId]?.let { !it.connected && !it.connecting } == true }
        h.waitFor { h.played(AppSound.CONNECT_FAILED) }
        assertFalse(h.played(AppSound.DISCONNECTED))
        assertFalse(h.played(AppSound.CONNECTED))
    }

    @Test
    fun someoneAwaySoundsAsTheirMessageIsShown() {
        val h = app { copy(appSoundsEnabled = true, appSoundsOff = emptySet()) }
        h.hear(":srv 301 me bob :gone fishing")
        assertTrue(h.played(AppSound.AWAY))
        h.clearSounds()
        h.pastTheSoundGap()
        // The same away message again isn't shown, so isn't heard.
        h.hear(":srv 301 me bob :gone fishing")
        assertFalse(h.played(AppSound.AWAY))
    }

    /** Every sound on, with #c, which bob and carol are in, on screen. */
    private fun awayApp(settings: UiSettings.() -> UiSettings = { this }): VmHarness {
        val h = app(caps = "echo-message away-notify") { copy(appSoundsEnabled = true, appSoundsOff = emptySet()).settings() }
        h.join("#c", "bob", "carol")
        h.join("#d", "dave")
        // The member lists, which say where a line about someone shows, are made as the names end.
        for (c in listOf("#c", "#d")) h.hear(":srv 366 me $c :End of /NAMES list.")
        h.look("#c")
        return h
    }

    private fun VmHarness.type(line: String) = vm.sendInput(line, vm.bufKey(netId, "#c"))

    private fun VmHarness.hearAfresh(line: String) {
        clearSounds()
        // Past the 250 ms a sound waits before it plays again.
        pastTheSoundGap()
        hear(line)
    }

    @Test
    fun someoneGoingAwayAndComingBackSounds() {
        val h = awayApp()
        h.hearAfresh(":bob!b@h AWAY :lunch")
        assertTrue(h.played(AppSound.GONE_AWAY))
        // A new away message isn't going away again.
        h.hearAfresh(":bob!b@h AWAY :long lunch")
        assertFalse(h.played(AppSound.GONE_AWAY))
        h.hearAfresh(":bob!b@h AWAY")
        assertTrue(h.played(AppSound.BACK))
        assertFalse(h.played(AppSound.GONE_AWAY))
        // Back already.
        h.hearAfresh(":bob!b@h AWAY")
        assertFalse(h.played(AppSound.BACK))
    }

    @Test
    fun awaySoundsStartOff() {
        val h = awayApp { copy(appSoundsOff = AppSound.OFF_AT_FIRST) }
        h.hearAfresh(":bob!b@h AWAY :lunch")
        assertFalse(h.played(AppSound.GONE_AWAY))
        h.hearAfresh(":bob!b@h AWAY")
        assertFalse(h.played(AppSound.BACK))
    }

    @Test
    fun someoneGoingAwayInAnotherBufferIsQuietUnlessOnYourNotifyList() {
        val h = awayApp()
        h.hearAfresh(":dave!d@h AWAY :lunch")
        assertFalse(h.played(AppSound.GONE_AWAY))
        h.vm.addToNotifyList(h.netId, "dave")
        h.waitFor { h.vm.isOnNotifyList(h.netId, "dave") }
        h.hearAfresh(":dave!d@h AWAY")
        assertTrue(h.played(AppSound.BACK))
    }

    @Test
    fun awayLinesHiddenAreHeardOnlyWithSoundsForHiddenEvents() {
        val h = awayApp { copy(hideAwayNotify = true) }
        h.hearAfresh(":bob!b@h AWAY :lunch")
        assertFalse(h.played(AppSound.GONE_AWAY))
        h.vm.updateSettings { copy(soundsForHiddenEvents = true) }
        h.hearAfresh(":bob!b@h AWAY")
        assertTrue(h.played(AppSound.BACK))
        assertFalse(h.lines("#c").any { "bob is back" in it })
    }

    @Test
    fun someoneIgnoredGoesAwayQuietly() {
        val h = awayApp()
        h.type("/ignore bob EVENTS")
        h.waitFor { h.vm.isIgnoredSender(h.netId, "bob", fail.terrible.dev.heidrun.data.IgnoreType.EVENTS) }
        h.hearAfresh(":bob!b@h AWAY :lunch")
        assertFalse(h.played(AppSound.GONE_AWAY))
    }

    @Test
    fun goingAwayYourselfAndComingBackSounds() {
        val h = awayApp()
        fun typed(command: String, sent: String) {
            h.clearSounds()
            h.pastTheSoundGap()
            h.type(command)
            h.sent { it == sent }
        }
        typed("/away lunch", "AWAY :lunch")
        h.waitFor { h.played(AppSound.OWN_AWAY) }
        assertFalse(h.played(AppSound.GONE_AWAY))
        typed("/away long lunch", "AWAY :long lunch")
        h.waitFor { h.vm.awayMessages[h.netId] == "long lunch" }
        assertFalse("still away", h.played(AppSound.OWN_AWAY))
        typed("/back", "AWAY")
        h.waitFor { h.played(AppSound.OWN_BACK) }
        typed("/back", "AWAY")
        h.hear(":srv NOTICE me :settled")
        assertFalse("back already", h.played(AppSound.OWN_BACK))
    }

    /** The sounds for what you do, and theirs for the same done by or to someone else. */
    private val ownDoings = AppSound.entries.filter { it.name.removePrefix("OWN_") in
        setOf("VOICE", "DEVOICE", "OP", "DEOP", "BAN", "UNBAN", "TOPIC", "INVITE", "NICK", "BANNED") }

    /** What [line] plays of [ownDoings], heard afresh. */
    private fun VmHarness.doings(line: String): List<AppSound> {
        hearAfresh(line)
        return ownDoings.filter { played(it) }
    }

    @Test
    fun givingAndTakingVoiceAndOpSounds() {
        val h = awayApp()
        assertEquals(listOf(AppSound.OWN_VOICE), h.doings(":me!u@h MODE #c +v bob"))
        assertEquals(listOf(AppSound.OWN_DEVOICE), h.doings(":me!u@h MODE #c -v bob"))
        assertEquals(listOf(AppSound.OWN_OP), h.doings(":me!u@h MODE #c +o bob"))
        assertEquals(listOf(AppSound.OWN_DEOP), h.doings(":me!u@h MODE #c -o bob"))
        // Several at once are one sound.
        assertEquals(listOf(AppSound.OWN_VOICE), h.doings(":me!u@h MODE #c +vv bob carol"))
        // Done by someone else, or by you in a buffer that isn't on screen, it's quiet.
        assertEquals(emptyList<AppSound>(), h.doings(":carol!c@h MODE #c +o bob"))
        assertEquals(emptyList<AppSound>(), h.doings(":me!u@h MODE #d +v dave"))
        // Your own status keeps its own sound, whoever changed it.
        assertEquals(listOf(AppSound.VOICE), h.doings(":carol!c@h MODE #c +v me"))
        assertEquals(listOf(AppSound.DEVOICE), h.doings(":me!u@h MODE #c -v me"))
    }

    @Test
    fun banningAndUnbanningSounds() {
        val h = awayApp()
        assertEquals(listOf(AppSound.OWN_BAN), h.doings(":me!u@h MODE #c +b *!*@bad"))
        assertEquals(listOf(AppSound.OWN_UNBAN), h.doings(":me!u@h MODE #c -b *!*@bad"))
        assertEquals(emptyList<AppSound>(), h.doings(":bob!b@h MODE #c +b *!*@bad"))
        // A change to the channel itself isn't one to a person.
        assertEquals(emptyList<AppSound>(), h.doings(":me!u@h MODE #c +m"))
    }

    @Test
    fun changingTheTopicYourselfSoundsWithItsLineHiddenToo() {
        val h = awayApp()
        assertEquals(listOf(AppSound.OWN_TOPIC), h.doings(":me!u@h TOPIC #c :mine"))
        assertEquals(listOf(AppSound.TOPIC), h.doings(":bob!b@h TOPIC #c :theirs"))
        h.vm.updateSettings { copy(hideTopicChanges = true) }
        assertEquals(listOf(AppSound.OWN_TOPIC), h.doings(":me!u@h TOPIC #c :mine again"))
        assertEquals(emptyList<AppSound>(), h.doings(":bob!b@h TOPIC #c :theirs again"))
    }

    @Test
    fun invitingSomeoneAndChangingYourNickSound() {
        val h = awayApp()
        assertEquals(listOf(AppSound.OWN_INVITE), h.doings(":srv 341 me dave #c"))
        assertEquals(listOf(AppSound.NICK), h.doings(":bob!b@h NICK bobby"))
        assertEquals(listOf(AppSound.OWN_NICK), h.doings(":me!u@h NICK myself"))
        // Known by the new nick, what you do next is still yours.
        assertEquals(listOf(AppSound.OWN_VOICE), h.doings(":myself!u@h MODE #c +v carol"))
    }

    @Test
    fun soundsForWhatYouDoStartOff() {
        val h = awayApp { copy(appSoundsOff = AppSound.OFF_AT_FIRST) }
        for (line in listOf("MODE #c +v bob", "MODE #c -v bob", "MODE #c +o bob", "MODE #c -o bob", "MODE #c +b *!*@x",
            "MODE #c -b *!*@x", "TOPIC #c :mine", "NICK myself")) assertEquals(line, emptyList<AppSound>(), h.doings(":me!u@h $line"))
        assertEquals(emptyList<AppSound>(), h.doings(":srv 341 myself dave #c"))
    }

    @Test
    fun aCtcpRequestSounds() {
        val h = app { copy(appSoundsEnabled = true, appSoundsOff = emptySet(), ctcpRepliesEnabled = true) }
        h.hear(":bob!b@h PRIVMSG me :\u0001VERSION\u0001")
        h.waitFor { h.played(AppSound.CTCP) }
        assertTrue(h.played(AppSound.CTCP))
    }

    @Test
    fun lagSoundsAsItGoesHighAndAsItsNormalAgain() {
        val h = app { copy(appSoundsEnabled = true, appSoundsOff = emptySet()) }
        fun lag(ms: Long) {
            h.clearSounds()
            // Past the 250 ms a sound waits before it plays again.
            h.pastTheSoundGap()
            h.vm.handleEvent(h.netId, IrcEvent.LagUpdated(ms))
        }
        lag(4_000)
        assertFalse(h.played(AppSound.LAG_HIGH))
        lag(6_000)
        assertTrue(h.played(AppSound.LAG_HIGH))
        lag(7_000)
        assertFalse("once", h.played(AppSound.LAG_HIGH))
        lag(3_000)
        assertFalse("not yet normal", h.played(AppSound.LAG_OK))
        lag(500)
        assertTrue(h.played(AppSound.LAG_OK))
        lag(400)
        assertFalse("once", h.played(AppSound.LAG_OK))
    }

    @Test
    fun withSoundsOffNothingPlays() {
        val h = app()
        h.join("#c", "alice")
        h.look("#c")
        h.clearSounds()
        h.hear(":alice!a@h PRIVMSG #c :hi")
        assertFalse(h.played(AppSound.MESSAGE))
    }

    private val hideAll: UiSettings.() -> UiSettings = {
        copy(appSoundsEnabled = true, hideJoins = true, hideParts = true, hideQuits = true, hideNickChanges = true, hideKicks = true)
    }

    /** A join, part, quit, nick change and kick in #c, which is on screen, each a moment apart. */
    private fun channelEvents(h: VmHarness) {
        h.hear(":dave!d@h JOIN #c")
        h.pastTheSoundGap()
        h.hear(":dave!d@h PART #c")
        h.pastTheSoundGap()
        h.hear(":alice!a@h QUIT :gone")
        h.pastTheSoundGap()
        h.hear(":bob!b@h NICK robert")
        h.pastTheSoundGap()
        h.hear(":robert!b@h KICK #c carol")
    }

    @Test
    fun hiddenEventsStayQuiet() {
        val h = app(settings = hideAll)
        h.join("#c", "alice", "bob", "carol")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.look("#c")
        h.clearSounds()
        channelEvents(h)
        for (s in listOf(AppSound.JOIN, AppSound.PART, AppSound.QUIT, AppSound.NICK, AppSound.KICK)) assertFalse(s.name, h.played(s))
    }

    @Test
    fun hiddenEventsSoundWhenAskedTo() {
        val h = app { hideAll().copy(soundsForHiddenEvents = true) }
        h.join("#c", "alice", "bob", "carol")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.look("#c")
        h.clearSounds()
        channelEvents(h)
        for (s in listOf(AppSound.JOIN, AppSound.PART, AppSound.QUIT, AppSound.NICK, AppSound.KICK)) assertTrue(s.name, h.played(s))
    }

    @Test
    fun aSmartFilteredJoinSoundsOnlyWhenAskedTo() {
        val h = app { copy(appSoundsEnabled = true, smartFilter = true) }
        h.join("#c", "alice")
        h.look("#c")
        h.clearSounds()
        h.hear(":dave!d@h JOIN #c")
        assertFalse(h.played(AppSound.JOIN))
        h.vm.updateSettings { copy(soundsForHiddenEvents = true) }
        h.pastTheSoundGap()
        h.hear(":erin!e@h JOIN #c")
        assertTrue(h.played(AppSound.JOIN))
    }

    @Test
    fun someoneIgnoredStaysQuietEvenSo() {
        val h = app { hideAll().copy(soundsForHiddenEvents = true) }
        h.join("#c", "alice")
        h.look("#c")
        h.vm.sendInput("/ignore dave EVENTS", serverKey(h.netId))
        h.clearSounds()
        h.hear(":dave!d@h JOIN #c")
        assertFalse(h.played(AppSound.JOIN))
    }

    @Test
    fun aNickChangeThatIsntShownStaysQuiet() {
        val h = app { copy(appSoundsEnabled = true, smartFilter = true) }
        h.join("#c", "alice", "bob")
        h.look("#c")
        // Ignored for events: no line, so no sound.
        h.vm.sendInput("/ignore alice EVENTS", serverKey(h.netId))
        h.clearSounds()
        h.hear(":alice!a@h NICK alicia")
        assertFalse(h.played(AppSound.NICK))
        // Held back by the smart filter, as bob hasn't spoken: no line yet, so no sound either.
        h.pastTheSoundGap()
        h.hear(":bob!b@h NICK robert")
        assertFalse(h.played(AppSound.NICK))
    }

    @Test
    fun aPrivateMessageInViewSoundsAsOneNotAsAMention() {
        val h = soundsOn()
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.look("bob")
        // The same sound plays at most every quarter of a second.
        h.pastTheSoundGap()
        h.clearSounds()
        h.hear(":bob!b@h PRIVMSG me :again")
        val played = AppSound.entries.filter { h.played(it) }
        assertTrue(played.toString(), AppSound.PRIVATE in played)
        assertFalse(played.toString(), AppSound.MENTION in played)
    }

    @Test
    fun aMessageInAnOpenBubbleSoundsThoughHeidrunIsntInFront() {
        val h = soundsOn()
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.waitFor { h.buffer("bob") != null }
        // bob's conversation is open as a bubble, over another app.
        h.vm.bubblesShowing.add(h.vm.bufKey(h.netId, "bob"))
        h.background()
        h.pastTheSoundGap()
        h.clearSounds()
        h.hear(":bob!b@h PRIVMSG me :again")
        assertTrue(h.played(AppSound.PRIVATE))
    }

    @Test
    fun aMentionElsewhereIsQuietWithItsSoundOffAndNotificationsOffWhileOpen() {
        // Sound for mentions and highlight words off: no sound, as there's none with a notification.
        val h = app { copy(appSoundsEnabled = true, notifyWhileOpen = false, playSoundOnHighlight = false) }
        h.join("#c", "alice")
        h.join("#d", "alice")
        h.look("#d")
        h.clearSounds()
        h.hear(":alice!a@h PRIVMSG #c :me: look")
        assertFalse(h.played(AppSound.MENTION))
        // Private messages have no such switch, and still sound.
        h.hear(":alice!a@h PRIVMSG me :psst")
        assertTrue(h.played(AppSound.PRIVATE))
    }

    /** The sound notes since [from], as the debug report has them: each sound and what became of it. */
    private fun VmHarness.soundNotes(from: Int = 0) = synchronized(vm.soundNotes) { vm.soundNotes.drop(from).map { "${it.text}: ${it.how}" } }

    @Test
    fun theSpacingIsAsSettingsHaveIt() {
        // As Settings are read, and as they change.
        val h = app { copy(sounds = sounds.copy(soundGapMs = 1_000)) }
        h.waitFor { SoundGate.shared.settings == SoundGateSettings(soundGapMs = 1_000) }
        h.vm.updateSettings { copy(sounds = sounds.copy(alertGapMs = 0, quietFloods = false, floodCount = 5, catchUp = CatchUpSound.NONE)) }
        h.waitFor {
            SoundGate.shared.settings == SoundGateSettings(soundGapMs = 1_000, alertGapMs = 0, quietFloods = false, floodCount = 5, catchUp = CatchUpSound.NONE)
        }
    }

    @Test
    fun aSoundTooSoonAfterAnotherIsHeldBackButYourOwnArent() {
        // Longer than the test takes, so nothing it does waits it out.
        val h = app { copy(appSoundsEnabled = true, sounds = sounds.copy(soundGapMs = SoundChoices.MAX_GAP_MS)) }
        h.join("#c", "alice")
        h.look("#c")
        h.clearSounds()
        h.hear(":alice!a@h PRIVMSG #c :one")
        assertTrue(h.played(AppSound.MESSAGE))
        h.clearSounds()
        val notes = h.soundNotes().size
        h.hear(":alice!a@h PRIVMSG #c :two")
        h.hear(":dave!d@h JOIN #c")
        assertFalse(h.played(AppSound.MESSAGE))
        assertFalse(h.played(AppSound.JOIN))
        assertTrue(h.soundNotes(notes).toString(), "MESSAGE: not played: too soon after another" in h.soundNotes(notes))
        // What you send still sounds, and so does a mention, which has its own gap.
        h.vm.sendInput("mine", h.vm.bufKey(h.netId, "#c"))
        h.waitFor { h.played(AppSound.OWN_MESSAGE) }
        h.hear(":alice!a@h PRIVMSG #c :me: look")
        assertTrue(h.played(AppSound.MENTION))
    }

    @Test
    fun aFloodOfMentionsGoesQuiet() {
        val h = soundsOn()
        h.join("#c", "alice")
        h.look("#c")
        h.clearSounds()
        val notes = h.soundNotes().size
        for (i in 1..9) {
            // Past the gap between them, well within ten seconds.
            h.pastTheSoundGap()
            h.clearSounds()
            h.hear(":alice!a@h PRIVMSG #c :me: look $i")
            assertTrue("mention $i", h.played(AppSound.MENTION) == (i <= 8))
        }
        assertTrue(h.soundNotes(notes).toString(), "MENTION: not played: a flood of alerts" in h.soundNotes(notes))
        // A three-second lull, and they sound again.
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(4))
        h.clearSounds()
        h.hear(":alice!a@h PRIVMSG #c :me: after the lull")
        assertTrue(h.played(AppSound.MENTION))
    }
}
