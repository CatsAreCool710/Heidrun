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

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The debug report as the view model builds it: what's always there, and what's there only when chosen. */
class VmDebugReportTest : VmTest() {
    private val servers = mutableListOf<TlsServer>()
    @After fun closeServers() = servers.forEach { runCatching { it.socket.close() } }

    private fun VmHarness.joined(): VmHarness {
        hear(":me!u@h JOIN #c")
        waitFor { buffer("#c") != null }
        return this
    }

    @Test
    fun theBasicsAreThereAndTheChosenPartsArent() {
        val h = app().joined()
        val port = h.vm.state.value.networks.first { it.id == h.netId }.port
        val r = h.vm.buildDebugInfo(DebugParts(hideNames = false))
        assertTrue(r, "Network: Test (127.0.0.1:$port, plaintext)" in r)
        assertTrue(r, "  State: connected" in r)
        assertTrue(r, "  ISUPPORT: CASEMAPPING=rfc1459 CHANTYPES=# PREFIX=(ov)@+" in r)
        assertTrue(r, Regex("  Buffers: \\d+, channels: 1\n").containsMatchIn(r))
        assertTrue(r, "Recent errors:\n  (none)" in r)
        for (part in listOf("Last crash:", "Phone:", "Settings changed from the defaults", "Raw lines,")) {
            assertFalse("$part in:\n$r", part in r)
        }
    }

    @Test
    fun eachChosenPartIsAdded() {
        val h = app()
        LastCrash.forget(h.ctx)
        val r = h.vm.buildDebugInfo(DebugParts(rawLines = 50, settings = true, phone = true, crash = true, hideNames = false))
        assertTrue(r, "Last crash:\n  (none kept)" in r)
        assertTrue(r, "Phone:\n  " in r && "Battery optimisation:" in r)
        assertTrue(r, "Settings changed from the defaults (passwords, keys and tokens left out):" in r)
        assertTrue(r, "Raw lines, Test (last " in r)
        assertTrue(r, Regex(" >> NICK me\n").containsMatchIn(r))
        assertTrue(r, Regex(" << :srv 001 me ").containsMatchIn(r))
    }

    @Test
    fun theWordsReadAloudOnlyWhenChosen() {
        val h = app()
        h.vm.noteSpeech("read", "hello there")
        val without = h.vm.buildDebugInfo(DebugParts(hideNames = false))
        val with = h.vm.buildDebugInfo(DebugParts(speech = true, hideNames = false))
        for (r in listOf(without, with)) assertTrue(r, Regex("  Lately: \\d+ lines; .*\\b1 read\n").containsMatchIn(r))
        assertFalse(without, "hello there" in without)
        assertTrue(with, Regex(" read: hello there\n").containsMatchIn(with))
    }

    /** Read aloud when Heidrun isn't open: whether it's on, with what it reads and on the lock screen, and the engine. */
    @Test
    fun readingAloudWhenHeidrunIsntOpenIsSaid() {
        val off = app().vm.buildDebugInfo(DebugParts(hideNames = false))
        assertTrue(off, "  When Heidrun isn't open: off\n" in off)
        val h = app(settings = {
            copy(speech = speech.copy(inBackground = true, backgroundReads = BackgroundReads.AS_WHEN_OPEN, whileLocked = true))
        })
        val on = h.vm.buildDebugInfo(DebugParts(hideNames = false))
        assertTrue(on, "  When Heidrun isn't open: on, reads AS_WHEN_OPEN, while locked: on, voice engine not started\n" in on)
        // Speak with Screen reader still names no engine of its own.
        assertTrue(on, "  Reads with: SCREEN_READER\n" in on)
    }

    /** Sound flood protection's settings, and how many sounds it held back: counts only. */
    @Test
    fun soundFloodProtectionIsSaid() {
        val h = app()
        SoundGate.shared.sound()
        SoundGate.shared.sound()
        val r = h.vm.buildDebugInfo(DebugParts(hideNames = false))
        assertTrue(r, "  Flood protection: on, time between sounds 250 ms, between alerts 250 ms, important events always play; " +
            "quiet floods on, 3 alerts in 10 s, sound back after 5 s; catching up: ONE, missed after 2 min\n" in r)
        assertTrue(r, "  Held back since Heidrun started: ${SoundGate.shared.heldBack}\n" in r)
        assertTrue(r, SoundGate.shared.heldBack >= 1)
        val off = app(settings = { copy(sounds = sounds.copy(limitFloods = false)) }).vm.buildDebugInfo(DebugParts(hideNames = false))
        assertTrue(off, "  Flood protection: off\n" in off)
    }

    @Test
    fun vibrateInTheBackgroundIsSaidWithWhyItsQuiet() {
        val off = app().vm.buildDebugInfo(DebugParts(hideNames = false))
        assertTrue(off, "  Vibrate in the background: false, now off: Vibrate in the background is off\n" in off)
        val on = app(settings = { copy(sounds = sounds.copy(vibrateInBackground = true)) }).vm.buildDebugInfo(DebugParts(hideNames = false))
        assertTrue(on, "  Vibrate in the background: true, now off: the keep-alive service isn't running\n" in on)
    }

    @Test
    fun namesAreHiddenByDefault() {
        val h = app().joined()
        val r = h.vm.buildDebugInfo(DebugParts(rawLines = 50))
        assertTrue(r, "Network: network1 (server1.example:" in r)
        assertFalse(r, "Test" in r || "127.0.0.1" in r)
        assertFalse(r, Regex("#c\\b").containsMatchIn(r))
        assertFalse(r, Regex("\\bme\\b").containsMatchIn(r.substringAfter("Raw lines")))
    }

    @Test
    fun theServersOwnNameAndTheNetworksAreHiddenToo() {
        val h = app()
        h.hear(":irc.real.example 004 me irc.real.example solanum-1.0 DGIMQ")
        h.hear(":irc.real.example 005 me NETWORK=RealNet :are supported")
        h.waitFor { h.vm.runtimes[h.netId]?.client?.serverVersion != null }
        val r = h.vm.buildDebugInfo(DebugParts(rawLines = 50))
        assertTrue(r, "  Server: server" in r)
        assertFalse(r, "real.example" in r || "RealNet" in r)
    }

    @Test
    fun recentErrorsAreListedByNetwork() {
        val h = app()
        h.vm.noteDebugError(h.netId, "Auth failed (SASL): bad password")
        val r = h.vm.buildDebugInfo(DebugParts(hideNames = false))
        assertTrue(r, Regex("Recent errors:\n  \\d\\d:\\d\\d:\\d\\d Test: Auth failed \\(SASL\\): bad password\n").containsMatchIn(r))
    }

    @Test
    fun aCertificateNotMatchingItsPinIsSaid() {
        val s = TlsServer().also { servers += it }
        val pin = "ab".repeat(32).chunked(2).joinToString(":")
        val h = app(
            profile = { copy(useTls = true, port = s.socket.localPort, allowInvalidCerts = true, tlsTofuFingerprint = pin) },
            registers = false,
        )
        h.waitFor { h.vm.state.value.connections[h.netId]?.tlsPinMismatch == true }
        val r = h.vm.buildDebugInfo(DebugParts(hideNames = false))
        assertTrue(r, ", TLS)" in r)
        assertTrue(r, "  TLS: the certificate doesn't match the one pinned" in r)
    }
}
