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

package fail.terrible.dev.heidrun.push

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.push.WebPushManager.Subscription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The push subscriptions kept: one per server key, ZNC's apart, each forgotten on its own. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WebPushManagerTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun nothingIsKeptUntilADistributorGivesAnEndpoint() {
        assertNull(WebPushManager.subscription(ctx))
        assertNull(WebPushManager.zncEndpoint(ctx))
    }

    @Test
    fun aSubscriptionMissingAKeyIsNone() {
        WebPushManager.storeSubscription(ctx, "https://push.example/a", "", "pub")
        assertNull(WebPushManager.subscription(ctx))
    }

    @Test
    fun theFirstKeyHasTheDefaultAndAnotherGetsItsOwn() {
        assertEquals("default", WebPushManager.instanceFor(ctx, "K1"))
        WebPushManager.selectDistributor(ctx, "org.example.distributor", "K1")
        assertEquals("K1", WebPushManager.subscribedVapid(ctx))
        assertEquals("default", WebPushManager.instanceFor(ctx, "K1"))
        assertEquals("default", WebPushManager.instanceFor(ctx, null))
        val other = WebPushManager.instanceFor(ctx, "K2")
        assertNotEquals("default", other)
        assertEquals(other, WebPushManager.instanceFor(ctx, "K2"))
        assertNotEquals(other, WebPushManager.instanceFor(ctx, "K3"))

        WebPushManager.storeSubscription(ctx, "https://push.example/one", "a1", "p1")
        WebPushManager.storeSubscription(ctx, "https://push.example/two", "a2", "p2", instance = other)
        assertEquals(Subscription("https://push.example/one", "a1", "p1"), WebPushManager.subscription(ctx, "K1"))
        assertEquals(Subscription("https://push.example/two", "a2", "p2"), WebPushManager.subscription(ctx, "K2"))

        WebPushManager.clearSubscription(ctx, other)
        assertNull(WebPushManager.subscription(ctx, "K2"))
        assertEquals(Subscription("https://push.example/one", "a1", "p1"), WebPushManager.subscription(ctx))
    }

    @Test
    fun zncHasItsOwnEndpointAndAKeptSecret() {
        WebPushManager.storeSubscription(ctx, "https://push.example/main", "a", "p")
        WebPushManager.storeSubscription(ctx, "https://push.example/znc", "za", "zp", instance = WebPushManager.ZNC_INSTANCE)
        assertEquals("https://push.example/znc", WebPushManager.zncEndpoint(ctx))
        assertEquals("https://push.example/main", WebPushManager.subscription(ctx)!!.endpoint)

        val secret = WebPushManager.zncSecret(ctx)
        assertTrue(secret, secret.matches(Regex("[0-9a-f]{32}")))
        assertEquals(secret, WebPushManager.zncSecret(ctx))

        WebPushManager.clearSubscription(ctx, WebPushManager.ZNC_INSTANCE)
        assertNull(WebPushManager.zncEndpoint(ctx))
        assertEquals("https://push.example/main", WebPushManager.subscription(ctx)!!.endpoint)
    }
}
