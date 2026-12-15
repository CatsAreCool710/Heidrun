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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiMessage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The floating window: messages shown whole, and its controls full-size targets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FloatingChatTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    // Real text layout, which wraps lines; Robolectric's own keeps all on one.
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aLongMessageIsShownWhole() {
        val text = (1..60).joinToString(" ") { "word$it" }
        rule.setContent {
            Box(Modifier.width(200.dp)) { FloatingLine(UiMessage(id = 1, timeMs = 0, from = "bob", text = text)) }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, substring = true).performSemanticsActionGetLayout(layouts)
        val layout = layouts.single()
        assertTrue("${layout.lineCount} lines", layout.lineCount > 3)
        assertFalse(layout.hasVisualOverflow)
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performSemanticsActionGetLayout(into: MutableList<TextLayoutResult>) {
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(into)
    }

    @Test
    fun aTabIsAtLeast48dpTall() {
        rule.setContent {
            FloatingTabs(buffers = listOf("n::#a", "n::#b"), selected = "n::#a", labelOf = { it.substringAfter("::") }, unreadOf = { 0 }, onSelect = {})
        }
        val tab = rule.onNodeWithContentDescription("#b").fetchSemanticsNode()
        assertTrue("${tab.size.height / rule.density.density} dp", tab.size.height / rule.density.density >= 47.9f)
    }

    @Test
    fun theResizeGripIsAtLeast48dp() {
        rule.setContent { FloatingComposer(onSend = {}, onKeyboard = {}, onResize = { _, _ -> }) }
        val grip = rule.onNodeWithContentDescription(ctx.getString(R.string.float_resize)).fetchSemanticsNode()
        val d = rule.density.density
        assertTrue("${grip.size.width / d} by ${grip.size.height / d} dp", grip.size.width / d >= 47.9f && grip.size.height / d >= 47.9f)
    }
}
