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
import fail.terrible.dev.heidrun.SNOTE_USUAL_READ
import fail.terrible.dev.heidrun.SNOTE_USUAL_SOUND
import fail.terrible.dev.heidrun.ServerNoteKind
import fail.terrible.dev.heidrun.ShownWhere
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.labelRes
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker

/** How a kind of server notice is shown. */
private enum class SnoteShown { READ, SHOW, HIDE }

/** The kinds, grouped, each group a page of its own. */
internal val SNOTE_GROUPS: List<Pair<SettingsCategory, List<ServerNoteKind>>> = listOf(
    SettingsCategory.SNOTES_PEOPLE to listOf(ServerNoteKind.CONNECT, ServerNoteKind.EXIT, ServerNoteKind.NICK, ServerNoteKind.WHOIS),
    SettingsCategory.SNOTES_OPERS to listOf(ServerNoteKind.OPER, ServerNoteKind.OPER_FAILED, ServerNoteKind.OVERRIDE, ServerNoteKind.REHASH),
    SettingsCategory.SNOTES_BANS to listOf(ServerNoteKind.KILL, ServerNoteKind.BAN, ServerNoteKind.UNBAN, ServerNoteKind.FLOOD),
    SettingsCategory.SNOTES_SERVERS to listOf(ServerNoteKind.NETSPLIT, ServerNoteKind.LINK),
)

/**
 * Server notices, opened from Notifications: for an operator, what each kind of server notice does, shown
 * and read, shown only or hidden, with a sound and a notification of its own. Only in Heidrun:
 * the server and other clients still get every notice. The kinds are in groups, each a page
 * opened from a button here; on one page, each group follows.
 */
internal fun LazyListScope.serverNoticeSettings(
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    onOpen: (SettingsCategory) -> Unit = {},
) {
    if (onePage) item(key = "hdr_SNOTES") { OnePageHeader(SettingsCategory.SNOTES) }
    item(key = "snote_intro") {
        Column(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.snote_intro), style = MaterialTheme.typography.bodyMedium)
        }
    }
    item(key = "snote_usual") {
        BackToUsualButton(
            label = stringResource(R.string.snote_usual),
            ask = stringResource(R.string.snote_usual_ask, stringResource(R.string.snote_short)),
            done = stringResource(R.string.snote_usual_done),
        ) {
            onUpdate { copy(snoteRead = SNOTE_USUAL_READ, snoteHidden = emptySet(), snoteSound = SNOTE_USUAL_SOUND, snoteNotify = emptySet(), snoteHere = emptySet(), snoteEverywhere = emptySet()) }
        }
    }
    item(key = "snote_short") {
        SettingToggle(stringResource(R.string.snote_short), s.snoteShort, description = stringResource(R.string.snote_short_desc)) {
            onUpdate { copy(snoteShort = !snoteShort) }
        }
    }
    // Every kind's sound, or notification, at once.
    val keys = SNOTE_GROUPS.flatMap { it.second }.map { it.key }.toSet()
    item(key = "snote_all_sounds") {
        AllOnOffButtons(
            onLabel = stringResource(R.string.setting_all_sounds_on),
            offLabel = stringResource(R.string.setting_all_sounds_off),
            onAll = { onUpdate { copy(snoteSound = snoteSound + keys) } },
            offAll = { onUpdate { copy(snoteSound = snoteSound - keys) } },
        )
    }
    item(key = "snote_all_notify") {
        AllOnOffButtons(
            onLabel = stringResource(R.string.snote_all_notify_on),
            offLabel = stringResource(R.string.snote_all_notify_off),
            onAll = { onUpdate { copy(snoteNotify = snoteNotify + keys) } },
            offAll = { onUpdate { copy(snoteNotify = snoteNotify - keys) } },
        )
    }
    if (onePage) return
    item(key = "snote_groups_hdr") { SettingsSubheading(stringResource(R.string.snote_groups_heading)) }
    for ((page, kinds) in SNOTE_GROUPS) item(key = "snote_open_${page.name}") { SnoteGroupButton(page, kinds, s, onUpdate) { onOpen(page) } }
}

/** A group's page: each of its kinds, how it's shown, its sound, notification and where it's read. */
internal fun LazyListScope.snoteGroupSettings(
    page: SettingsCategory,
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
) {
    val kinds = SNOTE_GROUPS.firstOrNull { it.first == page }?.second ?: return
    if (onePage) item(key = "hdr_${page.name}") { OnePageHeader(page) }
    for (kind in kinds) item(key = "snote_" + kind.key) { KindRows(kind, s, onUpdate) }
}

