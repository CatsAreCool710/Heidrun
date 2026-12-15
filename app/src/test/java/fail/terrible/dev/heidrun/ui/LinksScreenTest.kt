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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.LinkEntry
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Links: each row's menu button says which link, and removing one keeps the reader's place. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LinksScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val now = System.currentTimeMillis()
    // Kept oldest first, as the app keeps them; the screen shows the newest first.
    private val links = mutableStateOf(listOf(
        LinkEntry("n", "n::#one", "alice", "https://one.example/", "see https://one.example/", now - 60_000),
        LinkEntry("n", "n::#two", "bob", "https://two.example/", "see https://two.example/", now),
    ))

    private fun show() = rule.setContent {
        LinksScreen(
            state = UiState(links = links.value).let { it.copy(settings = it.settings.copy(collectLinks = true)) },
            onBack = {}, onFilter = {}, onOpenLink = {}, onCopy = {}, onGoToMessage = {},
            onDismiss = { e -> links.value = links.value - e }, onClearAll = {},
        )
    }

    @Test
    fun eachMenuButtonSaysWhichLink() {
        show()
        val names = rule.onAllNodesWithContentDescription(ctx.getString(R.string.links_more), substring = true, useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString() }
        assertEquals(2, names.size)
        assertTrue(names.toString(), names.any { "https://one.example/" in it })
        assertTrue(names.toString(), names.any { "https://two.example/" in it })
    }

    @Test
    fun removingALinkMovesToTheNextOne() {
        show()
        // The newest is first: removing it moves to the one after.
        val first = rule.onNodeWithContentDescription("https://two.example/, ", substring = true)
        val remove = first.fetchSemanticsNode().config[SemanticsActions.CustomActions]
            .first { it.label == ctx.getString(R.string.links_remove) }
        rule.runOnIdle { remove.action() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("https://one.example/, ", substring = true).assertIsFocused()
    }
}
