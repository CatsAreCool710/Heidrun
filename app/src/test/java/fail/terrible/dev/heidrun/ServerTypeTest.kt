/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The network editor's Server type: how existing settings map to it, and detecting a bouncer. */
class ServerTypeTest {

    private val harnesses = mutableListOf<IrcTestHarness>()

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    private fun harness(caps: String, kind: BouncerKind) =
        IrcTestHarness(caps, configure = { it.copy(isBouncer = false, bouncerKind = kind) }).also { harnesses += it }

    @Test
    fun existingSettingsMapToAServerType() {
        assertEquals(ServerType.DETECT, ServerType.of(false, BouncerKind.NONE))
        // Bouncer Mode off with a type left chosen is Detect automatically too.
        assertEquals(ServerType.DETECT, ServerType.of(false, BouncerKind.SOJU))
        assertEquals(ServerType.PLAIN, ServerType.of(false, BouncerKind.PLAIN))
        assertEquals(ServerType.ZNC, ServerType.of(true, BouncerKind.ZNC))
        assertEquals(ServerType.SOJU, ServerType.of(true, BouncerKind.SOJU))
        assertEquals(ServerType.OTHER, ServerType.of(true, BouncerKind.GENERIC))
        assertEquals(ServerType.OTHER, ServerType.of(true, BouncerKind.NONE))
        // And back: each type stores as itself.
        for (t in ServerType.entries) assertEquals(t, ServerType.of(t.isBouncer, t.kind))
    }

    @Test
    fun aPlainServerLogsInWithTheUsernameAlone() {
        val config = IrcConfig(
            host = "h", port = 6667, useTls = false, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "u", realname = "r",
            bouncerKind = BouncerKind.PLAIN, bouncerNetworkName = "libera",
        )
        assertEquals("u", config.effectiveAuthIdentity("u"))
        assertFalse(config.detectBouncer)
        assertEquals("pw", config.effectivePassLine("pw"))
    }

    @Test
    fun theServerPasswordIsComposedOnlyForZnc() {
        val base = IrcConfig(
            host = "h", port = 6667, useTls = false, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "u", realname = "r",
            bouncerKind = BouncerKind.ZNC, bouncerNetworkName = "libera",
        )
        assertEquals("u/libera:pw", base.effectivePassLine("pw"))
        // soju reads the network from USER, and its PASS is the password alone.
        val soju = base.copy(bouncerKind = BouncerKind.SOJU, bouncerClientId = "phone")
        assertEquals("pw", soju.effectivePassLine("pw"))
        assertEquals("u/libera@phone", soju.effectiveAuthIdentity("u"))
    }

    @Test
    fun zncIsDetectedAndPlaysBackMissedMessages() {
        val h = harness(IrcClientZncTest.ZNC_CAPS, BouncerKind.NONE)
        assertEquals(BouncerKind.ZNC, h.client.detectedBouncer)
        assertTrue(h.client.isBouncer)
        // The playback module is used, as it is for a network set to ZNC.
        h.server.expect { it == "ZNC *playback PLAY * 0" }
    }

    @Test
    fun sojuIsDetectedByItsNetworksFeature() {
        val h = harness("echo-message batch message-tags server-time soju.im/bouncer-networks", BouncerKind.NONE)
        assertEquals(BouncerKind.SOJU, h.client.detectedBouncer)
        assertTrue(h.client.isBouncer)
    }

    @Test
    fun anIrcServerIsNeverTreatedAsABouncer() {
        val h = harness(IrcClientZncTest.ZNC_CAPS, BouncerKind.PLAIN)
        assertNull(h.client.detectedBouncer)
        assertFalse(h.client.isBouncer)
        h.sync("done")
        assertFalse(h.server.pending().any { it.contains("playback", ignoreCase = true) })
    }

    @Test
    fun everyFeatureGetsOneAnswerForTheKindOfServer() {
        val base = IrcConfig(
            host = "h", port = 6667, useTls = false, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "u", realname = "r",
        )
        fun p(isBouncer: Boolean, kind: BouncerKind) = fail.terrible.dev.heidrun.data.NetworkProfile(
            id = "n", name = "n", host = "h", port = 6667, useTls = false, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "u", realname = "r",
            saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList(),
            isBouncer = isBouncer, bouncerKind = kind,
        )
        // IRC server, the default: what detection found, if anything.
        assertEquals(BouncerKind.SOJU, effectiveBouncer(p(false, BouncerKind.NONE), "soju"))
        assertNull(effectiveBouncer(p(false, BouncerKind.NONE), null))
        // A type left chosen with bouncer mode off is still the default.
        assertEquals(BouncerKind.ZNC, effectiveBouncer(p(false, BouncerKind.SOJU), "ZNC"))
        // Never a bouncer, whatever was seen; set types as set; Other bouncer is GENERIC.
        assertNull(effectiveBouncer(p(false, BouncerKind.PLAIN), "ZNC"))
        assertEquals(BouncerKind.SOJU, effectiveBouncer(p(true, BouncerKind.SOJU), null))
        assertEquals(BouncerKind.GENERIC, effectiveBouncer(p(true, BouncerKind.NONE), "soju"))
        assertFalse(base.isBouncer)
    }

    @Test
    fun ergoIsNotTakenForZnc() {
        // Ergo's own list includes znc.in/playback and znc.in/self-message.
        val h = harness("batch echo-message message-tags server-time draft/persistence ergo.chat/nope znc.in/playback znc.in/self-message", BouncerKind.NONE)
        assertNull(h.client.detectedBouncer)
        assertFalse(h.client.isBouncer)
    }

    @Test
    fun anOrdinaryServerIsNotABouncer() {
        val h = harness("echo-message batch message-tags server-time", BouncerKind.NONE)
        assertNull(h.client.detectedBouncer)
        assertFalse(h.client.isBouncer)
    }
}
