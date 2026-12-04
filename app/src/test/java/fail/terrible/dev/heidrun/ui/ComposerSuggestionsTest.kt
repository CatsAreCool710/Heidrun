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

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.data.Draft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The message field moves through the suggestions above it and uses one, by action or key. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ComposerSuggestionsTest {
    @get:Rule
    val rule = createComposeRule()

    private val input = mutableStateOf(TextFieldValue(""))
    private val sent = mutableListOf<String>()

    private fun show(state: UiState = UiState(), nicks: List<String> = emptyList()) {
        rule.setContent {
            val focus = remember { FocusRequester() }
            ChatComposer(
                boldActive = false, buffersByNet = emptyMap(), canBan = false, canKick = false, canTopic = false,
                chatTextStyle = TextStyle(), completionNicks = nicks, draftFor = { Draft("", 0) },
                focusManager = LocalFocusManager.current, formatMenu = {}, inputFocus = focus,
                inputFormatting = MircInputTransformation(), onInputHasFocusChange = {}, inputHistory = mutableListOf("an old line"),
                isChannel = true, italicActive = false, liveInputState = { input }, liveSelected = { "net::#chan" },
                messages = emptyList(), netName = { it }, networkIconOf = { null }, nicklist = nicks,
                onDraftChanged = { _, _, _ -> }, onSelectBuffer = {}, onSend = { sent += it }, onTypingChanged = {},
                selBufName = "#chan", selNetId = "net", selected = "net::#chan", selectedBgColor = null, selectedFgColor = null,
                onShowChanOpsChange = {}, onShowEmojiPickerChange = {}, onShowEncryptionDialogChange = {},
                splitKey = { "net" to "#chan" }, state = state, typingNicks = emptySet(), underlineActive = false,
                viewModel = null, reviewLast = {}, reviewNext = {}, reviewPrevious = {},
                sendNow = { sent += input.value.text },
                inputState = input, conversationUi = remember { ConversationUiState() }, ui = remember { ChatScreenState() },
            )
        }
    }

    private fun type(text: String) {
        rule.runOnIdle { input.value = TextFieldValue(text, TextRange(text.length)) }
        rule.waitForIdle()
    }

    private val field get() = rule.onNode(hasSetTextAction())

    private fun actionLabels(): List<String> =
        field.fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label }

    private fun act(label: String) {
        val action = field.fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == label }
        rule.runOnIdle { action.action() }
        rule.waitForIdle()
    }

    /** What the suggestions' live region says now. */
    private fun said(): String {
        rule.mainClock.advanceTimeBy(1_000)
        return rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).fetchSemanticsNodes()
            .mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() }
            .firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    @OptIn(ExperimentalTestApi::class)
    private fun key(k: Key) {
        field.performSemanticsAction(SemanticsActions.RequestFocus)
        field.performKeyInput { pressKey(k) }
        rule.waitForIdle()
    }

    @Test
    fun withSuggestionsShowingTheFieldHasActionsToMoveAndUseThem() {
        show()
        assertEquals(emptyList<String>(), actionLabels())
        type("/jo")
        assertEquals(listOf("Next suggestion", "Previous suggestion", "Use suggestion"), actionLabels())
        act("Next suggestion")
        assertTrue(said(), said().startsWith("/join, 1 of "))
        act("Use suggestion")
        assertEquals("/join ", input.value.text)
    }

    @Test
    fun theFirstAndHowManyAreReadOnceTypingPausesUnlessTurnedOff() {
        show()
        type("@ali")
        type("/jo")
        assertTrue(said(), said().startsWith("/join, 1 of "))
    }

    @Test
    fun turnedOffOnlyAChosenSuggestionIsRead() {
        show(UiState().let { it.copy(settings = it.settings.copy(readSuggestions = false)) })
        type("/jo")
        assertEquals("", said())
        act("Next suggestion")
        assertTrue(said(), said().startsWith("/join, 1 of "))
    }

    @Test
    fun downAndEnterUseASuggestionAndEnterAloneStillSends() {
        show()
        type("/jo")
        key(Key.DirectionDown)
        key(Key.Enter)
        assertEquals("/join ", input.value.text)
        assertEquals(emptyList<String>(), sent)
        type(":nosuchemojiword")
        key(Key.Enter)
        assertEquals(listOf(":nosuchemojiword"), sent)
    }

    @Test
    fun tabUsesTheFirstNick() {
        show(nicks = listOf("@alice", "bob"))
        type("@al")
        key(Key.Tab)
        assertEquals("alice: ", input.value.text)
    }

    @Test
    fun escapeHidesThemUntilTheTextChanges() {
        show()
        type("/jo")
        key(Key.Escape)
        assertEquals(emptyList<String>(), actionLabels())
        type("/joi")
        assertEquals(listOf("Next suggestion", "Previous suggestion", "Use suggestion"), actionLabels())
    }

    @Test
    fun withoutSuggestionsUpStillRecallsTheLastMessage() {
        show()
        key(Key.DirectionUp)
        assertEquals("an old line", input.value.text)
    }

    @Test
    fun typingTheSecondColonTurnsTheNameIntoItsEmoji() {
        EmojiAssets.forget()
        EmojiAssets.load(ApplicationProvider.getApplicationContext(), "en") { true }
        show()
        type("love you :jacol")
        field.performSemanticsAction(SemanticsActions.RequestFocus)
        field.performTextInput(":")
        rule.waitForIdle()
        assertEquals("love you 🎃", input.value.text)
    }
}
