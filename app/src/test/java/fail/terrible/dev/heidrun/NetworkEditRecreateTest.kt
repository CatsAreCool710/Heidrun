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

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.data.AutoJoinChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The network editor open in the real window while it's made again within one run, as for a change
 * of font size or language: a password and channel key typed there are still there, and Heidrun
 * doesn't say they weren't kept.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NetworkEditRecreateTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<HeidrunApp>()
    private fun text(id: Int) = app.getString(id)

    private fun open(section: Int) {
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text(section)))
        rule.onNodeWithText(text(section)).performClick()
    }
    private fun back() = rule.onNodeWithContentDescription(text(R.string.back)).performClick()
    private fun type(label: Int, value: String) = rule.onNodeWithText(text(label)).performScrollTo().performTextReplacement(value)
    private fun typeIn(label: Int, value: String) =
        rule.onNode(hasSetTextAction() and hasText(text(label))).performScrollTo().performTextReplacement(value)

    private fun waitFor(what: () -> Boolean) {
        val until = System.currentTimeMillis() + 10_000
        while (!what()) {
            check(System.currentTimeMillis() < until) { "timed out waiting" }
            rule.waitForIdle()
            Thread.sleep(20)
        }
    }

    /** Heidrun's window open, past the first start's welcome and setup, on Add network. */
    private fun addingANetwork(): ActivityScenario<MainActivity> {
        FakeAndroidKeyStore.install()
        val vm = app.ircViewModel
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        waitFor { vm.state.value.settingsLoaded && vm.networksRead.value }
        vm.updateSettings {
            copy(welcomeCompleted = true, setupStepsDone = SetupStep.ALL, permissionsStepDone = true, helpStepDone = true)
        }
        vm.startAddNetwork()
        return scenario
    }

    @Test
    fun aTypedPasswordAndChannelKeyOutliveTheWindowBeingMadeAgain() {
        val vm = app.ircViewModel
        val scenario = addingANetwork()
        val id = vm.state.value.editingNetwork!!.id
        rule.waitForIdle()
        open(R.string.network_section_connection)
        type(R.string.network_server_password_label, "typed secret")
        back()
        open(R.string.network_section_autojoin)
        typeIn(R.string.network_section_autojoin, "#typed typedkey")

        scenario.recreate()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()

        assertTrue("no notice", rule.onAllNodesWithText(text(R.string.network_passwords_not_kept).substringBefore("%1"), substring = true)
            .fetchSemanticsNodes().isEmpty())
        rule.onNodeWithText("#typed typedkey").assertExists()
        rule.onNodeWithText(text(R.string.save)).performClick()
        waitFor { vm.state.value.editingNetwork == null && vm.state.value.networks.any { it.id == id } }
        assertEquals(listOf(AutoJoinChannel("#typed", "typedkey")), vm.state.value.networks.first { it.id == id }.autoJoin)
        assertEquals("typed secret", vm.repo.secretStore.getServerPassword(id))
        // Saved: the edit has ended, and what was typed isn't held any longer.
        assertFalse(vm.networkEditSecrets.isHolding())
        scenario.close()
    }

    @Test
    fun whatsHeldIsLetGoWhenTheWindowIsClosed() {
        val vm = app.ircViewModel
        val scenario = addingANetwork()
        rule.waitForIdle()
        open(R.string.network_section_connection)
        type(R.string.network_server_password_label, "typed secret")
        // To the background, where the window keeps its state, and so the editor's is held.
        scenario.moveToState(Lifecycle.State.CREATED)
        assertTrue(vm.networkEditSecrets.isHolding())

        // Closed, such as by Back or swiping Heidrun away, with the edit still open.
        scenario.onActivity { it.finish() }
        scenario.close()
        assertFalse(vm.networkEditSecrets.isHolding())
    }
}
