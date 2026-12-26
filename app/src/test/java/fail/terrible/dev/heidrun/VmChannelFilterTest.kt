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

import fail.terrible.dev.heidrun.data.ChannelPrefs
import fail.terrible.dev.heidrun.data.ChannelPrefsCodec
import fail.terrible.dev.heidrun.push.HexPushService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import org.unifiedpush.android.connector.data.PushMessage

/** /filter here and Channel settings: patterns that hide others' messages in one channel only. */
class VmChannelFilterTest : VmTest() {

    private val iso = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(java.time.ZoneOffset.UTC)

    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.str(id: Int, vararg a: Any) = ctx.getString(id, *a)
    private fun VmHarness.key(name: String) = vm.bufKey(netId, name)
    private fun VmHarness.filters(name: String) = vm.channelPrefsFor(key(name)).lineFilters
    private fun VmHarness.last(where: String = "#c") = lines(where).last()

    /** In #c and #d, with [patterns] hidden in #c. */
    private fun filtered(vararg patterns: String, caps: String = "echo-message", settings: UiSettings.() -> UiSettings = { this }): VmHarness {
        val h = app(caps = caps, settings = settings)
        h.join("#c", "bot", "alice")
        h.join("#d", "bot")
        h.vm.setChannelPrefs(h.key("#c"), ChannelPrefs(lineFilters = patterns.toList()))
        return h
    }

    @Test
    fun theCommandAddsListsRemovesAndClearsThisChannelsPatterns() {
        val h = filtered()
        h.type("/filter here")
        h.waitFor { h.last() == "*** " + h.str(R.string.vm_filter_here_none) }
        h.type("/filter here *XDCC*  offer*")
        h.waitFor { h.last() == "*** " + h.str(R.string.vm_filter_here_added, "*XDCC*  offer*") }
        h.type("/filter HERE /msg bot")
        h.waitFor { h.filters("#c") == listOf("*XDCC*  offer*", "/msg bot") }
        // Once, however often it's added.
        h.type("/filter here /msg bot")
        h.type("/filter here")
        h.waitFor { h.last() == "*** " + h.str(R.string.vm_filter_here_list, "*XDCC*  offer*, /msg bot") }
        h.type("/filter here -nothing like it")
        h.waitFor { h.last() == "*** " + h.str(R.string.vm_filter_here_not_there, "nothing like it") }
        h.type("/filter here -/msg bot")
        h.waitFor { h.last() == "*** " + h.str(R.string.vm_filter_here_removed, "/msg bot") }
        assertEquals(listOf("*XDCC*  offer*"), h.filters("#c"))
        // Only here: not in another channel, nor everywhere.
        assertEquals(emptyList<String>(), h.filters("#d"))
        assertEquals(emptyList<String>(), h.vm.state.value.settings.lineFilters)
        h.type("/filter here clear")
        h.waitFor { h.last() == "*** " + h.str(R.string.vm_filter_here_cleared) }
        assertEquals(emptyList<String>(), h.filters("#c"))
    }

    @Test
    fun plainFilterStillGoesEverywhereAndListsThisChannelsToo() {
        val h = filtered("*xdcc*")
        h.type("/filter")
        h.waitFor { h.last() == "*** " + h.str(R.string.vm_filter_here_list, "*xdcc*") }
        h.type("/filter *here*")
        h.waitFor { h.vm.state.value.settings.lineFilters == listOf("*here*") }
        h.type("/filter heretic")
        h.waitFor { h.vm.state.value.settings.lineFilters == listOf("*here*", "heretic") }
        h.type("/filter")
        h.waitFor { h.last() == "*** " + h.str(R.string.vm_filter_here_list, "*xdcc*") }
        assertTrue(h.lines("#c").any { it == "*** " + h.str(R.string.vm_filter_list, "*here*, heretic") })
        // Nowhere of its own: as before.
        val n = h.lines("#d").size
        h.type("/filter", "#d")
        h.waitFor { h.lines("#d").size > n }
        assertEquals("*** " + h.str(R.string.vm_filter_list, "*here*, heretic"), h.last("#d"))
        assertEquals(n + 1, h.lines("#d").size)
    }

    @Test
    fun onlyChannelsHaveFiltersOfTheirOwn() {
        val h = filtered()
        h.hear(":alice!a@h PRIVMSG me :hi")
        h.type("/filter here buy", "alice")
        h.waitFor { h.last("alice") == "*** " + h.str(R.string.vm_filter_here_channels) }
        h.type("/filter here buy", "*server*")
        h.waitFor { h.lines("*server*").any { it == "*** " + h.str(R.string.vm_filter_here_channels) } }
        // Kept from elsewhere, as in a restored backup, it still hides nothing in a private conversation.
        h.vm.setChannelPrefs(h.key("alice"), ChannelPrefs(lineFilters = listOf("*buy*")))
        h.hear(":alice!a@h PRIVMSG me :buy milk")
        assertTrue(h.lines("alice").any { it == "buy milk" })
    }

