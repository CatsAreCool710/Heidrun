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
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.IrcViewModel
import fail.terrible.dev.heidrun.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Encryption screen's +AGE part says what it's on for: a channel or a private conversation. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AgeControlsTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int) = ctx.getString(id)

    private fun show(target: String, isChannel: Boolean, enabled: Boolean) {
        val info = IrcViewModel.AgeUiInfo(
            available = true, myFingerprint = "ABCD EFGH", isChannel = isChannel,
            peerKnown = false, peerFingerprint = null, peerVerified = false, enabled = enabled,
        )
        rule.setContent { Column { AgeControls(ctx, target, info, {}, {}, {}) } }
    }

    @Test
    fun aChannelSaysItsOnForTheChannel() {
        show("#c", isChannel = true, enabled = true)
        rule.onNodeWithText(str(R.string.enc_this_channel)).assertExists()
        rule.onNodeWithText(str(R.string.enc_age_channel_how)).assertExists()
        rule.onNodeWithText(str(R.string.enc_age_on_channel)).assertExists()
        rule.onNodeWithText(str(R.string.enc_age_on_query)).assertDoesNotExist()
    }

    @Test
    fun aPrivateConversationSaysItsOnForTheQuery() {
        show("alice", isChannel = false, enabled = true)
        rule.onNodeWithText(str(R.string.enc_this_contact)).assertExists()
        rule.onNodeWithText(str(R.string.enc_age_query_how)).assertExists()
        rule.onNodeWithText(str(R.string.enc_age_on_query)).assertExists()
        rule.onNodeWithText(str(R.string.enc_age_on_channel)).assertDoesNotExist()
    }

    @Test
    fun aChannelWithAnUnusualPrefixIsStillAChannel() {
        // The network names its channel types; the heading and the line agree with it.
        show("~c", isChannel = true, enabled = true)
        rule.onNodeWithText(str(R.string.enc_this_channel)).assertExists()
        rule.onNodeWithText(str(R.string.enc_age_on_channel)).assertExists()
    }

    @Test
    fun offItOffersToTurnItOn() {
        show("#c", isChannel = true, enabled = false)
        rule.onNodeWithText(str(R.string.enc_age_on_channel)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.enc_turn_on_age)).assertExists()
    }
}
