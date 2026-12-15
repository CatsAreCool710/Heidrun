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


package fail.terrible.dev.heidrun.ui

import android.net.Uri
import androidx.compose.runtime.*
import fail.terrible.dev.heidrun.CapPrefs
import fail.terrible.dev.heidrun.ClientCertFormat
import fail.terrible.dev.heidrun.data.AutoJoinChannel
import fail.terrible.dev.heidrun.data.NetworkProfile
import fail.terrible.dev.heidrun.data.ircWord
import fail.terrible.dev.heidrun.connection.ProxyConfig

/**
 * What the network editor's fields hold while the user edits [n0], and the profile they make.
 * One per network, so its sections can sit in their own files and still edit the same form.
 */
internal class NetworkEditForm(n0: NetworkProfile) {
    // Connection
    var name by mutableStateOf(n0.name)
    var host by mutableStateOf(n0.host)
    var port by mutableStateOf(n0.port.toString())
    var portError by mutableStateOf(false)
    var tls by mutableStateOf(n0.useTls)
    var allowInvalidCerts by mutableStateOf(n0.allowInvalidCerts)
    var allowInsecurePlaintext by mutableStateOf(n0.allowInsecurePlaintext)

    // TLS client certificate selection
    var tlsClientCertId by mutableStateOf(n0.tlsClientCertId)
    var tlsClientCertLabel by mutableStateOf(n0.tlsClientCertLabel ?: "")
    var autoClientCert by mutableStateOf(n0.autoClientCert)

    var certFormat by mutableStateOf(ClientCertFormat.PEM_BUNDLE)

    var pendingPemUri by mutableStateOf<Uri?>(null)
    var pendingPemLabel by mutableStateOf<String?>(null)

    var pendingCertUri by mutableStateOf<Uri?>(null)
    var pendingCertLabel by mutableStateOf<String?>(null)

    var pendingKeyUri by mutableStateOf<Uri?>(null)
    var pendingKeyLabel by mutableStateOf<String?>(null)

    var pendingKeyPassword by mutableStateOf("")
    var removeClientCert by mutableStateOf(false)
    var clientCertUiError by mutableStateOf<String?>(null)

    fun clearPendingCertSelection() {
        pendingPemUri = null
        pendingPemLabel = null
        pendingCertUri = null
        pendingCertLabel = null
        pendingKeyUri = null
        pendingKeyLabel = null
        pendingKeyPassword = ""
        clientCertUiError = null
    }

    var serverPassword by mutableStateOf(n0.serverPassword ?: "")
    var autoConnect by mutableStateOf(n0.autoConnect)
    var showInSidebar by mutableStateOf(n0.showInSidebar)
    var autoReconnect by mutableStateOf(n0.autoReconnect)
    var notifyOnErrors by mutableStateOf(n0.notifyOnErrors)
    var speech by mutableStateOf(n0.speech)
    var highlightIgnoreText by mutableStateOf(n0.highlightIgnoreMasks.joinToString("\n"))
    // Server type: how Heidrun treats the server, stored as isBouncer and bouncerKind.
    var serverType by mutableStateOf(fail.terrible.dev.heidrun.ServerType.of(n0.isBouncer, n0.bouncerKind))
    val isBouncer get() = serverType.isBouncer
    val bouncerKind get() = serverType.kind
    var bouncerNetworkName by mutableStateOf(n0.bouncerNetworkName ?: "")
    var bouncerClientId by mutableStateOf(n0.bouncerClientId ?: "")
    var zncPlayback by mutableStateOf(n0.zncPlayback)
    var zncClearAfterPlayback by mutableStateOf(n0.zncClearAfterPlayback)
    var sojuShareMutes by mutableStateOf(n0.sojuShareMutes)
    var sojuSharePins by mutableStateOf(n0.sojuSharePins)
    var encoding by mutableStateOf(n0.encoding)
    var sendPace by mutableStateOf(n0.sendPace)

    // Proxy (SOCKS/Tor)
    var proxyType by mutableStateOf(n0.proxyType)
    var proxyHost by mutableStateOf(n0.proxyHost)
    var proxyPort by mutableStateOf(n0.proxyPort.toString())
    var proxyPortError by mutableStateOf(false)
    var proxyUsername by mutableStateOf(n0.proxyUsername ?: "")
    var proxyPassword by mutableStateOf(n0.proxyPassword ?: "")

    // Identity
    var nick by mutableStateOf(n0.nick)
    var altNick by mutableStateOf(n0.altNick ?: "")
    var username by mutableStateOf(n0.username)
    var realname by mutableStateOf(n0.realname)

    // SASL
    var saslEnabled by mutableStateOf(n0.saslEnabled)
    var saslMechanism by mutableStateOf(n0.saslMechanism)
    var saslAuthcid by mutableStateOf(n0.saslAuthcid ?: "")
    var saslPassword by mutableStateOf(n0.saslPassword ?: "")
    var saslDisconnectOnFail by mutableStateOf(n0.saslDisconnectOnFail)

