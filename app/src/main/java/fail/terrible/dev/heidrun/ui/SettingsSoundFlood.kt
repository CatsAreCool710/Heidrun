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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heidrun.CatchUpSound
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SoundChoices
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker

/** The times either gap can be set to on screen; /set can give it any other up to 5 seconds. */
private val GAPS_MS = listOf(0L, 100L, 250L, 500L, 1_000L, 2_000L, 3_000L, 5_000L)
private val CATCH_UP_MINUTES = listOf(1, 2, 3, 5, 10)
private val FLOOD_WINDOWS_S = listOf(5, 10, 15, 20, 30, 60)
private val FLOOD_LULLS_S = listOf(2, 3, 5, 10, 15, 30)

/**
 * The Sound flood protection page, opened from In-app sounds: how sounds are spaced out, how a
 * flood of mentions and private messages goes quiet, and what catching up on missed messages
 * sounds like. With Limit floods of sounds off, the rest of the page is hidden: none of it applies.
 */
internal fun LazyListScope.soundFloodSettings(
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
) {
    val f = s.sounds
    fun change(edit: SoundChoices.() -> SoundChoices) = onUpdate { copy(sounds = sounds.edit()) }
    if (onePage) item(key = "hdr_SOUND_FLOOD") { OnePageHeader(SettingsCategory.SOUND_FLOOD) }
    item(key = "limit_sound_floods") {
        SettingToggle(stringResource(R.string.setting_limit_sound_floods), f.limitFloods,
            description = stringResource(R.string.setting_limit_sound_floods_desc),
            modifier = Modifier.settingTarget("limit_sound_floods"), reveals = true) {
            change { copy(limitFloods = !limitFloods) }
        }
    }
    if (!f.limitFloods) return

    item(key = "sound_flood_catching_up") { SettingsSubheading(stringResource(R.string.sound_flood_catching_up)) }
    item(key = "catch_up_sound") {
        Column(Modifier.fillMaxWidth()) {
            ChoicePicker(
                label = stringResource(R.string.setting_catch_up_sound),
                choices = listOf(
                    CatchUpSound.ONE to stringResource(R.string.catch_up_one),
                    CatchUpSound.NONE to stringResource(R.string.catch_up_none),
                    CatchUpSound.EVERY to stringResource(R.string.catch_up_every),
                ),
                current = f.catchUp,
            ) { v -> change { copy(catchUp = v) } }
            Text(stringResource(R.string.setting_catch_up_sound_desc), style = MaterialTheme.typography.bodySmall)
        }
    }
    // With a sound for each message, nothing is told apart by its age.
    if (f.catchUp != CatchUpSound.EVERY) item(key = "catch_up_after") {
        TimePicker(stringResource(R.string.setting_catch_up_after), stringResource(R.string.setting_catch_up_after_desc),
            f.catchUpMinutes * 60_000L, CATCH_UP_MINUTES.map { it * 60_000L }) { ms -> change { copy(catchUpMinutes = (ms / 60_000L).toInt()) } }
    }

    item(key = "sound_flood_gaps") { SettingsSubheading(stringResource(R.string.setting_sound_gap)) }
    item(key = "sound_gap") {
        TimePicker(stringResource(R.string.setting_sound_gap), stringResource(R.string.setting_sound_gap_desc),
            f.soundGapMs, GAPS_MS) { ms -> change { copy(soundGapMs = ms) } }
    }
    item(key = "alert_gap") {
        TimePicker(stringResource(R.string.setting_alert_gap), stringResource(R.string.setting_alert_gap_desc),
            f.alertGapMs, GAPS_MS) { ms -> change { copy(alertGapMs = ms) } }
    }
    item(key = "important_sounds") {
        SettingToggle(stringResource(R.string.setting_important_sounds), f.importantAlways,
            description = stringResource(R.string.setting_important_sounds_desc)) {
            change { copy(importantAlways = !importantAlways) }
        }
    }

    item(key = "sound_flood_alerts") { SettingsSubheading(stringResource(R.string.sound_flood_alerts)) }
    item(key = "quiet_floods") {
        SettingToggle(stringResource(R.string.setting_quiet_floods), f.quietFloods,
            description = stringResource(R.string.setting_quiet_floods_desc),
            modifier = Modifier.settingTarget("quiet_floods"), reveals = true) {
            change { copy(quietFloods = !quietFloods) }
        }
    }
    if (f.quietFloods) {
        item(key = "flood_count") {
            Column(Modifier.fillMaxWidth()) {
                ChoicePicker(
                    label = stringResource(R.string.setting_flood_count),
                    choices = (1..SoundChoices.MAX_FLOOD_COUNT).map { it to it.toString() },
                    current = f.floodCount,
                ) { v -> change { copy(floodCount = v) } }
                Text(stringResource(R.string.setting_flood_count_desc), style = MaterialTheme.typography.bodySmall)
            }
        }
        item(key = "flood_window") {
            TimePicker(stringResource(R.string.setting_flood_window), null,
                f.floodWindowSeconds * 1_000L, FLOOD_WINDOWS_S.map { it * 1_000L }) { ms -> change { copy(floodWindowSeconds = (ms / 1_000L).toInt()) } }
        }
        item(key = "flood_lull") {
            TimePicker(stringResource(R.string.setting_flood_lull), stringResource(R.string.setting_flood_lull_desc),
                f.floodLullSeconds * 1_000L, FLOOD_LULLS_S.map { it * 1_000L }) { ms -> change { copy(floodLullSeconds = (ms / 1_000L).toInt()) } }
        }
    }
}

/**
 * A time picked from [choicesMs], each read with its unit: Off for none, then milliseconds,
 * seconds or minutes. One set another way, by /set or a backup, is listed too, so it shows.
 */
@Composable
private fun TimePicker(label: String, description: String?, currentMs: Long, choicesMs: List<Long>, onPick: (Long) -> Unit) {
    val all = (choicesMs + currentMs).distinct().sorted()
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(label = label, choices = all.map { it to timeText(it) }, current = currentMs, onPick = onPick)
        if (description != null) Text(description, style = MaterialTheme.typography.bodySmall)
    }
}

/** [ms] in words with its unit, as a screen reader reads it: "250 milliseconds", "2 seconds", "Off". */
@Composable
internal fun timeText(ms: Long): String = when {
    ms <= 0L -> stringResource(R.string.sound_flood_off)
    ms % 60_000L == 0L -> (ms / 60_000L).toInt().let { pluralStringResource(R.plurals.sound_flood_minutes, it, it) }
    ms % 1_000L == 0L -> (ms / 1_000L).toInt().let { pluralStringResource(R.plurals.sound_flood_seconds, it, it) }
    else -> ms.toInt().let { pluralStringResource(R.plurals.sound_flood_milliseconds, it, it) }
}
