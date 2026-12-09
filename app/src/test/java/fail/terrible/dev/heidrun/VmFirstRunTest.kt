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
import org.junit.Test

/** The setup steps after the welcome screen. */
class VmFirstRunTest : VmTest() {

    @Test
    fun aNewSetupOffersThePhonesOwnLightOrDarkAfterTheWelcome() {
        val h = app { copy(welcomeCompleted = false, setupStepsDone = emptySet(), themeMode = ThemeMode.DARK) }
        h.vm.completeWelcome(null, "me")
        h.waitFor { h.vm.state.value.settings.welcomeCompleted }
        assertEquals(ThemeMode.SYSTEM, h.vm.state.value.settings.themeMode)
    }

    @Test
    fun theWelcomeKeepsAThemeAlreadyChosen() {
        val h = app { copy(welcomeCompleted = false, setupStepsDone = setOf(SetupStep.LOOK), themeMode = ThemeMode.DARK) }
        h.vm.completeWelcome(null, "me")
        h.waitFor { h.vm.state.value.settings.welcomeCompleted }
        assertEquals(ThemeMode.DARK, h.vm.state.value.settings.themeMode)
    }

    @Test
    fun continuingFromLookAndFeelEndsThatStep() {
        val h = app { copy(setupStepsDone = emptySet()) }
        h.vm.completeLookStep()
        h.waitFor { SetupStep.LOOK in h.vm.state.value.settings.setupStepsDone }
        assertEquals(setOf(SetupStep.LOOK), h.vm.state.value.settings.setupStepsDone)
    }

    @Test
    fun continuingFromSoundsAndSpeechEndsThatStep() {
        val h = app { copy(setupStepsDone = setOf(SetupStep.LOOK)) }
        h.vm.completeSoundStep()
        h.waitFor { SetupStep.SOUNDS in h.vm.state.value.settings.setupStepsDone }
        assertEquals(SetupStep.ALL, h.vm.state.value.settings.setupStepsDone)
    }

    /** Choose again: set up long ago, Permissions and all, with [step] to do again. */
    private fun choosingAgain(step: String): VmHarness {
        val h = app { copy(setupStepsDone = SetupStep.ALL - step, permissionsStepDone = true) }
        h.waitFor { h.vm.state.value.settings.permissionsStepDone }
        return h
    }

    @Test
    fun lookAndFeelChosenAgainGoesBackToAppearance() {
        val h = choosingAgain(SetupStep.LOOK)
        h.vm.completeLookStep()
        h.waitFor { h.vm.state.value.settingsRequest != null }
        assertEquals(AppScreen.SETTINGS, h.vm.state.value.screen)
        assertEquals("APPEARANCE", h.vm.state.value.settingsRequest?.page)
    }

    @Test
    fun soundsAndSpeechChosenAgainGoesBackToInAppSounds() {
        val h = choosingAgain(SetupStep.SOUNDS)
        h.vm.completeSoundStep()
        h.waitFor { h.vm.state.value.settingsRequest != null }
        assertEquals(AppScreen.SETTINGS, h.vm.state.value.screen)
        assertEquals("SOUNDS", h.vm.state.value.settingsRequest?.page)
    }

    @Test
    fun aFirstSetupGoesOnToTheNextStep() {
        val h = app { copy(setupStepsDone = emptySet(), permissionsStepDone = false) }
        h.vm.completeLookStep()
        h.waitFor { SetupStep.LOOK in h.vm.state.value.settings.setupStepsDone }
        assertEquals(null, h.vm.state.value.settingsRequest)
    }
}
