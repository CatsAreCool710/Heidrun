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

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.script.ScriptInfo
import fail.terrible.dev.heidrun.script.ScriptsUiState
import fail.terrible.dev.heidrun.ui.kit.LocalFeedback
import fail.terrible.dev.heidrun.ui.script.ScriptsScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A script being edited when Android ends Heidrun: its unsaved text is kept in Heidrun's own
 * storage as Heidrun goes to the background, and offered back, to keep or discard, when the editor
 * opens again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScriptEditorDraftTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun str(id: Int, vararg a: Any) = rule.activity.getString(id, *a)

    private val sources = mutableMapOf("greet.hex" to "on(\"x\")")
    /** The drafts kept, by script: Heidrun's own storage, which outlasts it. */
    private val drafts = mutableMapOf<String, String>()
    private val said = mutableListOf<String>()

    private fun show(tester: StateRestorationTester) = tester.setContent {
        CompositionLocalProvider(LocalFeedback provides { said += it }) {
            MaterialTheme {
                ScriptsScreen(
                    state = ScriptsUiState(listOf(ScriptInfo("greet.hex", "hex", enabled = false, error = null)), "hex"),
                    onBack = {}, onToggle = { _, _ -> }, onRemove = {}, onReloadAll = {}, onImportFile = {},
                    onPaste = { n, s -> sources[n] = s },
                    onRead = { sources[it] },
                    draftFor = { drafts[it] },
                    onKeepDraft = { n, t -> drafts[n] = t },
                    onDropDraft = { drafts.remove(it) },
                )
            }
        }
    }

    private fun edit() = rule.onNodeWithContentDescription(str(R.string.edit_named, "greet.hex")).performScrollTo().performClick()
    private fun field() = rule.onNode(hasSetTextAction())
    private fun shown(t: String) = rule.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()
    private fun restoredNotice() = str(R.string.editor_changes_restored)

    /** Heidrun goes to the background, as Android may end it there. */
    private fun backgroundedAndBack() {
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
    }

    @Test
    fun unsavedChangesAreKeptAndOfferedBackAfterAndroidEndsHeidrun() {
        val tester = StateRestorationTester(rule)
        show(tester)
        edit()
        field().performTextReplacement("on(\"y\")")
        backgroundedAndBack()
        assertEquals("on(\"y\")", drafts["greet.hex"])

        // Ended, and brought back: the editor opens again on the script, with the changes.
        tester.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        assertTrue("it says so", shown(restoredNotice()))
        assertEquals(listOf(restoredNotice()), said)
        field().assertTextContains("on(\"y\")", substring = true)

        rule.onNodeWithText(str(R.string.editor_keep_restored)).performClick()
        assertFalse(shown(restoredNotice()))
        rule.onNodeWithText(str(R.string.save)).performClick()
        assertEquals("on(\"y\")", sources["greet.hex"])
        assertNull("saving forgets the draft", drafts["greet.hex"])
    }

    @Test
    fun discardingThemPutsTheSavedScriptBack() {
        drafts["greet.hex"] = "on(\"draft\")"
        val tester = StateRestorationTester(rule)
        show(tester)
        edit()
        assertTrue(shown(restoredNotice()))
        field().assertTextContains("on(\"draft\")", substring = true)

        rule.onNodeWithText(str(R.string.editor_discard)).performClick()
        assertFalse(shown(restoredNotice()))
        field().assertTextContains("on(\"x\")", substring = true)
        assertNull(drafts["greet.hex"])
        // Nothing changed now: Cancel leaves without asking.
        rule.onNodeWithText(str(R.string.cancel)).performClick()
        rule.onNodeWithText(str(R.string.scripts_browse)).assertExists()
    }

    @Test
    fun withNothingUnsavedNoDraftIsKept() {
        val tester = StateRestorationTester(rule)
        show(tester)
        edit()
        backgroundedAndBack()
        assertNull(drafts["greet.hex"])
        field().performTextReplacement("on(\"y\")")
        rule.onNodeWithText(str(R.string.save)).performClick()
        backgroundedAndBack()
        assertNull(drafts["greet.hex"])
    }

    @Test
    fun leavingWithoutSavingForgetsTheDraft() {
        drafts["greet.hex"] = "on(\"draft\")"
        val tester = StateRestorationTester(rule)
        show(tester)
        edit()
        rule.onNodeWithText(str(R.string.cancel)).performClick()
        // Asked first, as there are unsaved changes; Discard leaves.
        rule.onNodeWithText(str(R.string.editor_discard_title)).assertExists()
        rule.onNode(hasText(str(R.string.editor_discard)) and hasAnyAncestor(isDialog())).performClick()
        assertNull(drafts["greet.hex"])
    }
}
