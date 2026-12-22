/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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


package fail.terrible.dev.heidrun

import fail.terrible.dev.heidrun.data.ThemeMode
import fail.terrible.dev.heidrun.ui.SETTINGS_SEARCH_INDEX
import fail.terrible.dev.heidrun.ui.SOUND_GROUPS
import fail.terrible.dev.heidrun.ui.SearchNeed
import fail.terrible.dev.heidrun.ui.SettingsCategory
import fail.terrible.dev.heidrun.ui.need
import fail.terrible.dev.heidrun.ui.shownWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every switch on a settings screen can be found by searching the settings. */
class SettingsSearchTest {

    @Test
    fun everySettingsSwitchIsSearchable() {
        val indexed = SETTINGS_SEARCH_INDEX.map { it.titleRes }.toSet()
        val ui = File("src/main/java/fail/terrible/dev/heidrun/ui")
        val label = Regex("""(?:SettingToggle|SwitchRow)\(\s*(?:label\s*=\s*)?stringResource\(R\.string\.(\w+)\)""")
        val screens = ui.listFiles { f -> f.name.startsWith("Settings") && f.name != "SettingsSearch.kt" }.orEmpty()
        val names = screens.flatMap { f -> label.findAll(f.readText()).map { it.groupValues[1] }.toList() }.distinct()
        assertTrue(names.size > 50)
        val missing = names.filter { n -> R.string::class.java.getField(n).getInt(null) !in indexed }
        assertEquals(emptyList<String>(), missing)
    }

    /** Settings that aren't switches, such as choices, fields and buttons, can be found too. */
    @Test
    fun theseSettingsCanBeSearched() {
        val indexed = SETTINGS_SEARCH_INDEX.map { it.titleRes }.toSet()
        val wanted = mapOf(
            "Voice speed" to R.string.setting_voice_rate,
            "Text-to-speech engine" to R.string.setting_tts_engine,
            "Voice" to R.string.setting_tts_voice,
            "Voice volume" to R.string.setting_voice_volume,
            "Voice volume follows" to R.string.setting_voice_volume_follows,
            "Try voice" to R.string.setting_try_voice,
            "What to read" to R.string.setting_tts_background_reads,
            "Review permissions" to R.string.setting_review_permissions,
            "Number keys go to buffers 1 to 20 with" to R.string.key_buffer_numbers,
            "Message length in ZNC push" to R.string.setting_znc_push_text_length,
            "Vibration type" to R.string.setting_haptic_type,
            "Notification sounds in the background" to R.string.setting_bg_sound,
            "VERSION reply" to R.string.setting_ctcp_version_reply,
            "Now playing format" to R.string.setting_np_format,
            "Sound flood protection" to R.string.sound_flood_title,
            "When catching up on missed messages" to R.string.setting_catch_up_sound,
            "Count as missed after" to R.string.setting_catch_up_after,
            "Time between sounds" to R.string.setting_sound_gap,
            "Time between mentions and private messages" to R.string.setting_alert_gap,
            "Alerts before going quiet" to R.string.setting_flood_count,
            "Counted within" to R.string.setting_flood_window,
            "Lull before sound comes back" to R.string.setting_flood_lull,
        )
        assertEquals(emptyList<String>(), wanted.filterValues { it !in indexed }.keys.toList())
    }

    @Test
    fun aSoundGroupsResultAsksForSoundsOrVibrationFirst() {
        // Its page shows nothing with both off, as they are to start with.
        for ((page, _) in SOUND_GROUPS) {
            val need = SETTINGS_SEARCH_INDEX.first { it.category == page }.need as? SearchNeed.Setting
            assertTrue(page.name, need != null && !need.isOn(UiSettings()))
            assertTrue(page.name, need!!.isOn(UiSettings(appSoundsEnabled = true)) && need.isOn(UiSettings(appHapticsEnabled = true)))
        }
    }

    @Test
    fun aResultLeadsOnlyToWhatItsScreenShows() {
        fun entry(res: Int) = SETTINGS_SEARCH_INDEX.first { it.titleRes == res }
        fun shown(res: Int, s: UiSettings) = entry(res).shownWith(s, hasLogs = true) &&
            (entry(res).need as? SearchNeed.Setting)?.isOn?.invoke(s) != false
        // Under a switch: said to need it first.
        assertFalse(shown(R.string.setting_incoming_port_max, UiSettings()))
        assertTrue(shown(R.string.setting_incoming_port_max, UiSettings(dccEnabled = true)))
        assertFalse(shown(R.string.sound_theme, UiSettings()))
        assertTrue(shown(R.string.sound_theme, UiSettings(appSoundsEnabled = true)))
        // Shown only with a choice made: left out till then.
        assertFalse(entry(R.string.setting_timestamp_format).shownWith(UiSettings(), hasLogs = true))
        assertTrue(entry(R.string.setting_timestamp_format).shownWith(UiSettings(timeFormat = TimeFormat.CUSTOM), hasLogs = true))
        assertTrue(entry(R.string.setting_theme_colour).shownWith(UiSettings(), hasLogs = true))
        assertFalse(entry(R.string.setting_theme_colour).shownWith(UiSettings(themeMode = ThemeMode.MATRIX), hasLogs = true))
        // Heidrun's own voice: only while it speaks.
        for (res in listOf(R.string.setting_tts_engine, R.string.setting_tts_voice, R.string.setting_voice_volume, R.string.setting_voice_volume_follows, R.string.setting_try_voice)) {
            assertFalse(entry(res).shownWith(UiSettings(), hasLogs = true))
            assertTrue(entry(res).shownWith(UiSettings(speechEngine = SpeechEngine.TEXT_TO_SPEECH), hasLogs = true))
            assertTrue(entry(res).shownWith(UiSettings(speech = SpeechChoices(inBackground = true)), hasLogs = true))
        }
        // What to read and the lock screen's, under Read aloud when Heidrun isn't open.
        assertTrue(shown(R.string.setting_tts_background, UiSettings()))
        for (res in listOf(R.string.setting_tts_background_reads, R.string.setting_tts_background_locked)) {
            assertFalse(shown(res, UiSettings()))
            assertTrue(shown(res, UiSettings(speech = SpeechChoices(inBackground = true))))
        }
        // Sound flood protection's settings, each on its page, under the switch they need.
        for (res in listOf(R.string.setting_catch_up_sound, R.string.setting_sound_gap, R.string.setting_alert_gap, R.string.setting_important_sounds, R.string.setting_quiet_floods)) {
            assertTrue(entry(res).category == SettingsCategory.SOUND_FLOOD)
            assertTrue(shown(res, UiSettings()))
            assertFalse(shown(res, UiSettings(sounds = SoundChoices(limitFloods = false))))
        }
        for (res in listOf(R.string.setting_flood_count, R.string.setting_flood_window, R.string.setting_flood_lull)) {
            assertTrue(shown(res, UiSettings()))
            assertFalse(shown(res, UiSettings(sounds = SoundChoices(quietFloods = false))))
        }
        assertFalse(shown(R.string.setting_catch_up_after, UiSettings(sounds = SoundChoices(catchUp = CatchUpSound.EVERY))))
        assertTrue(shown(R.string.sound_flood_title, UiSettings()))
        // Bubbles are on Android 11 and later only.
        assertTrue(entry(R.string.setting_bubbles).need is SearchNeed.Shown)
    }
}
