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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The emoji picker's data from assets/emoji, and finding an emoji by name in the picker. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EmojiPickerTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun data(lang: String = "en", draws: (String) -> Boolean = { true }) =
        EmojiAssets.forget().let { EmojiAssets.load(ctx, lang, draws) }

    @Test
    fun everyPageHasItsEmojiInUnicodesOrder() {
        val d = data()
        for (page in EMOJI_PAGES) assertTrue(page.key, d.pages[page.key].orEmpty().isNotEmpty())
        assertEquals("😀", d.pages.getValue("smileys").first())
        assertTrue("🇫🇷" in d.pages.getValue("flags"))
        // Skin tones are left to the keyboard.
        val tones = (0x1F3FB..0x1F3FF).map { String(Character.toChars(it)) }
        assertFalse(d.pages.values.flatten().any { e -> tones.any { it in e } })
    }

    @Test
    fun anEmojiThePhoneCantDrawIsLeftOut() {
        val d = EmojiData(EmojiData.pagesFrom(sequenceOf("smileys\t😀", "smileys\t🫩"), draws = { it != "🫩" }), emptyList())
        assertEquals(listOf("😀"), d.pages["smileys"])
    }

    @Test
    fun aNameIsFoundFromTheStartOfAWord() {
        val d = data()
        assertEquals("👍", d.search("thumbs up").first())
        assertTrue("👍" in d.search("thu"))
        assertTrue("👍" in d.search("UP thumbs"))
        // Not from the middle of a word.
        assertFalse("👍" in d.search("umbs"))
        assertTrue(d.search("   ").isEmpty())
        assertTrue(d.search("zzzqqq").isEmpty())
    }

    @Test
    fun nameMatchesComeBeforeKeywordMatches() {
        // The cat 🐈 is named cat, on a later page than 🫴, whose keyword is catch.
        val found = data().search("cat")
        assertTrue(found.indexOf("🐈") in 0 until found.indexOf("🫴"))
    }

    @Test
    fun aFlagIsFoundByItsCountry() {
        assertTrue("🇫🇷" in data().search("france"))
    }

    @Test
    fun theAppsLanguageIsSearchedAndEnglishToo() {
        val de = data("de")
        assertTrue("👍" in de.search("daumen"))
        assertTrue("👍" in de.search("thumbs"))
        // Accents and capitals don't matter.
        assertTrue("😂" in data("fr").search("EMOTICONE"))
    }

    @Test
    fun spacelessScriptsMatchAnywhere() {
        assertTrue("👍" in data("ja").search("親指"))
        assertTrue("🐱" in data("zh").search("猫"))
    }

    @Test
    fun typingFindsAnEmojiAndPickingItKeepsTheSheetOpen() {
        data()
        val picked = mutableListOf<String>()
        rule.setContent { EmojiPickerSheet(onPick = { picked += it }, onDismiss = {}) }
        val field = rule.onNodeWithText(ctx.getString(R.string.emoji_search))
        field.performTextInput("thumbs up")
        rule.onAllNodesWithText(ctx.getString(R.string.settings_search_count, data().search("thumbs up").size)).fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        // The pages' tabs give way to the results.
        assertTrue(rule.onAllNodesWithContentDescription(ctx.getString(R.string.emoji_smileys)).fetchSemanticsNodes().isEmpty())
        // The sheet may still be sliding up, so the click's action rather than a tap at its place.
        rule.onNodeWithText("👍").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("👍"), picked)
        rule.onNodeWithText(ctx.getString(R.string.emoji_search)).performTextClearance()
        rule.onNodeWithText(ctx.getString(R.string.emoji_search)).performTextInput("zzzqqq")
        rule.onNodeWithText(ctx.getString(R.string.emoji_search_none)).assertExists()
    }

    /** The Skin tone drop-down, read with [res] as its value. */
    private fun toneShown(res: Int) {
        rule.onNodeWithContentDescription(ctx.getString(R.string.emoji_tone))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, ctx.getString(res)))
    }

    @Test
    fun anEmojiTakesTheSkinToneChosenAndOthersStayAsTheyAre() {
        val d = data()
        assertEquals("👍", d.toned("👍", 0))
        assertEquals("👍🏻", d.toned("👍", 1))
        assertEquals("👍🏿", d.toned("👍", 5))
        // Both people take the one tone.
        assertEquals("🧑🏽‍🤝‍🧑🏽", d.toned("🧑‍🤝‍🧑", 3))
        assertEquals("😀", d.toned("😀", 3))
    }

    @Test
    fun anEmojiKeepsNoToneWhereThePhoneCantDrawThemAll() {
        val line = sequenceOf("people\t👍\t👍🏻 👍🏼 👍🏽 👍🏾 👍🏿")
        val d = EmojiData(EmojiData.pagesFrom(line) { true }, emptyList(), EmojiData.tonesFrom(line) { it != "👍🏿" })
        assertEquals("👍", d.toned("👍", 2))
    }

    @Test
    fun noSkinToneToStartWith() {
        data()
        assertEquals(0, fail.terrible.dev.heidrun.UiSettings().emojiSkinTone)
        rule.setContent { EmojiPickerSheet(onPick = {}, onDismiss = {}) }
        toneShown(R.string.emoji_tone_none)
        rule.onNodeWithText(ctx.getString(R.string.emoji_search)).performTextInput("thumbs up")
        rule.onNodeWithText("👍").assertExists()
    }

    @Test
    fun theSkinToneChosenIsShownTypedAndKept() {
        data()
        val picked = mutableListOf<String>()
        rule.setContent { EmojiPickerSheet(onPick = { picked += it }, onDismiss = {}, tone = 3) }
        toneShown(R.string.emoji_tone_medium)
        rule.onNodeWithText(ctx.getString(R.string.emoji_search)).performTextInput("thumbs up")
        rule.onNodeWithText("👍🏽").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("👍🏽"), picked)
        // Recently used keeps it as it was picked.
        assertEquals("👍🏽", EmojiRecents.load(ctx).first())
    }

    @Test
    fun aToneKeptOnThePhoneBeforeGoesIntoSettingsOnce() {
        data()
        ctx.getSharedPreferences("heidrun_emoji", Context.MODE_PRIVATE).edit().putInt("tone", 4).commit()
        val told = mutableListOf<Int>()
        rule.setContent { EmojiPickerSheet(onPick = {}, onDismiss = {}, onTone = { told += it }) }
        rule.waitForIdle()
        assertEquals(listOf(4), told)
        assertEquals(null, EmojiRecents.takeOldTone(ctx))
    }
}
