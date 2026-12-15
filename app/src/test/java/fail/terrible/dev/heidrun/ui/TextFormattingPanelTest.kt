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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Text formatting: on a phone, every colour is a full-size target. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TextFormattingPanelTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun everyColourIsAtLeast48dpOnAPhone() {
        rule.setContent {
            // A 360 dp phone, tall enough that every colour is laid out.
            Column(Modifier.width(360.dp).height(3000.dp)) {
                TextFormattingPanel(
                    boldActive = false, onBoldActiveChange = {}, chatTextStyle = TextStyle(),
                    colourForSelection = null, input = TextFieldValue(""), onInputChange = {},
                    italicActive = false, onItalicActiveChange = {}, reverseActive = false, onReverseActiveChange = {},
                    selectedBgColor = null, onSelectedBgColorChange = {}, selectedFgColor = null, onSelectedFgColorChange = {},
                    onClose = {}, underlineActive = false, onUnderlineActiveChange = {},
                )
            }
        }
        val prefix = ctx.getString(R.string.chat_fmt_colour_code, 0).substringBefore("0")
        val density = rule.density.density
        val swatches = rule.onAllNodesWithContentDescription(prefix, substring = true).fetchSemanticsNodes()
            .filter { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith(prefix) } }
        assertEquals(99, swatches.size)
        val small = swatches.filter { it.size.width / density < 47.9f || it.size.height / density < 47.9f }
            .map { it.config[SemanticsProperties.ContentDescription].first() + " " + it.size.width / density + "x" + it.size.height / density }
        assertTrue("${small.size} small: " + small.take(5), small.isEmpty())
    }
}
