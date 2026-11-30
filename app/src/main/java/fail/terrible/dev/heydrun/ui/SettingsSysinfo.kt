/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.SYSINFO_PART_LIST
import fail.terrible.dev.heydrun.SYSINFO_USUAL
import fail.terrible.dev.heydrun.UiSettings
import fail.terrible.dev.heydrun.ui.kit.KitButton

/**
 * System info, opened from IRC: a switch for each part /sysinfo sends, in the order it sends
 * them. The usual ones are on to start with; those that tell others much are under a heading of
 * their own, and stay off until chosen.
 */
internal fun LazyListScope.sysinfoSettings(
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    /** What each part sends from this phone, by key; null while it's still being read. */
    preview: Map<String, String?>? = null,
) {
    if (onePage) item(key = "hdr_SYSINFO") { OnePageHeader(SettingsCategory.SYSINFO) }
    item(key = "sysinfo_intro") {
        Column(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.sysinfo_intro), style = MaterialTheme.typography.bodyMedium)
        }
    }
    item(key = "sysinfo_usual") {
        KitButton(label = stringResource(R.string.sysinfo_usual), onClick = { onUpdate { copy(sysinfoParts = SYSINFO_USUAL) } })
    }
    item(key = "sysinfo_hdr_parts") { SettingsSubheading(stringResource(R.string.sysinfo_group_parts)) }
    for (part in SYSINFO_PART_LIST.filter { !it.revealing }) {
        item(key = "sysinfo_" + part.key) { PartSwitch(part.key, part.labelRes, s, onUpdate, preview) }
    }
    item(key = "sysinfo_hdr_revealing") { SettingsSubheading(stringResource(R.string.sysinfo_group_revealing)) }
    item(key = "sysinfo_revealing_note") {
        Text(stringResource(R.string.sysinfo_revealing_note), style = MaterialTheme.typography.bodySmall)
    }
    for (part in SYSINFO_PART_LIST.filter { it.revealing }) {
        item(key = "sysinfo_" + part.key) { PartSwitch(part.key, part.labelRes, s, onUpdate, preview) }
    }
}

@androidx.compose.runtime.Composable
private fun PartSwitch(
    key: String,
    labelRes: Int,
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    preview: Map<String, String?>?,
) {
    // What it sends from this phone, read with the switch, so it's known before it's turned on.
    val sends = when {
        preview == null -> stringResource(R.string.sysinfo_sends_reading)
        preview[key] == null -> stringResource(R.string.sysinfo_sends_nothing)
        else -> stringResource(R.string.sysinfo_sends, preview[key].orEmpty())
    }
    SettingToggle(stringResource(labelRes), key in s.sysinfoParts, description = sends) {
        onUpdate { copy(sysinfoParts = if (key in sysinfoParts) sysinfoParts - key else sysinfoParts + key) }
    }
}
