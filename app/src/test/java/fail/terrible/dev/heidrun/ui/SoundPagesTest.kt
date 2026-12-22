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
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.AppSound
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * In-app sounds: a button for each kind of event, saying how many are on and switching them as
 * actions, opening a page with its events, each of whose switches plays and changes its sound.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SoundPagesTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)

    private var state by mutableStateOf(UiState())
    private val played = mutableListOf<String>()

    private fun show(page: SettingsCategory) {
        state = state.copy(
            settings = state.settings.copy(appSoundsEnabled = true, appHapticsEnabled = true, appSoundsOff = setOf("DISCONNECTED")),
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
                onPreviewSound = { played += "sound ${it.name}" },
                onPreviewHaptic = { played += "vibration ${it.name}" },
            )
        }
        rule.waitForIdle()
    }

    private val connectionSounds = SOUND_GROUPS.first { it.first == SettingsCategory.SOUNDS_CONNECTION }.second.map { it.toggle }

    // All its sounds but Disconnected on, and its vibrations but those that start off.
    private val connection get() = connectionSounds.size.let { n ->
        str(R.string.sound_group_connection) + ", " + str(R.string.sound_group_sounds_on, n - 1, n) + ", " +
            str(R.string.sound_group_vibrations_on, connectionSounds.count { it !in AppSound.OFF_AT_FIRST }, n)
    }

    /** The Connection button, scrolled to, as it's below the page's other settings. */
    private fun connectionButton(): SemanticsNodeInteraction {
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription(connection))
        return rule.onNode(hasContentDescription(connection))
    }

    @Test
    fun eachKindOfEventIsAPageOfItsOwn() {
        show(SettingsCategory.SOUNDS)
        val connected = str(R.string.setting_sound_connected)
        // Not anywhere on In-app sounds itself, scrolled to its end.
        assertTrue(runCatching { rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasRowWords(connected)) }.isFailure)
        connectionButton().performClick()
        rule.waitForIdle()
        rule.onRow(connected).assertExists()
        rule.onRow(str(R.string.setting_sound_messages)).assertDoesNotExist()
    }

    @Test
    fun aKindsButtonSwitchesItsSoundsWithoutOpeningIt() {
        show(SettingsCategory.SOUNDS)
        val actions = connectionButton().fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(
            listOf(R.string.setting_all_sounds_on, R.string.setting_all_sounds_off, R.string.setting_all_vibrations_on, R.string.setting_all_vibrations_off).map { str(it) },
            actions.map { it.label },
        )
        actions[0].action()
        assertEquals(emptySet<String>(), state.settings.appSoundsOff)
        actions[3].action()
        assertEquals(AppSound.OFF_AT_FIRST + connectionSounds, state.settings.appHapticsOff)
    }

    @Test
    fun anEventsSwitchesPreviewAndChangeItsSound() {
        show(SettingsCategory.SOUNDS_CONNECTION)
        val label = str(R.string.setting_sound_connected)
        val want = listOf(R.string.sound_preview, R.string.sound_action_android, R.string.sound_action_file).map { str(it) }
        for (row in listOf(label, str(R.string.haptic_for, label))) {
            val actions = rule.onRow(row).fetchSemanticsNode().config[SemanticsActions.CustomActions]
            assertEquals(row, want, actions.map { it.label })
        }
    }

    /** What an event's Preview action plays, with its sound and vibration switches as given. */
    private fun previewed(sound: AppSound, soundOn: Boolean, vibrationOn: Boolean): List<String> {
        state = state.copy(settings = state.settings.copy(
            appSoundsOff = if (soundOn) emptySet() else setOf(sound.toggle),
            appHapticsOff = if (vibrationOn) emptySet() else setOf(sound.toggle),
        ))
        rule.waitForIdle()
        played.clear()
        rule.onRow(str(sound.labelRes)).fetchSemanticsNode().config[SemanticsActions.CustomActions].first().action()
        return played.toList()
    }

    @Test
    fun previewPlaysWhatAnEventsSwitchesHaveOn() {
        show(SettingsCategory.SOUNDS_CONNECTION)
        val e = AppSound.CONNECTED
        assertEquals(listOf("sound CONNECTED", "vibration CONNECTED"), previewed(e, soundOn = true, vibrationOn = true))
        assertEquals(listOf("sound CONNECTED"), previewed(e, soundOn = true, vibrationOn = false))
        assertEquals(listOf("vibration CONNECTED"), previewed(e, soundOn = false, vibrationOn = true))
    }

    @Test
    fun previewPlaysBothWhileBothAreOff() {
        // So an event can be tried before it's turned on.
        show(SettingsCategory.SOUNDS_CONNECTION)
        assertEquals(listOf("sound CONNECTED", "vibration CONNECTED"), previewed(AppSound.CONNECTED, soundOn = false, vibrationOn = false))
    }

    @Test
    fun theButtonIsOnePreviewNamedForItsEvent() {
        show(SettingsCategory.SOUNDS_CONNECTION)
        val label = str(R.string.setting_sound_connected)
        played.clear()
        rule.onNode(hasContentDescription(str(R.string.sound_preview_cd, label))).performClick()
        assertEquals(listOf("sound CONNECTED", "vibration CONNECTED"), played)
    }

    @Test
    fun aChosenSoundCanGoBackToTheThemes() {
        state = state.copy(settings = state.settings.copy(appSoundCustom = mapOf("CONNECTED" to "content://x/1")))
        show(SettingsCategory.SOUNDS_CONNECTION)
        val actions = rule.onRow(str(R.string.setting_sound_connected)).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(str(R.string.sound_action_reset), actions.last().label)
        actions.last().action()
        assertEquals(emptyMap<String, String>(), state.settings.appSoundCustom)
    }

    @Test
    fun vibrateInTheBackgroundIsASwitchOfItsOwnBesidePlaySounds() {
        state = state.copy(settings = state.settings.copy(keepAliveInBackground = true))
        show(SettingsCategory.SOUNDS)
        val vibrate = str(R.string.setting_vibrate_background)
        val dnd = str(R.string.setting_app_sounds_android_dnd)
        val list = rule.onNode(hasScrollToIndexAction())
        // What Android's Do Not Disturb does waits for one of the two to be on.
        list.performScrollToNode(hasRowWords(dnd))
        rule.onRow(dnd).assertIsNotEnabled()
        list.performScrollToNode(hasRowWords(vibrate))
        rule.onRow(vibrate).performClick()
        rule.waitForIdle()
        assertTrue(state.settings.sounds.vibrateInBackground)
        assertFalse(state.settings.appSoundsInBackground)
        list.performScrollToNode(hasRowWords(dnd))
        rule.onRow(dnd).assertIsEnabled()
    }

    @Test
    fun vibrateInTheBackgroundWaitsForKeepTheConnectionAlive() {
        state = state.copy(settings = state.settings.copy(keepAliveInBackground = false))
        show(SettingsCategory.SOUNDS)
        val vibrate = str(R.string.setting_vibrate_background)
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasRowWords(vibrate))
        rule.onRow(vibrate).assertIsNotEnabled()
    }
}
