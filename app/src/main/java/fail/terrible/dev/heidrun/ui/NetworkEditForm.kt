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
import android.os.Bundle
import androidx.compose.runtime.saveable.Saver
import androidx.core.os.BundleCompat
import androidx.compose.runtime.*
import fail.terrible.dev.heidrun.CapPrefs
import fail.terrible.dev.heidrun.ClientCertFormat
import fail.terrible.dev.heidrun.data.AutoJoinChannel
import fail.terrible.dev.heidrun.data.NetworkProfile
import fail.terrible.dev.heidrun.data.ircWord
import fail.terrible.dev.heidrun.connection.ProxyConfig
import kotlin.reflect.KMutableProperty1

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

    /** Passwords, channel keys and commands typed here that weren't kept when Android ended Heidrun, by field name (see kept). */
    var passwordsLost by mutableStateOf<List<String>>(emptyList())
    /** That they weren't kept has been said. */
    var passwordsLostSaid by mutableStateOf(false)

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

// Kept in the activity's saved state, so the editor comes back as it was left when Android ends
// Heidrun with it open, such as while a certificate file is being chosen. Passwords, and the channel
// keys and commands that can hold one, aren't: saved state is kept by Android, outside Heidrun.

/** One of the form's fields, kept in saved state under its name. */
private class KeptField<T>(
    val field: KMutableProperty1<NetworkEditForm, T>,
    val write: Bundle.(String, T) -> Unit,
    val read: Bundle.(String) -> T,
) {
    fun save(b: Bundle, f: NetworkEditForm) = b.write(field.name, field.get(f))
    fun restore(b: Bundle, f: NetworkEditForm) {
        if (b.containsKey(field.name)) runCatching { field.set(f, b.read(field.name)) }
    }
}

private fun text(p: KMutableProperty1<NetworkEditForm, String>) =
    KeptField(p, { k, v -> putString(k, v) }, { k -> getString(k).orEmpty() })
private fun maybeText(p: KMutableProperty1<NetworkEditForm, String?>) =
    KeptField(p, { k, v -> putString(k, v) }, { k -> getString(k) })
private fun switch(p: KMutableProperty1<NetworkEditForm, Boolean>) =
    KeptField(p, { k, v -> putBoolean(k, v) }, { k -> getBoolean(k) })
private fun maybeSwitch(p: KMutableProperty1<NetworkEditForm, Boolean?>) =
    KeptField(p, { k, v -> putString(k, v?.toString()) }, { k -> getString(k)?.toBooleanStrictOrNull() })
private fun file(p: KMutableProperty1<NetworkEditForm, Uri?>) =
    KeptField(p, { k, v -> putParcelable(k, v) }, { k -> BundleCompat.getParcelable(this, k, Uri::class.java) })
private fun texts(p: KMutableProperty1<NetworkEditForm, List<String>>) =
    KeptField(p, { k, v -> putStringArrayList(k, ArrayList(v)) }, { k -> getStringArrayList(k).orEmpty() })
// By name, not as the value itself, which would need Heidrun's own classes to be read back.
private inline fun <reified E : Enum<E>> choice(p: KMutableProperty1<NetworkEditForm, E>) =
    KeptField(p, { k, v -> putString(k, v.name) }, { k -> enumValues<E>().first { it.name == getString(k) } })
private inline fun <reified E : Enum<E>> maybeChoice(p: KMutableProperty1<NetworkEditForm, E?>) =
    KeptField(p, { k, v -> putString(k, v?.name) }, { k -> getString(k)?.let { n -> enumValues<E>().firstOrNull { it.name == n } } })

