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

import android.os.Looper
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** Auto-away: away after Heidrun has been in the background a while, and back on returning. */
class VmAutoAwayTest : VmTest() {
    private fun autoAway(settings: UiSettings.() -> UiSettings = { this }) =
        app { copy(away = AwayChoices(auto = true, autoMinutes = 1)).settings() }

    /** Heidrun goes to the background, as switching away from it does. */
    private fun VmHarness.leave() {
        background()
        vm.onAutoAwayAppActive(false)
    }

    /** Heidrun comes back on screen. */
    private fun VmHarness.comeBack() {
        AppVisibility.isForeground = true
        AppVisibility.isActivityStarted = true
        vm.onAutoAwayAppActive(true)
    }

    /** [seconds] pass on Android's clock, with what was due meanwhile run. */
    private fun VmHarness.later(seconds: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))
        hear(":srv NOTICE me :later")
    }

    private fun VmHarness.aways() = server.pending().filter { it.startsWith("AWAY") }

    @Test
    fun awayAfterTheTimeAndBackOnReturning() {
        val h = autoAway()
        h.leave()
        h.later(130)
        h.sent { it == "AWAY :Away (auto)" }
        h.comeBack()
        h.sent { it == "AWAY" }
    }

    @Test
    fun returningSoonerNeverGoesAway() {
        val h = autoAway()
        h.leave()
        h.later(30)
        h.comeBack()
        h.later(130)
        assertTrue(h.aways().toString(), h.aways().isEmpty())
    }

    @Test
    fun awayYouSetYourselfIsLeftAlone() {
        val h = autoAway()
        h.vm.sendInput("/away out to lunch", h.vm.bufKey(h.netId, "*server*"))
        h.sent { it == "AWAY :out to lunch" }
        h.hear(":srv 306 me :You have been marked as being away")
        h.leave()
        h.later(130)
        h.comeBack()
        h.later(1)
        assertTrue(h.aways().toString(), h.aways() == listOf("AWAY :out to lunch"))
    }

    @Test
    fun offByDefault() {
        val h = app()
        h.leave()
        h.later(15 * 60)
        assertTrue(h.aways().toString(), h.aways().isEmpty())
    }

    @Test
    fun yourOwnMessage() {
        val h = autoAway { copy(away = away.copy(autoMessage = "gone for a walk")) }
        h.leave()
        h.later(130)
        h.sent { it == "AWAY :gone for a walk" }
    }

    @Test
    fun aReconnectWhileAwayGoesAwayAgain() {
        val h = autoAway()
        h.leave()
        h.later(130)
        h.sent { it == "AWAY :Away (auto)" }
        h.server.drop()
        h.waitFor { h.server.connections >= 2 && h.vm.runtimes[h.netId]?.client?.registered == true }
        h.waitFor { h.aways().count { it == "AWAY :Away (auto)" } >= 2 }
    }
}
