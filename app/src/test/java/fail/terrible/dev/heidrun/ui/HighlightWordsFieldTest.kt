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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Extra highlight words, typed one to a line. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HighlightWordsFieldTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private var state by mutableStateOf(UiState().let { it.copy(settingsRequest = SettingsRequest(SettingsCategory.NOTIFICATIONS.name)) })

    private val field = hasSetTextAction() and hasText(ctx.getString(R.string.setting_extra_highlights))

    private fun show() {
        rule.setContent {
            SettingsScreen(
                state = state,
                onBack = {},
                onUpdate = { f -> state = state.copy(settings = state.settings.f()) },
                onOpenNetworks = {},
                onOpenIgnoreList = {},
                onSettingsRequestDone = {},
            )
        }
        rule.waitForIdle()
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(field)
    }

    private fun typed() = rule.onNode(field).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    @Test
    fun aLineBeingTypedIsntTakenAway() {
        show()
        rule.onNode(field).performTextReplacement("foo")
        rule.waitForIdle()
        // A space and a blank line typed on the way stay where they are.
        rule.onNode(field).performTextReplacement("foo \n\nb")
        rule.waitForIdle()
        assertEquals("foo \n\nb", typed())
        assertEquals(listOf("foo", "b"), state.settings.extraHighlightWords)
    }

    @Test
    fun wordsChangedElsewhereAreShown() {
        show()
        rule.onNode(field).performTextReplacement("foo")
        rule.waitForIdle()
        // As /hilight bar would.
        state = state.copy(settings = state.settings.copy(extraHighlightWords = listOf("foo", "bar")))
        rule.waitForIdle()
        assertEquals("foo\nbar", typed())
    }
}
