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


@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fail.terrible.dev.heidrun.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.SwitchRow

// The network editor's sections about connecting: when, which channels, and which commands after.

/** The network editor's section titled by [R.string.network_section_autoconnect]. */
@Composable
internal fun ColumnScope.AutoconnectSection(
    f: NetworkEditForm,
    visible: Boolean,
) {
    var serverPassword by f::serverPassword
    var autoConnect by f::autoConnect
    var showInSidebar by f::showInSidebar
    var autoReconnect by f::autoReconnect

    CardSection(stringResource(R.string.network_section_autoconnect), visible = visible) {
        SwitchRow(
            label = stringResource(R.string.network_auto_connect_label),
            checked = autoConnect,
            onCheckedChange = { autoConnect = it },
        )
        SwitchRow(
            label = stringResource(R.string.network_show_in_switcher_label),
            checked = showInSidebar,
            onCheckedChange = { showInSidebar = it },
        )
        SwitchRow(
            label = stringResource(R.string.network_auto_reconnect_label),
            checked = autoReconnect,
            onCheckedChange = { autoReconnect = it },
        )
        KitField(
            value = serverPassword,
            onValueChange = { serverPassword = it },
            label = stringResource(R.string.network_server_password_label),
            kind = FieldKind.PASSWORD,
            imeAction = ImeAction.Done,
        )
    }
}

/** The network editor's section titled by [R.string.network_section_autojoin]. */
@Composable
internal fun ColumnScope.AutojoinSection(
    f: NetworkEditForm,
    visible: Boolean,
) {
    var autoJoinText by f::autoJoinText

    CardSection(stringResource(R.string.network_section_autojoin), visible = visible) {
        Text(
            stringResource(R.string.network_autojoin_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        KitField(
            value = autoJoinText,
            onValueChange = { autoJoinText = it },
            label = stringResource(R.string.network_section_autojoin),
            singleLine = false,
            minLines = 4,
        )
    }
}

/** The network editor's section titled by [R.string.network_section_postcmds]. */
@Composable
internal fun ColumnScope.PostCommandsSection(
    f: NetworkEditForm,
    visible: Boolean,
) {
    var postDelayText by f::postDelayText
    var serviceAuthCommand by f::serviceAuthCommand
    var identifyAgain by f::identifyAgain
    var nickServName by f::nickServName
    var nickServHost by f::nickServHost
    var autoCommandsText by f::autoCommandsText

    CardSection(stringResource(R.string.network_section_postcmds), visible = visible) {
        KitField(
            value = postDelayText,
            onValueChange = { postDelayText = it.filter { c -> c.isDigit() } },
            label = stringResource(R.string.network_command_delay_label),
            kind = FieldKind.NUMBER,
            hint = stringResource(R.string.network_command_delay_desc),
            imeAction = ImeAction.Done,
        )

        KitField(
            value = serviceAuthCommand,
            onValueChange = { serviceAuthCommand = it },
            label = stringResource(R.string.network_service_auth_label),
            hint = stringResource(R.string.network_service_auth_hint),
            singleLine = false,
        )

        // NickServ asking again, and which NickServ: only with a command to answer it with.
        if (serviceAuthCommand.isNotBlank()) {
            SwitchRow(
                label = stringResource(R.string.setting_identify_again),
                checked = identifyAgain ?: !f.isBouncer,
                onCheckedChange = { identifyAgain = it },
                description = stringResource(R.string.setting_identify_again_desc) + " " +
                    stringResource(R.string.network_identify_again_bouncer),
            )
            KitField(
                value = nickServHost,
                onValueChange = { nickServHost = it },
                label = stringResource(R.string.network_nickserv_host_label),
                hint = stringResource(R.string.network_nickserv_host_hint),
                imeAction = ImeAction.Next,
            )
        }
        KitField(
            value = nickServName,
            onValueChange = { nickServName = it },
            label = stringResource(R.string.network_nickserv_name_label),
            hint = stringResource(R.string.network_nickserv_name_hint),
            imeAction = ImeAction.Next,
        )

        Text(
            stringResource(R.string.network_postcmds_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        KitField(
            value = autoCommandsText,
            onValueChange = { autoCommandsText = it },
            label = stringResource(R.string.network_section_postcmds),
            hint = stringResource(R.string.network_commands_hint) + " " + stringResource(R.string.network_commands_vars),
            singleLine = false,
            minLines = 3,
        )
    }
}