    @Test
    fun aMatchingLineLeavesNoTraceInItsChannelAndShowsInOthers() {
        val h = filtered("*xdcc*") {
            copy(appSoundsEnabled = true, readMessagesAloud = true, loggingEnabled = true, announceOtherConversations = true)
        }
        // Every message in #c notifies, is read, and is unread while #d is on screen.
        h.vm.setChannelPrefs(h.key("#c"), ChannelPrefs(lineFilters = listOf("*xdcc*"), notifyAll = true, speech = fail.terrible.dev.heidrun.data.ChannelSpeech.ALL))
        h.look("#d")
        h.background()
        h.newSpeech(); h.clearSounds()
        val unread = h.buffer("#c")!!.unread
        h.hear(":bot!b@h PRIVMSG #c :get \u0002XDCC\u0002 pack 1")
        h.hear(":bot!b@h PRIVMSG #c :\u0001ACTION offers xdcc pack 2\u0001")
        assertTrue(h.lines("#c").toString(), h.lines("#c").none { "pack" in it })
        assertEquals(unread, h.buffer("#c")!!.unread)
        assertTrue(h.notifications().toString(), h.notifications().none { "pack" in it })
        assertTrue(h.newSpeech().none { "pack" in it })
        assertFalse(AppSound.entries.any { h.played(it) })
        // Logged is what comes after, so what was hidden would have been written before it.
        h.hear(":alice!a@h PRIVMSG #c :a real message")
        h.hear(":bot!b@h PRIVMSG #d :xdcc pack 3")
        val log = h.logged("#c")
        assertTrue(log.toString(), log.any { "a real message" in it } && log.none { "pack" in it })
        assertEquals(unread + 1, h.buffer("#c")!!.unread)
        assertTrue(h.notifications().any { "a real message" in it })
        assertTrue(h.lines("#d").any { "pack 3" in it })
    }

    @Test
    fun aMentionIsAlwaysShownAndSoAreYourOwnLines() {
        val h = filtered(caps = "echo-message message-tags") { copy(extraHighlightWords = listOf("pizza")) }
        h.vm.setChannelPrefs(h.key("#c"), ChannelPrefs(lineFilters = listOf("*pack*"), highlightWords = listOf("comet")))
        h.hear(":bot!b@h PRIVMSG #c :me: pack for you")
        h.hear(":bot!b@h PRIVMSG #c :pizza pack")
        h.hear(":bot!b@h PRIVMSG #c :comet pack")
        h.hear("@msgid=mine :me!u@h PRIVMSG #c :my own pack")
        h.hear("@+draft/reply=mine :bot!b@h PRIVMSG #c :a pack in reply")
        // Not a mention: the nick within another word.
        h.hear(":bot!b@h PRIVMSG #c :some pack")
        val shown = h.lines("#c").filter { "pack" in it }
        assertEquals(listOf("me: pack for you", "pizza pack", "comet pack", "my own pack", "a pack in reply"), shown)
        // Heidrun's own lines, and notices, as with /filter everywhere.
        h.type("/echo a pack from Heidrun")
        h.waitFor { h.lines("#c").any { "a pack from Heidrun" in it } }
    }

    @Test
    fun historyAndPlaybackAreFilteredWhetherOrNotTheyCountAsUnread() {
        for (counts in listOf(false, true)) {
            val h = filtered("*xdcc*", caps = "batch server-time message-tags znc.in/playback draft/chathistory") { copy(ircHistoryCountsAsUnread = counts) }
            for (type in listOf("znc.in/playback", "chathistory")) {
                h.server.send(":srv BATCH +$type $type #c")
                val t = { ago: Long -> iso.format(java.time.Instant.now().minusSeconds(ago)) }
                h.server.send("@batch=$type;time=${t(60)};msgid=$type-1 :bot!b@h PRIVMSG #c :$type xdcc advert")
                h.server.send("@batch=$type;time=${t(59)};msgid=$type-2 :alice!a@h PRIVMSG #c :$type hello")
                h.server.send("@batch=$type;time=${t(58)};msgid=$type-3 :bot!b@h PRIVMSG #c :$type me: your xdcc")
                h.server.send("@batch=$type;time=${t(57)};msgid=$type-4 :me!u@h PRIVMSG #c :$type my xdcc")
                h.hear(":srv BATCH -$type")
                h.waitFor { h.lines("#c").any { it == "$type hello" } }
            }
            val shown = h.lines("#c")
            assertTrue(shown.toString(), shown.none { "advert" in it })
            for (type in listOf("znc.in/playback", "chathistory")) {
                assertTrue(shown.toString(), "$type me: your xdcc" in shown && "$type my xdcc" in shown)
            }
        }
    }

