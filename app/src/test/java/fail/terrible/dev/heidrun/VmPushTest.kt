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

import fail.terrible.dev.heidrun.push.HexPushService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import org.unifiedpush.android.connector.data.PushMessage

/** A push for something the connection has brought already, or brings after: one alert, not two. */
class VmPushTest : VmTest() {
    /** The app's view model is [VmHarness.vm], as the push service finds it through [HeidrunApp]. */
    private fun VmHarness.asTheApps(): VmHarness {
        val f = HeidrunApp::class.java.getDeclaredField("ircViewModelDelegate")
        f.isAccessible = true
        f.set(ctx as HeidrunApp, lazyOf(vm))
        return this
    }

    /** [line] as the server would push it, once the app has the settings the push service reads. */
    private fun VmHarness.pushed(line: String) {
        waitFor { fail.terrible.dev.heidrun.push.PushNotifyPolicy.read(ctx).notificationsEnabled }
        Robolectric.buildService(HexPushService::class.java).create().get()
            .onMessage(PushMessage(line.toByteArray(), true), "default")
    }

    @Test
    fun aMentionSoundedWhileOpenDoesntNotifyAgainByPush() {
        // While you're using Heidrun off: the mention sounds, and nothing is posted.
        val h = app(caps = "message-tags", settings = { copy(notifyWhileOpen = false) }).asTheApps()
        h.join("#c", "alice")
        val line = "@msgid=m1 :alice!a@h PRIVMSG #c :me: look at this"
        h.hear(line)
        h.pushed(line)
        assertTrue(h.notifications().toString(), h.notifications().none { "look at this" in it })
    }

    @Test
    fun anInviteNotifiesOnceWhetherByPushOrTheConnection() {
        val h = app(caps = "message-tags").asTheApps()
        h.background()
        val line = "@msgid=i1 :alice!a@h INVITE me #x"
        h.hear(line)
        h.pushed(line)
        assertEquals(h.notifications().toString(), 1, h.notifications().count { "#x" in it })
    }

    @Test
    fun anInvitePushedFirstIsntNotifiedAgainByTheConnection() {
        val h = app(caps = "message-tags").asTheApps()
        h.background()
        val line = "@msgid=i2 :alice!a@h INVITE me #y"
        h.pushed(line)
        h.hear(line)
        assertEquals(h.notifications().toString(), 1, h.notifications().count { "#y" in it })
    }
}
