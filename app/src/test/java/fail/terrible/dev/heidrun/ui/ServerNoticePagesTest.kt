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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ServerNoteKind
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.labelRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Server notices: a button for each group of kinds, saying how many are shown, sound and notify,
 * and switching those as actions, opening a page with the group's kinds.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ServerNoticePagesTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)

    private var state by mutableStateOf(UiState())

    private fun show(page: SettingsCategory) {
        state = state.copy(
            settings = state.settings.copy(snoteHidden = setOf("WHOIS"), snoteSound = setOf("CONNECT"), snoteNotify = emptySet()),
            settingsRequest = SettingsRequest(page.name),
        )
        rule.setContent {
            SettingsScreen(
                state = state,
                onBack = {},
                onUpdate = { f -> state = state.copy(settings = state.settings.f()) },
                onOpenNetworks = {},
                onOpenIgnoreList = {},
                onSettingsRequestDone = { state = state.copy(settingsRequest = null) },
            )
        }
        rule.waitForIdle()
    }

    private val people get() = str(R.string.snote_group_people) + ", " + str(R.string.snote_group_shown, 3, 4) + ", " +
        str(R.string.sound_group_sounds_on, 1, 4) + ", " + str(R.string.snote_group_notify_on, 0, 4)

    private fun peopleButton(): SemanticsNodeInteraction {
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription(people))
        return rule.onNode(hasContentDescription(people))
    }

    @Test
    fun eachGroupIsAPageOfItsOwn() {
        show(SettingsCategory.SNOTES)
        val connect = str(ServerNoteKind.CONNECT.labelRes)
        assertTrue(runCatching { rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasRowWords(connect)) }.isFailure)
        peopleButton().performClick()
        rule.waitForIdle()
        rule.onRow(connect).assertExists()
        rule.onRow(str(ServerNoteKind.KILL.labelRes)).assertDoesNotExist()
    }

    @Test
    fun aGroupsButtonSwitchesItsSoundsAndNotificationsWithoutOpeningIt() {
        show(SettingsCategory.SNOTES)
        val actions = peopleButton().fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(
            listOf(R.string.setting_all_sounds_on, R.string.setting_all_sounds_off, R.string.snote_all_notify_on, R.string.snote_all_notify_off).map { str(it) },
            actions.map { it.label },
        )
        val people = setOf("CONNECT", "EXIT", "NICK", "WHOIS")
        actions[0].action()
        assertEquals(people, state.settings.snoteSound)
        actions[2].action()
        assertEquals(people, state.settings.snoteNotify)
        actions[3].action()
        assertEquals(emptySet<String>(), state.settings.snoteNotify)
    }
}
