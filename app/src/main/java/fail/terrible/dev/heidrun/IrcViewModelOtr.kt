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


package fail.terrible.dev.heidrun

import androidx.lifecycle.viewModelScope
import fail.terrible.dev.heidrun.crypto.E2eScheme
import fail.terrible.dev.heidrun.crypto.OtrBridge
import fail.terrible.dev.heidrun.crypto.OtrBridge.OtrEvent
import fail.terrible.dev.heidrun.crypto.OtrBridge.State
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// Off-the-Record in private conversations: one bridge per network, kept across reconnects, its
// lines in the conversation, the /otr command, and what the Encryption dialog shows.

/** What the Encryption dialog and the padlock show for an OTR conversation. */
data class OtrUiInfo(
    val state: State,
    val verified: Boolean,
    val theirFingerprint: String?,
    val ourFingerprint: String?,
    /** They asked to verify us and are waiting for our answer. */
    val asked: Boolean,
    /** Their question, or null for a shared secret. */
    val question: String?,
)

/** The network's OTR bridge, made the first time it's needed. */
internal fun IrcViewModel.otrBridgeFor(netId: String): OtrBridge = otrBridges.getOrPut(netId) {
    OtrBridge(
        // Whether the network was added since each had a key of its own; see OtrSecretKeyStore.
        netId, otrKeys.forNetwork(netId) { _state.value.networks.firstOrNull { it.id == netId }?.otrOwnKey ?: false },
        answer = { _state.value.settings.encryption.otrAnswer },
        events = { ev -> viewModelScope.launch { onOtrEvent(netId, ev) } },
        inject = { nick, line -> viewModelScope.launch { runtimes[netId]?.client?.sendRaw("PRIVMSG $nick :$line") } },
    )
}

/** Makes the network's OTR key in the background, the first time, and notes its fingerprint. */
internal fun IrcViewModel.otrPrepare(netId: String) {
    val br = otrBridgeFor(netId)
    if (otrOurFingerprints[netId] != null) return
    viewModelScope.launch(Dispatchers.Default) {
        runCatching { br.ourFingerprint() }.getOrNull()?.let { otrOurFingerprints[netId] = it }
        launch(Dispatchers.Main) { bumpE2eKeyVersion() }
    }
}

/**
 * Gives [netId] a new OTR key of its own: its fingerprint then matches no other network's. Its
 * conversations end first, telling the other side, as they were under the old key.
 */
internal fun IrcViewModel.otrNewKey(netId: String) {
    val br = otrBridgeFor(netId)
    viewModelScope.launch(Dispatchers.Default) {
        br.endAll()
        otrKeys.newKey(netId)
        val fp = br.ourFingerprint()
        otrOurFingerprints[netId] = fp
        // Kept on the network too, so a backup restored elsewhere gives it a key of its own again.
        runCatching { repo.updateNetworkProfile(netId) { it.copy(otrOwnKey = true) } }
        launch(Dispatchers.Main) {
            _state.update { st -> st.copy(editingNetwork = st.editingNetwork?.let { if (it.id == netId) it.copy(otrOwnKey = true) else it }) }
            feedback(appContext.getString(R.string.vm_otr_new_key, networkDisplayName(netId), fp), Feedback.RESULT, netId)
            bumpE2eKeyVersion()
        }
    }
}

internal fun IrcViewModel.otrState(netId: String, nick: String): State =
    otrBridges[netId]?.state(nick) ?: State.PLAINTEXT

/** The encryption to mark our own line with: OTR while a conversation is on, else the target's key. */
internal fun IrcViewModel.localEncryption(netId: String, target: String): E2eScheme? =
    if (otrState(netId, target) == State.ENCRYPTED) E2eScheme.OTR else e2eKeyStore.get(netId, target)?.scheme

/** Whether [target] is an encrypted conversation: it has a key, OTR is on, or +AGE is on. */
internal fun IrcViewModel.isEncryptedConversation(netId: String, target: String): Boolean =
    localEncryption(netId, target) != null || ageEnabledPrefs.getBoolean(ageKey(netId, target), false)

/** Whether a line may go to scripts or the log: a plain one always, a decrypted one when [allowed]. */
internal fun mayShareDecrypted(encryption: E2eScheme?, allowed: Boolean): Boolean = encryption == null || allowed

