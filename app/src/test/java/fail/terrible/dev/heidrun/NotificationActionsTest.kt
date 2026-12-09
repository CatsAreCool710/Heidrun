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

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.data.ChannelPrefsCodec
import fail.terrible.dev.heidrun.push.PushNotifyPolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * A notification's buttons when Heidrun isn't running: what each does without starting the app,
 * so it still holds when the app starts.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationActionsTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val app = ctx as HeidrunApp
    private val nm = ctx.getSystemService(NotificationManager::class.java)

    private fun press(action: String, extras: Intent.() -> Unit) {
        ctx.sendBroadcast(Intent(ctx, NotificationReplyReceiver::class.java).setAction(action).apply(extras))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun Intent.on(net: String, buffer: String) {
        putExtra(NotificationHelper.EXTRA_NETWORK_ID, net)
        putExtra(NotificationHelper.EXTRA_BUFFER, buffer)
    }

    private fun pm(net: String, from: String, text: String) =
        NotificationHelper(ctx).notifyPm(networkId = net, buffer = from, text = text, from = from)

    private fun tags() = nm.activeNotifications.map { it.tag }

    @Test
    fun aNotificationFromAnEarlierRunStillWorks() {
        // As the run before this one left it: its notifications carry this.
        ctx.getSharedPreferences("notification_action_token", Context.MODE_PRIVATE).edit().putString("token", "from-before").commit()
        val tapped = Intent().putExtra(NotificationHelper.EXTRA_ACTION_TOKEN, "from-before")
        assertTrue(NotificationHelper.hasActionToken(ctx, tapped))
        // One another app made up doesn't.
        assertFalse(NotificationHelper.hasActionToken(ctx, Intent().putExtra(NotificationHelper.EXTRA_ACTION_TOKEN, "guess")))
        assertFalse(NotificationHelper.hasActionToken(ctx, Intent()))
    }

    @Test
    fun muteHoldsForAnHourWithoutStartingTheApp() {
        pm("n1", "bob", "hi")
        pm("n1", "carol", "hello")
        val before = System.currentTimeMillis()
        press(NotificationHelper.ACTION_MUTE_FOR) { on("n1", "bob") }

        assertFalse(tags().toString(), NotificationHelper.notifTagFor("n1", "bob") in tags())
        assertTrue(tags().toString(), NotificationHelper.notifTagFor("n1", "carol") in tags())
        // Kept for pushes now, and for the app when it starts.
        val policy = PushNotifyPolicy.read(ctx)
        assertTrue(policy.mutesBuffer("n1", "bob"))
        assertFalse(policy.mutesBuffer("n1", "carol"))
        assertFalse(policy.mutesBuffer("n1", "bob", nowMs = before + NotificationHelper.MUTE_FOR_MS + 60_000))
        val until = waitForStored("n1", "bob")
        assertTrue(until in before + NotificationHelper.MUTE_FOR_MS..System.currentTimeMillis() + NotificationHelper.MUTE_FOR_MS)
        assertNull(app.ircViewModelOrNull)
    }

    /** The mute the app keeps for [buffer], once the write in the background has finished. */
    private fun waitForStored(net: String, buffer: String): Long {
        val key = ChannelPrefsCodec.keyFor(bufferKey(net, buffer))
        val end = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < end) {
            val until = runBlocking { app.repo.channelPrefsFlow.first()[key]?.mutedUntilMs } ?: 0L
            if (until > 0) return until
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        throw AssertionError("the mute was never stored")
    }

    @Test
    fun markReadClearsOnlyThatConversation() {
        pm("n1", "bob", "hi")
        pm("n1", "carol", "hello")
        press(NotificationHelper.ACTION_MARK_READ) { on("n1", "bob") }
        assertEquals(listOf(NotificationHelper.notifTagFor("n1", "carol")), tags().distinct())
        assertNull(app.ircViewModelOrNull)
    }

    @Test
    fun markReadAlsoClearsAPushedMessageWithNoNetwork() {
        pm("", "bob", "pushed")
        press(NotificationHelper.ACTION_MARK_READ) { on("n1", "bob") }
        assertEquals(emptyList<String>(), tags())
    }

    @Test
    fun declineClearsTheOfferWithoutStartingTheApp() {
        NotificationHelper(ctx).notifyDccIncomingFile("n1", "bob", "a.txt")
        val id = nm.activeNotifications.single().id
        press(NotificationHelper.ACTION_DECLINE_DCC) {
            putExtra(NotificationHelper.EXTRA_NOTIF_ID, id)
            putExtra(NotificationHelper.EXTRA_NETWORK_ID, "n1")
            putExtra(NotificationHelper.EXTRA_DCC_FROM, "bob")
            putExtra(NotificationHelper.EXTRA_DCC_FILENAME, "a.txt")
        }
        assertEquals(emptyList<Int>(), nm.activeNotifications.map { it.id })
        assertNull(app.ircViewModelOrNull)
    }

    @Test
    fun aButtonMissingWhatItActsOnDoesNothing() {
        pm("n1", "bob", "hi")
        press(NotificationHelper.ACTION_MUTE_FOR) { putExtra(NotificationHelper.EXTRA_NETWORK_ID, "n1") }
        press(NotificationHelper.ACTION_MARK_READ) { putExtra(NotificationHelper.EXTRA_BUFFER, "bob") }
        assertEquals(1, tags().size)
        assertTrue(PushNotifyPolicy.read(ctx).mutedUntil.isEmpty())
    }
}
