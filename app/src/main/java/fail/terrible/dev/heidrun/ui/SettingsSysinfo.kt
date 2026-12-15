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

/**
 * System info, opened from Extras: a switch for the whole of it, then one for each part /sysinfo
 * sends, in the order it sends them, on three pages by how much they tell, each opened from a
 * button here; on one page, each follows. The usual ones are on to start with; the rest stay off
 * until chosen.
 */
internal fun LazyListScope.sysinfoSettings(
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    onOpen: (SettingsCategory) -> Unit = {},
) {
    if (onePage) item(key = "hdr_SYSINFO") { OnePageHeader(SettingsCategory.SYSINFO) }
    // The whole extra, off to start with; off, there's nothing else to choose.
    item(key = "sysinfo_enabled") {
        SettingToggle(stringResource(R.string.sysinfo_enabled), s.sysinfoEnabled, description = stringResource(R.string.sysinfo_enabled_desc),
            modifier = Modifier.settingTarget("sysinfo_enabled")) {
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
        BackToUsualButton(
            label = stringResource(R.string.sysinfo_usual),
            ask = stringResource(R.string.sysinfo_usual_ask),
            done = stringResource(R.string.sysinfo_usual_done),
        ) { onUpdate { copy(sysinfoParts = SYSINFO_USUAL) } }
    }
    item(key = "sysinfo_hdr_format") { SettingsSubheading(stringResource(R.string.sysinfo_group_format)) }
    item(key = "sysinfo_format") { FormatPickers(s, onUpdate) }
    if (onePage) return
    item(key = "sysinfo_hdr_parts") { SettingsSubheading(stringResource(R.string.sysinfo_group_parts)) }
    for ((page, parts) in SYSINFO_GROUPS) item(key = "sysinfo_open_${page.name}") {
        val keys = parts.map { it.key }.toSet()
        val labels = SYSINFO_GROUP_ALL.getValue(page)
        CountsButton(
            stringResource(page.titleRes),
            stringResource(R.string.sysinfo_group_on, keys.count { it in s.sysinfoParts }, keys.size),
            { onOpen(page) },
            listOf(
                stringResource(labels.first) to { onUpdate { copy(sysinfoParts = sysinfoParts + keys) } },
                stringResource(labels.second) to { onUpdate { copy(sysinfoParts = sysinfoParts - keys) } },
            ),
            targetKey = page.openerKey,
        )
    }
}

/** The parts, by how much they tell: those that tell little, those that reveal more, and those that say who or where you are. */
internal val SYSINFO_GROUPS: List<Pair<SettingsCategory, List<fail.terrible.dev.heidrun.SysinfoPart>>> = listOf(
    SettingsCategory.SYSINFO_LITTLE to SYSINFO_PART_LIST.filter { !it.revealing },
    SettingsCategory.SYSINFO_REVEALING to SYSINFO_PART_LIST.filter { it.revealing && !it.veryRevealing },
    SettingsCategory.SYSINFO_VERY_REVEALING to SYSINFO_PART_LIST.filter { it.veryRevealing },
)

/** Each group's All on and All off, and the note above its parts, if it has one. */
private val SYSINFO_GROUP_ALL = mapOf(
    SettingsCategory.SYSINFO_LITTLE to (R.string.sysinfo_parts_all_on to R.string.sysinfo_parts_all_off),
    SettingsCategory.SYSINFO_REVEALING to (R.string.sysinfo_revealing_all_on to R.string.sysinfo_revealing_all_off),
    SettingsCategory.SYSINFO_VERY_REVEALING to (R.string.sysinfo_very_revealing_all_on to R.string.sysinfo_very_revealing_all_off),
)
private val SYSINFO_GROUP_NOTE = mapOf(
    SettingsCategory.SYSINFO_REVEALING to R.string.sysinfo_revealing_note,
    // Who you are or where: apart, so turning on the revealing parts doesn't send these.
    SettingsCategory.SYSINFO_VERY_REVEALING to R.string.sysinfo_very_revealing_note,
)

/** A group's page: its note, All on and All off, and a switch for each of its parts. */
internal fun LazyListScope.sysinfoPartSettings(
    page: SettingsCategory,
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    /** What each part sends from this phone, by key; null while it's still being read. */
    preview: Map<String, String?>? = null,
) {
    if (!s.sysinfoEnabled) return
    val parts = SYSINFO_GROUPS.firstOrNull { it.first == page }?.second ?: return
    val keys = parts.map { it.key }.toSet()
    val labels = SYSINFO_GROUP_ALL.getValue(page)
    if (onePage) item(key = "hdr_${page.name}") { OnePageHeader(page) }
    SYSINFO_GROUP_NOTE[page]?.let { note ->
        item(key = "sysinfo_note_${page.name}") { Text(stringResource(note), style = MaterialTheme.typography.bodySmall) }
    }
    item(key = "sysinfo_all_${page.name}") {
        AllOnOffButtons(
            onLabel = stringResource(labels.first),
            offLabel = stringResource(labels.second),
            onAll = { onUpdate { copy(sysinfoParts = sysinfoParts + keys) } },
            offAll = { onUpdate { copy(sysinfoParts = sysinfoParts - keys) } },
        )
    }
    for (part in parts) {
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
