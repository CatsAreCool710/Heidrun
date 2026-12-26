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
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.data.EventPrefs
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.data.ChannelPrefs
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A conversation's own settings. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChannelSettingsDialogTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    /**
     * A length, as the kit's RadioGroup has it: a selectable row read as its words. The lengths
     * are the dialog's first choices; others further down have an Off too.
     */
    private fun choice(id: Int) = rule.onAllNodes(hasContentDescription(ctx.getString(id)) and isSelectable()).onFirst()

    @Test
    fun aMuteForAWhileIsTheOneChosen() {
        rule.setContent {
            ChannelSettingsDialog(name = "#heidrun", isChannel = true, prefs = ChannelPrefs(), globalEvents = EventPrefs(),
                onSave = {}, onDismiss = {})
        }
        choice(R.string.mute_8h).performScrollTo().performClick()
        choice(R.string.mute_8h).assertIsSelected()
        choice(R.string.mute_off).assertIsNotSelected()
        choice(R.string.mute_1h).assertIsNotSelected()
        choice(R.string.mute_always).assertIsNotSelected()
        // Another length, then Off, moves the choice with it.
        choice(R.string.mute_1h).performScrollTo().performClick()
        choice(R.string.mute_1h).assertIsSelected()
        choice(R.string.mute_8h).assertIsNotSelected()
        choice(R.string.mute_off).performScrollTo().performClick()
        choice(R.string.mute_off).assertIsSelected()
        choice(R.string.mute_1h).assertIsNotSelected()
    }

    private val filters = hasSetTextAction() and hasText(ctx.getString(R.string.channel_settings_filters))

    @Test
    fun aChannelsFiltersAreTypedOneToALine() {
        var saved: ChannelPrefs? = null
        rule.setContent {
            ChannelSettingsDialog(name = "#heidrun", isChannel = true, prefs = ChannelPrefs(lineFilters = listOf("*a, b*", "xdcc")),
                globalEvents = EventPrefs(), onSave = { saved = it }, onDismiss = {})
        }
        rule.onNode(filters).performScrollTo()
        // As typed, the comma in the first being part of it.
        rule.onNode(filters and hasText("*a, b*\nxdcc")).assertExists()
        rule.onNode(filters).performTextReplacement("*a, b*\n\n buy now \n*a, b*")
        rule.onNode(hasText(ctx.getString(R.string.save))).performClick()
        assertEquals(listOf("*a, b*", "buy now"), saved!!.lineFilters)
    }

    @Test
    fun aPrivateConversationHasNoFilters() {
        rule.setContent {
            ChannelSettingsDialog(name = "alice", isChannel = false, prefs = ChannelPrefs(), globalEvents = EventPrefs(), onSave = {}, onDismiss = {})
        }
        rule.onNode(filters).assertDoesNotExist()
    }
}
