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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SNOTE_USUAL_SOUND
import fail.terrible.dev.heidrun.SYSINFO_USUAL
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.ui.kit.LocalFeedback
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Back to the usual, on Server notices and System info: asked first, and said when done. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackToTheUsualTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private var state by mutableStateOf(UiState())
    private val said = mutableListOf<String>()

    private fun show(page: SettingsCategory) {
        state = state.copy(settingsRequest = SettingsRequest(page.name))
        rule.setContent {
            CompositionLocalProvider(LocalFeedback provides { said += it }) {
                SettingsScreen(
                    state = state, onBack = {},
                    onUpdate = { f -> state = state.copy(settings = state.settings.f()) },
                    onOpenNetworks = {}, onOpenIgnoreList = {},
                    onSettingsRequestDone = { state = state.copy(settingsRequest = null) },
                )
            }
        }
        rule.waitForIdle()
    }

    private fun tap(label: Int) = rule.onNode(hasText(ctx.getString(label)) and hasClickAction()).performScrollTo().performClick()
    private val inDialog = hasAnyAncestor(isDialog())

    @Test
    fun serverNoticesAskBeforeGoingBack() {
        state = state.copy(settings = state.settings.copy(snoteSound = emptySet()))
        show(SettingsCategory.SNOTES)
        tap(R.string.snote_usual)
        // Asked, not yet done; Cancel keeps them.
        rule.onNode(hasText(ctx.getString(R.string.snote_usual_ask, ctx.getString(R.string.snote_short))) and inDialog).assertExists()
        assertEquals(emptySet<String>(), state.settings.snoteSound)
        rule.onNode(hasText(ctx.getString(R.string.cancel)) and inDialog).performClick()
        assertEquals(emptySet<String>(), state.settings.snoteSound)
        tap(R.string.snote_usual)
        rule.onNode(hasText(ctx.getString(R.string.reset)) and inDialog).performClick()
        assertEquals(SNOTE_USUAL_SOUND, state.settings.snoteSound)
        assertEquals(listOf(ctx.getString(R.string.snote_usual_done)), said)
    }

    @Test
    fun systemInfoAsksBeforeGoingBack() {
        state = state.copy(settings = state.settings.copy(sysinfoEnabled = true, sysinfoParts = setOf("os")))
        show(SettingsCategory.SYSINFO)
        tap(R.string.sysinfo_usual)
        rule.onNode(hasText(ctx.getString(R.string.sysinfo_usual_ask)) and inDialog).assertExists()
        assertEquals(setOf("os"), state.settings.sysinfoParts)
        rule.onNode(hasText(ctx.getString(R.string.reset)) and inDialog).performClick()
        assertEquals(SYSINFO_USUAL, state.settings.sysinfoParts)
        assertEquals(listOf(ctx.getString(R.string.sysinfo_usual_done)), said)
    }
}
