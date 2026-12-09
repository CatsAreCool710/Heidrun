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

package fail.terrible.dev.heidrun.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.push.WebPushManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Push notifications' switch, with and without an app on the phone to bring them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WebPushSwitchTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var installed = emptyList<String>()

    @After fun lookup() { WebPushManager.distributorsOf = { org.unifiedpush.android.connector.UnifiedPush.getDistributors(it) } }

    private fun show() {
        WebPushManager.distributorsOf = { installed }
        rule.setContent {
            SettingsScreen(
                state = UiState().let { it.copy(settings = it.settings.copy(webPushEnabled = true), settingsRequest = SettingsRequest(SettingsCategory.IRC.name)) },
                onBack = {},
                onUpdate = {},
                onOpenNetworks = {},
                onOpenIgnoreList = {},
                onSettingsRequestDone = {},
            )
        }
        rule.waitForIdle()
    }

    private fun switch(): androidx.compose.ui.semantics.SemanticsConfiguration {
        val label = rule.activity.getString(R.string.setting_webpush)
        val matcher = SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState) and hasContentDescription(label, substring = true)
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)
        return rule.onNode(matcher).fetchSemanticsNode().config
    }

    @Test
    fun withNoAppToBringThemItIsOff() {
        show()
        // Not on and greyed out, which can't be turned off.
        assertEquals(ToggleableState.Off, switch()[SemanticsProperties.ToggleableState])
        assertTrue(switch().contains(SemanticsProperties.Disabled))
    }

    @Test
    fun anAppInstalledMeanwhileIsSeenOnReturn() {
        show()
        assertTrue(switch().contains(SemanticsProperties.Disabled))
        installed = listOf("org.example.push")
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
        assertFalse(switch().contains(SemanticsProperties.Disabled))
        assertEquals(ToggleableState.On, switch()[SemanticsProperties.ToggleableState])
    }
}
