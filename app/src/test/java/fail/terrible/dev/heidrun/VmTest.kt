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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The view model's tests: each starts the app with [app] and closes it after. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
abstract class VmTest {
    private val harnesses = mutableListOf<VmHarness>()

    internal fun app(
        profile: fail.terrible.dev.heidrun.data.NetworkProfile.() -> fail.terrible.dev.heidrun.data.NetworkProfile = { this },
        /** The capabilities the test server offers. */
        caps: String = "echo-message",
        /** What the test server says once logged in. */
        welcome: List<String> = DEFAULT_WELCOME,
        /** The network as it is before the app connects: its services, accounts and people. */
        network: FakeIrcState.() -> Unit = {},
        /** Whether the app gets as far as the welcome; false when it's meant to quit before. */
        registers: Boolean = true,
        /** The server echoes what's sent; off for a test that answers each send itself. */
        echoes: Boolean = true,
        /** How the sound gate spaces sounds out, from the start. */
        soundGate: SoundGateSettings = SoundGateSettings(),
        settings: UiSettings.() -> UiSettings = { this },
    ) = VmHarness(caps = caps, welcome = welcome, settings = settings, profile = profile, network = network, registers = registers, echoes = echoes, soundGate = soundGate).also { harnesses += it }

    @After
    fun tearDown() = harnesses.forEach { it.close() }
}
