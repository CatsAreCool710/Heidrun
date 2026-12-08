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
import fail.terrible.dev.heidrun.SYSINFO_PART_LIST
import fail.terrible.dev.heidrun.SYSINFO_USUAL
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
 * System info's parts: a page for each group, by how much they tell, opened from a button saying
 * how many of its parts are on, whose actions turn them all on or off.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SysinfoPagesTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)

    private var state by mutableStateOf(UiState())
    private val little = SYSINFO_PART_LIST.filter { !it.revealing }.map { it.key }.toSet()
    private val revealing = SYSINFO_PART_LIST.filter { it.revealing && !it.veryRevealing }.map { it.key }.toSet()

    private fun show(page: SettingsCategory) {
        state = state.copy(
            settings = state.settings.copy(sysinfoEnabled = true, sysinfoParts = SYSINFO_USUAL),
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

    private fun button(title: Int, on: Int, of: Int): SemanticsNodeInteraction {
        val d = str(title) + ", " + str(R.string.sysinfo_group_on, on, of)
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription(d))
        return rule.onNode(hasContentDescription(d))
    }

    @Test
    fun eachGroupOfPartsIsAPageOfItsOwn() {
        show(SettingsCategory.SYSINFO)
        val chip = str(R.string.sysinfo_part_chip)
        assertTrue(runCatching { rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasRowWords(chip)) }.isFailure)
        button(R.string.sysinfo_group_little, SYSINFO_USUAL.size, little.size).performClick()
        rule.waitForIdle()
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasRowWords(chip))
        rule.onRow(chip).assertExists()
        rule.onRow(str(R.string.sysinfo_part_timezone)).assertDoesNotExist()
    }

    @Test
    fun aGroupsButtonTurnsItsPartsOnOrOff() {
        show(SettingsCategory.SYSINFO)
        val actions = button(R.string.sysinfo_group_revealing, 0, revealing.size).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf(str(R.string.sysinfo_revealing_all_on), str(R.string.sysinfo_revealing_all_off)), actions.map { it.label })
        actions[0].action()
        assertEquals(SYSINFO_USUAL + revealing, state.settings.sysinfoParts)
        actions[1].action()
        assertEquals(SYSINFO_USUAL, state.settings.sysinfoParts)
    }
}
