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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Every switch in Settings turns its own setting on and off, on every page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsSwitchesTest {
    @get:Rule
    val rule = createComposeRule()

    private var state by mutableStateOf(UiState())

    private fun label(n: SemanticsNode): String =
        (n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()).joinToString(" ")

    private fun toggle(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.ToggleableState)

    @Test
    fun everySwitchFlipsItsOwnSetting() {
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
        val wrong = mutableListOf<String>()
        var tried = 0
        for (page in SettingsCategory.entries) {
            state = state.copy(settingsRequest = SettingsRequest(page.name))
            rule.waitForIdle()
            val list = rule.onNode(hasScrollToIndexAction())
            val rows = list.fetchSemanticsNode().config.getOrNull(SemanticsProperties.CollectionInfo)?.rowCount ?: 0
            val done = mutableSetOf<String>()
            for (i in 0 until maxOf(rows, 1)) {
                runCatching { list.performScrollToIndex(i) }
                rule.waitForIdle()
                val switches = rule.onAllNodes(isToggleable() and isEnabled() and hasAnyAncestor(hasScrollToIndexAction()))
                    .fetchSemanticsNodes()
                for (n in switches) {
                    val name = label(n)
                    val same = SemanticsMatcher("node ${n.id}") { it.id == n.id }
                    // One tapped before it, such as Logging, can hide it; it's tried when shown again.
                    if (rule.onAllNodes(same).fetchSemanticsNodes().isEmpty()) continue
                    if (!done.add(name)) continue
                    val before = toggle(n)
                    runCatching { rule.onNode(same).performScrollTo().performClick() }.onFailure { wrong += "${page.name}: $name: ${it.message?.take(80)}"; continue }
                    rule.waitForIdle()
                    tried++
                    val after = rule.onAllNodes(same).fetchSemanticsNodes().firstOrNull()?.let { toggle(it) }
                    if (after == null) wrong += "${page.name}: $name: gone after a tap (was $before)"
                    else if (after == before) wrong += "${page.name}: $name: stayed $before"
                }
            }
        }
        println("SWITCHES tried $tried")
        wrong.forEach { println("SWITCH $it") }
        assertTrue("tried $tried", tried > 50)
        assertEquals(emptyList<String>(), wrong)
    }
}
