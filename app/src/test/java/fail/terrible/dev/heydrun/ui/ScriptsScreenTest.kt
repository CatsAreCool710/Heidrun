/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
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

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heydrun.CatalogueScript
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.ScriptCatalogueState
import fail.terrible.dev.heydrun.ScriptRepo
import fail.terrible.dev.heydrun.script.ScriptInfo
import fail.terrible.dev.heydrun.script.ScriptsUiState
import fail.terrible.dev.heydrun.ui.script.ScriptsScreen
import fail.terrible.dev.heydrun.ui.script.scriptFileName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Scripts screen's ways into the editor: Edit on a card or a script's Browse page, and New script. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScriptsScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)

    private val saved = mutableListOf<Pair<String, String>>()

    private val greet = CatalogueScript(
        repo = ScriptRepo("https://example.org/index.json", "Example", official = true), name = "greet", version = "1.0",
        summary = "says hello", description = "Says hello.", authors = listOf("someone"), license = "GPL-3.0",
        commands = emptyList(), uses = emptyList(), categories = listOf("fun"), help = emptyMap(),
        url = "https://example.org/greet.hex", sha256 = "", size = 10,
    )

    private fun show() {
        val installed = listOf(ScriptInfo("greet.hex", "hex", enabled = false, error = null, catalogueVersion = "1.0"))
        rule.setContent {
            MaterialTheme {
                ScriptsScreen(
                    state = ScriptsUiState(installed, "hex"), onBack = {}, onToggle = { _, _ -> }, onRemove = {},
                    onReloadAll = {}, onImportFile = {}, onPaste = { n, s -> saved += n to s },
                    onRead = { if (it == "greet.hex") "on(\"x\")" else null },
                    catalogue = ScriptCatalogueState(scripts = listOf(greet)),
                )
            }
        }
    }

    @Test
    fun theFileNameGainsItsExtensionOnce() {
        assertEquals("hello.hex", scriptFileName(" hello ", "hex"))
        assertEquals("hello.hex", scriptFileName("hello.hex", "hex"))
    }

    @Test
    fun aNewScriptIsNamedThenWrittenInTheEditor() {
        show()
        rule.onNodeWithText(str(R.string.scripts_new)).performClick()
        rule.onNodeWithText(str(R.string.scripts_name_hint, "hex"), substring = true).performTextInput("hello")
        rule.onNodeWithText(str(R.string.scripts_new_write)).performClick()
        // The editor, titled with the file it saves as, empty.
        rule.onNodeWithText("hello.hex").assertExists()
        rule.onNodeWithText(str(R.string.save)).performClick()
        assertEquals(listOf("hello.hex" to ""), saved)
    }

    @Test
    fun aNameAlreadyInstalledIsntOpenedAsNew() {
        show()
        rule.onNodeWithText(str(R.string.scripts_new)).performClick()
        rule.onNodeWithText(str(R.string.scripts_name_hint, "hex"), substring = true).performTextInput("greet")
        rule.onNodeWithText(str(R.string.scripts_new_write)).performClick()
        // Still the dialog, saying why.
        assertTrue(rule.onAllNodesWithText(str(R.string.scripts_new_exists, "greet.hex"), substring = true).fetchSemanticsNodes().isNotEmpty())
        assertEquals(0, rule.onAllNodesWithText(str(R.string.editor_tools)).fetchSemanticsNodes().size)
    }

    @Test
    fun aScriptsBrowsePageHasEditAndBackReturnsThere() {
        show()
        rule.onNodeWithText(str(R.string.scripts_browse)).performClick()
        rule.onAllNodesWithText("greet", substring = true).fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        rule.onAllNodesWithText("greet", substring = true)[0].performClick()
        rule.onNodeWithContentDescription(str(R.string.edit_named, "greet")).performScrollTo().performClick()
        // The editor, with the script's source.
        rule.onNodeWithText("on(\"x\")", substring = true).assertExists()
        rule.onNodeWithText(str(R.string.cancel)).performClick()
        // Back on its page, not the list.
        rule.onNodeWithContentDescription(str(R.string.edit_named, "greet")).assertExists()
    }
}
