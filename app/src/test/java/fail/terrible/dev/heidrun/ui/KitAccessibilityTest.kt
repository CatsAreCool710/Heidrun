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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ui.kit.ActionRow
import fail.terrible.dev.heidrun.ui.kit.ActionsMenuButton
import fail.terrible.dev.heidrun.ui.kit.CheckRow
import fail.terrible.dev.heidrun.ui.kit.Choice
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitDialog
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.MenuButton
import fail.terrible.dev.heidrun.ui.kit.RadioGroup
import fail.terrible.dev.heidrun.ui.kit.StepButton
import fail.terrible.dev.heidrun.ui.kit.announced
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What the app's own building blocks give a screen reader: each one's name, role, state and
 * actions, as its documentation says, so a later change can't quietly undo it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KitAccessibilityTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int, vararg args: Any) = ctx.getString(id, *args)
    private fun role(r: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, r)

    @Test
    fun aButtonIsAButtonNamedByItsLabel() {
        var pressed = 0
        rule.setContent { KitButton("Connect", { pressed++ }) }
        rule.onNodeWithText("Connect").assert(role(Role.Button)).assertHasClickAction().performClick()
        assertEquals(1, pressed)
    }

    @Test
    fun aButtonsDescriptionIsReadInsteadOfItsLabelNotBoth() {
        rule.setContent { KitButton("Import", {}, description = "Import, Libera.Chat") }
        rule.onNodeWithContentDescription("Import, Libera.Chat").assert(role(Role.Button))
        // The label inside is left out, or it would be read twice.
        rule.onAllNodesWithText("Import").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
    }

    @Test
    fun aLoadingButtonSaysSoStaysFocusableAndIgnoresPresses() {
        var pressed = 0
        var loading by mutableStateOf(false)
        rule.setContent { KitButton("Connect", { pressed++; loading = true }, loading = loading, loadingLabel = "Connecting…", doneLabel = "Connected") }
        rule.onNodeWithText("Connect").performClick()
        rule.onNodeWithText("Connecting…").assertIsEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .performClick()
        assertEquals(1, pressed)
        loading = false
        rule.waitForIdle()
        // Done: said as its state for a moment, without moving focus.
        rule.onNodeWithText("Connect")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Connected"))
    }

    @Test
    fun aLoadTheButtonDidntStartIsntSaid() {
        // As when opening a conversation fetches its history by itself.
        var loading by mutableStateOf(true)
        rule.setContent { KitButton("Load older", {}, loading = loading, loadingLabel = "Loading…", doneLabel = "Loaded") }
        rule.onNodeWithText("Loading…").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
        loading = false
        rule.waitForIdle()
        rule.onNodeWithText("Load older")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
    }

    @Test
    fun aStepButtonReadsWhatItDoesAndTheValueNow() {
        rule.setContent { StepButton("+", "Larger", "120%", {}) }
        rule.onNodeWithContentDescription("Larger", useUnmergedTree = true).assertExists()
        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "120%")).assertHasClickAction()
        rule.onAllNodesWithText("+").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
    }

    @Test
    fun anActionRowIsAButtonAndADisabledOneSaysSo() {
        rule.setContent {
            androidx.compose.foundation.layout.Column {
                ActionRow("Copy link", {}, description = "The address of this message")
                ActionRow("Delete", {}, enabled = false)
            }
        }
        rule.onNodeWithText("Copy link").assert(role(Role.Button)).assertIsEnabled()
        rule.onNodeWithText("The address of this message").assertExists()
        rule.onNodeWithText("Delete").assertIsNotEnabled()
    }

    @Test
    fun aHeadingIsOne() {
        rule.setContent { Heading("Connection") }
        rule.onNode(isHeading()).assertExists()
        rule.onNodeWithText("Connection").assert(isHeading())
    }

    @Test
    fun aRequiredFieldSaysSoAndAnErrorIsTheFieldsOwn() {
        rule.setContent { KitField("", {}, "Nickname", required = true, error = "Can't be blank") }
        val label = str(R.string.kit_required, "Nickname")
        rule.onNodeWithText(label, substring = true)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Can't be blank"))
    }

    @Test
    fun aPasswordIsMarkedAsOneUntilShown() {
        rule.setContent {
            var pw by remember { mutableStateOf("hunter2") }
            KitField(pw, { pw = it }, "Password", kind = FieldKind.PASSWORD)
        }
        val field = SemanticsMatcher.keyIsDefined(SemanticsProperties.Password)
        rule.onNode(field).assertExists()
        // The show button is a toggle, named for what it does.
        rule.onNodeWithContentDescription(str(R.string.show_secret), useUnmergedTree = true).assertExists()
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)).assertIsOff().performClick()
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)).assertIsOn()
        rule.onNode(field).assertDoesNotExist()
    }

    @Test
    fun aMenuButtonIsADropdownThatSaysWhetherItsOpen() {
        rule.setContent { MenuButton("Sort") { close -> Text("By name") } }
        rule.onNodeWithText("Sort")
            .assert(role(Role.DropdownList))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
            .performClick()
        rule.onNodeWithText("Sort").assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
        rule.onNodeWithText("By name").assertExists()
    }

    @Test
    fun aMenusWindowIsNamedMenu() = assertMenuWindowNamedMenu()

    // Plain English, as Heidrun's own language setting gives, picks a regional English over the default.
    @Test
    @Config(qualifiers = "en")
    fun aMenusWindowIsNamedMenuInPlainEnglish() = assertMenuWindowNamedMenu()

    private fun assertMenuWindowNamedMenu() {
        rule.setContent { MenuButton("Sort") { close -> Text("By name") } }
        rule.onNodeWithText("Sort").performClick()
        rule.onNodeWithText("By name").assertExists()
        // The name a screen reader says as the window opens, not Compose's "Pop-Up Window".
        val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)!!
        @Suppress("UNCHECKED_CAST")
        val params = global.javaClass.getDeclaredField("mParams").apply { isAccessible = true }.get(global) as List<android.view.WindowManager.LayoutParams>
        val names = rule.runOnIdle {
            params.filter { it.type != android.view.WindowManager.LayoutParams.TYPE_BASE_APPLICATION }.map { it.title.toString() }
        }
        assertEquals(listOf("Menu"), names)
    }

    @Test
    fun theActionsButtonIsNamedForItsThing() {
        rule.setContent { ActionsMenuButton("Actions for Libera.Chat") { Text("Edit") } }
        rule.onNodeWithContentDescription("Actions for Libera.Chat", useUnmergedTree = true).assertExists()
        rule.onNode(role(Role.DropdownList)).assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
    }

    @Test
    fun aCheckRowIsACheckboxAndADisabledOneSaysWhy() {
        rule.setContent {
            androidx.compose.foundation.layout.Column {
                var on by remember { mutableStateOf(false) }
                CheckRow("Don't ask again", on, { on = it })
                CheckRow("Save the password", false, {}, enabled = false, disabledReason = "Turn on SASL first.")
            }
        }
        rule.onNodeWithText("Don't ask again").assert(role(Role.Checkbox)).assertIsOff().performClick()
        rule.onNodeWithText("Don't ask again").assertIsOn()
        rule.onNodeWithText("Save the password").assertIsNotEnabled()
        rule.onNodeWithText("Turn on SASL first.", substring = true).assertExists()
    }

    @Test
    fun aRadioGroupsChoicesAreRadioButtonsOneSelected() {
        rule.setContent {
            var picked by remember { mutableStateOf("b") }
            RadioGroup(listOf(Choice("a", "Off"), Choice("b", "Short"), Choice("c", "Long")), picked, { picked = it })
        }
        rule.onNodeWithText("Short").assert(role(Role.RadioButton)).assertIsSelected()
        rule.onNodeWithText("Long").assertIsNotSelected().performClick()
        rule.onNodeWithText("Long").assertIsSelected()
        rule.onNodeWithText("Short").assertIsNotSelected()
        // Grouped, so a screen reader counts them ("2 of 3").
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)).assertExists()
    }

    @Test
    fun aChoicePickerIsADropdownReadWithItsValue() {
        rule.setContent { ChoicePicker("Theme", listOf(1 to "Light", 2 to "Dark"), current = 2) {} }
        rule.onNodeWithContentDescription("Theme")
            .assert(role(Role.DropdownList))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Dark"))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
    }

    @Test
    fun aGreyedChoicePickerSaysWhy() {
        rule.setContent { ChoicePicker("Voice", listOf(1 to "Default"), current = 1, enabled = false, disabledReason = "Turn on Read aloud first.") {} }
        // Why is read with its value, and there's nothing to open.
        rule.onNodeWithContentDescription("Voice")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Default, Turn on Read aloud first."))
            .assertIsNotEnabled()
        assertFalse(rule.onNodeWithContentDescription("Voice").fetchSemanticsNode().config.contains(SemanticsActions.Expand))
    }

    @Test
    fun anAnnouncedLineIsAPoliteLiveRegionWithItsText() {
        rule.setContent { Box(Modifier.announced("3 results")) }
        rule.onNodeWithContentDescription("3 results")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun aDialogsTitleIsAHeadingAndABlockedButtonSaysWhy() {
        var confirmed = false
        rule.setContent {
            KitDialog(
                title = "Identify to NickServ",
                onDismiss = {},
                confirm = DialogAction("Identify", blockedBy = "Password is needed") { confirmed = true },
            ) { Text("Enter the password.") }
        }
        rule.onNodeWithText("Identify to NickServ").assert(isHeading())
        rule.onNodeWithText("Identify").performClick()
        assertFalse(confirmed)
        rule.onNodeWithContentDescription("Password is needed")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        // Cancel comes before the main button, so it's read last.
        val order = rule.onAllNodesWithText("Cancel").fetchSemanticsNodes()
        assertEquals(1, order.size)
    }
}