    // IRCv3 caps
    var showAdvancedCaps by mutableStateOf(false)
    var capMessageTags by mutableStateOf(n0.caps.messageTags)
    var capServerTime by mutableStateOf(n0.caps.serverTime)
    var capEcho by mutableStateOf(n0.caps.echoMessage)
    var capLabeled by mutableStateOf(n0.caps.labeledResponse)
    var capBatch by mutableStateOf(n0.caps.batch)
    var capDraftHistory by mutableStateOf(n0.caps.draftChathistory)
    var capDraftPlayback by mutableStateOf(n0.caps.draftEventPlayback)
    var capUtf8Only by mutableStateOf(n0.caps.utf8Only)
    var capAccountNotify by mutableStateOf(n0.caps.accountNotify)
    var capAwayNotify by mutableStateOf(n0.caps.awayNotify)
    var capChghost by mutableStateOf(n0.caps.chghost)
    var capExtendedJoin by mutableStateOf(n0.caps.extendedJoin)
    var capInviteNotify by mutableStateOf(n0.caps.inviteNotify)
    var capMultiPrefix by mutableStateOf(n0.caps.multiPrefix)
    var capSetname by mutableStateOf(n0.caps.setname)
    var capUserhostInNames by mutableStateOf(n0.caps.userhostInNames)
    var capDraftRelaymsg by mutableStateOf(n0.caps.draftRelaymsg)
    var capDraftReadMarker by mutableStateOf(n0.caps.draftReadMarker)
    var capAccountTag by mutableStateOf(n0.caps.accountTag)
    var capTypingIndicator by mutableStateOf(n0.caps.typingIndicator)
    var capStandardReplies by mutableStateOf(n0.caps.standardReplies)
    var capPreAway by mutableStateOf(n0.caps.preAway)
    var capUnrealJsonLog by mutableStateOf(n0.caps.unrealJsonLog)
    var capWhox by mutableStateOf(n0.caps.whox)
    var capChannelRename by mutableStateOf(n0.caps.channelRename)
    var capExtendedMonitor by mutableStateOf(n0.caps.extendedMonitor)
    var capNoImplicitNames by mutableStateOf(n0.caps.noImplicitNames)
    var capMultiline by mutableStateOf(n0.caps.multiline)
    var capMessageRedaction by mutableStateOf(n0.caps.messageRedaction)
    var capAccountRegistration by mutableStateOf(n0.caps.accountRegistration)
    var capExtendedIsupport by mutableStateOf(n0.caps.extendedIsupport)
    var capMetadata2 by mutableStateOf(n0.caps.metadata2)
    var capFilehostUploads by mutableStateOf(n0.caps.filehostUploads)
    var capWebPush by mutableStateOf(n0.caps.webPush)
    // Bouncer-specific caps
    var capSojuRead by mutableStateOf(n0.caps.sojuRead)
    var capSojuNoImplicitNames by mutableStateOf(n0.caps.sojuNoImplicitNames)

    var autoJoinText by mutableStateOf(n0.autoJoin.joinToString("\n") { it.toLine() })

    // Post-connect commands
    var connectModes by mutableStateOf(n0.connectModes)
    var postDelayText by mutableStateOf(n0.autoCommandDelaySeconds.toString())
    var serviceAuthCommand by mutableStateOf(n0.serviceAuthCommand ?: "")
    var nickServPassword by mutableStateOf(n0.nickServPassword ?: "")
    /** Null until switched: then the usual, on except through a bouncer, follows Is a bouncer. */
    var identifyAgain by mutableStateOf(n0.identifyAgain)
    var nickServName by mutableStateOf(n0.nickServName)
    var nickServHost by mutableStateOf(n0.nickServHost)
    var autoCommandsText by mutableStateOf(n0.autoCommandsText)

    /** [n0] with this form's values, [portNumber] already checked. */
    fun toProfile(n0: NetworkProfile, portNumber: Int, defaultName: String): NetworkProfile {
        val aj = autoJoinText
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val parts = line.split(Regex("\\s+"))
                val c = parts.getOrNull(0) ?: return@mapNotNull null
                val k = parts.getOrNull(1)
                AutoJoinChannel(c, k?.takeIf { it.isNotBlank() })
            }

        val caps = CapPrefs(
            messageTags = capMessageTags,
            serverTime = capServerTime,
            echoMessage = capEcho,
            labeledResponse = capLabeled,
            batch = capBatch,
            draftChathistory = capDraftHistory,
            draftEventPlayback = capDraftPlayback,
            utf8Only = capUtf8Only,
            accountNotify = capAccountNotify,
            awayNotify = capAwayNotify,
            chghost = capChghost,
            extendedJoin = capExtendedJoin,
            inviteNotify = capInviteNotify,
            multiPrefix = capMultiPrefix,
            setname = capSetname,
            userhostInNames = capUserhostInNames,
            draftRelaymsg = capDraftRelaymsg,
            draftReadMarker = capDraftReadMarker,
            accountTag = capAccountTag,
            typingIndicator = capTypingIndicator,
            standardReplies = capStandardReplies,
            preAway = capPreAway,
            unrealJsonLog = capUnrealJsonLog,
            whox = capWhox,
            sojuRead = capSojuRead,
            sojuNoImplicitNames = capSojuNoImplicitNames,
            channelRename = capChannelRename,
            extendedMonitor = capExtendedMonitor,
            noImplicitNames = capNoImplicitNames,
            multiline = capMultiline,
            messageRedaction = capMessageRedaction,
            accountRegistration = capAccountRegistration,
            extendedIsupport = capExtendedIsupport,
            metadata2 = capMetadata2,
            filehostUploads = capFilehostUploads,
            webPush = capWebPush,
        )

