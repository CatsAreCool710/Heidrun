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

package fail.terrible.dev.heidrun.ui.kit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A row with a button inside holds its own words, read once, and the button stays its own stop. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReadsAsBesideButtonsTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun theRowHoldsItsWordsAndTheButtonStaysApart() {
        rule.setContent {
            Row(Modifier.clickable {}.readsAsBesideButtons("bob, Online")) {
                Column(Modifier.saidByItsRow()) {
                    Text("bob")
                    Text("Online")
                }
                IconButton(onClick = {}) { Icon(Icons.Default.Close, contentDescription = "Remove bob") }
            }
        }
        val row = rule.onNode(hasText("bob, Online")).fetchSemanticsNode()
        // Its own text, as a screen reader moving by character or word needs, said once.
        assertEquals(listOf("bob, Online"), row.config.getOrNull(SemanticsProperties.Text)?.map { it.text })
        assertNull(row.config.getOrNull(SemanticsProperties.ContentDescription))
        assertTrue(row.config.contains(SemanticsActions.OnClick))
        rule.onNodeWithContentDescription("Remove bob").assertHasClickAction()
    }
}
