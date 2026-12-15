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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.NowPlayingReader
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.SwitchRow

/**
 * Extras: what Heidrun does beyond chatting. System info (/sysinfo) on a page of its own, what's
 * playing (/np), scripts and everything that lets them do more, your own aliases, and the raw
 * protocol log for troubleshooting.
 */
internal fun LazyListScope.extrasSettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    onOpenScripts: () -> Unit,
    onOpenSysinfo: () -> Unit,
) {
if (onePage) item(key = "hdr_EXTRAS") { OnePageHeader(SettingsCategory.EXTRAS) }
// /sysinfo has a page of its own, a switch for each part; on one page it follows this one.
if (!onePage) item(key = "sysinfo_open") {
    Column(Modifier.fillMaxWidth()) {
        KitButton(label = stringResource(R.string.sysinfo_title), onClick = onOpenSysinfo, modifier = Modifier.settingTarget("sysinfo_open"))
        Text(stringResource(R.string.sysinfo_title_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "extras_hdr_np") { SettingsSubheading(stringResource(R.string.extras_group_np)) }
// The whole extra, off to start with; off, there's nothing else to choose.
item(key = "np_enabled") {
    SettingToggle(stringResource(R.string.np_enabled), s.nowPlayingEnabled, description = stringResource(R.string.np_enabled_desc), modifier = Modifier.settingTarget("np_enabled")) {
        onUpdate { copy(nowPlayingEnabled = !nowPlayingEnabled) }
    }
}
if (s.nowPlayingEnabled) item(key = "np_format") {
    KitField(
        value = s.nowPlayingFormat,
        onValueChange = { v -> onUpdate { copy(nowPlayingFormat = v) } },
        label = stringResource(R.string.setting_np_format),
        placeholder = NowPlayingReader.DEFAULT_FORMAT,
        hint = stringResource(R.string.setting_np_format_desc),
        modifier = Modifier.settingTarget("np_format"),
    )
}
// When buffers set to announce what's playing say it, and how often at most.
if (s.nowPlayingEnabled) item(key = "np_announce") {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_np_announce_after),
            choices = listOf(0, 15, 30, 60, 120).map { sec ->
                sec to if (sec == 0) stringResource(R.string.np_after_now) else stringResource(R.string.np_after_seconds, sec)
            },
            current = s.npAnnounceAfterSec,
        ) { v -> onUpdate { copy(npAnnounceAfterSec = v) } }
        ChoicePicker(
            label = stringResource(R.string.setting_np_announce_every),
            choices = listOf(0, 1, 2, 3, 5, 10, 15).map { min ->
                min to if (min == 0) stringResource(R.string.np_every_track) else stringResource(R.string.np_every_minutes, min)
            },
            current = s.npAnnounceEveryMin,
        ) { v -> onUpdate { copy(npAnnounceEveryMin = v) } }
        Text(stringResource(R.string.setting_np_announce_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "extras_hdr_scripts") { SettingsSubheading(stringResource(R.string.settings_scripts)) }
item(key = "set_45") {
    val scripts = stringResource(R.string.settings_scripts)
    val manage = stringResource(R.string.manage)
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(scripts, style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.settings_scripts_desc), style = MaterialTheme.typography.bodySmall)
            }
            // Said with what it manages, so it isn't only "Manage" when moving from button to button.
            KitButton(label = manage, onClick = onOpenScripts, description = "$manage, $scripts")
        }
    }
}
item(key = "set_46") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_script_images), s.scriptImagesEnabled, description = stringResource(R.string.setting_script_images_desc)) {
            onUpdate { copy(scriptImagesEnabled = !scriptImagesEnabled) }
        }
    }
}
item(key = "scripts_speak") {
    SettingToggle(stringResource(R.string.setting_scripts_speak), s.scriptsCanSpeak, description = stringResource(R.string.setting_scripts_speak_desc)) {
        onUpdate { copy(scriptsCanSpeak = !scriptsCanSpeak) }
    }
}
item(key = "scripts_read_encrypted") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_scripts_read_encrypted), s.scriptsReadEncrypted, description = stringResource(R.string.setting_scripts_read_encrypted_desc), modifier = Modifier.padding(bottom = 8.dp)) {
            onUpdate { copy(scriptsReadEncrypted = !scriptsReadEncrypted) }
        }
    }
}

item(key = "extras_hdr_trouble") { SettingsSubheading(stringResource(R.string.extras_group_trouble)) }
item(key = "set_47") {
    Card(Modifier.fillMaxWidth()) {
        SwitchRow(
            label = stringResource(R.string.settings_raw_log),
            checked = s.rawLog,
            onCheckedChange = { want -> onUpdate { copy(rawLog = want) } },
            modifier = Modifier.padding(12.dp),
            description = stringResource(R.string.settings_raw_log_desc),
        )
    }
}
}
