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

import fail.terrible.dev.heidrun.data.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The setup steps after the welcome screen. */
class VmFirstRunTest : VmTest() {

    @Test
    fun aNewSetupOffersThePhonesOwnLightOrDarkAfterTheWelcome() {
        val h = app { copy(welcomeCompleted = false, lookStepDone = false, themeMode = ThemeMode.DARK) }
        h.vm.completeWelcome(null, "me")
        h.waitFor { h.vm.state.value.settings.welcomeCompleted }
        assertEquals(ThemeMode.SYSTEM, h.vm.state.value.settings.themeMode)
    }

    @Test
    fun theWelcomeKeepsAThemeAlreadyChosen() {
        val h = app { copy(welcomeCompleted = false, lookStepDone = true, themeMode = ThemeMode.DARK) }
        h.vm.completeWelcome(null, "me")
        h.waitFor { h.vm.state.value.settings.welcomeCompleted }
        assertEquals(ThemeMode.DARK, h.vm.state.value.settings.themeMode)
    }

    @Test
    fun continuingFromLookAndFeelEndsThatStep() {
        val h = app { copy(lookStepDone = false) }
        h.vm.completeLookStep()
        h.waitFor { h.vm.state.value.settings.lookStepDone }
        assertTrue(h.vm.state.value.settings.lookStepDone)
    }
}
