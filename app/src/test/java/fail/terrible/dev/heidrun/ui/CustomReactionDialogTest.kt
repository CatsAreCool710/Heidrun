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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Custom reaction: typed, or chosen with the emoji picker from the button in its field. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CustomReactionDialogTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val sent = mutableListOf<String>()
    private var closed = false

    @Before
    fun loadEmoji() {
        EmojiAssets.forget()
        EmojiAssets.load(ctx, "en") { true }
    }

    private fun show(tone: Int = 0) = rule.setContent {
        CustomReactionDialog(key = "m1", onSend = { sent += it }, onDismiss = { closed = true }, tone = tone)
    }

    private fun pick(name: String, emoji: String) {
        rule.onNodeWithContentDescription(ctx.getString(R.string.chat_cd_emoji)).performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText(ctx.getString(R.string.emoji_search)).performTextInput(name)
        rule.onNodeWithText(emoji).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun send() = rule.onNodeWithText(ctx.getString(R.string.chat_react_send)).performSemanticsAction(SemanticsActions.OnClick)

    @Test
    fun anEmojiPickedGoesInTheFieldToSend() {
        show()
        pick("thumbs up", "👍")
        send()
        assertEquals(listOf("👍"), sent)
        assertTrue(closed)
    }

    @Test
    fun theSkinToneSetIsTheOnePicked() {
        show(tone = 2)
        pick("thumbs up", "👍🏼")
        send()
        assertEquals(listOf("👍🏼"), sent)
    }

    @Test
    fun anEmojiGoesAfterWhatsTyped() {
        show()
        // Named with "(required)" after it.
        rule.onNodeWithText(ctx.getString(R.string.chat_react_custom_hint), substring = true).performTextInput("nice ")
        pick("party popper", "🎉")
        send()
        assertEquals(listOf("nice 🎉"), sent)
    }

    private val field get() = rule.onNodeWithText(ctx.getString(R.string.chat_react_custom_hint), substring = true)

    @Test
    fun theLimitNeverCutsAnEmojiInTwo() {
        show()
        // 31 letters and an emoji of two units go past 32: the emoji is left out whole.
        field.performTextInput("a".repeat(31) + "\uD83D\uDC4D")
        send()
        assertEquals(listOf("a".repeat(31)), sent)
    }

    @Test
    fun theLimitNeverCutsAJoinedEmoji() {
        show()
        // A family, three people joined by zero-width joiners: eight units, none of it kept.
        field.performTextInput("a".repeat(28) + "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67")
        send()
        assertEquals(listOf("a".repeat(28)), sent)
    }

    @Test
    fun anEmojiThatWontFitSaysSo() {
        show()
        field.performTextInput("a".repeat(31))
        pick("thumbs up", "\uD83D\uDC4D")
        rule.onNodeWithText(ctx.getString(R.string.chat_react_no_room), substring = true, useUnmergedTree = true).assertExists()
        send()
        assertEquals(listOf("a".repeat(31)), sent)
    }
}