    @Test
    fun linesAlreadyShownStayAndHiddenOnesDontComeBack() {
        val h = filtered()
        h.hear(":bot!b@h PRIVMSG #c :xdcc one")
        h.type("/filter here xdcc")
        h.waitFor { h.filters("#c").isNotEmpty() }
        h.hear(":bot!b@h PRIVMSG #c :xdcc two")
        h.type("/filter here clear")
        h.waitFor { h.filters("#c").isEmpty() }
        h.hear(":bot!b@h PRIVMSG #c :xdcc three")
        assertEquals(listOf("xdcc one", "xdcc three"), h.lines("#c").filter { it.startsWith("xdcc") })
    }

    @Test
    fun theSameChannelNameOnAnotherNetworkHasItsOwn() {
        val h = filtered("*xdcc*")
        val other = "other::#c"
        h.vm.append(other, "bot", "xdcc there", fromServer = true)
        h.vm.append(h.key("#c"), "bot", "xdcc here", fromServer = true)
        assertTrue(h.vm.state.value.buffers[other]!!.messages.any { it.text == "xdcc there" })
        assertTrue(h.lines("#c").none { it == "xdcc here" })
        assertEquals(emptyList<String>(), h.vm.channelPrefsFor(other).lineFilters)
    }

    @Test
    fun aDroppedConnectionIsSaidThereWhateverTheFilter() {
        val h = filtered("*")
        h.vm.append(h.key("#c"), "ERROR", "Closing link", isConnAlert = true)
        assertTrue(h.lines("#c").any { it == "Closing link" })
    }

    @Test
    fun thePatternsAreSavedAndReadBackAndOlderSettingsHaveNone() {
        val saved = ChannelPrefsCodec.encode(mapOf("net::#c" to ChannelPrefs(lineFilters = listOf("*a, b*", "Buy \"now\""))))
        assertEquals(listOf("*a, b*", "Buy \"now\""), ChannelPrefsCodec.decode(saved)["net::#c"]!!.lineFilters)
        assertFalse(ChannelPrefs(lineFilters = listOf("x")).isDefault)
        // From before there were any: none, and nothing else changes.
        val before = ChannelPrefsCodec.decode("""{"net::#c":{"muted":true,"highlightWords":["comet"]}}""")["net::#c"]!!
        assertEquals(ChannelPrefs(muted = true, highlightWords = listOf("comet")), before)
        assertFalse("lineFilters" in ChannelPrefsCodec.encode(mapOf("net::#c" to before)))
    }

    /** [line] as the server would push it, with the app's view model there or not. */
    private fun VmHarness.pushed(line: String, running: Boolean = true) {
        val f = HeidrunApp::class.java.getDeclaredField("ircViewModelDelegate")
        f.isAccessible = true
        f.set(ctx as HeidrunApp, if (running) lazyOf(vm) else lazy<IrcViewModel> { error("not running") })
        Robolectric.buildService(HexPushService::class.java).create().get()
            .onMessage(PushMessage(line.toByteArray(), true), "default")
    }

    @Test
    fun aPushForAHiddenLineDoesntNotifyWhetherOrNotHeidrunIsRunning() {
        val h = filtered(caps = "message-tags")
        h.vm.setChannelPrefs(h.key("#c"), ChannelPrefs(lineFilters = listOf("*pack*"), highlightWords = listOf("comet"), notifyAll = true))
        h.hear("@msgid=mine :me!u@h PRIVMSG #c :my own line")
        h.background()
        for (running in listOf(true, false)) {
            val n = if (running) "a" else "b"
            h.pushed(":bot!b@h PRIVMSG #c :$n hidden pack", running)
            h.pushed(":bot!b@h PRIVMSG #c :\u0001ACTION $n waves a hidden pack\u0001", running)
            h.pushed(":bot!b@h PRIVMSG #c :me: $n nick pack", running)
            h.pushed(":bot!b@h PRIVMSG #c :$n comet pack", running)
            h.pushed("@+draft/reply=mine :bot!b@h PRIVMSG #c :$n reply pack", running)
            h.pushed(":bot!b@h PRIVMSG #d :$n elsewhere pack", running)
            val all = h.notifications().joinToString("\n")
            assertFalse(all, "$n hidden" in all || "$n waves" in all)
            for (t in listOf("nick", "comet", "reply", "elsewhere")) assertTrue("$t in $all", "$n $t pack" in all)
        }
    }

    @Test
    fun aPushKnowsTheNickYouHaveNow() {
        val h = filtered("*pack*", caps = "message-tags")
        // The filter saved and read back first, as that tells push afresh too.
        h.waitFor { h.vm.channelPrefsWritesPending.get() == 0 }
        Thread.sleep(300)
        h.hear(":alice!a@h PRIVMSG #c :settled")
        h.hear(":me!u@h NICK :newme")
        h.background()
        h.pushed(":bot!b@h PRIVMSG #c :newme: pack", running = false)
        assertTrue(h.notifications().any { "newme: pack" in it })
    }
}
