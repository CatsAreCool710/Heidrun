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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ui.kit.LocalFeedback
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The IRC operator tools: what's hard to undo is asked first, and each send says so and closes the sheet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class IrcOpToolsSheetTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val sent = mutableListOf<String>()
    private val said = mutableListOf<String>()
    private var closed = 0

    private fun show() {
        rule.setContent {
            CompositionLocalProvider(LocalFeedback provides { said += it }) {
                IrcOpToolsSheet(netName = "Libera", onSend = { sent += it }, onDismiss = { closed++ })
            }
        }
        rule.waitForIdle()
    }

    private fun type(label: Int, text: String) =
        rule.onNode(hasSetTextAction() and hasText(ctx.getString(label), substring = true)).performScrollTo().performTextInput(text)

    // As a screen reader taps: the half-open sheet can leave a button outside the window.
    private fun SemanticsNodeInteraction.tap() = performSemanticsAction(SemanticsActions.OnClick)

    // Before a question is open, the only one.
    private fun button(label: Int) = rule.onNode(hasText(ctx.getString(label)) and hasClickAction())

    @Test
    fun aShunIsAskedFirstThenSentAndTheSheetCloses() {
        show()
        type(R.string.chat_nick_mask_label, "*!*@bad.example")
        type(R.string.chat_duration_label, "1d")
        button(R.string.ircop_shun).tap()
        val command = "/shun *!*@bad.example 1d " + ctx.getString(R.string.chat_no_reason)
        // Asked, not yet sent; Cancel sends nothing.
        val question = hasText(ctx.getString(R.string.ircop_sends, command))
        val inQuestion = hasAnyAncestor(hasAnyDescendant(question))
        rule.onNode(question).assertExists()
        assertEquals(emptyList<String>(), sent)
        rule.onNode(hasText(ctx.getString(R.string.cancel)) and hasClickAction() and inQuestion).tap()
        assertEquals(emptyList<String>(), sent)
        button(R.string.ircop_shun).tap()
        rule.onNode(hasText(ctx.getString(R.string.ircop_shun)) and hasClickAction() and inQuestion).tap()
        assertEquals(listOf(command), sent)
        assertEquals(listOf(ctx.getString(R.string.ircop_sent, command)), said)
        assertEquals(1, closed)
    }

    @Test
    fun aWallopsSaysItWasSentAndTheSheetCloses() {
        show()
        type(R.string.chat_message_label, "Maintenance at noon")
        button(R.string.ircop_wallops).tap()
        assertEquals(listOf("/wallops Maintenance at noon"), sent)
        assertEquals(listOf(ctx.getString(R.string.ircop_sent, "/wallops Maintenance at noon")), said)
        assertEquals(1, closed)
    }
}
