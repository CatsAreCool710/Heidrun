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
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The nick list as a screen reader meets it: its count, and each person with their mode, away, and actions. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NicklistAccessibilityTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int) = ctx.getString(id)

    private val did = mutableListOf<String>()

    private fun show(nicks: List<String>, away: Set<String> = emptySet(), state: UiState = UiState()) {
        rule.setContent {
            MaterialTheme {
                NicklistPane(
                    awayNicks = away, baseNick = { it.trimStart('~', '&', '@', '%', '+') }, bgLum = 1f,
                    botNicks = emptySet(), metadataAvatars = emptyMap(), metadataDisplayNames = emptyMap(),
                    metadataNickColor = { null }, nickPrefix = { n -> n.firstOrNull()?.takeIf { it in "~&@%+" } },
                    nicklist = nicks, sortedBaseNicks = nicks.map { it.trimStart('~', '&', '@', '%', '+') },
                    state = state, openNickActions = { did += "actions $it" },
                    onOpenQuery = { did += "query $it" }, onWhois = { did += "whois $it" }, onMention = { did += "mention $it" },
                )
            }
        }
    }

    @Test
    fun theCountIsAHeading() {
        show(listOf("@alice", "bob", "+carol"))
        rule.onNodeWithText(ctx.resources.getQuantityString(R.plurals.chat_nicklist_users, 3, 3)).assert(isHeading())
    }

    /** The mode and away before the nick, in the row's own words, as braille shows no state description. */
    @Test
    fun eachPersonIsReadWithTheirModeAndAway() {
        show(listOf("@alice", "bob", "+carol"), away = setOf("alice"))
        val alice = rule.onNodeWithContentDescription(str(R.string.nick_mode_op) + ", " + str(R.string.nick_away) + ", alice")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .fetchSemanticsNode().config
        assertEquals(false, alice.contains(SemanticsProperties.StateDescription))
        rule.onNodeWithContentDescription(str(R.string.nick_mode_voice) + ", carol").fetchSemanticsNode()
        // Plain, with nothing to say.
        val bob = rule.onNodeWithContentDescription("bob").fetchSemanticsNode().config
        assertEquals(false, bob.contains(SemanticsProperties.StateDescription))
    }

    @Test
    fun withNicksBeforeTheirRoleTheModeAndAwayFollowTheNick() {
        show(listOf("@alice", "bob"), away = setOf("alice"), state = UiState().let { it.copy(settings = it.settings.copy(nicklistNameFirst = true)) })
        val alice = rule.onNodeWithContentDescription("alice, " + str(R.string.nick_mode_op) + ", " + str(R.string.nick_away)).fetchSemanticsNode().config
        assertEquals(false, alice.contains(SemanticsProperties.StateDescription))
        rule.onNodeWithContentDescription("bob").fetchSemanticsNode()
    }

    @Test
    fun theUsualActionsAreOnEachRowAndADoubleTapOpensTheRest() {
        show(listOf("@alice"))
        val row = rule.onNodeWithContentDescription(str(R.string.nick_mode_op) + ", alice")
        val actions = row.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf(str(R.string.nick_open_query), str(R.string.nick_whois), str(R.string.nick_mention)), actions.map { it.label })
        actions.forEach { it.action() }
        row.performClick()
        assertEquals(listOf("query alice", "whois alice", "mention alice", "actions @alice"), did)
    }
}