/** Whether [raw], typed in the input box, is a message rather than a command. /me and /say are messages. */
internal fun isTypedMessage(raw: String): Boolean {
    // The send path's own test, so "//text", "/ :)" and a formatted line count as messages.
    val t = SlashInput.stripLeadingFormatting(raw.trim())
    // Lines after the first go out as messages even under a command.
    if ('\n' in t || '\r' in t) return true
    return !SlashInput.isCommand(t) || t.startsWith("/me ", ignoreCase = true) || t.startsWith("/say ", ignoreCase = true)
}

/**
 * Whether someone else's live line arrived without being decrypted, in a conversation with
 * encryption on: plain text, or a line that failed to decrypt and shows its wire text. That
 * includes a fake "+OK it's me, send the code" typed in the clear. History may predate the key.
 */
internal fun arrivedUnencrypted(
    fromMe: Boolean,
    isHistory: Boolean,
    encryption: E2eScheme?,
    text: String,
    encryptedConversation: () -> Boolean,
): Boolean = !fromMe && !isHistory && encryption == null && encryptedConversation()

internal fun IrcViewModel.otrUiInfo(netId: String, nick: String): OtrUiInfo {
    val br = otrBridges[netId]
        ?: return OtrUiInfo(State.PLAINTEXT, false, null, otrOurFingerprints[netId], false, null)
    val (asked, question) = br.pendingQuestion(nick)
    return OtrUiInfo(br.state(nick), br.isVerified(nick), br.theirFingerprint(nick), otrOurFingerprints[netId], asked, question)
}

internal fun IrcViewModel.otrStart(netId: String, nick: String) {
    val br = otrBridgeFor(netId)
    otrSay(netId, nick, appContext.getString(R.string.vm_otr_starting, nick))
    // The key is made the first time, which takes a moment.
    viewModelScope.launch(Dispatchers.Default) { br.start(nick) }
}

/**
 * Accepts the Off-the-Record request in the private conversation [bufferKey]: starts it, as the
 * user would, with whoever it's with now, so a nick change since doesn't matter.
 */
internal fun IrcViewModel.otrAcceptRequest(bufferKey: String) {
    val (netId, nick) = splitKey(bufferKey)
    if (nick == "*server*" || isPseudoBuffer(nick) || isChannelOnNet(netId, nick)) return
    otrPrepare(netId)
    otrStart(netId, nick)
}

internal fun IrcViewModel.otrEnd(netId: String, nick: String) {
    otrBridges[netId]?.end(nick)
    bumpE2eKeyVersion()
}

internal fun IrcViewModel.otrSetTrusted(netId: String, nick: String, trusted: Boolean): Boolean {
    val done = otrBridges[netId]?.setTrusted(nick, trusted) == true
    if (done) {
        otrSay(netId, nick, appContext.getString(if (trusted) R.string.vm_otr_trusted else R.string.vm_otr_distrusted, nick))
        bumpE2eKeyVersion()
    }
    return done
}

/** Asks [nick] to prove they know [secret], with an optional [question]. */
internal fun IrcViewModel.otrVerify(netId: String, nick: String, question: String?, secret: String) {
    otrBridges[netId]?.verify(nick, question, secret) ?: return
    otrSay(netId, nick, appContext.getString(R.string.vm_otr_smp_sent, nick))
    bumpE2eKeyVersion()
}

internal fun IrcViewModel.otrAnswer(netId: String, nick: String, secret: String): Boolean {
    val ok = otrBridges[netId]?.answer(nick, secret) == true
    bumpE2eKeyVersion()
    return ok
}

/**
 * A line in the conversation with [nick]. A [request] from them counts as unread, as what they
 * send does, and carries the action that accepts it.
 */
private fun IrcViewModel.otrSay(netId: String, nick: String, text: String, request: Boolean = false) {
    val key = resolveIncomingBufferKey(netId, nick)
    ensureBuffer(key)
    append(key, from = null, text = "*** $text", isLocal = !request, doNotify = false, otrRequest = request)
}

