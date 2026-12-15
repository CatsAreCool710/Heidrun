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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.CatalogueScript
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ScriptCatalogueState
import fail.terrible.dev.heidrun.ScriptRepo
import fail.terrible.dev.heidrun.script.ScriptInfo
import fail.terrible.dev.heidrun.ui.script.ScriptCatalogueScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Browse scripts: a short list by category, a page for each script, and back to where you were. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w420dp-h2400dp")
class ScriptCatalogueScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int, vararg args: Any) = ctx.getString(id, *args)
    private val repo = ScriptRepo("https://example.org/index.json", "Heidrun scripts", official = true)

    private fun script(name: String, vararg cats: String, help: Map<String, String> = emptyMap(), uses: List<String> = emptyList()) = CatalogueScript(
        repo = repo, name = name, version = "1.0.0", summary = "Do $name", description = "Does $name things.", authors = listOf("A"),
        license = "MIT", commands = listOf(name), uses = uses, categories = cats.toList(), help = help,
        url = "https://example.org/$name.hex", sha256 = "a".repeat(64), size = 10,
    )

    private val scripts = listOf(
        script("dice", "fun", "games", help = mapOf("dice" to "Rolls dice")),
        script("rainbow", "text"),
        script("translate", "tools", uses = listOf("http", "age")),
    )

    /** Scrolls the list until a row with [text] is built and on screen. */
    private fun listTo(text: String) = rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    private var installs = mutableListOf<String>()
    private var toggled = mutableListOf<Pair<String, Boolean>>()
    private var updated = mutableListOf<String>()

    private fun show(installed: List<ScriptInfo> = emptyList()) = rule.setContent {
        ScriptCatalogueScreen(
            state = ScriptCatalogueState(repos = listOf(repo), scripts = scripts),
            installed = installed,
            onBack = {}, onReload = {}, onInstall = { installs += it.name }, onInstallLink = {},
            onAddRepo = {}, onRemoveRepo = {}, onToggle = { n, on -> toggled += n to on }, onRemove = {},
            onUpdateAll = { list -> updated += list.map { it.name } },
        )
    }

    @Test
    fun scriptsAreButtonsUnderTheirCategories() {
        show()
        for (h in listOf(R.string.script_cat_fun, R.string.script_cat_games, R.string.script_cat_text, R.string.script_cat_tools)) {
            listTo(str(h)); rule.onNodeWithText(str(h)).assertIsDisplayed()
        }
        // A script in two categories is under both.
        listTo("dice")
        assertEquals(2, rule.onAllNodesWithText("dice").fetchSemanticsNodes().size)
        // Its description is on its own page, not in the list.
        assertEquals(0, rule.onAllNodesWithText("Does dice things.").fetchSemanticsNodes().size)
    }

    @Test
    fun aScriptsPageHasWhatItDoesAndInstall() {
        show()
        listTo("dice"); rule.onAllNodesWithText("dice")[0].performClick()
        rule.onNodeWithText("Does dice things.").assertIsDisplayed()
        rule.onNodeWithText("/dice: Rolls dice").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.catalogue_category_line, str(R.string.script_cat_fun) + ", " + str(R.string.script_cat_games))).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.catalogue_install_named, "dice")).performScrollTo().performClick()
        assertEquals(listOf("dice"), installs)
        // Back: the list again.
        rule.onNodeWithText(str(R.string.back)).performClick()
        listTo(str(R.string.script_cat_text)); rule.onNodeWithText(str(R.string.script_cat_text)).assertIsDisplayed()
    }

    @Test
    fun aScriptThatUsesWhatHeidrunNoLongerHasStillHasItsPage() {
        // +AGE's "age", removed in 1.9.9, isn't a kind Heidrun names any more: it's shown as written.
        show()
        listTo("translate"); rule.onNodeWithText("translate").performClick()
        rule.onNodeWithText(str(R.string.catalogue_uses, str(R.string.catalogue_uses_http) + ", age")).performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.catalogue_install_named, "translate")).performScrollTo().performClick()
        assertEquals(listOf("translate"), installs)
    }

    @Test
    fun anInstalledScriptCanBeTurnedOnFromItsPage() {
        show(listOf(ScriptInfo("rainbow.hex", "hex", enabled = false, error = null, catalogueVersion = "1.0.0")))
        listTo("rainbow"); rule.onNodeWithText("rainbow").performClick()
        rule.onNodeWithText(str(R.string.catalogue_state_off)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.catalogue_turn_on)).performScrollTo().performClick()
        assertEquals(listOf("rainbow.hex" to true), toggled)
    }

    @Test
    fun searchAndCategoryNarrowTheList() {
        show()
        rule.onNodeWithText(str(R.string.catalogue_search)).performScrollTo().performTextInput("rain")
        listTo("rainbow")
        assertEquals(1, rule.onAllNodesWithText("rainbow").fetchSemanticsNodes().size)
        assertEquals(0, rule.onAllNodesWithText("translate").fetchSemanticsNodes().size)
        rule.onNodeWithText(str(R.string.catalogue_search)).performTextInput("zzz")
        listTo(str(R.string.catalogue_no_match)); rule.onNodeWithText(str(R.string.catalogue_no_match)).assertIsDisplayed()
    }

    @Test
    fun anotherRepositorysScriptOfTheSameNameIsNoUpdate() {
        val added = ScriptRepo("https://added.example/index.json", "added")
        val theirs = script("rainbow", "text").copy(repo = added, version = "9.0.0")
        rule.setContent {
            ScriptCatalogueScreen(
                state = ScriptCatalogueState(repos = listOf(repo, added), scripts = scripts + theirs),
                installed = listOf(ScriptInfo("rainbow.hex", "hex", enabled = true, error = null, catalogueVersion = "1.0.0", catalogueRepo = repo.url)),
                onBack = {}, onReload = {}, onInstall = { installs += it.name }, onInstallLink = {},
                onAddRepo = {}, onRemoveRepo = {}, onToggle = { _, _ -> }, onRemove = {},
                onUpdateAll = { list -> updated += list.map { it.name } },
            )
        }
        assertEquals(0, rule.onAllNodesWithText(str(R.string.catalogue_updates_heading)).fetchSemanticsNodes().size)
        // Its row says so, and its page, with no Update.
        val row = hasText(str(R.string.catalogue_state_other_repo) + ", added", substring = true)
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(row)
        rule.onNode(row).performClick()
        rule.onNodeWithText(str(R.string.catalogue_other_repo, "rainbow", "added")).performScrollTo().assertIsDisplayed()
        assertEquals(0, rule.onAllNodesWithContentDescription(str(R.string.catalogue_update_named, "rainbow", "9.0.0")).fetchSemanticsNodes().size)
        assertEquals(emptyList<String>(), installs)
    }

    @Test
    fun updateAllLeavesOutScriptsYouChanged() {
        show(listOf(
            ScriptInfo("rainbow.hex", "hex", enabled = true, error = null, catalogueVersion = "0.9.0"),
            ScriptInfo("translate.hex", "hex", enabled = true, error = null, catalogueVersion = "0.9.0", edited = true),
            ScriptInfo("dice.hex", "hex", enabled = true, error = null, catalogueVersion = "1.0.0"),
        ))
        rule.onNodeWithText(str(R.string.catalogue_updates_for, "rainbow, translate")).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.catalogue_update_all_edited)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.catalogue_update_all)).performClick()
        assertEquals(listOf("rainbow"), updated)
    }
}
