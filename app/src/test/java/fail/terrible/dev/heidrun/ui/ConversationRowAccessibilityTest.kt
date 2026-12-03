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
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiBuffer
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.data.ChannelPrefs
import fail.terrible.dev.heidrun.data.ChannelPrefsCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A row of the conversation list as a screen reader meets it: its name and what's unread in words,
 * the open one alone said as selected, and close, pin and detach as actions rather than stops.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConversationRowAccessibilityTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)
    private fun plural(id: Int, n: Int) = ctx.resources.getQuantityString(id, n, n)

    private val did = mutableListOf<String>()

    private fun split(k: String) = k.substringBefore("::") to k.substringAfter("::")

    /** The rows for [names] on network "n", with "n::#a" open, as [state] has them. */
    private fun show(rows: List<Pair<String, UiBuffer?>>, state: UiState = UiState(), pins: Boolean = false) {
        rule.setContent {
            MaterialTheme {
                val scope = rememberCoroutineScope()
                val drawer = rememberDrawerState(DrawerValue.Open)
                Column {
                    for ((name, meta) in rows) {
                        val key = "n::$name"
                        BufferRowItem(
                            key = key, label = name, selected = "n::#a", meta = meta, indent = androidx.compose.ui.unit.Dp(0f),
                            closable = true, onClose = { did += "close $name" },
                            onTogglePin = if (pins) ({ did += "pin $name" }) else null,
                            onMovePin = if (pins) ({ up -> did += "move $name ${if (up) "up" else "down"}" }) else null,
                            drawerState = drawer, isWide = true, onSelectBuffer = { did += "open $it" },
                            scope = scope, splitKey = ::split, state = state,
                        )
                    }
                }
            }
        }
    }

    private fun row(name: String) = rule.onNodeWithText(name)

    @Test
    fun onlyTheOpenConversationIsSaidAsSelected() {
        show(listOf("#a" to null, "#b" to null))
        row("#a").assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
        // Not "not selected" before every other row.
        assertFalse(row("#b").fetchSemanticsNode().config.contains(SemanticsProperties.Selected))
    }

    @Test
    fun whatsUnreadIsSaidInWordsNotAsTheBadge() {
        show(listOf("#a" to UiBuffer("#a", unread = 3), "#b" to UiBuffer("#b", unread = 5, highlights = 2)))
        val a = row("#a").fetchSemanticsNode().config
        assertTrue(a[SemanticsProperties.ContentDescription].toString(), plural(R.plurals.chat_unread_count, 3) in a[SemanticsProperties.ContentDescription])
        val b = row("#b").fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
        assertTrue(b, plural(R.plurals.chat_mention_count, 2) in b)
        // The badge's own "@2" isn't read.
        assertEquals(0, rule.onAllNodesWithText("@2").fetchSemanticsNodes().size)
    }

    @Test
    fun closeIsAnActionNotAStopOfItsOwn() {
        show(listOf("#a" to null))
        val actions = row("#a").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf(str(R.string.chat_cd_close_label, "#a")), actions.map { it.label })
        actions.single().action()
        assertEquals(listOf("close #a"), did)
        // The ✕ is for touch and keys; a screen reader skips it.
        assertTrue(rule.onNodeWithText("✕").fetchSemanticsNode().config.contains(SemanticsProperties.HideFromAccessibility))
    }

    @Test
    fun choosingARowOpensIt() {
        show(listOf("#a" to null, "#b" to null))
        // As a screen reader's double-tap does it.
        row("#b").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("open n::#b"), did)
    }

    @Test
    fun aPinnedRowSaysSoAndMovesOnlyWhereItCan() {
        val prefs = mapOf(
            ChannelPrefsCodec.keyFor("n::#a") to ChannelPrefs(pinned = true, pinOrder = 1),
            ChannelPrefsCodec.keyFor("n::#b") to ChannelPrefs(pinned = true, pinOrder = 2),
        )
        val state = UiState(channelPrefs = prefs, buffers = mapOf("n::#a" to UiBuffer("#a"), "n::#b" to UiBuffer("#b")))
        show(listOf("#a" to null, "#b" to null), state = state, pins = true)
        val a = row("#a").fetchSemanticsNode().config
        assertTrue(str(R.string.buffer_pinned) in a[SemanticsProperties.ContentDescription])
        assertEquals(
            listOf(str(R.string.buffer_unpin, "#a"), str(R.string.buffer_pin_down, "#a"), str(R.string.chat_cd_close_label, "#a")),
            a[SemanticsActions.CustomActions].map { it.label },
        )
        val b = row("#b").fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }
        assertEquals(listOf(str(R.string.buffer_unpin, "#b"), str(R.string.buffer_pin_up, "#b"), str(R.string.chat_cd_close_label, "#b")), b)
    }
}
