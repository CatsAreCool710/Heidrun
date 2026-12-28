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
import org.junit.Assert.assertTrue
import org.junit.Test

/** The commands other clients have: /help, /echo, /timer, /allchan, /describe, /onotice, /hilight, /filter, /window and more. */
class VmCommandsTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "*server*") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.said(text: String, where: String = "*server*") = lines(where).any { text in it }

    @Test
    fun helpListsAndExplains() {
        val h = app()
        h.type("/help")
        h.waitFor { h.said("Commands: ") }
        h.type("/help join")
        h.waitFor { h.said("/join") }
        h.type("/help nothing")
        h.waitFor { h.said("There's no /nothing") }
    }

    @Test
    fun sysinfoSafeLeavesOutThePartsThatRevealMore() {
        val h = app { copy(sysinfoEnabled = true, sysinfoParts = setOf("app", "timezone")) }
        val zone = h.vm.sysInfoPart("timezone")!!
        val app = h.vm.sysInfoPart("app")!!
        h.type("/sysinfo safe -show")
        h.waitFor { h.said(app) }
        assertTrue(h.lines("*server*").none { zone in it })
        h.type("/sysinfo -show")
        h.waitFor { h.said(zone) }
    }

    @Test
    fun privateAndPublicAddressesAreToldApart() {
        fun ip(s: String) = java.net.InetAddress.getByName(s)
        for (a in listOf("192.168.1.5", "10.0.0.2", "172.20.1.1", "100.70.3.4", "169.254.1.1", "fe80::1", "fd12:3456::1")) {
            assertTrue(a, isPrivateAddress(ip(a)))
        }
        for (a in listOf("8.8.8.8", "172.32.0.1", "100.128.0.1", "2001:db8::1", "2a00:1450:4001::1")) {
            assertTrue(a, !isPrivateAddress(ip(a)))
        }
    }

    @Test
    fun theDeviceNameIsSentOnlyWhenChosenAndNeverAsSafe() {
        val h = app { copy(sysinfoEnabled = true, sysinfoParts = setOf("app")) }
        android.provider.Settings.Global.putString(h.ctx.contentResolver, android.provider.Settings.Global.DEVICE_NAME, "Alex's phone")
        assertEquals("Device name: Alex's phone", h.vm.sysInfoPart("devicename"))
        // Among those that say who or where you are, apart from the merely revealing.
        assertEquals(setOf("timezone", "carrier", "privateaddresses", "publicaddresses", "dns", "devicename"),
            SYSINFO_PART_LIST.filter { it.veryRevealing }.map { it.key }.toSet())
        assertTrue(SYSINFO_PART_LIST.filter { it.veryRevealing }.all { it.revealing && !it.usual })
        h.type("/sysinfo -show")
        h.waitFor { h.said(h.vm.sysInfoPart("app")!!) }
        assertTrue(h.lines("*server*").none { "Alex's phone" in it })
        h.vm.updateSettings { copy(sysinfoParts = sysinfoParts + "devicename") }
        h.type("/sysinfo safe -show")
        h.type("/sysinfo -show")
        h.waitFor { h.lines("*server*").any { "Alex's phone" in it } }
        assertEquals(1, h.lines("*server*").count { "Alex's phone" in it })
    }

    @Test
    fun newPartsAreWhereTheyBelong() {
        val h = app()
        android.provider.Settings.Global.putInt(h.ctx.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 42)
        assertEquals("Times started: 42", h.vm.sysInfoPart("restarts"))
        val byKey = SYSINFO_PART_LIST.associateBy { it.key }
        assertTrue(byKey.getValue("wifi").revealing && !byKey.getValue("wifi").veryRevealing)
        assertTrue(!byKey.getValue("traffic").revealing && !byKey.getValue("restarts").revealing)
        // Off until chosen.
        assertTrue(listOf("wifi", "traffic", "restarts").none { it in SYSINFO_USUAL })
    }

    @Test
    fun namesListsAChannelYoureInAsIrssiDoes() {
        val h = app()
        h.join("#c", "me", "bob", "@carol", "+dave")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.waitFor { h.vm.state.value.nicklists[h.vm.bufKey(h.netId, "#c")]?.size == 4 }
        h.type("/nicks", "#c")
        h.waitFor { h.said("Total of 4 nicks [1 ops, 0 halfops, 1 voices, 2 normal]", "#c") }
        val lines = h.lines("#c")
        assertTrue(lines.toString(), "[Users #c]" in lines)
        assertTrue(lines.toString(), lines.any { it.startsWith("[@carol") })
        assertTrue(h.server.pending().none { it.startsWith("NAMES") })
        h.type("/names -count", "#c")
        h.waitFor { h.lines("#c").count { "Total of" in it } == 2 }
    }

    @Test
    fun namesOnOneLineListsEveryNickInIt() {
        val h = app(settings = { copy(namesLayout = NamesLayout.ONE_LINE) })
        h.join("#c", "bob", "@carol", "+dave")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.waitFor { h.vm.state.value.nicklists[h.vm.bufKey(h.netId, "#c")]?.size == 4 }
        h.type("/names", "#c")
        h.waitFor { h.said("Total of 4 nicks [1 ops, 0 halfops, 1 voices, 2 normal]", "#c") }
        val lines = h.lines("#c")
        assertTrue(lines.toString(), "[Users #c]" in lines)
        assertTrue(lines.toString(), "@carol +dave bob me" in lines)
    }

    @Test
    fun namesSmallerToFitTakesMoreColumns() {
        val h = app(settings = { copy(namesLayout = NamesLayout.COLUMNS_SHRUNK) })
        val nicks = (1..9).map { "long_nick_no_$it" }
        h.join("#c", *nicks.toTypedArray())
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.waitFor { h.vm.state.value.nicklists[h.vm.bufKey(h.netId, "#c")]?.size == 10 }
        val all = (nicks + "me").map { ' ' to it }
        val full = namesColumns(all, h.vm.namesWidth())
        val small = namesColumns(all, h.vm.namesWidth(NAMES_SHRUNK))
        // What the test needs: smaller text fits more columns here.
        assertTrue("$full $small", small.size < full.size)
        h.type("/names", "#c")
        h.waitFor { h.said("Total of 10 nicks [0 ops, 0 halfops, 0 voices, 10 normal]", "#c") }
        val rows = h.buffer("#c")!!.messages.filter { it.text.startsWith("[ ") }
        assertEquals(small, rows.map { it.text })
        assertTrue(rows.all { it.shrunk })
        // Nothing else in the chat is drawn smaller.
        assertTrue(h.buffer("#c")!!.messages.filterNot { it.text.startsWith("[ ") }.none { it.shrunk })
    }

    @Test
    fun settingsAfterSysinfoOrNpOpensTheirPage() {
        val h = app()
        h.type("/sysinfo settings")
        h.waitFor { h.vm.state.value.settingsRequest == SettingsRequest("SYSINFO") }
        assertTrue(h.vm.state.value.screen == AppScreen.SETTINGS)
        h.vm.settingsRequestDone()
        h.type("/np settings")
        h.waitFor { h.vm.state.value.settingsRequest == SettingsRequest("EXTRAS", "np_enabled") }
    }

    @Test
    fun openingTheNickListDoesntAskTheServerAgain() {
        val h = app()
        h.join("#c", "me", "bob")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.look("#c")
        h.vm.refreshNicklistForSelectedBuffer()
        h.hear(":srv NOTICE me :after")
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("NAMES") })
    }

    @Test
    fun echoAndCap() {
        val h = app()
        h.type("/echo just for me")
        h.waitFor { h.lines("*server*").any { it == "just for me" } }
        h.type("/cap")
        h.waitFor { h.said("echo-message") }
    }

    @Test
    fun aTimerRunsAndStops() {
        val h = app()
        h.type("/timer ping 2 1 /raw PING x")
        h.waitFor { h.said("Timer ping runs") }
        h.type("/timer")
        h.waitFor { h.said("ping: every 1 seconds") }
        h.type("/timer ping off")
        h.waitFor { h.said("Timer ping is stopped") }
        assertTrue(h.vm.commandTimers.isEmpty())
    }

    @Test
    fun aTimerStopsWhenItsConversationCloses() {
        val h = app()
        h.join("#a", "bob")
        h.join("#b", "bob")
        h.type("/timer hi 0 1 hello", "#a")
        h.waitFor { h.said("Timer hi runs", "#a") }
        h.vm.sendInput("/close", h.vm.bufKey(h.netId, "#a"))
        h.waitFor { h.buffer("#a") == null }
        h.vm.openBuffer(h.vm.bufKey(h.netId, "#b"))
        h.later(3_000)
        // Not said where you happen to be instead.
        assertTrue(h.server.pending().toString(), h.server.pending().none { it == "PRIVMSG #b :hello" })
        assertTrue(h.vm.commandTimers.isEmpty())
    }

    @Test
    fun commandsTheServerHears() {
        // A server with halfops, for /halfop.
        val h = app(welcome = listOf(":srv 001 me :Welcome", ":srv 005 me CHANTYPES=# PREFIX=(ohv)@%+ :are supported", ":srv 376 me :End of MOTD"))
        h.join("#c", "bob")
        h.join("#d", "bob")
        h.type("/allchan /me waves", "#c")
        h.sent { it == "PRIVMSG #c :\u0001ACTION waves\u0001" }
        h.sent { it == "PRIVMSG #d :\u0001ACTION waves\u0001" }
        h.type("/describe bob grins", "#c")
        h.sent { it == "PRIVMSG bob :\u0001ACTION grins\u0001" }
        h.type("/action #d nods", "#c")
        h.sent { it == "PRIVMSG #d :\u0001ACTION nods\u0001" }
        h.type("/onotice ops only", "#c")
        h.sent { it == "NOTICE @#c :ops only" }
        h.type("/halfop bob", "#c")
        h.sent { it == "MODE #c +h bob" }
        h.type("/whowas carol")
        h.sent { it == "WHOWAS carol" }
    }

    @Test
    fun hilightWords() {
        val h = app()
        h.type("/hilight pizza")
        h.waitFor { h.said("pizza highlights you now") }
        // Said as the change is made; the setting is saved a moment later.
        h.waitFor { h.vm.state.value.settings.extraHighlightWords == listOf("pizza") }
        h.type("/hilight -pizza")
        h.waitFor { h.said("pizza no longer highlights you") }
        h.waitFor { h.vm.state.value.settings.extraHighlightWords.isEmpty() }
    }

    @Test
    fun aFilterHidesOthersMessagesOnly() {
        val h = app()
        h.join("#c", "alice")
        h.type("/filter *buy now*")
        h.waitFor { h.said("are hidden") }
        h.hear(":alice!a@h PRIVMSG #c :BUY NOW cheap things")
        h.hear(":alice!a@h PRIVMSG #c :a real message")
        assertTrue(h.lines("#c").toString(), h.lines("#c").none { "cheap things" in it })
        assertTrue(h.lines("#c").any { "a real message" in it })
        h.type("/filter clear")
        h.waitFor { h.said("Every filter is removed") }
    }

    @Test
    fun windowGoesByNameAndSaysWhere() {
        val h = app()
        h.join("#rust", "alice")
        h.join("#kotlin", "alice")
        h.look("#kotlin")
        h.newSpeech()
        h.type("/window rus", "#kotlin")
        h.waitFor { h.vm.state.value.selectedBuffer == h.vm.bufKey(h.netId, "#rust") }
        h.waitFor { h.newSpeech().any { "#rust on Test" in it } }
    }

    @Test
    fun dccListWithNothingOffered() {
        val h = app()
        h.type("/dcc list")
        h.waitFor { h.said("Nothing is on offer") }
    }
    /** [ms] pass on Android's clock, with what was due meanwhile run. */
    private fun VmHarness.later(ms: Long) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
        hear(":srv NOTICE me :later")
    }

    @Test
    fun knockoutLiftsTheBanItSet() {
        val h = app()
        h.type("/join #new")
        h.waitFor { "@me" in h.vm.state.value.nicklists[h.vm.bufKey(h.netId, "#new")].orEmpty() }
        h.hear(":bob!b@bobhost JOIN #new")
        h.type("/knockout bob 2 calm down", "#new")
        h.sent { it.startsWith("MODE #new +b ") }
        h.sent { it.startsWith("KICK #new bob") && "calm down" in it }
        val ban = h.server.pending().first { it.startsWith("MODE #new +b ") }.removePrefix("MODE #new +b ")
        h.later(60_000)
        assertTrue(h.server.pending().none { it.startsWith("MODE #new -b") })
        h.later(61_000)
        // The very mask banned is the one lifted, or the ban stays for good.
        assertEquals("MODE #new -b $ban", h.sent { it.startsWith("MODE #new -b") })
    }

    @Test
    fun knockoutOfSomeoneUnseenBansAndLiftsByNick() {
        val h = app()
        h.type("/join #new")
        h.waitFor { "@me" in h.vm.state.value.nicklists[h.vm.bufKey(h.netId, "#new")].orEmpty() }
        h.type("/knockout carol 1", "#new")
        h.sent { it == "MODE #new +b carol!*@*" }
        h.later(61_000)
        assertEquals("MODE #new -b carol!*@*", h.sent { it.startsWith("MODE #new -b") })
    }

    @Test
    fun knockoutOfAMaskLiftsThatMask() {
        val h = app()
        h.type("/join #new")
        h.waitFor { "@me" in h.vm.state.value.nicklists[h.vm.bufKey(h.netId, "#new")].orEmpty() }
        h.type("/knockout ~account:bob 1", "#new")
        h.sent { it == "MODE #new +b ~account:bob" }
        h.later(61_000)
        assertEquals("MODE #new -b ~account:bob", h.sent { it.startsWith("MODE #new -b") })
    }

    @Test
    fun knockoutOutsideAChannelSaysHow() {
        val h = app()
        h.type("/knockout bob")
        h.waitFor { h.lines("*server*").any { "/knockout" in it } }
        assertTrue(h.server.pending().none { it.startsWith("MODE") || it.startsWith("KICK") })
    }

    @Test
    fun allservRunsOnEachConnectedNetwork() {
        val h = app()
        h.type("/allserv /away lunch")
        h.sent { it == "AWAY :lunch" }
        h.type("/allserv")
        h.waitFor { h.lines("*server*").any { "/allserv" in it } }
    }

    @Test
    fun charsetShowsSetsAndRefuses() {
        val h = app()
        h.type("/charset")
        h.waitFor { h.said("auto") }
        h.type("/charset windows-1251")
        h.waitFor { h.vm.state.value.networks.first { it.id == h.netId }.encoding == "windows-1251" }
        h.type("/charset klingon-8")
        h.waitFor { h.said("klingon-8") }
        assertEquals("windows-1251", h.vm.state.value.networks.first { it.id == h.netId }.encoding)
    }

    @Test
    fun logSwitchesAndSays() {
        val h = app()
        h.type("/log on")
        h.waitFor { h.vm.state.value.settings.loggingEnabled }
        h.type("/log off")
        h.waitFor { !h.vm.state.value.settings.loggingEnabled }
        h.type("/log maybe")
        h.waitFor { h.lines("*server*").any { "/log" in it } }
    }

    @Test
    fun uptimeSaysBothInWords() {
        val h = app()
        h.type("/uptime")
        // The sentence, with Heidrun's time and the phone's each said in words.
        val parts = h.ctx.getString(R.string.vm_uptime, "\u0000", "\u0000").split('\u0000')
        val sentence = Regex("\\*\\*\\* " + Regex.escape(parts[0]) + "(.+)" + Regex.escape(parts[1]) + "(.+)" + Regex.escape(parts[2]))
        val inWords = Regex("""\d+ (second|minute|hour)s?""")
        h.waitFor { h.lines("*server*").any { sentence.matches(it) } }
        val m = sentence.matchEntire(h.lines("*server*").first { sentence.matches(it) })!!
        assertTrue(m.value, inWords.containsMatchIn(m.groupValues[1]) && inWords.containsMatchIn(m.groupValues[2]))
    }

    @Test
    fun lagcheckMeasuresNow() {
        val h = app()
        h.type("/lagcheck")
        h.waitFor { h.lines("*server*").any { "Test" in it && "ms" in it } }
    }

    @Test
    fun aTimerStartedOnALaterLineOfWhatYouTypedRuns() {
        val h = app()
        h.join("#a", "bob")
        // The second command runs after the first has waited for something.
        h.type("/sysinfo\n/timer hi 1 1 hello", "#a")
        h.waitFor { h.said("Timer hi runs", "#a") }
        h.later(1_500)
        h.waitFor { h.server.pending().any { it == "PRIVMSG #a :hello" } }
    }

    @Test
    fun aSecondLagcheckIsntAnsweredByTheFirstOnesTimeout() {
        val h = app()
        val noAnswer = h.ctx.getString(R.string.vm_lag_no_answer, "Test")
        // A server that has stopped answering.
        h.server.mute = true
        h.type("/lagcheck")
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(6_000))
        h.type("/lagcheck")
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(5_000))
        // Eleven seconds after the first, five after the second: the second is still waiting.
        assertTrue(h.lines("*server*").toString(), h.lines("*server*").none { noAnswer in it })
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(6_000))
        h.waitFor { h.said(noAnswer) }
        assertEquals(1, h.lines("*server*").count { noAnswer in it })
    }
}
