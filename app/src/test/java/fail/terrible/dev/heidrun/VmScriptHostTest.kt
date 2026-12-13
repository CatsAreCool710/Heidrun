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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What the app does for a script: the lists and values it reads, the lines and commands it
 * sends, its alerts and how many it may make, its launchers and views, and the files it's given.
 */
class VmScriptHostTest : VmTest() {
    private fun VmHarness.list(name: String, vararg args: String) = vm.scriptIrcList(netId, name, args.toList())
    private fun VmHarness.value(name: String, vararg args: String) = vm.scriptIrcValue(netId, name, args.toList())
    private fun VmHarness.netName() = vm.state.value.networks.first { it.id == netId }.name
    private fun VmHarness.said(text: String) = lines("*server*").any { text in it }

    /** In #a with an op, a voice and someone, and in #b. */
    private fun inChannels(settings: UiSettings.() -> UiSettings = { this }): VmHarness {
        val h = app(settings = settings)
        h.join("#a", "@alice", "+bob", "carol")
        h.hear(":srv 366 me #a :End of /NAMES list.")
        h.join("#b")
        h.hear(":srv 366 me #b :End of /NAMES list.")
        return h
    }

    private fun VmHarness.withScript(source: String) {
        vm.scriptManager.install("s.hex", source.replace('§', '$'))
        vm.scriptManager.setEnabled("s.hex", true)
    }

    @Test
    fun networksChannelsAndPeople() {
        val h = inChannels()
        assertEquals(listOf(h.netName()), h.list("networks"))
        assertEquals(listOf("#a", "#b"), h.list("chans"))
        assertEquals(listOf("#a", "#b"), h.list("chans", h.netName().uppercase()))
        assertEquals(emptyList<String>(), h.list("chans", "no such network"))
        assertEquals(setOf("me", "alice", "bob", "carol"), h.list("nicks", "#A").toSet())
        assertEquals(emptyList<String>(), h.list("nicks", "#nowhere"))
        assertEquals(emptyList<String>(), h.list("nothing"))
    }

    @Test
    fun whoIsWhatInAChannel() {
        val h = inChannels()
        h.hear(":srv 332 me #a :the topic")
        assertEquals("4", h.value("usercount", "#a"))
        assertEquals("the topic", h.value("topic", "#A"))
        assertEquals("true", h.value("isop", "Alice", "#a"))
        assertEquals("false", h.value("isop", "bob", "#a"))
        assertEquals("true", h.value("isvoice", "bob", "#a"))
        assertEquals("false", h.value("ishop", "bob", "#a"))
        assertEquals("true", h.value("ison", "carol", "#a"))
        assertEquals("false", h.value("ison", "dave", "#a"))
        assertEquals("false", h.value("isop", "alice", "#a", "no such network"))
        assertEquals("", h.value("nothing"))
    }