/** Every field of the form but the passwords, channel keys and commands. */
private val keptFields: List<KeptField<*>> = listOf(
    text(NetworkEditForm::name), text(NetworkEditForm::host), text(NetworkEditForm::port),
    switch(NetworkEditForm::portError), switch(NetworkEditForm::tls),
    switch(NetworkEditForm::allowInvalidCerts), switch(NetworkEditForm::allowInsecurePlaintext),
    maybeText(NetworkEditForm::tlsClientCertId), text(NetworkEditForm::tlsClientCertLabel),
    switch(NetworkEditForm::autoClientCert), choice(NetworkEditForm::certFormat),
    file(NetworkEditForm::pendingPemUri), maybeText(NetworkEditForm::pendingPemLabel),
    file(NetworkEditForm::pendingCertUri), maybeText(NetworkEditForm::pendingCertLabel),
    file(NetworkEditForm::pendingKeyUri), maybeText(NetworkEditForm::pendingKeyLabel),
    switch(NetworkEditForm::removeClientCert), maybeText(NetworkEditForm::clientCertUiError),
    switch(NetworkEditForm::autoConnect), switch(NetworkEditForm::showInSidebar),
    switch(NetworkEditForm::autoReconnect), switch(NetworkEditForm::notifyOnErrors),
    maybeChoice(NetworkEditForm::speech), text(NetworkEditForm::highlightIgnoreText),
    choice(NetworkEditForm::serverType), text(NetworkEditForm::bouncerNetworkName),
    text(NetworkEditForm::bouncerClientId), choice(NetworkEditForm::zncPlayback),
    switch(NetworkEditForm::zncClearAfterPlayback), switch(NetworkEditForm::sojuShareMutes),
    switch(NetworkEditForm::sojuSharePins), text(NetworkEditForm::encoding), choice(NetworkEditForm::sendPace),
    choice(NetworkEditForm::proxyType), text(NetworkEditForm::proxyHost), text(NetworkEditForm::proxyPort),
    switch(NetworkEditForm::proxyPortError), text(NetworkEditForm::proxyUsername),
    text(NetworkEditForm::nick), text(NetworkEditForm::altNick), text(NetworkEditForm::username),
    text(NetworkEditForm::realname),
    switch(NetworkEditForm::saslEnabled), choice(NetworkEditForm::saslMechanism),
    text(NetworkEditForm::saslAuthcid), switch(NetworkEditForm::saslDisconnectOnFail),
    switch(NetworkEditForm::showAdvancedCaps), switch(NetworkEditForm::capMessageTags),
    switch(NetworkEditForm::capServerTime), switch(NetworkEditForm::capEcho), switch(NetworkEditForm::capLabeled),
    switch(NetworkEditForm::capBatch), switch(NetworkEditForm::capDraftHistory),
    switch(NetworkEditForm::capDraftPlayback), switch(NetworkEditForm::capUtf8Only),
    switch(NetworkEditForm::capAccountNotify), switch(NetworkEditForm::capAwayNotify),
    switch(NetworkEditForm::capChghost), switch(NetworkEditForm::capExtendedJoin),
    switch(NetworkEditForm::capInviteNotify), switch(NetworkEditForm::capMultiPrefix),
    switch(NetworkEditForm::capSetname), switch(NetworkEditForm::capUserhostInNames),
    switch(NetworkEditForm::capDraftRelaymsg), switch(NetworkEditForm::capDraftReadMarker),
    switch(NetworkEditForm::capAccountTag), switch(NetworkEditForm::capTypingIndicator),
    switch(NetworkEditForm::capStandardReplies), switch(NetworkEditForm::capPreAway),
    switch(NetworkEditForm::capUnrealJsonLog), switch(NetworkEditForm::capWhox),
    switch(NetworkEditForm::capChannelRename), switch(NetworkEditForm::capExtendedMonitor),
    switch(NetworkEditForm::capNoImplicitNames), switch(NetworkEditForm::capMultiline),
    switch(NetworkEditForm::capMessageRedaction), switch(NetworkEditForm::capAccountRegistration),
    switch(NetworkEditForm::capExtendedIsupport), switch(NetworkEditForm::capMetadata2),
    switch(NetworkEditForm::capFilehostUploads), switch(NetworkEditForm::capWebPush),
    switch(NetworkEditForm::capSojuRead), switch(NetworkEditForm::capSojuNoImplicitNames),
    text(NetworkEditForm::connectModes), text(NetworkEditForm::postDelayText),
    maybeSwitch(NetworkEditForm::identifyAgain),
    text(NetworkEditForm::nickServName), text(NetworkEditForm::nickServHost),
    texts(NetworkEditForm::passwordsLost), switch(NetworkEditForm::passwordsLostSaid),
)

