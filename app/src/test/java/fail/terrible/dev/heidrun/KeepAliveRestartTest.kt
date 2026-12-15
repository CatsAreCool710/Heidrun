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

import android.app.Service
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Android starts the connection service again after the app was stopped, with nothing to say. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeepAliveRestartTest {
    private fun shown(service: KeepAliveService): String =
        shadowOf(service).lastForegroundNotification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString() +
            " | " + shadowOf(service).lastForegroundNotification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)

    @Test
    fun aRestartDoesntSayConnected() {
        val service = Robolectric.buildService(KeepAliveService::class.java).create().get()
        val before = shown(service)
        // As a sticky restart is: no intent at all.
        service.onStartCommand(null, Service.START_FLAG_RETRY, 1)
        assertEquals(before, shown(service))
        val connected = service.getString(R.string.vm_status_connected)
        assert(connected !in shown(service)) { shown(service) }
    }

    /**
     * After Android ended the process, the restarted service is all there is: it starts the app's
     * connections again, as nothing else will until Heidrun is opened.
     */
    @Test
    fun aRestartPicksUpTheConnections() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<HeidrunApp>()
        val service = Robolectric.buildService(KeepAliveService::class.java).create().get()
        assertNull(app.ircViewModelOrNull)
        service.onStartCommand(null, Service.START_FLAG_RETRY, 1)
        val vm = app.ircViewModelOrNull
        assertNotNull(vm)
        // Its coroutines and connections stop with the test, as an activity's store would stop them.
        androidx.lifecycle.ViewModelStore().apply { put("vm", vm!!) }.clear()
    }
}
