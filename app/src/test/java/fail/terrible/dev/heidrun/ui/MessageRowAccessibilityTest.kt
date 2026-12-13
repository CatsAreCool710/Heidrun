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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.NickStyle
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SpeechExtra
import fail.terrible.dev.heidrun.UiMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A chat message as a screen reader meets it: one line, in the words read-aloud uses, with who
 * sent it, its state, and its reply, copy, react, delete, links and channels as actions.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MessageRowAccessibilityTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int, vararg args: Any) = ctx.getString(id, *args)

    private var replied = 0
    private var copied = 0
    private var opened = mutableListOf<Pair<String, String>>()

    /** [m] shown as one row, read as "<from> <text>", with the parts given. */
    private fun show(
        m: UiMessage,
        copyRange: Boolean = false,
        selected: Boolean = false,
        displayName: String? = null,
        readByPeer: Boolean = false,
        onDelete: (() -> Unit)? = null,
        onAddReaction: ((String) -> Unit)? = null,
        myNick: String? = "me",
        extras: Set<SpeechExtra> = SpeechExtra.entries.toSet(),
    ) {
        rule.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalMessageSpeech provides { msg -> "${msg.from} ${msg.text}" },
                    LocalListPosition provides ListPosition(37, 400),
                    LocalSpeechExtras provides extras,
                ) {
                    SingleMessageItem(
                        m = m, readByPeer = readByPeer, ts = "12:00", nickStyle = NickStyle.ANGLE, timestampColor = null,
                        isFlickering = false, flickerAlpha = { 0f }, isFindMatch = false, isFindCurrent = false, findHighlight = null,
                        isSelectedForCopy = selected, isExpanded = false, onToggleExpanded = {}, copyRangeMode = copyRange,
                        selBufName = "#c", messages = listOf(m), reversedMessages = listOf(m), listState = rememberLazyListState(),
                        msgIdToDisplayIdx = emptyMap(), msgStrToDisplayIdx = emptyMap(), myNick = myNick,
                        onAddReaction = onAddReaction, msgIdToText = emptyMap(), scope = rememberCoroutineScope(),
                        chatTextStyle = MaterialTheme.typography.bodyMedium, motdStyle = MaterialTheme.typography.bodySmall,
                        motdFontSizeSp = 12f, linkStyle = SpanStyle(), onAnnotationClick = { k, v -> opened += k to v },
                        colorizeNicks = false, mircColorsEnabled = false, ansiColorsEnabled = false,
                        imagePreviewsEnabled = false, imagePreviewsWifiOnly = true,
                        nickColor = { Color.Unspecified }, displayNick = { it },
                        onToggleSelected = {}, onLongPress = {}, onSwipeReply = { replied++ },
                        onCopy = { copied++ }, onDelete = onDelete, displayName = displayName,
                    )
                }
            }
        }
    }

    private fun msg(text: String, from: String? = "bob", msgId: String? = "m1", vararg flags: String) = UiMessage(
        id = 1, timeMs = 0, from = from, text = text, msgId = msgId,
        isMention = "mention" in flags, pending = "pending" in flags, failed = "failed" in flags,
        fromOper = "oper" in flags, fromBot = "bot" in flags,
    )

    private fun SemanticsNodeInteraction.actions(): List<CustomAccessibilityAction> =
        fetchSemanticsNode().config.getOrElse(SemanticsActions.CustomActions) { emptyList() }

    @Test
    fun aMessageIsReadAsOneLineInItsSpokenWords() {
        show(msg("hello there"))
        rule.onNodeWithContentDescription("bob hello there")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
            // "37 of 400": where it is in the backlog.
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo))
        val click = rule.onNodeWithContentDescription("bob hello there").fetchSemanticsNode().config[SemanticsActions.OnClick]
        assertEquals(str(R.string.chat_message_actions), click.label)
    }

    @Test
    fun theLineHasItsWordsItselfToReadByCharacterOrWord() {
        show(msg("hello there"))
        // A screen reader moving by character or word reads the focused line's own words. Were it
        // to merge its parts, Compose would move them onto a part made up to hold them.
        val row = rule.onNodeWithContentDescription("bob hello there", useUnmergedTree = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
            .fetchSemanticsNode()
        assertFalse(row.config.isMergingSemanticsOfDescendants)
    }

    @Test
    fun replyCopyAndTheNicksOptionsAreActions() {
        show(msg("hello"))
        val row = rule.onNodeWithContentDescription("bob hello")
        val labels = row.actions().map { it.label }
        assertEquals(listOf(str(R.string.chat_reply_to, "bob"), str(R.string.copy), str(R.string.chat_user_options, "bob")), labels)
        row.actions().first().action()
        row.actions()[1].action()
        assertEquals(1, replied)
        assertEquals(1, copied)
    }

    @Test
    fun eachLinkAndChannelIsAnActionToo() {
        show(msg("see https://example.org/a and join #heidrun"))
        val labels = rule.onNodeWithContentDescription("bob see https://example.org/a and join #heidrun").actions().map { it.label }
        assertTrue(labels.toString(), str(R.string.chat_open_link, "https://example.org/a") in labels)
        assertTrue(labels.toString(), str(R.string.chat_join_channel, "#heidrun") in labels)
    }

    @Test
    fun aMessageNamingManyChannelsAndLinksKeepsItsOwnActionsAndFewerThanComposeAllows() {
        val text = (1..40).joinToString(" ") { "#c$it" } + " " + (1..40).joinToString(" ") { "https://example.org/$it" }
        show(msg(text), onDelete = {}, onAddReaction = {})
        val labels = rule.onNodeWithContentDescription("bob $text").actions().map { it.label }
        // Compose stops the app when a screen reader reads an item with 32 actions or more.
        assertTrue("${labels.size} actions", labels.size < 32)
        val own = listOf(
            str(R.string.chat_reply_to, "bob"), str(R.string.copy), str(R.string.chat_react_custom),
            str(R.string.chat_delete_message), str(R.string.chat_user_options, "bob"),
        )
        assertEquals(own, labels.filter { it in own })
        // Some of each, from the start of the message.
        assertTrue(labels.toString(), str(R.string.chat_join_channel, "#c1") in labels)
        assertTrue(labels.toString(), str(R.string.chat_open_link, "https://example.org/1") in labels)
    }

    @Test
    fun reactAndDeleteOnlyForAMessageWithAnId() {
        show(msg("hi"), onDelete = {}, onAddReaction = {})
        val labels = rule.onNodeWithContentDescription("bob hi").actions().map { it.label }
        assertTrue(str(R.string.chat_react_custom) in labels)
        assertTrue(str(R.string.chat_delete_message) in labels)
    }

    @Test
    fun withoutAnIdThereIsNothingToReactToOrDelete() {
        show(msg("hi", msgId = null), onDelete = {}, onAddReaction = {})
        val labels = rule.onNodeWithContentDescription("bob hi").actions().map { it.label }
        assertTrue(str(R.string.chat_react_custom) !in labels)
        assertTrue(str(R.string.chat_delete_message) !in labels)
    }

    @Test
    fun anOperatorOrBotIsSaidFirstAndADisplayNameAfterTheNick() {
        show(msg("hi", "bob", "m1", "oper"), displayName = "Robert")
        val said = str(R.string.chat_oper_prefix).trim() + " bob hi, (Robert)"
        rule.onNodeWithContentDescription(said).assertExists()
    }

    @Test
    fun aBotIsSaidFirst() {
        show(msg("hi", "bob", "m1", "bot"))
        rule.onNodeWithContentDescription(str(R.string.chat_bot_prefix).trim() + " bob hi").assertExists()
    }

    @Test
    fun whatsUntickedIsntSaid() {
        show(msg("hi", "bob", "m1", "oper", "bot"), displayName = "Robert", extras = emptySet())
        rule.onNodeWithContentDescription("bob hi").assertExists()
    }

    @Test
    fun aMentionSendingAndFailingAreSaidAsItsState() {
        show(msg("me: look", "bob", "m1", "mention"))
        rule.onNodeWithContentDescription("bob me: look")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, str(R.string.chat_mentions_you)))
    }

    @Test
    fun aMessageStillSendingSaysSo() {
        show(msg("on its way", "me", null, "pending"))
        rule.onNodeWithContentDescription("me on its way")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, str(R.string.chat_sending)))
    }

    @Test
    fun aMessageNotDeliveredSaysSo() {
        show(msg("lost", "me", null, "failed"))
        rule.onNodeWithContentDescription("me lost")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, str(R.string.chat_not_delivered)))
    }

    @Test
    fun whenChoosingWhatToCopyEachIsACheckbox() {
        show(msg("pick me"), copyRange = true, selected = true)
        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
    }
}
