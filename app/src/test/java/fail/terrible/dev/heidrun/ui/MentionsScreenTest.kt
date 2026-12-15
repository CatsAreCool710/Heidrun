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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.MentionEntry
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Mentions: each row's remove button says which mention it removes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MentionsScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun eachRemoveButtonSaysWhichMention() {
        val now = System.currentTimeMillis()
        val mentions = listOf(
            MentionEntry("n", "n::#one", "alice", "hello me", now - 60_000),
            MentionEntry("n", "n::#two", "bob", "me again", now),
        )
        rule.setContent {
            MentionsScreen(state = UiState(mentions = mentions), onBack = {}, onOpen = {}, onDismiss = {}, onClearAll = {})
        }
        val names = rule.onAllNodesWithContentDescription(ctx.getString(R.string.mentions_dismiss), substring = true, useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString() }
        assertEquals(2, names.size)
        assertEquals(2, names.toSet().size)
        assertTrue(names.toString(), names.any { "alice" in it && "#one" in it })
        assertTrue(names.toString(), names.any { "bob" in it && "#two" in it })
    }
}