    @Test
    fun aRawLineIsOneLineAndGoesOnlyToItsNetwork() {
        val h = app()
        h.vm.scriptSendRaw(h.netId, "PRIVMSG x :one\r\nQUIT :bye")
        h.sent { it == "PRIVMSG x :one QUIT :bye" }
        h.vm.scriptSendRaw("no such network", "PRIVMSG x :elsewhere")
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().none { "elsewhere" in it })
    }

    @Test
    fun aCommandRunsWhereTheScriptRan() {
        val h = inChannels()
        h.look("#b")
        // A bare verb gets its slash, and goes to the channel the script ran in.
        h.vm.scriptAppCommand(h.netId, "#a", "topic new topic")
        h.sent { it == "TOPIC #a :new topic" }
        // A line break can't start a second command.
        h.vm.scriptAppCommand(h.netId, "#a", "/part #a\nquit")
        h.sent { it.startsWith("PART #a") }
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().none { it.startsWith("QUIT") })
    }

    @Test
    fun aCommandForAnotherNetworkWithNowhereToRunIsDropped() {
        val h = inChannels()
        h.look("#b")
        h.vm.scriptAppCommand("another network", null, "join #elsewhere")
        h.vm.scriptAppCommand(h.netId, null, "   ")
        h.vm.scriptAppCommand(null, null, "join #here")
        h.sent { it.startsWith("JOIN #here") }
        assertTrue(h.server.pending().none { "#elsewhere" in it })
    }

    @Test
    fun speechIsKeptToAFewLines() {
        val h = app()
        h.newSpeech()
        repeat(7) { h.vm.scriptSpeak("line $it", interrupt = false) }
        // Only the script's: something else may be said as it settles after connecting.
        h.waitFor { h.newSpeech().filter { it.startsWith("line ") }.also { said -> if (said.isNotEmpty()) assertEquals((0..4).map { "line $it" }, said) }.isNotEmpty() }
    }

    @Test
    fun speechIsCutAndPlain() {
        val h = app()
        h.newSpeech()
        h.vm.scriptSpeak("\u0002bold\u0002 " + "x".repeat(600), interrupt = true)
        // Only the script's: something else may be said as it settles after connecting.
        var said: String? = null
        h.waitFor { said = h.newSpeech().firstOrNull { it.startsWith("bold") } ?: said; said != null }
        assertTrue(said!!.startsWith("bold xxx"))
        assertTrue(said!!.endsWith("…"))
        assertTrue(said!!.length <= 501)
    }

    @Test
    fun noSpeechWhenSwitchedOffOrInDoNotDisturb() {
        val h = app(settings = { copy(scriptsCanSpeak = false) })
        h.newSpeech()
        h.vm.scriptSpeak("not said", interrupt = false)
        h.vm.updateSettings { copy(scriptsCanSpeak = true) }
        h.waitFor { h.vm.state.value.settings.scriptsCanSpeak }
        h.vm.scriptDnd("on")
        h.waitFor { h.vm.dndActive() }
        h.vm.scriptSpeak("nor this", interrupt = false)
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.newSpeech().none { "not said" in it || "nor this" in it })
    }

    @Test
    fun doNotDisturbOnOffAndForAWhile() {
        val h = app()
        h.vm.scriptDnd("on")
        h.waitFor { h.vm.dndActive() }
        assertEquals(DND_UNTIL_OFF, h.vm.state.value.settings.dndUntilMs)
        h.vm.scriptDnd("off")
        h.waitFor { !h.vm.dndActive() }

        // Minutes from 1 to a week; anything else is ignored.
        for (wrong in listOf("0", "10081", "soon", "")) h.vm.scriptDnd(wrong)
        h.hear(":srv NOTICE me :settled")
        assertFalse(h.vm.dndActive())
        val start = System.currentTimeMillis()
        h.vm.scriptDnd("30")
        h.waitFor { h.vm.dndActive() }
        val until = h.vm.state.value.settings.dndUntilMs!!
        assertTrue(until in start + 30 * 60_000L..System.currentTimeMillis() + 30 * 60_000L)
    }

    @Test
    fun notificationsAreKeptToAFewAndEachKindCountsApart() {
        val h = inChannels { copy(appSoundsEnabled = true) }
        repeat(7) { h.vm.scriptNotify("ping $it", h.netId, "#a") }
        h.hear(":srv NOTICE me :settled")
        assertEquals(h.notifications().toString(), 5, h.notifications().count { "ping" in it })
        assertTrue(h.notifications().filter { "ping" in it }.all { it.startsWith("#a ") })
        h.clearSounds()
        h.vm.scriptSound("join")
        h.waitFor { h.played(AppSound.JOIN) }
        h.hear(":srv NOTICE me :settled")
        assertEquals(5, h.notifications().count { "ping" in it })
    }

    @Test
    fun noNotificationsWhenTheyAreOff() {
        val h = app(settings = { copy(notificationsEnabled = false) })
        h.vm.scriptNotify("quiet", h.netId, "*server*")
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.notifications().none { "quiet" in it })
    }

    @Test
    fun soundsByName() {
        assertEquals(AppSound.HIGHLIGHT_WORD, scriptSoundNamed("Highlight"))
        assertEquals(AppSound.KICKED, scriptSoundNamed("kick"))
        assertEquals(AppSound.IDENTIFY_FAILED, scriptSoundNamed("identifyfailed"))
        assertNull(scriptSoundNamed("trumpet"))
    }

    @Test
    fun launchersComeAndGoAndAReloadClearsThem() {
        val h = app()
        h.vm.scriptRegisterLauncher("one", "One", "ONE")
        h.vm.scriptRegisterLauncher("two", "Two", "TWO")
        h.vm.scriptRegisterLauncher("one", "First", "FIRST")
        assertEquals(listOf("two" to "Two", "one" to "First"), h.vm.scriptLaunchers.value.map { it.id to it.label })
        h.vm.scriptUnregisterLauncher("two")
        assertEquals(listOf("one"), h.vm.scriptLaunchers.value.map { it.id })
        h.vm.reloadScripts()
        assertTrue(h.vm.scriptLaunchers.value.isEmpty())
    }

    @Test
    fun anActionRunsItsAliasElseRaisesItsSignal() {
        val h = app()
        h.look("*server*")
        h.withScript("""
            alias hello { echo -s hello ran §1 }
            on SIGNAL:WAVE { echo -s wave raised §1 }
            on SIGNAL:VIEW_CLOSED { echo -s view closed }
        """.trimIndent())
        h.vm.scriptViewAction("hello", listOf("there"))
        h.waitFor { h.said("hello ran there") }
        h.vm.runScriptLauncher("wave")
        h.waitFor { h.said("wave raised") }
        h.vm.scriptViewAction("wave", listOf("back"))
        h.waitFor { h.said("wave raised back") }
        h.vm.closeScriptView()
        h.waitFor { h.said("view closed") }
        assertNull(h.vm.scriptView.value)
    }

    @Test
    fun aPickIsNamedForWhereTheScriptRan() {
        val h = inChannels()
        assertEquals("#a (${h.netName()})", h.vm.scriptPickPlace(h.netId, "#a"))
        assertEquals(h.netName(), h.vm.scriptPickPlace(h.netId, "*server*"))
        assertEquals("#a", h.vm.scriptPickPlace("no such network", "#a"))
    }

    @Test
    fun onePickAtATimeAndAQuietSpellAfterOneDeclined() {
        val h = app()
        val results = mutableListOf<Any?>()
        h.vm.scriptMediaPick(h.netId, "*server*", "", "a.hex", userInitiated = true) { results += it ?: "declined" }
        h.waitFor { h.vm.scriptFilePick.value != null }
        assertEquals("*/*", h.vm.scriptFilePick.value!!.mimeFilter)
        h.vm.scriptMediaPick(h.netId, "*server*", "image/*", "b.hex", userInitiated = true) { results += it ?: "refused" }
        h.waitFor { results == listOf("refused") }

        h.vm.scriptFilePickResult(null)
        h.waitFor { results == listOf("refused", "declined") }
        assertNull(h.vm.scriptFilePick.value)
        // Not asked again on its own for a while, but when you ask for it.
        h.vm.scriptMediaPick(h.netId, "*server*", "", "a.hex", userInitiated = false) { results += it ?: "quiet" }
        h.waitFor { results.last() == "quiet" }
        h.vm.scriptMediaPick(h.netId, "*server*", "", "a.hex", userInitiated = true) { results += it ?: "declined again" }
        h.waitFor { h.vm.scriptFilePick.value != null }
    }

    @Test
    fun aPickedFileIsOnlyForTheScriptThatAskedAndOnlyUntilAReload() {
        val h = app()
        val file = java.io.File.createTempFile("pick", ".txt").apply { writeText("hello"); deleteOnExit() }
        var ref: fail.terrible.dev.heidrun.script.ScriptMediaRef? = null
        h.vm.scriptMediaPick(h.netId, "*server*", "", "a.hex", userInitiated = true) { ref = it }
        h.waitFor { h.vm.scriptFilePick.value != null }
        h.vm.scriptFilePickResult(android.net.Uri.fromFile(file))
        h.waitFor { ref != null }
        val token = ref!!.token
        assertNotNull(h.vm.scriptMediaSource(token, "a.hex"))
        assertNull(h.vm.scriptMediaSource(token, "b.hex"))
        assertNull(h.vm.scriptMediaSource("made-up", "a.hex"))
        h.vm.reloadScripts()
        assertNull(h.vm.scriptMediaSource(token, "a.hex"))
    }

    @Test
    fun aDeclinedPickIsAnsweredWhenScriptsReload() {
        val h = app()
        var answered = false
        h.vm.scriptMediaPick(h.netId, "*server*", "", "a.hex", userInitiated = true) { answered = it == null }
        h.waitFor { h.vm.scriptFilePick.value != null }
        h.vm.reloadScripts()
        assertTrue(answered)
        assertNull(h.vm.scriptFilePick.value)
    }

    @Test
    fun ageProtocolLinesAndTheAppsLanguage() {
        val h = app()
        val wire = fail.terrible.dev.heidrun.crypto.AgeWire
        assertTrue(wire.isWireLine("AGE MSG #c 0a1b2c3d 0 7 QUJDREVGR0hJSktMTU5PUA=="))
        assertTrue(wire.isWireLine("AGE FRAG f1 1/2 QUJD"))
        // The verb alone doesn't make it one: this is someone's text.
        assertFalse(wire.isWireLine("AGE MSG abc"))
        assertFalse(wire.isWireLine("AGE of empires"))
        assertFalse(wire.isWireLine("hello"))
        assertTrue(h.vm.scriptSetting("lang")!!.isNotEmpty())
        assertNull(h.vm.scriptSetting("password"))
    }

    @Test
    fun aScriptsLineToTheServerWindowOrRawLogIsNotSent() {
        val h = app(caps = "") { copy(rawLog = true) }
        val raw = h.vm.RAW_BUFFER
        h.waitFor { h.buffer(raw) != null }
        h.vm.scriptSendMessage(h.netId, "*server*", "to the server window")
        h.vm.scriptSendMessage(h.netId, raw, "to the raw log")
        val notSent = "*** " + h.ctx.getString(R.string.vm_server_buffer_text)
        h.waitFor { h.lines("*server*").any { it == notSent } && h.lines(raw).any { it == notSent } }
        h.vm.scriptSendMessage(h.netId, "bob", "settled")
        h.sent { it == "PRIVMSG bob :settled" }
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("PRIVMSG *server*") || it.startsWith("PRIVMSG $raw") })
        assertTrue(h.lines("*server*").toString(), h.lines("*server*").none { "to the server window" in it })
    }

    @Test
    fun aScriptsLineAfterTheConnectionDropsIsNotShownAsSent() {
        // Without echo-message, where a script's line is shown as it's sent.
        val h = app(caps = "") { copy(autoReconnectEnabled = false) }
        h.join("#c", "bob")
        h.server.drop()
        h.waitFor { h.vm.state.value.connections[h.netId]?.connected != true }
        h.vm.scriptSendMessage(h.netId, "#c", "from a script")
        val notConnected = "*** " + h.ctx.getString(R.string.vm_not_connected)
        h.waitFor { h.lines("#c").any { it == notConnected } }
        assertTrue(h.lines("#c").toString(), h.lines("#c").none { "from a script" in it })
    }
}
