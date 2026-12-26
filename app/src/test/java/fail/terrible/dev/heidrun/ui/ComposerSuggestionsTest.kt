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

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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

/**
 * The message field moves through the suggestions in the pop-up attached to it and uses one, by
 * action or key. It's an Android text box, driven here as a keyboard and the screen reader do.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ComposerSuggestionsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val input = mutableStateOf(TextFieldValue(""))
    private val sent = mutableListOf<String>()
    private val focus = FocusRequester()
    /** What the composer is shown with; a test can change it while it's on screen. */
    private val shown = mutableStateOf(UiState())

    private fun show(state: UiState = UiState(), nicks: List<String> = emptyList()) {
        shown.value = state
        rule.setContent {
            ChatComposer(
                boldActive = false, buffersByNet = emptyMap(), canBan = false, canKick = false, canTopic = false,
                chatTextStyle = TextStyle(), completionNicks = nicks, draftFor = { Draft("", 0) },
                focusManager = LocalFocusManager.current, formatMenu = emptyList(), inputFocus = focus,
                onInputHasFocusChange = {}, inputHistory = mutableListOf("an old line"),
                isChannel = true, italicActive = false, liveInputState = { input }, liveSelected = { "net::#chan" },
                messages = emptyList(), netName = { it }, networkIconOf = { null }, nicklist = nicks,
                onDraftChanged = { _, _, _ -> }, onSelectBuffer = {}, onSend = { sent += it }, onTypingChanged = {},
                selBufName = "#chan", selNetId = "net", selected = "net::#chan", selectedBgColor = null, selectedFgColor = null,
                onShowChanOpsChange = {}, onShowEmojiPickerChange = {}, onShowEncryptionDialogChange = {},
                splitKey = { "net" to "#chan" }, state = shown.value, typingNicks = emptySet(), underlineActive = false,
                viewModel = null, reviewLast = {}, reviewNext = {}, reviewPrevious = {},
                sendNow = { sent += input.value.text },
                inputState = input, conversationUi = remember { ConversationUiState() }, ui = remember { ChatScreenState() },
            )
        }
        // The suggestions show, and are said, while the field has focus.
        rule.runOnIdle { focus.requestFocus() }
        rule.waitForIdle()
    }

    private fun type(text: String) {
        rule.runOnIdle { input.value = TextFieldValue(text, TextRange(text.length)) }
        rule.waitForIdle()
    }

    private fun find(v: View): MessageEditText? =
        v as? MessageEditText ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }

    private val field: MessageEditText get() = find(rule.activity.window.decorView)!!

    /** The field's own actions, apart from the text box's Enter. */
    private fun actionLabels(): List<String> = rule.runOnIdle {
        field.createAccessibilityNodeInfo().actionList.filter { it.id != android.R.id.accessibilityActionImeEnter }.mapNotNull { it.label?.toString() }
    }

    private fun act(label: String) {
        rule.runOnIdle {
            val node = field.createAccessibilityNodeInfo()
            field.performAccessibilityAction(node.actionList.first { it.label == label }.id, null)
        }
        rule.waitForIdle()
    }

    /** What the suggestions' live region says now. */
    private fun said(): String {
        rule.mainClock.advanceTimeBy(1_000)
        return rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).fetchSemanticsNodes()
            .mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() }
            .firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    /** Presses [code] on a physical keyboard, with the message field focused. */
    private fun key(code: Int, meta: Int = 0) {
        rule.runOnIdle { field.requestFocus() }
        rule.runOnIdle {
            rule.activity.dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, code, 0, meta))
            rule.activity.dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_UP, code, 0, meta))
        }
        rule.waitForIdle()
    }

    @Test
    fun withSuggestionsShowingTheFieldHasActionsToMoveAndUseThem() {
        show()
        assertEquals(listOf("Repeat last speech"), actionLabels())
        type("/jo")
        assertEquals(listOf("Next suggestion", "Previous suggestion", "Use suggestion", "Repeat last speech"), actionLabels())
        act("Next suggestion")
        assertTrue(said(), said().startsWith("/join, 1 of "))
        act("Use suggestion")
        assertEquals("/join ", input.value.text)
    }

    @Test
    fun repeatLastSpeechIsThereWithEitherVoiceBesideStopSpeaking() {
        show()
        assertEquals(listOf("Repeat last speech"), actionLabels())
        rule.runOnIdle { shown.value = shown.value.let { it.copy(settings = it.settings.copy(speechEngine = fail.terrible.dev.heidrun.SpeechEngine.TEXT_TO_SPEECH)) } }
        rule.waitForIdle()
        assertEquals(listOf("Stop speaking", "Repeat last speech"), actionLabels())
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
    fun aNickIsReadBeforeItsRole() {
        show(nicks = listOf("@alice", "bob"))
        type("@al")
        assertTrue(said(), said().startsWith("alice, op, 1 of 1"))
    }

    /** The names screen readers are given for the windows showing, other than the activity's. */
    private fun windowNames(): List<String> {
        val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)!!
        @Suppress("UNCHECKED_CAST")
        val params = global.javaClass.getDeclaredField("mParams").apply { isAccessible = true }.get(global) as List<android.view.WindowManager.LayoutParams>
        val name = android.view.WindowManager.LayoutParams::class.java.getDeclaredField("accessibilityTitle")
        return rule.runOnIdle {
            params.filter { it.type != android.view.WindowManager.LayoutParams.TYPE_BASE_APPLICATION }.map { name.get(it)?.toString().orEmpty() }
        }
    }

    @Test
    fun thePopUpsWindowIsNamedSuggestions() {
        show()
        type("/jo")
        assertEquals(listOf("Suggestions"), windowNames())
        type("")
        assertEquals(emptyList<String>(), windowNames())
    }

    @Test
    fun withoutSuggestionsNothingWaitsToBeSaid() {
        // The pop-up says the suggestions; with none, there's no stop left between the messages
        // and the field for a screen reader to land on.
        show()
        rule.mainClock.advanceTimeBy(1_000)
        assertTrue(rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun downAndEnterUseASuggestionAndEnterAloneStillSends() {
        show()
        type("/jo")
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_ENTER)
        assertEquals("/join ", input.value.text)
        assertEquals(emptyList<String>(), sent)
        type(":nosuchemojiword")
        key(KeyEvent.KEYCODE_ENTER)
        assertEquals(listOf(":nosuchemojiword"), sent)
    }

    @Test
    fun tabUsesTheFirstNick() {
        show(nicks = listOf("@alice", "bob"))
        type("@al")
        key(KeyEvent.KEYCODE_TAB)
        assertEquals("alice: ", input.value.text)
    }

    @Test
    fun escapeHidesThemUntilTheTextChanges() {
        show()
        type("/jo")
        key(KeyEvent.KEYCODE_ESCAPE)
        assertEquals(listOf("Repeat last speech"), actionLabels())
        type("/joi")
        assertEquals(listOf("Next suggestion", "Previous suggestion", "Use suggestion", "Repeat last speech"), actionLabels())
    }

    @Test
    fun withoutSuggestionsUpStillRecallsTheLastMessage() {
        show()
        key(KeyEvent.KEYCODE_DPAD_UP)
        assertEquals("an old line", input.value.text)
    }

    @Test
    fun typingTheSecondColonTurnsTheNameIntoItsEmoji() {
        EmojiAssets.forget()
        EmojiAssets.load(ApplicationProvider.getApplicationContext(), "en") { true }
        show()
        type("love you :jacol")
        rule.runOnIdle { field.requestFocus(); field.text.append(":") }
        rule.waitForIdle()
        assertEquals("love you 🎃", input.value.text)
    }

    @Test
    fun theSuggestionsShowInAPopUpAttachedToTheField() {
        show()
        rule.runOnIdle { focus.requestFocus() }
        rule.waitForIdle()
        assertTrue(rule.runOnIdle { field.hasFocus() })
        type("/jo")
        assertTrue(rule.onAllNodesWithText("/join").fetchSemanticsNodes().isNotEmpty())
        type("")
        assertTrue(rule.onAllNodesWithText("/join").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun typingInTheBoxReachesTheComposerAndItsNameIsMessage() {
        show()
        rule.runOnIdle { field.setText("hello") }
        rule.waitForIdle()
        assertEquals("hello", input.value.text)
        // With text, "Message" follows the role, as a labelled field's name does; empty, it's the placeholder.
        assertEquals("Message", rule.runOnIdle { field.createAccessibilityNodeInfo().stateDescription?.toString() })
        rule.runOnIdle { field.setText("") }
        assertEquals("Message", rule.runOnIdle { field.hint?.toString() })
        assertEquals(null, rule.runOnIdle { field.createAccessibilityNodeInfo().stateDescription })
    }

    @Test
    fun withSendOnEnterOffEnterStartsANewLineAndCtrlEnterSends() {
        show(UiState().let { it.copy(settings = it.settings.copy(sendOnEnter = false)) })
        type("hello")
        key(KeyEvent.KEYCODE_ENTER)
        assertEquals(emptyList<String>(), sent)
        assertEquals("hello\n", input.value.text)
        key(KeyEvent.KEYCODE_ENTER, KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON)
        assertEquals(listOf("hello\n"), sent)
    }

    @Test
    fun aKeyboardsSendActionSends() {
        show()
        type("hi")
        rule.runOnIdle { field.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEND) }
        assertEquals(listOf("hi"), sent)
    }

    @Test
    fun theSendActionUsesASuggestionChosenAsEnterDoes() {
        show()
        type("/jo")
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        rule.runOnIdle { field.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEND) }
        assertEquals("/join ", input.value.text)
        assertEquals(emptyList<String>(), sent)
    }

    /** The keyboard's Enter key, as the field tells it when the keyboard connects. */
    private fun enterStartsANewLine(): Boolean = rule.runOnIdle {
        val info = EditorInfo()
        field.onCreateInputConnection(info)
        info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
    }

    @Test
    fun theOnScreenEnterSettingReachesTheFieldAndFollowsAChange() {
        show()
        assertTrue(enterStartsANewLine())
        rule.runOnIdle { shown.value = shown.value.let { it.copy(settings = it.settings.copy(onScreenEnterSends = true)) } }
        rule.waitForIdle()
        assertEquals(false, enterStartsANewLine())
        rule.runOnIdle { shown.value = shown.value.let { it.copy(settings = it.settings.copy(onScreenEnterSends = false)) } }
        rule.waitForIdle()
        assertTrue(enterStartsANewLine())
    }
}
