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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Emoji suggested while typing a : and a word, as in ":thumbs". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EmojiHintsTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun data() = EmojiAssets.forget().let { EmojiAssets.load(ctx, "en") { true } }

    @Test
    fun aColonAndAWordAtTheEndAskForEmoji() {
        assertEquals("thumbs", emojiQuery(":thumbs"))
        assertEquals("thumbs", emojiQuery("nice one :thumbs"))
        assertEquals("party_popper", emojiQuery("yay :party_popper"))
    }

    @Test
    fun smileysTimesLinksAndNicksDont() {
        assertNull(emojiQuery("ok :D"))
        assertNull(emojiQuery("ok :P"))
        assertNull(emojiQuery("at 12:30"))
        assertNull(emojiQuery("see https://example.org"))
        assertNull(emojiQuery("bob:hello"))
        assertNull(emojiQuery(":thumbs up"))
        assertNull(emojiQuery("no colon"))
    }

    @Test
    fun theSuggestionsAreInTheToneSetAndPickedWithATap() {
        val d = data()
        val picked = mutableListOf<String>()
        rule.setContent { EmojiHints("thumbs", d, tone = 5) { picked += it } }
        assertTrue(rule.onAllNodesWithText("👍🏿").fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithText("👍🏿").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("👍🏿"), picked)
    }

    @Test
    fun aWordNothingMatchesShowsNothing() {
        val d = data()
        rule.setContent { EmojiHints("zzzqqq", d, tone = 0) {} }
        assertTrue(rule.onAllNodesWithText("👍").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun eachIsReadAsOneOfHowMany() {
        val d = data()
        val count = emojiMatches("heart", d, 0).size
        rule.setContent { EmojiHints("heart", d, tone = 0, selected = 1) {} }
        val list = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo)).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.CollectionInfo] }
        assertTrue(list.toString(), list.any { it.rowCount == 1 && it.columnCount == count })
        val second = rule.onNodeWithText(emojiMatches("heart", d, 0)[1]).fetchSemanticsNode()
        val item = generateSequence(second) { it.parent }.firstNotNullOf { it.config.getOrNull(SemanticsProperties.CollectionItemInfo) }
        assertEquals(1, item.columnIndex)
    }

    @Test
    fun aNameIsFoundWholeBeforeAsPartOfAWord() {
        val d = data()
        assertEquals("❤️", d.suggest("heart").first())
        assertEquals("❤️", d.suggest("redheart").first())
        assertEquals("❤️", d.suggest("red_heart").first())
        assertEquals("💔", d.suggest("broken").first())
    }

    @Test
    fun withNoMatchTheLettersInOrderFindIt() {
        val d = data()
        assertEquals("🎃", d.suggest("jacol").first())
        assertEquals(emptyList<String>(), d.suggest("zzqq"))
    }

    @Test
    fun aSecondColonClosesTheName() {
        assertEquals("heart", closedEmojiName("love you :heart:"))
        assertEquals("thumbs_up", closedEmojiName(":thumbs_up:"))
        assertNull(closedEmojiName("at 12:30:"))
        assertNull(closedEmojiName("ok :D:"))
        assertNull(closedEmojiName(":heart"))
    }
}