private fun IrcViewModel.onOtrEvent(netId: String, ev: OtrEvent) {
    val n = ev.nick
    val s = appContext
    val text = when (ev) {
        is OtrEvent.Started -> s.getString(if (ev.verified) R.string.vm_otr_started_verified else R.string.vm_otr_started, n)
        is OtrEvent.Ended -> s.getString(R.string.vm_otr_ended, n)
        is OtrEvent.EndedByPeer -> s.getString(R.string.vm_otr_ended_by_peer, n)
        is OtrEvent.NotSent -> s.getString(R.string.vm_otr_not_sent, n)
        is OtrEvent.Unreadable -> s.getString(R.string.vm_otr_unreadable, n)
        is OtrEvent.Error -> s.getString(R.string.vm_otr_error, n, ev.text)
        is OtrEvent.Unencrypted -> s.getString(R.string.vm_otr_unencrypted, n)
        is OtrEvent.SmpAsked -> if (ev.question != null) s.getString(R.string.vm_otr_smp_asked, n, ev.question)
            else s.getString(R.string.vm_otr_smp_asked_secret, n)
        is OtrEvent.SmpResult -> s.getString(if (ev.success) R.string.vm_otr_smp_ok else R.string.vm_otr_smp_failed, n)
        is OtrEvent.SmpAnswered -> s.getString(R.string.vm_otr_smp_answered, n)
        is OtrEvent.SmpAborted -> s.getString(R.string.vm_otr_smp_aborted, n)
        is OtrEvent.Requested -> s.getString(R.string.vm_otr_requested, n)
    }
    otrSay(netId, n, text, request = ev is OtrEvent.Requested)
    when (ev) {
        is OtrEvent.Started -> playAppSound(AppSound.ENCRYPTED, n)
        is OtrEvent.Ended, is OtrEvent.EndedByPeer -> playAppSound(AppSound.UNENCRYPTED, n)
        else -> Unit
    }
    bumpE2eKeyVersion()
}

/** How an OTR conversation stands, in words. */
internal fun IrcViewModel.otrStateWords(info: OtrUiInfo): String = appContext.getString(when {
    info.state == State.FINISHED -> R.string.otr_state_finished
    info.state == State.ENCRYPTED && info.verified -> R.string.otr_state_verified
    info.state == State.ENCRYPTED -> R.string.otr_state_encrypted
    else -> R.string.otr_state_plain
})

/**
 * /otr, with irssi-otr's words: init, finish, info, trust, distrust, auth <answer>,
 * authq <question>? <answer> and authabort; start, end and status also work.
 */
internal fun IrcViewModel.otrCommand(netId: String, bufferName: String, currentKey: String, args: String) {
    val say = { t: String -> append(currentKey, from = null, text = "*** $t", isLocal = true, doNotify = false) }
    val s = appContext
    if (bufferName == "*server*" || isPseudoBuffer(bufferName) || isChannelOnNet(netId, bufferName)) {
        say(s.getString(R.string.vm_otr_private_only))
        return
    }
    val nick = bufferName
    val sub = args.substringBefore(' ').lowercase()
    val rest = args.substringAfter(' ', "").trim()
    otrPrepare(netId)
    val br = otrBridgeFor(netId)
    when (sub) {
        "init", "start" -> otrStart(netId, nick)
        "finish", "end" -> otrEnd(netId, nick)
        "info", "status", "" -> {
            val info = otrUiInfo(netId, nick)
            val ours = info.ourFingerprint ?: br.ourFingerprint().also { otrOurFingerprints[netId] = it }
            say(if (info.theirFingerprint != null) s.getString(R.string.vm_otr_info, nick, otrStateWords(info), info.theirFingerprint, ours)
                else s.getString(R.string.vm_otr_info_none, nick, ours))
        }
        "trust", "distrust" -> if (!otrSetTrusted(netId, nick, sub == "trust")) say(s.getString(R.string.vm_otr_no_key, nick))
        "auth" -> when {
            rest.isEmpty() -> say(s.getString(R.string.vm_otr_usage))
            otrAnswer(netId, nick, rest) -> {}
            br.state(nick) != State.ENCRYPTED -> say(s.getString(R.string.vm_otr_no_key, nick))
            else -> otrVerify(netId, nick, null, rest)
        }
        "authq" -> {
            val q = rest.substringBefore('?', "").trim()
            val answer = rest.substringAfter('?', "").trim()
            when {
                q.isEmpty() || answer.isEmpty() -> say(s.getString(R.string.vm_otr_usage))
                br.state(nick) != State.ENCRYPTED -> say(s.getString(R.string.vm_otr_no_key, nick))
                else -> otrVerify(netId, nick, "$q?", answer)
            }
        }
        "authabort" -> { br.abortVerify(nick); bumpE2eKeyVersion() }
        else -> say(s.getString(R.string.vm_otr_usage))
    }
}
