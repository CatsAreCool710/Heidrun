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

import fail.terrible.dev.heidrun.push.WebPushManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Web Push, as soju and Ergo have it: the phone's push address given to the server with
 * WEBPUSH REGISTER, and taken back with WEBPUSH UNREGISTER.
 */
class VmWebPushTest : VmTest() {
    private val endpoint = "https://push.example/up/abc"

    private fun pushing(caps: String = "echo-message soju.im/webpush", on: Boolean = true) =
        app(caps = caps, settings = { copy(webPushEnabled = on) })

    /** The push address the distributor gives, as it arrives. */
    private fun VmHarness.addressGiven() {
        // Once the welcome has all been read, which hands over an address the phone already has.
        hear(":srv NOTICE me :welcomed")
        WebPushManager.storeSubscription(ctx, endpoint, "au", "pk")
        vm.onPushEndpointChanged()
    }

    private fun VmHarness.webpush() = server.pending().filter { "WEBPUSH " in it }

    @Test
    fun aNewPushAddressIsGivenToTheServer() {
        val h = pushing()
        h.addressGiven()
        h.sent { it.endsWith("WEBPUSH REGISTER $endpoint auth=au;p256dh=pk") }
    }

    @Test
    fun ergoIsAskedWhetherItKeepsYouConnected() {
        // Ergo pushes only while it keeps you connected.
        val h = pushing(caps = "echo-message draft/webpush draft/persistence")
        h.hear(":srv NOTICE me :welcomed")
        // Asked once on connecting, quietly, and again with the address.
        val asked = h.server.pending().count { it == "PERSISTENCE GET" }
        h.addressGiven()
        h.sent { it.endsWith("WEBPUSH REGISTER $endpoint auth=au;p256dh=pk") }
        h.waitFor { h.server.pending().count { it == "PERSISTENCE GET" } > asked }
    }

    @Test
    fun aDistributorChosenIsAskedWithTheServersKey() {
        val h = pushing(on = false)
        h.hear(":srv 005 me VAPID=serverkey :are supported")
        h.waitFor { h.vm.runtimes[h.netId]?.client?.webPushVapidKey() == "serverkey" }
        h.vm.selectPushDistributor("org.example.distributor")
        // The server's key is the first one's now; another server's would need one of its own.
        assertEquals(WebPushManager.instanceFor(h.ctx, null), WebPushManager.instanceFor(h.ctx, "serverkey"))
        assertNotEquals(WebPushManager.instanceFor(h.ctx, null), WebPushManager.instanceFor(h.ctx, "otherkey"))
    }

    @Test
    fun nothingIsGivenWithPushOff() {
        val h = pushing(on = false)
        h.addressGiven()
        h.vm.applyWebPushSetting(true)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500))
        h.hear(":srv NOTICE me :later")
        assertEquals(emptyList<String>(), h.webpush())
    }

    @Test
    fun turningPushOffTellsTheServerToForgetIt() {
        val h = pushing()
        h.hear(":srv NOTICE me :welcomed")
        WebPushManager.storeSubscription(h.ctx, endpoint, "au", "pk")
        h.vm.applyWebPushSetting(false)
        h.sent { it.endsWith("WEBPUSH UNREGISTER $endpoint") }
        h.waitFor { WebPushManager.subscription(h.ctx) == null }
    }
}
