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
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.data.Draft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Insert emoji opens the emoji panel in the keyboard's place under the message field, not over the
 * screen, so the conversation and the field stay within reach; the button then brings the keyboard
 * back, as Back closes the panel. The panel's own keys show the keyboard and delete, and what goes
 * in or out is said, as focus stays in the panel.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ComposerEmojiPanelTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val input = mutableStateOf(TextFieldValue("hi "))
    private val ui = ChatScreenState()
    private val formatting = mutableStateOf(false)

    private fun show() {
        EmojiAssets.forget()
        EmojiAssets.load(ctx, "en") { true }
        rule.setContent {
            ChatComposer(
                boldActive = false, buffersByNet = emptyMap(), canBan = false, canKick = false, canTopic = false,
                chatTextStyle = TextStyle(), completionNicks = emptyList(), draftFor = { Draft("", 0) },
                focusManager = LocalFocusManager.current, formatMenu = emptyList(), inputFocus = remember { FocusRequester() },
                onInputHasFocusChange = {}, inputHistory = mutableListOf(),
                isChannel = true, italicActive = false, liveInputState = { input }, liveSelected = { "net::#chan" },
                messages = emptyList(), netName = { it }, networkIconOf = { null }, nicklist = emptyList(),
                onDraftChanged = { _, _, _ -> }, onSelectBuffer = {}, onSend = {}, onTypingChanged = {},
                selBufName = "#chan", selNetId = "net", selected = "net::#chan", selectedBgColor = null, selectedFgColor = null,
                onShowChanOpsChange = {}, onShowEmojiPickerChange = { ui.showEmojiPicker = it }, onShowEncryptionDialogChange = {},
                showFormatting = formatting.value,
                onShowFormattingChange = { formatting.value = it },
                formattingPanel = { androidx.compose.material3.Text("Bold and colours") },
                emojiPanel = {
                    EmojiPanel(
                        onPick = { e ->
                            val t = input.value.text + e
                            input.value = TextFieldValue(t, TextRange(t.length))
                        },
                    )
                },
                splitKey = { "net" to "#chan" }, state = UiState(), typingNicks = emptySet(), underlineActive = false,
                viewModel = null, reviewLast = {}, reviewNext = {}, reviewPrevious = {},
                sendNow = {},
                inputState = input, conversationUi = remember { ConversationUiState() }, ui = ui,
            )
        }
        rule.waitForIdle()
    }

    // The first, in the message row, where the panel has its own Show keyboard too.
    private fun press(description: Int, which: Int = 0) {
        rule.onAllNodesWithContentDescription(ctx.getString(description))[which].performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private val reader = shadowOf(ctx.getSystemService(AccessibilityManager::class.java))

    private fun said(): List<String> = reader.sentAccessibilityEvents
        .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
        .map { it.text.joinToString("") }

    private fun panelShown(): Boolean =
        rule.onAllNodes(androidx.compose.ui.test.hasText(ctx.getString(R.string.emoji_search))).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theEmojiPanelOpensUnderTheFieldAndTheButtonBringsTheKeyboardBack() {
        show()
        press(R.string.chat_cd_emoji)
        assertTrue(panelShown())
        // In the chat's own window: nothing over the screen to hide the conversation.
        assertTrue(rule.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodes(isPopup()).fetchSemanticsNodes().isEmpty())
        // Under the message row, not drawn over it.
        val button = rule.onAllNodesWithContentDescription(ctx.getString(R.string.chat_cd_keyboard))[0].fetchSemanticsNode().boundsInRoot
        val search = rule.onNodeWithText(ctx.getString(R.string.emoji_search)).fetchSemanticsNode().boundsInRoot
        assertTrue("panel at ${search.top}, row ends at ${button.bottom}", search.top >= button.bottom)
        press(R.string.chat_cd_keyboard)
        assertFalse(ui.showEmojiPicker)
        assertFalse(panelShown())
        rule.onNodeWithContentDescription(ctx.getString(R.string.chat_cd_emoji)).assertExists()
    }

    @Test
    fun anEmojiPickedGoesInTheFieldAndThePanelStaysOpen() {
        show()
        press(R.string.chat_cd_emoji)
        rule.onNodeWithText("😀").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals("hi 😀", input.value.text)
        assertTrue(panelShown())
    }

    @Test
    fun backClosesThePanelAndLeavesTheKeyboardAway() {
        show()
        press(R.string.chat_cd_emoji)
        val imm = shadowOf(ctx.getSystemService(android.view.inputmethod.InputMethodManager::class.java))
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertFalse(ui.showEmojiPicker)
        assertFalse(panelShown())
        // The cursor goes back to the field, without the keyboard.
        rule.mainClock.advanceTimeBy(500)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        rule.waitForIdle()
        assertFalse(imm.isSoftInputVisible)
    }

    @Test
    fun anEmojiPickedIsSaidEachTime() {
        reader.setEnabled(true)
        show()
        press(R.string.chat_cd_emoji)
        rule.onNodeWithText("😀").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText("😀").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals("hi 😀😀", input.value.text)
        assertEquals(listOf("😀 added", "😀 added"), said())
    }

    @Test
    fun deleteTakesTheWholeEmojiAndSaysWhatWent() {
        reader.setEnabled(true)
        input.value = TextFieldValue("hi 👍🏽", TextRange("hi 👍🏽".length))
        show()
        press(R.string.chat_cd_emoji)
        press(R.string.delete)
        assertEquals("hi ", input.value.text)
        press(R.string.delete)
        assertEquals("hi", input.value.text)
        assertEquals(listOf("👍🏽 deleted", "Space deleted"), said())
        assertTrue(panelShown())
    }

    @Test
    fun thePanelsShowKeyboardKeyClosesIt() {
        show()
        press(R.string.chat_cd_emoji)
        press(R.string.chat_cd_keyboard, which = 1)
        assertFalse(ui.showEmojiPicker)
        assertFalse(panelShown())
    }

    @Test
    fun textFormattingOpensUnderTheFieldAndShowKeyboardClosesIt() {
        show()
        formatting.value = true
        rule.waitForIdle()
        val field = rule.onNodeWithContentDescription(ctx.getString(R.string.chat_cd_emoji)).fetchSemanticsNode().boundsInRoot
        val panel = rule.onNodeWithText("Bold and colours").fetchSemanticsNode().boundsInRoot
        assertTrue(panel.top >= field.bottom)
        press(R.string.chat_cd_keyboard)
        assertFalse(formatting.value)
        assertTrue(rule.onAllNodes(androidx.compose.ui.test.hasText("Bold and colours")).fetchSemanticsNodes().isEmpty())
    }
}