/** A group's button, saying how many of its kinds are shown, sound and notify, and switching those. */
@androidx.compose.runtime.Composable
private fun SnoteGroupButton(
    page: SettingsCategory,
    kinds: List<ServerNoteKind>,
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onOpen: () -> Unit,
) {
    val keys = kinds.map { it.key }.toSet()
    val counts = listOf(
        stringResource(R.string.snote_group_shown, keys.count { it !in s.snoteHidden }, keys.size),
        stringResource(R.string.sound_group_sounds_on, keys.count { it in s.snoteSound }, keys.size),
        stringResource(R.string.snote_group_notify_on, keys.count { it in s.snoteNotify }, keys.size),
    ).joinToString(", ")
    CountsButton(stringResource(page.titleRes), counts, onOpen, targetKey = page.openerKey, actions = listOf(
        stringResource(R.string.setting_all_sounds_on) to { onUpdate { copy(snoteSound = snoteSound + keys) } },
        stringResource(R.string.setting_all_sounds_off) to { onUpdate { copy(snoteSound = snoteSound - keys) } },
        stringResource(R.string.snote_all_notify_on) to { onUpdate { copy(snoteNotify = snoteNotify + keys) } },
        stringResource(R.string.snote_all_notify_off) to { onUpdate { copy(snoteNotify = snoteNotify - keys) } },
    ))
}

/** Where a line shows, as [ShownWhere]: for server notices, invites and errors alike. */
@androidx.compose.runtime.Composable
internal fun ShownWherePicker(
    label: String,
    current: ShownWhere,
    /** For a line about a channel: that channel, and it with where you are, are offered too. */
    aboutChannel: Boolean = false,
    onPick: (ShownWhere) -> Unit,
) {
    ChoicePicker(
        label = label,
        choices = listOfNotNull(
            ShownWhere.SERVER to stringResource(R.string.shown_where_server),
            ShownWhere.HERE to stringResource(R.string.shown_where_here),
            if (aboutChannel) ShownWhere.CHANNEL to stringResource(R.string.shown_where_channel) else null,
            if (aboutChannel) ShownWhere.HERE_AND_CHANNEL to stringResource(R.string.shown_where_here_channel) else null,
            ShownWhere.EVERYWHERE to stringResource(R.string.shown_where_every),
        ),
        current = current,
        modifier = Modifier.fillMaxWidth(),
        onPick = onPick,
    )
}

@androidx.compose.runtime.Composable
private fun KindRows(kind: ServerNoteKind, s: UiSettings, onUpdate: (UiSettings.() -> UiSettings) -> Unit) {
    val key = kind.key
    val label = stringResource(kind.labelRes)
    val shown = when (key) {
        in s.snoteHidden -> SnoteShown.HIDE
        in s.snoteRead -> SnoteShown.READ
        else -> SnoteShown.SHOW
    }
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = label,
            choices = listOf(
                SnoteShown.READ to stringResource(R.string.snote_read),
                SnoteShown.SHOW to stringResource(R.string.snote_show),
                SnoteShown.HIDE to stringResource(R.string.snote_hide),
            ),
            current = shown,
            modifier = Modifier.fillMaxWidth(),
        ) { pick ->
            onUpdate {
                copy(
                    snoteRead = if (pick == SnoteShown.READ) snoteRead + key else snoteRead - key,
                    snoteHidden = if (pick == SnoteShown.HIDE) snoteHidden + key else snoteHidden - key,
                )
            }
        }
        // A hidden one makes no sound, doesn't notify and isn't shown anywhere.
        if (shown != SnoteShown.HIDE) {
            SettingToggle(stringResource(R.string.snote_sound, label), key in s.snoteSound) {
                onUpdate { copy(snoteSound = if (key in snoteSound) snoteSound - key else snoteSound + key) }
            }
            SettingToggle(stringResource(R.string.snote_notify, label), key in s.snoteNotify) {
                onUpdate { copy(snoteNotify = if (key in snoteNotify) snoteNotify - key else snoteNotify + key) }
            }
            // Read once, in the buffer on screen, when it's read at all.
            ShownWherePicker(
                label = stringResource(R.string.snote_where, label),
                current = when (key) {
                    in s.snoteEverywhere -> ShownWhere.EVERYWHERE
                    in s.snoteHere -> ShownWhere.HERE
                    else -> ShownWhere.SERVER
                },
            ) { pick ->
                onUpdate {
                    copy(
                        snoteHere = if (pick == ShownWhere.HERE) snoteHere + key else snoteHere - key,
                        snoteEverywhere = if (pick == ShownWhere.EVERYWHERE) snoteEverywhere + key else snoteEverywhere - key,
                    )
                }
            }
        }
    }
}
