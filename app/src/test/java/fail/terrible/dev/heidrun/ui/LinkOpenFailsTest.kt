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

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiMessage
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/** A link that nothing on the phone opens, as on a TV without a browser, says so. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LinkOpenFailsTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun noBrowser() {
        // Starting an activity nothing handles fails, as on a phone.
        shadowOf(ctx).checkActivities(true)
        ShadowToast.reset()
    }

    @Test
    fun aboutsLinksSaySo() {
        rule.setContent { AboutScreen(onBack = {}) }
        rule.onNodeWithText(ctx.getString(R.string.about_open_website)).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(ctx.getString(R.string.no_app_for_action), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun aMessagesLinkSaysSo() {
        val m = UiMessage(id = 1, timeMs = 0, from = "bob", text = "see https://a.example/x", msgId = "m1")
        val noBrowser = object : UriHandler {
            override fun openUri(uri: String) = throw IllegalArgumentException("Can't open $uri.")
        }
        rule.setContent {
            MaterialTheme {
                MessageActionsSheet(
                    ctxMsg = m, state = UiState(), viewModel = null, scope = rememberCoroutineScope(),
                    snackbarHostState = remember { SnackbarHostState() }, selNetId = "n", selBufName = "#c", myNick = "me",
                    hasReactionSupport = true, uriHandler = noBrowser, clipboard = LocalClipboard.current,
                    onSendReaction = { _, _, _ -> }, onSend = {}, announceCopied = {}, longPressedMessage = m,
                    onLongPressedMessageChange = {}, selectedMsgIds = emptySet(), onSelectedMsgIdsChange = {},
                    reactionDetails = null, onReactionDetailsChange = {}, pendingReply = null, onPendingReplyChange = {},
                    customReactionFor = null, onCustomReactionForChange = {}, copyRangeMode = false,
                    onCopyRangeModeChange = {}, confirmRedact = null, onConfirmRedactChange = {},
                )
            }
        }
        rule.onNodeWithText("https://a.example/x").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(ctx.getString(R.string.no_app_for_action), ShadowToast.getTextOfLatestToast())
    }
}
