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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.ui.kit.LocalFeedback
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings, Aliases: adding one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AliasEditorTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private var state by mutableStateOf(UiState(settingsRequest = SettingsRequest(SettingsCategory.ALIASES.name)))
    private val said = mutableListOf<String>()

    private fun show() {
        rule.setContent {
            CompositionLocalProvider(LocalFeedback provides { said += it }) {
                SettingsScreen(
                    state = state, onBack = {},
                    onUpdate = { f -> state = state.copy(settings = state.settings.f()) },
                    onOpenNetworks = {}, onOpenIgnoreList = {},
                    onSettingsRequestDone = { state = state.copy(settingsRequest = null) },
                )
            }
        }
        rule.onNode(hasText(ctx.getString(R.string.settings_add_alias)) and hasClickAction()).performClick()
        rule.waitForIdle()
    }

    private val save get() = rule.onNode(hasText(ctx.getString(R.string.save)) and hasClickAction())

    @Test
    fun saveSaysWhatsMissingRatherThanBeingGreyed() {
        show()
        val before = state.settings.commandAliases
        save.assertIsEnabled().performClick()
        assertEquals(listOf(ctx.getString(R.string.kit_needed, ctx.getString(R.string.settings_alias_name))), said)
        val fields = rule.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("two words")
        save.performClick()
        assertEquals(ctx.getString(R.string.settings_alias_one_word), said.last())
        fields[0].performTextClearance()
        fields[0].performTextInput("hi")
        save.performClick()
        assertEquals(ctx.getString(R.string.kit_needed, ctx.getString(R.string.settings_alias_expansion)), said.last())
        assertEquals(before, state.settings.commandAliases)
        fields[1].performTextInput("say hello")
        save.performClick()
        assertEquals("say hello", state.settings.commandAliases["hi"])
    }
}
