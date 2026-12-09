/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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

import androidx.compose.runtime.Stable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextRange
import fail.terrible.dev.heidrun.UiMessage

// State holders for the chat screen, as Compose's guidance suggests for a complex screen: the
// screen's UI state lives here rather than in dozens of separate remembered values.

/** The chat screen's own UI state: which sheet or dialog is open, what's selected, and the like. */
@Stable
internal class ChatScreenState {
    var lastCtrlAMs by mutableLongStateOf(0L)
    var inputHasFocus by mutableStateOf(false)
    var colourForSelection by mutableStateOf<TextRange?>(null)
    var showNickSheet by mutableStateOf(false)
    var showNickActions by mutableStateOf(false)
    var confirmAutoAcceptFor by mutableStateOf<String?>(null)
    var selectedNick by mutableStateOf("")
    var longPressedMessage by mutableStateOf<UiMessage?>(null)
    var confirmRedact by mutableStateOf<Triple<String, String, String>?>(null)
    var customReactionFor by mutableStateOf<String?>(null)
    var reactionDetails by mutableStateOf<ReactionDetailsTarget?>(null)
    var copyRangeMode by mutableStateOf(false)
    var selectedMsgIds by mutableStateOf(emptySet<Long>())
    var expandedMsgIds by mutableStateOf(emptySet<Long>())
    var showChanOps by mutableStateOf(false)
    var showIrcOpTools by mutableStateOf(false)
    var showChanListSheet by mutableStateOf(false)
    var chanListTab by mutableIntStateOf(0) // 0=bans,1=quiets,2=excepts,3=invex
    var opsNick by mutableStateOf("")
    var opsReason by mutableStateOf("")
    var opsBanType by mutableStateOf("h")
    var showTopicQuickEdit by mutableStateOf(false)
    var showLogSearch by mutableStateOf(false)
    var showFind by mutableStateOf(false)
    var overflowExpanded by mutableStateOf(false)
    var launcherExpanded by mutableStateOf(false)
    var showEmojiPicker by mutableStateOf(false)
    /** The channel tools button, which gets focus back when its sheet closes. */
    val channelToolsButton = FocusRequester()
    /** Where the nick actions were opened from, to give focus back: a message's id, or a user list nick. */
    var nickActionsFromMsg by mutableStateOf<Long?>(null)
    var nickActionsFromList by mutableStateOf<String?>(null)
    /** A user list nick to move focus to, briefly, after the nick actions close. */
    var nicklistFocusNick by mutableStateOf<String?>(null)
    var actionsMsgId by mutableStateOf<Any?>(null)
    /** The reply waiting when the message actions opened, to tell whether they chose Reply. */
    var replyWhenActionsOpened by mutableStateOf<UiMessage?>(null)
    var showSwitcher by mutableStateOf(false)
    var flickerMsgId by mutableStateOf<Long?>(null)
    var msgIdToDisplayIdxHoisted by mutableStateOf(emptyMap<Long, Int>())
    var msgStrToDisplayIdxHoisted by mutableStateOf(emptyMap<String, Int>())
    var msgIdToTextHoisted by mutableStateOf(emptyMap<String, Pair<String?, String>>())

    /**
     * Closes what belongs to the conversation being left, so nothing left open acts on the one
     * opened instead.
     */
    fun closeBufferSheets() {
        copyRangeMode = false
        selectedMsgIds = emptySet()
        reactionDetails = null
        // Without giving focus back: what it went back to was in the conversation left.
        actionsMsgId = null
        replyWhenActionsOpened = null
        longPressedMessage = null
        confirmRedact = null
        customReactionFor = null
        nickActionsFromMsg = null
        nickActionsFromList = null
        showNickActions = false
        confirmAutoAcceptFor = null
        showChanOps = false
        showChanListSheet = false
        showTopicQuickEdit = false
    }
}

/** UI state for the open conversation, started afresh when another is opened. */
@Stable
internal class ConversationUiState {
    var pendingReply by mutableStateOf<UiMessage?>(null)
    var historyIndex by mutableIntStateOf(-1)
    var inputSnapshot by mutableStateOf("")
    var showEncryptionDialog by mutableStateOf(false)
    var showChannelSettings by mutableStateOf(false)
    var userScrolledUp by mutableStateOf(false)
    var unreadScrollTarget by mutableIntStateOf(-1)
    var hasReachedUnread by mutableStateOf(false)
    var a11yFocusKey by mutableStateOf<Any?>(null)
    var reviewPos by mutableIntStateOf(-1)
}

/** UI state for the open conversation's network, started afresh when the network changes. */
@Stable
internal class NetworkUiState {
    var showMetadataEditor by mutableStateOf(false)
    var showRegistration by mutableStateOf(false)
    var showNotifyList by mutableStateOf(false)
}

/** Where a find result is in the chat's list, and whether the list's own map said so. */
internal data class FindSpot(val index: Int, val exact: Boolean)

/**
 * Where [targetId] is in the chat's list: from [displayIdx], the list's map, or until that has it
 * (just after moving to another conversation) its place in [reversed], which drifts where lines
 * are drawn together.
 */
internal fun findSpot(targetId: Long, displayIdx: Map<Long, Int>, reversed: List<UiMessage>): FindSpot? {
    displayIdx[targetId]?.let { return FindSpot(it, exact = true) }
    val i = reversed.indexOfFirst { it.id == targetId }
    return if (i >= 0) FindSpot(i, exact = false) else null
}

/** A topic being written, starting from the channel's own. */
@Stable
internal class TopicDraft(topic: String?) {
    private var shown = topic ?: ""
    var text by mutableStateOf(shown)

    /** The channel's topic changed: shown instead, unless something else has been typed. */
    fun follow(topic: String?) {
        val edited = text != shown
        shown = topic ?: ""
        if (!edited) text = shown
    }
}

/** UI state for the channel topic, started afresh when the conversation or its topic changes. */
@Stable
internal class TopicUiState {
    var topicExpanded by mutableStateOf(false)
    var topicHasOverflow by mutableStateOf(false)
}

/**
 * Where the screen reader goes once the message actions for [msgId] close: back to the message,
 * unless they chose Reply, when the input has it. A reply already waiting before doesn't count.
 */
internal fun focusAfterActions(msgId: Any?, replyBefore: UiMessage?, replyAfter: UiMessage?): Any? =
    if (replyAfter == null || replyAfter == replyBefore) msgId else null

/** The chat screen's [ChatScreenState], kept across recompositions. */
@Composable
internal fun rememberChatScreenState(): ChatScreenState = remember { ChatScreenState() }
