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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SYSINFO_PART_LIST
import fail.terrible.dev.heidrun.SYSINFO_USUAL
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.ui.kit.KitButton

/**
 * System info, opened from Extras: a switch for the whole of it, then one for each part /sysinfo
 * sends, in the order it sends them. The usual ones are on to start with; those that tell others much are under a heading of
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
    // The whole extra, off to start with; off, there's nothing else to choose.
    item(key = "sysinfo_enabled") {
        SettingToggle(stringResource(R.string.sysinfo_enabled), s.sysinfoEnabled, description = stringResource(R.string.sysinfo_enabled_desc)) {
            onUpdate { copy(sysinfoEnabled = !sysinfoEnabled) }
        }
    }
    if (!s.sysinfoEnabled) return
    item(key = "sysinfo_intro") {
        Column(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.sysinfo_intro), style = MaterialTheme.typography.bodyMedium)
        }
    }
    item(key = "sysinfo_usual") {
        KitButton(label = stringResource(R.string.sysinfo_usual), onClick = { onUpdate { copy(sysinfoParts = SYSINFO_USUAL) } })
    }
    item(key = "sysinfo_hdr_format") { SettingsSubheading(stringResource(R.string.sysinfo_group_format)) }
    item(key = "sysinfo_format") { FormatPickers(s, onUpdate) }
    item(key = "sysinfo_hdr_parts") { SettingsSubheading(stringResource(R.string.sysinfo_group_parts)) }
    val safe = SYSINFO_PART_LIST.filter { !it.revealing }.map { it.key }.toSet()
    val revealing = SYSINFO_PART_LIST.filter { it.revealing && !it.veryRevealing }.map { it.key }.toSet()
    val veryRevealing = SYSINFO_PART_LIST.filter { it.veryRevealing }.map { it.key }.toSet()
    item(key = "sysinfo_parts_all") {
        AllOnOffButtons(
            onLabel = stringResource(R.string.sysinfo_parts_all_on),
            offLabel = stringResource(R.string.sysinfo_parts_all_off),
            onAll = { onUpdate { copy(sysinfoParts = sysinfoParts + safe) } },
            offAll = { onUpdate { copy(sysinfoParts = sysinfoParts - safe) } },
        )
    }
    for (part in SYSINFO_PART_LIST.filter { !it.revealing }) {
        item(key = "sysinfo_" + part.key) { PartSwitch(part.key, part.labelRes, s, onUpdate, preview) }
    }
    item(key = "sysinfo_hdr_revealing") { SettingsSubheading(stringResource(R.string.sysinfo_group_revealing)) }
    item(key = "sysinfo_revealing_note") {
        Text(stringResource(R.string.sysinfo_revealing_note), style = MaterialTheme.typography.bodySmall)
    }
    item(key = "sysinfo_revealing_all") {
        AllOnOffButtons(
            onLabel = stringResource(R.string.sysinfo_revealing_all_on),
            offLabel = stringResource(R.string.sysinfo_revealing_all_off),
            onAll = { onUpdate { copy(sysinfoParts = sysinfoParts + revealing) } },
            offAll = { onUpdate { copy(sysinfoParts = sysinfoParts - revealing) } },
        )
    }
    for (part in SYSINFO_PART_LIST.filter { it.revealing && !it.veryRevealing }) {
        item(key = "sysinfo_" + part.key) { PartSwitch(part.key, part.labelRes, s, onUpdate, preview) }
    }
    // Who you are or where: apart, so turning on the revealing parts doesn't send these.
    item(key = "sysinfo_hdr_very_revealing") { SettingsSubheading(stringResource(R.string.sysinfo_group_very_revealing)) }
    item(key = "sysinfo_very_revealing_note") {
        Text(stringResource(R.string.sysinfo_very_revealing_note), style = MaterialTheme.typography.bodySmall)
    }
    item(key = "sysinfo_very_revealing_all") {
        AllOnOffButtons(
            onLabel = stringResource(R.string.sysinfo_very_revealing_all_on),
            offLabel = stringResource(R.string.sysinfo_very_revealing_all_off),
            onAll = { onUpdate { copy(sysinfoParts = sysinfoParts + veryRevealing) } },
            offAll = { onUpdate { copy(sysinfoParts = sysinfoParts - veryRevealing) } },
        )
    }
    for (part in SYSINFO_PART_LIST.filter { it.veryRevealing }) {
        item(key = "sysinfo_" + part.key) { PartSwitch(part.key, part.labelRes, s, onUpdate, preview) }
    }
}

/** How /sysinfo writes its values, as other clients' sysinfo scripts let you choose. */
@androidx.compose.runtime.Composable
private fun FormatPickers(s: UiSettings, onUpdate: (UiSettings.() -> UiSettings) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        fail.terrible.dev.heidrun.ui.kit.ChoicePicker(
            label = stringResource(R.string.sysinfo_sizes),
            choices = listOf(
                fail.terrible.dev.heidrun.SysinfoSizes.GB_1024 to stringResource(R.string.sysinfo_sizes_1024),
                fail.terrible.dev.heidrun.SysinfoSizes.GB_1000 to stringResource(R.string.sysinfo_sizes_1000),
                fail.terrible.dev.heidrun.SysinfoSizes.GIB to "GiB",
            ),
            current = s.sysinfoSizes,
        ) { v -> onUpdate { copy(sysinfoSizes = v) } }
        fail.terrible.dev.heidrun.ui.kit.ChoicePicker(
            label = stringResource(R.string.sysinfo_decimals),
            choices = listOf(0 to "0", 1 to "1", 2 to "2"),
            current = s.sysinfoDecimals,
        ) { v -> onUpdate { copy(sysinfoDecimals = v) } }
        fail.terrible.dev.heidrun.ui.kit.ChoicePicker(
            label = stringResource(R.string.sysinfo_amounts),
            choices = listOf(
                fail.terrible.dev.heidrun.SysinfoAmounts.TOTAL to stringResource(R.string.sysinfo_amounts_total),
                fail.terrible.dev.heidrun.SysinfoAmounts.USED_FREE to stringResource(R.string.sysinfo_amounts_used),
                fail.terrible.dev.heidrun.SysinfoAmounts.PERCENT to stringResource(R.string.sysinfo_amounts_percent),
            ),
            current = s.sysinfoAmounts,
        ) { v -> onUpdate { copy(sysinfoAmounts = v) } }
        // Sent in English, as /sysinfo is, so shown as it's sent.
        fail.terrible.dev.heidrun.ui.kit.ChoicePicker(
            label = stringResource(R.string.sysinfo_part_uptime),
            choices = fail.terrible.dev.heidrun.SysinfoUptime.entries.map { it to fail.terrible.dev.heidrun.fmtDuration(183_845_000L, it) },
            current = s.sysinfoUptime,
        ) { v -> onUpdate { copy(sysinfoUptime = v) } }
        fail.terrible.dev.heidrun.ui.kit.ChoicePicker(
            label = stringResource(R.string.sysinfo_temperature),
            choices = listOf(false to "°C", true to "°F"),
            current = s.sysinfoFahrenheit,
        ) { v -> onUpdate { copy(sysinfoFahrenheit = v) } }
        fail.terrible.dev.heidrun.ui.kit.ChoicePicker(
            label = stringResource(R.string.sysinfo_between),
            choices = listOf(
                fail.terrible.dev.heidrun.SysinfoSeparator.COMMAS to stringResource(R.string.sysinfo_between_commas),
                fail.terrible.dev.heidrun.SysinfoSeparator.BARS to stringResource(R.string.sysinfo_between_bars),
                fail.terrible.dev.heidrun.SysinfoSeparator.BULLETS to stringResource(R.string.sysinfo_between_bullets),
            ),
            current = s.sysinfoSeparator,
        ) { v -> onUpdate { copy(sysinfoSeparator = v) } }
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