/**
 * The passwords, and the text that can hold one: channel keys and commands, such as a login. Each
 * with the section it's typed in: never kept in saved state.
 */
internal val networkEditPasswords: List<Pair<KMutableProperty1<NetworkEditForm, String>, NetEditSection>> = listOf(
    NetworkEditForm::serverPassword to NetEditSection.CONNECTION,
    NetworkEditForm::nickServPassword to NetEditSection.IDENTITY,
    NetworkEditForm::saslPassword to NetEditSection.SASL,
    NetworkEditForm::pendingKeyPassword to NetEditSection.TLS_CERT,
    NetworkEditForm::autoJoinText to NetEditSection.AUTOJOIN,
    NetworkEditForm::serviceAuthCommand to NetEditSection.POSTCMDS,
    NetworkEditForm::autoCommandsText to NetEditSection.POSTCMDS,
    NetworkEditForm::proxyPassword to NetEditSection.PROXY,
)

/**
 * Of [networkEditPasswords], those that come back as stored when what was typed in them isn't
 * kept, rather than empty: the channels and commands, which hold much that isn't secret, so what
 * was saved there isn't lost with what was typed.
 */
private val comeBackAsStored = setOf(
    NetworkEditForm::autoJoinText.name, NetworkEditForm::serviceAuthCommand.name, NetworkEditForm::autoCommandsText.name,
)

/** What [p], typed here and not kept, comes back as: as stored for a [stored] network, or empty. */
private fun cameBackAs(p: KMutableProperty1<NetworkEditForm, String>, n0: NetworkProfile, stored: Boolean): String =
    if (stored && p.name in comeBackAsStored) p.get(NetworkEditForm(n0)) else ""

private const val KEPT_FOR = "keptFor"
private const val KEPT_STORED = "keptStored"
private const val KEPT_EMPTIED = "passwordsEmptied"
/** The token [NetworkEditSecrets] holds what's typed under; never what's typed. */
private const val KEPT_HELD = "held"

/**
 * This form for [n0], a network [stored] or one being added, as saved state: every field but the
 * passwords, channel keys and commands. For each of those, only whether it was as stored, emptied,
 * or typed: one stored comes back from the saved network, and one typed can't, so it's noted to be
 * typed again. A typed password comes back empty; typed channels and commands come back as stored.
 * As they are, they're put in [held], in memory, and only a token to find them by is kept, so
 * within this run they come back as typed.
 */
internal fun NetworkEditForm.kept(n0: NetworkProfile, stored: Boolean, held: NetworkEditSecrets? = null): Bundle {
    val asStored = if (stored) NetworkEditForm(n0) else null
    val lost = ArrayList<String>()
    val emptied = ArrayList<String>()
    for ((p, _) in networkEditPasswords) {
        val now = p.get(this)
        val was = asStored?.let { p.get(it) }.orEmpty()
        when {
            // One lost before and not typed again yet is still to be typed.
            p.name in passwordsLost && now == cameBackAs(p, n0, stored) -> lost += p.name
            now == was -> Unit
            now.isEmpty() -> emptied += p.name
            else -> lost += p.name
        }
    }
    return Bundle().also { b ->
        b.putString(KEPT_FOR, n0.id)
        b.putBoolean(KEPT_STORED, stored)
        for (k in keptFields) k.save(b, this)
        b.putStringArrayList(NetworkEditForm::passwordsLost.name, lost)
        b.putStringArrayList(KEPT_EMPTIED, emptied)
        if (held != null) b.putString(KEPT_HELD, held.hold(n0.id, this))
    }
}