        return n0.copy(
            name = name.trim().ifBlank { defaultName },
            host = host.trim(),
            port = portNumber,
            useTls = tls,
            allowInvalidCerts = allowInvalidCerts,
            allowInsecurePlaintext = allowInsecurePlaintext,
            serverPassword = serverPassword.trim().takeIf { it.isNotBlank() },
            tlsClientCertId = tlsClientCertId,
            tlsClientCertLabel = tlsClientCertLabel.trim().takeIf { it.isNotBlank() },
            autoClientCert = autoClientCert,
            nick = nick.ircWord().ifBlank { "HeidrunUser" },
            altNick = altNick.ircWord().takeIf { it.isNotBlank() },
            username = username.ircWord().ifBlank { "heidrun" },
            realname = realname.trim().ifBlank { "Heidrun IRC for Android" },
            saslEnabled = saslEnabled,
            saslMechanism = saslMechanism,
            saslAuthcid = saslAuthcid.trim().takeIf { it.isNotBlank() },
            saslPassword = saslPassword.takeIf { it.isNotBlank() },
            saslDisconnectOnFail = saslDisconnectOnFail,
            caps = caps,
            autoJoin = aj,
            autoConnect = autoConnect,
            showInSidebar = showInSidebar,
            autoReconnect = autoReconnect,
            notifyOnErrors = notifyOnErrors,
            speech = speech,
            highlightIgnoreMasks = highlightIgnoreText
                .split("\n")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct(),
            isBouncer = isBouncer,
            bouncerKind = bouncerKind,
            bouncerNetworkName = bouncerNetworkName.trim().takeIf { it.isNotBlank() },
            bouncerClientId = bouncerClientId.trim().takeIf { it.isNotBlank() },
            zncPlayback = zncPlayback,
            zncClearAfterPlayback = zncClearAfterPlayback,
            sojuShareMutes = sojuShareMutes,
            sojuSharePins = sojuSharePins,
            connectModes = connectModes.trim(),
            autoCommandDelaySeconds = postDelayText.toIntOrNull() ?: 0,
            serviceAuthCommand = serviceAuthCommand.trim().takeIf { it.isNotBlank() },
            nickServPassword = nickServPassword.trim().takeIf { it.isNotBlank() },
            identifyAgain = identifyAgain,
            nickServName = nickServName.trim(),
            nickServHost = nickServHost.trim(),
            autoCommandsText = autoCommandsText,
            encoding = encoding,
            sendPace = sendPace,
            proxyType = proxyType,
            proxyHost = proxyHost.trim(),
            proxyPort = proxyPort.filter { it.isDigit() }.toIntOrNull()
                ?: ProxyConfig.TOR_ORBOT_PORT,
            proxyUsername = proxyUsername.trim().takeIf { it.isNotBlank() },
            proxyPassword = proxyPassword.takeIf { it.isNotBlank() }
        )
    }
}

/**
 * This profile, made by the form, with each field the form has that can also be changed outside
 * the editor taking [now]'s value, the network as saved now, where the form left it as it was in
 * [opened], what the form made before anything was typed. So SASL turned on after registering,
 * someone's notifications muted, the encoding set with /charset or a bouncer's rename, while the
 * editor was open, aren't undone by saving; a field changed here is saved as it was typed.
 */
internal fun NetworkProfile.overChangesSince(opened: NetworkProfile, now: NetworkProfile?): NetworkProfile {
    if (now == null) return this
    fun <T> keep(mine: T, was: T, theirs: T) = if (mine == was) theirs else mine
    return copy(
        saslEnabled = keep(saslEnabled, opened.saslEnabled, now.saslEnabled),
        saslMechanism = keep(saslMechanism, opened.saslMechanism, now.saslMechanism),
        saslAuthcid = keep(saslAuthcid, opened.saslAuthcid, now.saslAuthcid),
        highlightIgnoreMasks = keep(highlightIgnoreMasks, opened.highlightIgnoreMasks, now.highlightIgnoreMasks),
        encoding = keep(encoding, opened.encoding, now.encoding),
        bouncerNetworkName = keep(bouncerNetworkName, opened.bouncerNetworkName, now.bouncerNetworkName),
        autoConnect = keep(autoConnect, opened.autoConnect, now.autoConnect),
        showInSidebar = keep(showInSidebar, opened.showInSidebar, now.showInSidebar),
    )
}
