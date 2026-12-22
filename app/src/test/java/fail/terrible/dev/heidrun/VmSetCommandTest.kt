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
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** /set, /toggle and /chanset: settings read and changed by name, and bad values refused. */
class VmSetCommandTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "*server*") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.saidLine(text: String, where: String = "*server*") = lines(where).any { it == text }
    private fun VmHarness.said(text: String, where: String = "*server*") = lines(where).any { text in it }
    private val VmHarness.settings get() = vm.state.value.settings

    @Test
    fun setTurnsASwitchOnAndToggleFlipsIt() {
        val h = app()
        h.type("/set smart_filter on")
        h.waitFor { h.saidLine("smart_filter = ON") }
        h.waitFor { h.settings.smartFilter }
        h.type("/toggle smart_filter")
        h.waitFor { h.saidLine("smart_filter = OFF") }
        h.waitFor { !h.settings.smartFilter }
        // Any spelling of the name: dashes, no underscores, capitals.
        h.type("/set Smart-Filter yes")
        h.waitFor { h.settings.smartFilter }
    }

    @Test
    fun aValueTheSettingCantTakeIsRefused() {
        val h = app()
        h.type("/set smart_filter maybe")
        h.waitFor { h.said("maybe") }
        assertFalse(h.settings.smartFilter)
        h.type("/set smart_filter_minutes lots")
        h.waitFor { h.said("lots") }
        assertEquals(10, h.settings.smartFilterMinutes)
        h.type("/toggle smart_filter_minutes")
        h.waitFor { h.lines("*server*").count { "smart_filter_minutes" in it } >= 2 }
        assertEquals(10, h.settings.smartFilterMinutes)
    }

    @Test
    fun numbersAndDefaults() {
        val h = app()
        h.type("/set smart_filter_minutes 5")
        h.waitFor { h.settings.smartFilterMinutes == 5 }
        h.type("/set smart_filter_minutes")
        h.waitFor { h.saidLine("smart_filter_minutes = 5") }
        h.type("/set -default smart_filter_minutes")
        h.waitFor { h.settings.smartFilterMinutes == 10 }
    }

    /** Sound flood protection's two times, in milliseconds, by their saved names. */
    @Test
    fun theTimesBetweenSoundsAreSetInMilliseconds() {
        val h = app()
        h.type("/set sound_flood 500")
        h.waitFor { h.settings.sounds.soundGapMs == 500L }
        h.waitFor { SoundGate.shared.settings.soundGapMs == 500L }
        h.type("/set alert_flood 0")
        h.waitFor { h.settings.sounds.alertGapMs == 0L }
        // More than 5 seconds is refused.
        h.type("/set sound_flood 9000")
        h.waitFor { h.said("9000") }
        assertEquals(500L, h.settings.sounds.soundGapMs)
        h.type("/set -default alert_flood")
        h.waitFor { h.settings.sounds.alertGapMs == 250L }
    }

    @Test
    fun textInCapitalsDoesntMakeTheNextInCapitals() {
        val h = app()
        h.type("/set part_message BRB")
        h.waitFor { h.settings.partMessage == "BRB" }
        h.type("/set part_message See you later")
        h.waitFor { h.saidLine("part_message = See you later") || h.said("SEE_YOU_LATER") }
        assertEquals("See you later", h.settings.partMessage)
    }

    @Test
    fun aChoiceTakesAnyCase() {
        val h = app()
        h.type("/set time_format h24")
        h.waitFor { h.settings.timeFormat == TimeFormat.H24 }
        h.type("/set time_format nonsense")
        h.waitFor { h.said("nonsense") }
        assertEquals(TimeFormat.H24, h.settings.timeFormat)
    }

    @Test
    fun partOfANameListsTheMatchesAndAnUnknownOneSaysSo() {
        val h = app()
        h.type("/set smart_filter_min")
        h.waitFor { h.saidLine("smart_filter_minutes = 10") }
        h.type("/set no_such_setting_here")
        h.waitFor { h.said("no_such_setting_here") }
        // Part of a name with a value changes nothing.
        h.type("/set smart_fil on")
        h.waitFor { h.said("smart_fil") }
        assertFalse(h.settings.smartFilter)
    }

    @Test
    fun setOnItsOwnListsEverySettingButBookkeeping() {
        val h = app()
        h.type("/set")
        h.waitFor { h.saidLine("smart_filter = OFF") }
        assertTrue(h.lines("*server*").none { it.startsWith("welcome_completed") || it.startsWith("log_folder_uri") })
    }

    @Test
    fun chansetChangesOneConversation() {
        val h = app()
        h.join("#c", "me", "bob")
        h.join("#d", "me", "bob")
        val c = h.vm.bufKey(h.netId, "#c")
        h.type("/chanset speech mentions", "#c")
        h.waitFor { h.vm.channelPrefsFor(c).speech == ChannelSpeech.MENTIONS }
        h.type("/chanset pin on", "#c")
        h.waitFor { h.vm.channelPrefsFor(c).pinned }
        h.type("/chanset mute yes", "#c")
        h.waitFor { h.vm.channelPrefsFor(c).muted }
        // The other channel keeps its own.
        val d = h.vm.bufKey(h.netId, "#d")
        assertEquals(null, h.vm.channelPrefsFor(d).speech)
        assertFalse(h.vm.channelPrefsFor(d).pinned)
        h.type("/chanset speech loud", "#c")
        h.waitFor { h.said("loud", "#c") }
        assertEquals(ChannelSpeech.MENTIONS, h.vm.channelPrefsFor(c).speech)
        h.type("/chanset speech default", "#c")
        h.waitFor { h.vm.channelPrefsFor(c).speech == null }
    }

    @Test
    fun chansetHighlightAloneShowsTheWords() {
        val h = app()
        h.join("#c", "me", "bob")
        val c = h.vm.bufKey(h.netId, "#c")
        h.type("/chanset highlight apple pear", "#c")
        h.waitFor { h.vm.channelPrefsFor(c).highlightWords == listOf("apple", "pear") }
        h.type("/chanset highlight", "#c")
        h.waitFor { h.lines("#c").count { it == "highlight = apple pear" } == 2 }
        assertEquals(listOf("apple", "pear"), h.vm.channelPrefsFor(c).highlightWords)
        // Default is none of its own.
        h.type("/chanset highlight default", "#c")
        h.waitFor { h.vm.channelPrefsFor(c).highlightWords.isEmpty() }
    }

    @Test
    fun aNumberTooBigIsRefusedRatherThanWrappedRound() {
        val h = app()
        val before = h.vm.state.value.settings.maxScrollbackLines
        // 2^32 + 100: wrapped round, it would be 100.
        h.type("/set max_scrollback_lines 4294967396")
        h.waitFor { h.said("4294967396") }
        assertEquals(before, h.vm.state.value.settings.maxScrollbackLines)
    }

    @Test
    fun whatIsntAFiniteNumberIsRefused() {
        val h = app()
        // Each is a number to Kotlin, and none can be saved: the last is too big for the setting.
        for (bad in listOf("NaN", "Infinity", "-Infinity", "1e999", "1e39")) {
            val refusals = h.lines("*server*").count { bad in it && "font_scale" in it }
            h.type("/set font_scale $bad")
            h.waitFor { h.lines("*server*").count { bad in it && "font_scale" in it } > refusals }
            assertEquals(1.0f, h.settings.fontScale)
        }
        h.type("/set speech_rate NaN")
        h.waitFor { h.said("speech_rate") }
        assertEquals(1.0f, h.settings.speech.rate)
        // Heidrun is still running, and takes the next one.
        h.type("/set font_scale 1.5")
        h.waitFor { h.settings.fontScale == 1.5f }
    }

    @Test
    fun aDecimalIsTakenAndShownAsTyped() {
        val h = app()
        // Each is held as a float, which read back as 1.100000023841858 and was refused for it.
        h.type("/set font_scale 1.1")
        h.waitFor { h.saidLine("font_scale = 1.1") }
        assertEquals(1.1f, h.settings.fontScale)
        h.type("/set speech_rate 1.3")
        h.waitFor { h.saidLine("speech_rate = 1.3") }
        assertEquals(1.3f, h.settings.speech.rate)
        h.type("/set app_sound_volume 0.70")
        h.waitFor { h.saidLine("app_sound_volume = 0.7") }
        assertEquals(0.7f, h.settings.appSoundVolume)
        // And listed the same way.
        h.type("/set chat_line_spacing")
        h.waitFor { h.saidLine("chat_line_spacing = 0.15") }
        h.type("/set font_scale")
        h.waitFor { h.lines("*server*").count { it == "font_scale = 1.1" } == 2 }
    }

    @Test
    fun aNumberOutsideWhatTheSettingAllowsIsRefused() {
        val h = app()
        val before = h.settings
        // Each was answered as set, and shown in Settings, while the nearest allowed was used.
        val outside = listOf(
            "font_scale" to "5", "font_scale" to "0.5",
            "chat_font_line_height" to "0.5", "chat_font_line_height" to "2.5",
            "chat_line_spacing" to "-1",
            "nicklist_font_offset" to "-4", "nicklist_font_offset" to "5",
            "auto_reconnect_delay_sec" to "4", "auto_reconnect_delay_sec" to "601",
            "max_scrollback_lines" to "50", "max_scrollback_lines" to "5001",
            "irc_history_limit" to "-1", "irc_history_limit" to "501",
            "history_days" to "-1", "history_days" to "3651",
            "history_event_days" to "-1", "history_event_days" to "3651",
            "history_max_mb" to "-1", "history_max_mb" to "100001",
            "dcc_incoming_port_min" to "0", "dcc_incoming_port_min" to "65536",
            "dcc_incoming_port_max" to "0", "dcc_incoming_port_max" to "65536",
            "np_announce_after_sec" to "-1", "np_announce_every_min" to "-1",
        )
        // A refusal names the value and the setting; an answer that it's set has "=" in it.
        fun refusals(name: String, bad: String) = h.lines("*server*").count { bad in it && name in it && "=" !in it }
        for ((name, bad) in outside) {
            val sofar = refusals(name, bad)
            h.type("/set $name $bad")
            h.waitFor { refusals(name, bad) > sofar }
        }
        assertEquals(before, h.settings)
        // Each end of what's allowed is taken.
        val ends = listOf(
            "font_scale" to "0.6", "font_scale" to "2.0",
            "chat_font_line_height" to "0.9", "chat_font_line_height" to "2.0",
            "chat_line_spacing" to "0.0",
            "nicklist_font_offset" to "-3", "nicklist_font_offset" to "4",
            "auto_reconnect_delay_sec" to "5", "auto_reconnect_delay_sec" to "600",
            "max_scrollback_lines" to "100", "max_scrollback_lines" to "5000",
            "irc_history_limit" to "0", "irc_history_limit" to "500",
            "history_days" to "0", "history_days" to "3650",
            "history_event_days" to "0", "history_event_days" to "3650",
            "history_max_mb" to "0", "history_max_mb" to "100000",
            "dcc_incoming_port_min" to "1", "dcc_incoming_port_min" to "65535",
            "dcc_incoming_port_max" to "1", "dcc_incoming_port_max" to "65535",
            "np_announce_after_sec" to "0", "np_announce_every_min" to "0",
        )
        for ((name, ok) in ends) {
            h.type("/set $name $ok")
            h.waitFor { h.saidLine("$name = $ok") }
        }
        assertEquals(2.0f, h.settings.fontScale)
        assertEquals(5000, h.settings.maxScrollbackLines)
    }

    @Test
    fun logsAreKeptForAYearAtMostSoMoreIsRefused() {
        val h = app()
        // 730 was taken and shown, while logs older than 365 days were deleted.
        h.type("/set retention_days 730")
        h.waitFor { h.lines("*server*").any { "730" in it && "retention_days" in it && "=" !in it } }
        assertEquals(14, h.settings.retentionDays)
        h.type("/set retention_days -1")
        h.waitFor { h.lines("*server*").any { "-1" in it && "retention_days" in it && "=" !in it } }
        assertEquals(14, h.settings.retentionDays)
        h.type("/set retention_days 365")
        h.waitFor { h.saidLine("retention_days = 365") }
        assertEquals(365, h.settings.retentionDays)
        // 0 keeps them for ever.
        h.type("/set retention_days 0")
        h.waitFor { h.saidLine("retention_days = 0") }
        assertEquals(0, h.settings.retentionDays)
    }

    @Test
    fun chansetMuteForAWhile() {
        val h = app()
        h.join("#c", "me")
        val c = h.vm.bufKey(h.netId, "#c")
        val before = System.currentTimeMillis()
        h.type("/chanset mute 2h", "#c")
        h.waitFor { (h.vm.channelPrefsFor(c).mutedUntilMs ?: 0L) > before }
        val until = h.vm.channelPrefsFor(c).mutedUntilMs!!
        assertTrue("until $until", until - before in (2 * 3600_000L - 60_000)..(2 * 3600_000L + 60_000))
    }

    @Test
    fun aSettingChangedQuicklyNeverGoesBack() {
        val h = app()
        // Each change waits to be saved; one read back from an earlier save mustn't undo a later one.
        for (i in 1..20) h.vm.updateSettings { copy(awayMessagesOnce = i % 2 == 0) }
        h.waitFor {
            assertEquals(true, h.vm.state.value.settings.awayMessagesOnce)
            h.vm.settingsWritesPending.get() == 0
        }
        h.suspending { h.repo.settingsFlow.first { it.awayMessagesOnce } }
        assertTrue(h.vm.state.value.settings.awayMessagesOnce)
    }

    @Test
    fun aConversationsSettingChangedQuicklyNeverGoesBack() {
        val h = app()
        h.join("#c", "me")
        val c = h.vm.bufKey(h.netId, "#c")
        for (i in 1..20) h.vm.setChannelPrefs(c, h.vm.channelPrefsFor(c).copy(muted = i % 2 == 1))
        // Unmuted last: it mustn't show muted again while the earlier ones are saved.
        val until = System.currentTimeMillis() + 1500
        h.waitFor {
            assertFalse(h.vm.channelPrefsFor(c).muted)
            System.currentTimeMillis() > until
        }
    }

    @Test
    fun aSettingChangedBeforeTheSavedOnesAreReadIsntUndoneByThem() {
        val h = app()
        h.join("#quiet", "me")
        val q = h.vm.bufKey(h.netId, "#quiet")
        // As when Heidrun starts slowly: the saved settings are read in after a change is made.
        h.vm.channelPrefsLoaded = false
        h.vm.setChannelPrefs(q, h.vm.channelPrefsFor(q).copy(log = false))
        h.vm.channelPrefsRead(emptyMap())
        assertEquals(false, h.vm.channelPrefsFor(q).log)
        // Once it's saved, what's saved is read in, with it.
        h.waitFor { h.vm.channelPrefsWritesPending.get() == 0 }
        h.waitFor { h.vm.channelPrefsFor(q).log == false }
    }

    @Test
    fun aSettingSavedWhileAnotherIsBeingSavedIsReadInOnceBothAre() {
        val h = app()
        // As when Heidrun starts: a change is being saved, and what's saved changes meanwhile.
        h.vm.settingsWritesPending.incrementAndGet()
        h.suspending { h.repo.updateSettings { it.copy(nowPlayingEnabled = true) } }
        val readIn = System.currentTimeMillis() + 300
        h.waitFor { System.currentTimeMillis() > readIn }
        assertEquals(false, h.vm.state.value.settings.nowPlayingEnabled)
        // Once the change is saved, what's saved is read in, with the other.
        h.suspending { h.vm.settingsWriteDone() }
        h.waitFor { h.vm.state.value.settings.nowPlayingEnabled }
    }
}
