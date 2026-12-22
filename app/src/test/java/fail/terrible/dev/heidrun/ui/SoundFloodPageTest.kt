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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.CatchUpSound
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.SoundChoices
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Sound flood protection: a page of its own, opened from In-app sounds whether its sounds are on
 * or not, with each time read with its unit and what doesn't apply hidden.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SoundFloodPageTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)

    private var state by mutableStateOf(UiState())

    private fun show(page: SettingsCategory, sounds: SoundChoices = SoundChoices()) {
        state = state.copy(settings = state.settings.copy(sounds = sounds), settingsRequest = SettingsRequest(page.name))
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

    /** The node [matcher] finds, scrolled to. */
    private fun scrolledTo(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)
        return rule.onNode(matcher)
    }

    /** A drop-down named [label], read with [value]. */
    private fun picker(label: String, value: String) =
        hasContentDescription(label).and(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value))

    private fun shown(matcher: SemanticsMatcher) =
        runCatching { rule.onNode(hasScrollToIndexAction()).performScrollToNode(matcher) }.isSuccess

    @Test
    fun itsButtonIsOnInAppSoundsWithItsSoundsOffAndSaysWhetherItsOn() {
        // In-app sounds off, as to start with: notification sounds are spaced out too.
        show(SettingsCategory.SOUNDS)
        val title = str(R.string.sound_flood_title)
        scrolledTo(hasContentDescription("$title, ${str(R.string.sound_flood_on)}")).performClick()
        rule.waitForIdle()
        rule.onRow(str(R.string.setting_limit_sound_floods)).assertExists()
    }

    @Test
    fun itsButtonComesBeforeTheSoundsForEachEvent() {
        state = state.copy(settings = state.settings.copy(appSoundsEnabled = true))
        show(SettingsCategory.SOUNDS)
        val indexOf = rule.onNode(hasScrollToIndexAction()).fetchSemanticsNode().config[SemanticsProperties.IndexForKey]
        val button = indexOf("sound_flood_open")
        assertTrue(button >= 0)
        assertTrue(button < indexOf("sound_groups"))
    }

    @Test
    fun eachTimeIsReadWithItsUnit() {
        show(SettingsCategory.SOUND_FLOOD)
        val ms = ctx.resources.getQuantityString(R.plurals.sound_flood_milliseconds, 250, 250)
        scrolledTo(picker(str(R.string.setting_sound_gap), ms)).assertExists()
        scrolledTo(picker(str(R.string.setting_alert_gap), ms)).assertExists()
        scrolledTo(picker(str(R.string.setting_catch_up_after), ctx.resources.getQuantityString(R.plurals.sound_flood_minutes, 2, 2))).assertExists()
        scrolledTo(picker(str(R.string.setting_flood_window), ctx.resources.getQuantityString(R.plurals.sound_flood_seconds, 10, 10))).assertExists()
        scrolledTo(picker(str(R.string.setting_flood_lull), ctx.resources.getQuantityString(R.plurals.sound_flood_seconds, 5, 5))).assertExists()
        scrolledTo(picker(str(R.string.setting_flood_count), "3")).assertExists()
        // None at all is Off; one set by /set that the list hasn't is still shown as it is.
        state = state.copy(settings = state.settings.copy(sounds = SoundChoices(soundGapMs = 0, alertGapMs = 300)))
        rule.waitForIdle()
        scrolledTo(picker(str(R.string.setting_sound_gap), str(R.string.sound_flood_off))).assertExists()
        scrolledTo(picker(str(R.string.setting_alert_gap), ctx.resources.getQuantityString(R.plurals.sound_flood_milliseconds, 300, 300))).assertExists()
    }

    @Test
    fun withTheLimitOffTheRestIsHidden() {
        show(SettingsCategory.SOUND_FLOOD)
        assertTrue(shown(hasContentDescription(str(R.string.setting_sound_gap))))
        scrolledTo(hasRowWords(str(R.string.setting_limit_sound_floods))).performClick()
        rule.waitForIdle()
        assertFalse(state.settings.sounds.limitFloods)
        assertFalse(shown(hasContentDescription(str(R.string.setting_sound_gap))))
        assertFalse(shown(hasContentDescription(str(R.string.setting_catch_up_sound))))
    }

    @Test
    fun whatDoesntApplyIsHidden() {
        // A flood's size and length only while floods go quiet.
        show(SettingsCategory.SOUND_FLOOD, SoundChoices(quietFloods = false))
        assertTrue(shown(hasContentDescription(str(R.string.setting_catch_up_after))))
        assertFalse(shown(hasContentDescription(str(R.string.setting_flood_count))))
        assertFalse(shown(hasContentDescription(str(R.string.setting_flood_lull))))
        // How old counts as missed, only when it changes what sounds.
        state = state.copy(settings = state.settings.copy(sounds = SoundChoices(catchUp = CatchUpSound.EVERY)))
        rule.waitForIdle()
        assertFalse(shown(hasContentDescription(str(R.string.setting_catch_up_after))))
        assertTrue(shown(hasContentDescription(str(R.string.setting_flood_count))))
    }
}
