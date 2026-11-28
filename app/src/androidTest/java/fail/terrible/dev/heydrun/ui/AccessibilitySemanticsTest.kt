/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fail.terrible.dev.heydrun.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import fail.terrible.dev.heydrun.ui.kit.SymbolIcon
import fail.terrible.dev.heydrun.ui.kit.dropdownSemantics

/**
 * What the screen reader is given for the app's own accessibility building blocks, so a later
 * change can't quietly undo it. Expected text comes from the app's resources, so the tests hold
 * in any device language.
 */
@RunWith(AndroidJUnit4::class)
class AccessibilitySemanticsTest {

    @get:Rule
    val rule = createComposeRule()

    private val res = InstrumentationRegistry.getInstrumentation().targetContext.resources

    @Test
    fun symbolButtonReadsItsLabelNotTheSymbol() {
        rule.setContent { SymbolIcon("⚙", "Settings") }
        rule.onNodeWithContentDescription("Settings").assertExists()
        rule.onNodeWithText("⚙").assertDoesNotExist()
    }

    @Test
    fun dropdownIsADropdownListWithItsValue() {
        rule.setContent { Box(Modifier.dropdownSemantics("Theme", "Dark", expanded = false) {}) }
        rule.onNodeWithContentDescription("Theme")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Dark"))
            .assertHasClickAction()
            // Closed, it offers to open, which screen readers say as collapsed.
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
    }

    @Test
    fun dragHandleOffersMoveActions() {
        var position = 0
        rule.setContent {
            SidebarDragHandle(
                onStart = {}, onDrag = {}, onEnd = {},
                onMoveUp = { position -= 1 },
                onMoveDown = { position += 1 },
            )
        }
        val actions = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))
            .fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(
            listOf(res.getString(R.string.networks_move_up), res.getString(R.string.networks_move_down)),
            actions.map { it.label },
        )
        rule.runOnIdle { actions.last().action() }
        assertEquals(1, position)
    }

    @Test
    fun unreadBadgeSaysWhatItCounts() {
        var spoken = ""
        rule.setContent { spoken = unreadDescription(3, 1) }
        rule.waitForIdle()
        assertEquals(
            res.getQuantityString(R.plurals.chat_unread_count, 3, 3) + ", " +
                res.getQuantityString(R.plurals.chat_mention_count, 1, 1),
            spoken,
        )
    }
}
