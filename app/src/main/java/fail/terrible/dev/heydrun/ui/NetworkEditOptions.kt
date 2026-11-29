/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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


@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fail.terrible.dev.heydrun.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heydrun.EncodingHelper
import fail.terrible.dev.heydrun.connection.ProxyType
import fail.terrible.dev.heydrun.connection.ProxyConfig
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.ui.kit.ChoicePicker
import fail.terrible.dev.heydrun.ui.kit.FieldKind
import fail.terrible.dev.heydrun.ui.kit.KitField
import fail.terrible.dev.heydrun.ui.kit.SwitchRow
import fail.terrible.dev.heydrun.ui.kit.focusHighlight

// The network editor's remaining sections: proxy, encoding, notifications and IRCv3 capabilities.

/** The network editor's section titled by [R.string.network_section_proxy]. */
@Composable
internal fun ColumnScope.ProxySection(
    f: NetworkEditForm,
    visible: Boolean,
    proxyPortFocus: FocusRequester,
) {
    var host by f::host
    var proxyType by f::proxyType
    var proxyHost by f::proxyHost
    var proxyPort by f::proxyPort
    var proxyPortError by f::proxyPortError
    var proxyUsername by f::proxyUsername
    var proxyPassword by f::proxyPassword
    var username by f::username

    CardSection(stringResource(R.string.network_section_proxy), visible = visible) {
        // Proxy type selector. SOCKS5 is the right pick for Tor (Orbot) and for any
        // modern proxy; SOCKS4a is offered for legacy proxies. Both resolve the
        // destination host at the proxy (remote DNS), which is what lets `.onion`
        // hosts work and stops the IRC server hostname leaking to the local resolver.
        ChoicePicker(
            label = stringResource(R.string.network_proxy_type_label),
            choices = listOf(
                ProxyType.NONE to stringResource(R.string.network_proxy_type_none),
                ProxyType.SOCKS5 to stringResource(R.string.network_proxy_type_socks5),
                ProxyType.SOCKS4A to stringResource(R.string.network_proxy_type_socks4a),
            ),
            current = proxyType,
        ) { type ->
            val wasNone = proxyType == ProxyType.NONE
            proxyType = type
            proxyPortError = false
            // First time a proxy is turned on with empty fields, drop in
            // the Tor/Orbot defaults so the common case is one tap.
            if (wasNone && type != ProxyType.NONE && proxyHost.isBlank()) {
                proxyHost = "127.0.0.1"
                proxyPort = ProxyConfig.TOR_ORBOT_PORT.toString()
            }
        }

        AnimatedVisibility(visible = proxyType != ProxyType.NONE) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Quick presets for the two common local Tor SOCKS ports.
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        modifier = Modifier.focusHighlight(),
                        onClick = {
                            proxyType = ProxyType.SOCKS5
                            proxyHost = "127.0.0.1"
                            proxyPort = ProxyConfig.TOR_ORBOT_PORT.toString()
                            proxyPortError = false
                        },
                        label = { Text(stringResource(R.string.network_proxy_preset_orbot)) }
                    )
                    AssistChip(
                        modifier = Modifier.focusHighlight(),
                        onClick = {
                            proxyType = ProxyType.SOCKS5
                            proxyHost = "127.0.0.1"
                            proxyPort = ProxyConfig.TOR_BROWSER_PORT.toString()
                            proxyPortError = false
                        },
                        label = { Text(stringResource(R.string.network_proxy_preset_tor_browser)) }
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KitField(
                        value = proxyHost,
                        onValueChange = { proxyHost = it.trim() },
                        label = stringResource(R.string.network_proxy_host_label),
                        modifier = Modifier.weight(1f),
                        kind = FieldKind.HOST,
                        imeAction = ImeAction.Next,
                    )
                    KitField(
                        value = proxyPort,
                        onValueChange = {
                            proxyPort = it.filter { c -> c.isDigit() }
                            proxyPortError = false
                        },
                        label = stringResource(R.string.network_proxy_port_label),
                        modifier = Modifier.weight(0.5f).focusRequester(proxyPortFocus),
                        kind = FieldKind.NUMBER,
                        error = if (proxyPortError) stringResource(R.string.netedit_port_range) else null,
                        announceError = true,
                        imeAction = ImeAction.Next,
                    )
                }

                // RFC 1929 user/pass auth applies to SOCKS5 only. For SOCKS4a the
                // username is sent as the USERID field and the password is ignored.
                KitField(
                    value = proxyUsername,
                    onValueChange = { proxyUsername = it },
                    label = stringResource(R.string.network_proxy_username_label),
                    kind = FieldKind.PLAIN,
                    imeAction = ImeAction.Next,
                )
                AnimatedVisibility(visible = proxyType == ProxyType.SOCKS5) {
                    KitField(
                        value = proxyPassword,
                        onValueChange = { proxyPassword = it },
                        label = stringResource(R.string.network_proxy_password_label),
                        kind = FieldKind.PASSWORD,
                        imeAction = ImeAction.Done,
                    )
                }

                Text(
                    stringResource(R.string.network_proxy_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** The network editor's section titled by [R.string.network_section_encoding]. */
@Composable
internal fun ColumnScope.EncodingSection(
    f: NetworkEditForm,
    visible: Boolean,
) {
    var encoding by f::encoding

    CardSection(stringResource(R.string.network_section_encoding), visible = visible) {
        val encodingText = EncodingHelper.ENCODING_DISPLAY_NAMES[encoding] ?: encoding
        ChoicePicker(
            label = stringResource(R.string.network_encoding_label),
            choices = EncodingHelper.ENCODING_DISPLAY_NAMES.map { (key, label) -> key to label },
            current = encoding,
            shown = encodingText,
        ) { encoding = it }
        Text(
            when (encoding) {
                "auto" -> stringResource(R.string.network_encoding_auto_desc)
                "windows-1251" -> stringResource(R.string.network_encoding_cyrillic_desc)
                "UTF-8" -> stringResource(R.string.network_encoding_utf8_desc)
                else -> stringResource(R.string.network_encoding_manual_desc)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** The network editor's section titled by [R.string.network_section_notifications]. */
@Composable
internal fun ColumnScope.NotificationsSection(
    f: NetworkEditForm,
    visible: Boolean,
) {
    var notifyOnErrors by f::notifyOnErrors
    var highlightIgnoreText by f::highlightIgnoreText
    var speech by f::speech

    CardSection(stringResource(R.string.network_section_notifications), visible = visible) {
        SwitchRow(
            label = stringResource(R.string.network_notify_errors_label),
            checked = notifyOnErrors,
            onCheckedChange = { notifyOnErrors = it },
            description = stringResource(R.string.network_notify_errors_desc),
        )

        // What this network reads aloud, as mIRC With Speech can quiet a whole server; a buffer's
        // own choice comes first.
        ChoicePicker(
            label = stringResource(R.string.network_speech),
            choices = listOf(
                null to stringResource(R.string.speech_follow),
                fail.terrible.dev.heydrun.data.ChannelSpeech.ALL to stringResource(R.string.speech_all),
                fail.terrible.dev.heydrun.data.ChannelSpeech.MENTIONS to stringResource(R.string.speech_mentions),
                fail.terrible.dev.heydrun.data.ChannelSpeech.OFF to stringResource(R.string.speech_off),
            ),
            current = speech,
        ) { v -> speech = v }
        Text(
            stringResource(R.string.network_speech_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            stringResource(R.string.network_highlight_ignore_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        KitField(
            value = highlightIgnoreText,
            onValueChange = { highlightIgnoreText = it },
            label = stringResource(R.string.network_highlight_ignore_label),
            placeholder = stringResource(R.string.network_highlight_ignore_hint),
            singleLine = false,
            minLines = 2,
        )
    }
}

/** The network editor's section titled by [R.string.network_section_ircv3]. */
@Composable
internal fun ColumnScope.Ircv3Section(
    f: NetworkEditForm,
    visible: Boolean,
) {
    val isBouncer by f::isBouncer
    var showAdvancedCaps by f::showAdvancedCaps
    var capMessageTags by f::capMessageTags
    var capServerTime by f::capServerTime
    var capEcho by f::capEcho
    var capLabeled by f::capLabeled
    var capBatch by f::capBatch
    var capDraftHistory by f::capDraftHistory
    var capDraftPlayback by f::capDraftPlayback
    var capUtf8Only by f::capUtf8Only
    var capAccountNotify by f::capAccountNotify
    var capAwayNotify by f::capAwayNotify
    var capChghost by f::capChghost
    var capExtendedJoin by f::capExtendedJoin
    var capInviteNotify by f::capInviteNotify
    var capMultiPrefix by f::capMultiPrefix
    var capSetname by f::capSetname
    var capUserhostInNames by f::capUserhostInNames
    var capDraftRelaymsg by f::capDraftRelaymsg
    var capDraftReadMarker by f::capDraftReadMarker
    var capAccountTag by f::capAccountTag
    var capTypingIndicator by f::capTypingIndicator
    var capStandardReplies by f::capStandardReplies
    var capPreAway by f::capPreAway
    var capUnrealJsonLog by f::capUnrealJsonLog
    var capWhox by f::capWhox
    var capChannelRename by f::capChannelRename
    var capExtendedMonitor by f::capExtendedMonitor
    var capNoImplicitNames by f::capNoImplicitNames
    var capMultiline by f::capMultiline
    var capMessageRedaction by f::capMessageRedaction
    var capAccountRegistration by f::capAccountRegistration
    var capExtendedIsupport by f::capExtendedIsupport
    var capMetadata2 by f::capMetadata2
    var capFilehostUploads by f::capFilehostUploads
    var capWebPush by f::capWebPush
    var capSojuRead by f::capSojuRead
    var capSojuNoImplicitNames by f::capSojuNoImplicitNames

    CardSection(stringResource(R.string.network_section_ircv3), visible = visible) {
        SwitchRow(
            label = stringResource(R.string.network_edit_advanced_caps),
            checked = showAdvancedCaps,
            onCheckedChange = { showAdvancedCaps = it },
        )

        AnimatedVisibility(visible = showAdvancedCaps) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CapSwitch("message-tags", capMessageTags) { capMessageTags = it }
                CapSwitch("server-time", capServerTime) { capServerTime = it }
                CapSwitch("echo-message", capEcho) { capEcho = it }
                CapSwitch("labeled-response", capLabeled) { capLabeled = it }
                CapSwitch("batch", capBatch) { capBatch = it }
                // Not a capability: whether to honour the server's UTF8ONLY (005) token.
                CapSwitch("UTF8ONLY (005)", capUtf8Only) { capUtf8Only = it }

                HorizontalDivider(Modifier.padding(vertical = 8.dp))

                CapSwitch("account-notify", capAccountNotify) { capAccountNotify = it }
                CapSwitch("away-notify", capAwayNotify) { capAwayNotify = it }
                CapSwitch("chghost", capChghost) { capChghost = it }
                CapSwitch("extended-join", capExtendedJoin) { capExtendedJoin = it }
                CapSwitch("invite-notify", capInviteNotify) { capInviteNotify = it }
                CapSwitch("multi-prefix", capMultiPrefix) { capMultiPrefix = it }
                CapSwitch("userhost-in-names", capUserhostInNames) { capUserhostInNames = it }
                CapSwitch("setname", capSetname) { capSetname = it }

                HorizontalDivider(Modifier.padding(vertical = 8.dp))

                CapSwitch("draft/chathistory", capDraftHistory, alias = "chathistory") { capDraftHistory = it }
                CapSwitch("draft/event-playback", capDraftPlayback) { capDraftPlayback = it }
                CapSwitch("draft/relaymsg", capDraftRelaymsg) { capDraftRelaymsg = it }
                CapSwitch("draft/read-marker", capDraftReadMarker) { capDraftReadMarker = it }
                CapSwitch("draft/multiline", capMultiline, alias = "multiline") { capMultiline = it }
                CapSwitch("draft/channel-rename", capChannelRename) { capChannelRename = it }
                CapSwitch("draft/extended-monitor", capExtendedMonitor, alias = "extended-monitor") { capExtendedMonitor = it }
                CapSwitch("draft/message-redaction", capMessageRedaction, alias = "message-redaction") { capMessageRedaction = it }
                CapSwitch("draft/account-registration", capAccountRegistration) { capAccountRegistration = it }
                CapSwitch("draft/extended-isupport", capExtendedIsupport) { capExtendedIsupport = it }
                CapSwitch("draft/metadata-2", capMetadata2) { capMetadata2 = it }
                CapSwitch("draft/no-implicit-names", capNoImplicitNames, alias = "no-implicit-names") { capNoImplicitNames = it }
                CapSwitch("soju.im/FILEHOST uploads", capFilehostUploads) { capFilehostUploads = it }
                CapSwitch("draft/webpush", capWebPush, alias = "soju.im/webpush") { capWebPush = it }

                HorizontalDivider(Modifier.padding(vertical = 8.dp))

                CapSwitch("account-tag", capAccountTag) { capAccountTag = it }
                CapSwitch("typing", capTypingIndicator) { capTypingIndicator = it }
                CapSwitch("standard-replies", capStandardReplies, alias = "draft/standard-replies") { capStandardReplies = it }
                CapSwitch("pre-away", capPreAway, alias = "draft/pre-away") { capPreAway = it }
                CapSwitch("unrealircd.org/json-log", capUnrealJsonLog) { capUnrealJsonLog = it }
                CapSwitch("WHOX (005)", capWhox) { capWhox = it }

                if (isBouncer) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text(
                        stringResource(R.string.network_edit_bouncer_caps),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CapSwitch("soju.im/read", capSojuRead) { capSojuRead = it }
                    CapSwitch("soju.im/no-implicit-names", capSojuNoImplicitNames) { capSojuNoImplicitNames = it }
                }
            }
        }

        if (!showAdvancedCaps) {
            Text(
                stringResource(R.string.network_edit_caps_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CapSwitch(
    label: String,
    checked: Boolean,
    alias: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    SwitchRow(
        label = label,
        checked = checked,
        onCheckedChange = onCheckedChange,
        description = alias?.let { stringResource(R.string.network_edit_cap_also, it) },
    )
}
