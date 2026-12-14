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

package fail.terrible.dev.heidrun

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import fail.terrible.dev.heidrun.data.Draft
import fail.terrible.dev.heidrun.ui.ChatComposer
import fail.terrible.dev.heidrun.ui.ChatScreenState
import fail.terrible.dev.heidrun.ui.ConversationUiState
import org.junit.Rule
import org.junit.Test

/** The message field's lock shows whenever the conversation is encrypted. */
class EncryptionLockTest : VmTest() {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theLockShowsForAKey() {
        val h = app()
        h.join("#c")
        val input = mutableStateOf(TextFieldValue(""))
        val key = h.vm.bufKey(h.netId, "#c")
        rule.setContent {
            val state = h.vm.state.collectAsState().value
            ChatComposer(
                boldActive = false, buffersByNet = emptyMap(), canBan = false, canKick = false, canTopic = false,
                chatTextStyle = TextStyle(), completionNicks = emptyList(), draftFor = { Draft("", 0) },
                focusManager = LocalFocusManager.current, formatMenu = emptyList(), inputFocus = remember { FocusRequester() },
                onInputHasFocusChange = {}, inputHistory = mutableListOf(),
                isChannel = true, italicActive = false, liveInputState = { input }, liveSelected = { key },
                messages = emptyList(), netName = { it }, networkIconOf = { null }, nicklist = emptyList(),
                onDraftChanged = { _, _, _ -> }, onSelectBuffer = {}, onSend = {}, onTypingChanged = {},
                selBufName = "#c", selNetId = h.netId, selected = key, selectedBgColor = null, selectedFgColor = null,
                onShowChanOpsChange = {}, onShowEmojiPickerChange = {}, onShowEncryptionDialogChange = {},
                splitKey = { h.netId to "#c" }, state = state, typingNicks = emptySet(), underlineActive = false,
                viewModel = h.vm, reviewLast = {}, reviewNext = {}, reviewPrevious = {},
                sendNow = {}, inputState = input, conversationUi = remember { ConversationUiState() }, ui = remember { ChatScreenState() },
            )
        }
        // Its fingerprint follows, which is slow to work out, so only the start is matched.
        val lock = h.ctx.getString(R.string.chat_cd_encryption_configured, "FiSH", "").substringBefore(',')
        fun locks() = rule.onAllNodesWithContentDescription(lock, substring = true).fetchSemanticsNodes()
        rule.waitForIdle()
        check(locks().isEmpty()) { "a lock before there's a key" }
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "a long enough passphrase")
        rule.waitUntil(10_000) { locks().isNotEmpty() }
        h.vm.clearE2eKeyForTarget(h.netId, "#c")
        rule.waitUntil(10_000) { locks().isEmpty() }
    }
}
