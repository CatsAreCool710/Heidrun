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

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SpeechLevel
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What's read aloud: a page of its own, opened from a button on Accessibility saying how many
 * kinds are read, whose actions read them all or none.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpeechLevelsPageTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)

    private var state by mutableStateOf(UiState())
    private val all = SPEECH_LEVEL_GROUPS.flatMap { g -> g.second.map { it.level } }.toSet()

    private fun show(page: SettingsCategory) {
        state = state.copy(
            settings = state.settings.copy(readMessagesAloud = true, speechLevels = setOf(SpeechLevel.PUBLIC, SpeechLevel.MSGS)),
            settingsRequest = SettingsRequest(page.name),
        )
        rule.setContent {
            SettingsScreen(
                state = state,
                onBack = {},
                onUpdate = { f -> state = state.copy(settings = state.settings.f()) },
                onOpenNetworks = {},
                onOpenIgnoreList = {},
                onSettingsRequestDone = { state = state.copy(settingsRequest = null) },
            )
        }
        rule.waitForIdle()
    }

    private val button get() = str(R.string.speech_levels_title) + ", " + str(R.string.speech_levels_on, 2, all.size)

    private fun levelsButton(): SemanticsNodeInteraction {
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription(button))
        return rule.onNode(hasContentDescription(button))
    }

    @Test
    fun theKindsReadAreAPageOfTheirOwn() {
        show(SettingsCategory.ACCESSIBILITY)
        val wallops = str(R.string.speech_level_wallops)
        assertTrue(runCatching { rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasRowWords(wallops)) }.isFailure)
        levelsButton().performClick()
        rule.waitForIdle()
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasRowWords(wallops))
        rule.onRow(wallops).assertExists()
    }

    @Test
    fun theButtonReadsThemAllOrNone() {
        show(SettingsCategory.ACCESSIBILITY)
        val actions = levelsButton().fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf(str(R.string.speech_levels_all_on), str(R.string.speech_levels_all_off)), actions.map { it.label })
        actions[0].action()
        assertTrue(state.settings.speechLevels.containsAll(all))
        actions[1].action()
        assertEquals(emptySet<SpeechLevel>(), state.settings.speechLevels.intersect(all))
    }
}