/**
 * The form for [n0] that [kept] holds; null when it was kept for another network. Its passwords,
 * channel keys and commands are as typed when [held] still has them, within the same run.
 */
internal fun networkEditFormFrom(kept: Bundle, n0: NetworkProfile, held: NetworkEditSecrets? = null): NetworkEditForm? {
    if (kept.getString(KEPT_FOR) != n0.id) return null
    val f = NetworkEditForm(n0)
    for (k in keptFields) k.restore(kept, f)
    if (held?.restore(kept.getString(KEPT_HELD), n0.id, f) == true) return f
    val emptied = kept.getStringArrayList(KEPT_EMPTIED).orEmpty()
    val stored = kept.getBoolean(KEPT_STORED)
    for ((p, _) in networkEditPasswords) when (p.name) {
        in emptied -> p.set(f, "")
        in f.passwordsLost -> p.set(f, cameBackAs(p, n0, stored))
    }
    return f
}

/** Saves the form as [kept] does, for rememberSaveable, with what's typed [held] in memory. */
internal fun networkEditFormSaver(n0: NetworkProfile, stored: Boolean, held: NetworkEditSecrets) = Saver<NetworkEditForm, Bundle>(
    save = { it.kept(n0, stored, held) },
    restore = { networkEditFormFrom(it, n0, held) },
)

/**
 * The passwords, channel keys and commands typed in the network editor ([networkEditPasswords]),
 * held in memory while an edit lasts, never in saved state. So the editor made again within one
 * run, as for a change of font size or language while it's open, or on coming back to it from
 * another screen, has them as typed, and says nothing. When Android ends Heidrun they go
 * with it, and the editor says where to type them again. One edit's at a time; the view model lets
 * go of them when the edit ends.
 */
class NetworkEditSecrets {
    private class Held(val token: String, val networkId: String, val values: Map<String, String>, val lost: List<String>)

    private val held = java.util.concurrent.atomic.AtomicReference<Held?>(null)

    /** Holds [form]'s, for [networkId], in place of any held before; the token to find them by. */
    internal fun hold(networkId: String, form: NetworkEditForm): String {
        val token = java.util.UUID.randomUUID().toString()
        held.set(Held(token, networkId, networkEditPasswords.associate { (p, _) -> p.name to p.get(form) }, form.passwordsLost))
        return token
    }

    /**
     * Puts those held under [token] for [networkId] back in [form], with those still to be typed
     * again from an earlier run; false when none are, as in a new run.
     */
    internal fun restore(token: String?, networkId: String, form: NetworkEditForm): Boolean {
        val h = held.get()?.takeIf { it.token == token && it.networkId == networkId } ?: return false
        for ((p, _) in networkEditPasswords) h.values[p.name]?.let { p.set(form, it) }
        form.passwordsLost = h.lost
        return true
    }

    /** Whether any are held, for [networkId] when one's given. */
    fun isHolding(networkId: String? = null): Boolean =
        held.get()?.let { networkId == null || it.networkId == networkId } == true

    /** Lets go of those held, unless they're for [networkId], the network still being edited. */
    fun dropUnlessFor(networkId: String?) {
        held.updateAndGet { h -> h?.takeIf { networkId != null && it.networkId == networkId } }
    }

    /** Lets go of those held. */
    fun drop() = held.set(null)
}

/**
 * The sections with a password, channel key or command that wasn't kept and is still to be typed
 * again, as it came back for [n0], [stored] or not, in the editor's order.
 */
internal fun NetworkEditForm.passwordsToTypeAgain(n0: NetworkProfile, stored: Boolean): List<NetEditSection> =
    networkEditPasswords.filter { (p, _) -> p.name in passwordsLost && p.get(this) == cameBackAs(p, n0, stored) }
        .map { it.second }.distinct().sorted()
