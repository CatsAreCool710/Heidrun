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

/** Losing the server and coming back: reconnecting, rejoining, and when not to. */
class VmConnectionTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "*server*") = vm.sendInput(line, vm.bufKey(netId, where))

    private fun VmHarness.registered() =
        vm.state.value.connections[netId]?.connected == true && vm.runtimes[netId]?.client?.registered == true

    /** Waits for the connection to be gone, as the app sees it. */
    private fun VmHarness.down() = waitFor { vm.state.value.connections[netId]?.connected != true }

    /** Waits for the [n]th connection to be registered. */
    private fun VmHarness.backFor(n: Int) = waitFor { server.connections >= n && registered() }

    /** Runs the app for [ms], for a test that something doesn't happen. */
    private fun VmHarness.idle(ms: Long) {
        val until = System.currentTimeMillis() + ms
        waitFor(ms + TEST_TIMEOUT_MS) { System.currentTimeMillis() >= until }
    }

    private fun VmHarness.joinsSent(chan: String) = server.pending().count { it == "JOIN $chan" || it.startsWith("JOIN $chan ") }

    @Test
    fun aDroppedConnectionComesBackAndRejoins() {
        val h = app()
        h.join("#c", "me", "bob")
        h.hear(":bob!b@h PRIVMSG #c :before the drop")
        h.server.drop()
        h.backFor(2)
        h.sent { it == "JOIN #c" }
        // What was said is still there.
        assertTrue(h.lines("#c").any { "before the drop" in it })
    }

    @Test
    fun aChannelKeyIsUsedAgain() {
        val h = app()
        h.type("/join #k secret")
        h.sent { it == "JOIN #k secret" }
        h.hear(":me!u@h JOIN #k")
        h.server.drop()
        h.backFor(2)
        h.waitFor { h.server.pending().count { it == "JOIN #k secret" } >= 2 }
    }

    @Test
    fun aChannelYouLeftIsNotRejoined() {
        val h = app()
        h.join("#a", "me")
        h.join("#b", "me")
        h.hear(":me!u@h PART #b :bye")
        h.server.drop()
        h.backFor(2)
        h.sent { it == "JOIN #a" }
        h.hear(":srv NOTICE me :settled")
        assertEquals(0, h.joinsSent("#b"))
    }

    /** Connect automatically is about connecting at start: Auto-reconnect still brings it back. */
    @Test
    fun aConnectionStillComesBackWithConnectAutomaticallyTurnedOff() {
        val h = app()
        h.vm.setNetworkAutoConnect(h.netId, false)
        h.server.drop()
        h.backFor(2)
    }

    @Test
    fun aConnectionStillComesBackWithConnectAutomaticallyTurnedOffAndOn() {
        val h = app()
        h.vm.setNetworkAutoConnect(h.netId, false)
        h.vm.setNetworkAutoConnect(h.netId, true)
        h.server.drop()
        h.backFor(2)
    }

    /** Networks dropped together, as when a bouncer restarts, are dialled apart. */
    @Test
    fun retriesAtTheSameMomentAreSpacedOut() {
        val spacing = DialSpacing(500)
        assertEquals(0L, spacing.waitMs(10_000))
        assertEquals(500L, spacing.waitMs(10_000))
        assertEquals(800L, spacing.waitMs(10_200))
        // Later than the last one's turn: at once.
        assertEquals(0L, spacing.waitMs(20_000))
    }

    @Test
    fun withAutoReconnectOffItStaysDown() {
        val h = app { copy(autoReconnectEnabled = false) }
        h.server.drop()
        h.down()
        h.idle(1500)
        assertEquals(1, h.server.connections)
    }

    @Test
    fun disconnectingStaysDownUntilYouReconnect() {
        val h = app()
        h.type("/disconnect see you")
        h.sent { it == "QUIT :see you" }
        h.server.drop()
        h.down()
        h.idle(1500)
        assertEquals(1, h.server.connections)
        h.type("/reconnect")
        h.backFor(2)
    }

    @Test
    fun aBanFromTheServerStopsReconnecting() {
        val h = app()
        h.server.send("ERROR :Closing Link: me (K-Lined: You are banned from this server)")
        h.server.drop()
        h.down()
        h.idle(1500)
        assertEquals(1, h.server.connections)
        assertTrue(h.netId in h.vm.authBlockedReconnect)
        // Reconnecting yourself still works.
        h.type("/reconnect")
        h.backFor(2)
    }

    /** A login the server refused, which reconnecting would only repeat: the server's password, or none given where one is needed. */
    private fun refusedLoginStopsReconnecting(refusal: String) {
        val h = app()
        h.server.send(refusal)
        h.waitFor { h.netId in h.vm.authBlockedReconnect }
        h.server.drop()
        h.down()
        h.idle(1500)
        assertEquals(1, h.server.connections)
        // Reconnecting yourself still works.
        h.type("/reconnect")
        h.backFor(2)
    }

    @Test
    fun aRefusedServerPasswordStopsReconnecting() = refusedLoginStopsReconnecting(":srv 464 me :Password incorrect")

    @Test
    fun anAccountRequiredStopsReconnecting() = refusedLoginStopsReconnecting(":srv FAIL * ACCOUNT_REQUIRED :Authentication required")

    @Test
    fun losingItInTheBackgroundSaysSoOnce() {
        val h = app { copy(autoReconnectEnabled = false) }
        h.background()
        h.server.drop()
        h.down()
        h.waitFor { h.notifications().any { "Lost connection to Test" in it } }
        assertEquals(1, h.notifications().count { "Lost connection" in it })
    }

    @Test
    fun comingBackSaysSo() {
        val h = app()
        h.background()
        h.server.drop()
        h.backFor(2)
        h.waitFor { h.notifications().any { "Reconnected to Test" in it } }
        // The same notification, now saying it's back, rather than both.
        assertFalse(h.notifications().any { "Lost connection" in it })
    }

    @Test
    fun typingWhileDisconnectedSaysSoAndSendsNothing() {
        val h = app { copy(autoReconnectEnabled = false) }
        h.join("#c", "me", "bob")
        h.server.drop()
        h.down()
        val before = h.server.pending().size
        h.type("hello?", "#c")
        h.waitFor { h.lines("#c").any { it.contains("Not connected") } }
        assertFalse(h.lines("#c").any { it == "hello?" })
        assertEquals(before, h.server.pending().size)
    }

    @Test
    fun whatYouTypeAfterTheConnectionDropsIsNotShownAsSent() {
        val h = app { copy(autoReconnectEnabled = false) }
        h.join("#c", "bob")
        h.server.drop()
        h.down()
        h.type("/me waves", "#c")
        h.type("/msg bob hi there", "#c")
        val notConnected = "*** " + h.ctx.getString(R.string.vm_not_connected)
        h.waitFor { h.lines("#c").count { it == notConnected } >= 2 }
        assertTrue(h.lines("#c").toString(), h.lines("#c").none { "waves" in it })
        assertTrue(h.lines("bob").toString(), h.lines("bob").none { "hi there" in it })
    }

    @Test
    fun aSpaceInTheNickOrUsernameDoesNotSplitTheRegistration() {
        val h = app(profile = { copy(nick = "my nick", altNick = "my  alt", username = "jeremiah t") })
        h.sent { it == "NICK my_nick" }
        h.sent { it.startsWith("USER jeremiah_t 0 * :") }
    }
}
