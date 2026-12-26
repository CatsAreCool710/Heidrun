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

package fail.terrible.dev.heidrun.push

import fail.terrible.dev.heidrun.IrcParser
import fail.terrible.dev.heidrun.LIKELY_CHANNEL_PREFIXES
import fail.terrible.dev.heidrun.NotificationHelper
import fail.terrible.dev.heidrun.isBufferActivelyVisible
import fail.terrible.dev.heidrun.isMyMessage
import fail.terrible.dev.heidrun.knownServerNowMs
import fail.terrible.dev.heidrun.networkDisplayName
import fail.terrible.dev.heidrun.networkForPushTarget
import fail.terrible.dev.heidrun.noteSound
import fail.terrible.dev.heidrun.onPushEndpointChanged
import fail.terrible.dev.heidrun.resolveBufferKey
import fail.terrible.dev.heidrun.serverTimeTagMs
import fail.terrible.dev.heidrun.stripIrcFormatting
import fail.terrible.dev.heidrun.vibrateForHighlight
import fail.terrible.dev.heidrun.zncPushNetwork
import fail.terrible.dev.heidrun.data.IgnoreType
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage

/**
 * Receives Web Push messages from the UnifiedPush distributor, with or without a live connection.
 * Each payload is one IRC message, already decrypted, used only for a notification and never added
 * to buffers; the real messages arrive over the connection and are deduplicated by msgid.
 */
class HexPushService : PushService() {

    private val parser = IrcParser()

    /** Vibrates for a notification, as a private message or as a mention; a test's records it. */
    internal var vibrate: (fail.terrible.dev.heidrun.VibrateIntensity, Boolean) -> Unit =
        { intensity, private -> vibrateForHighlight(applicationContext, intensity, private) }

    override fun onNewEndpoint(endpoint: PushEndpoint, instance: String) {
        // A distributor with no key set cannot receive encrypted pushes, and the spec
        // requires encryption, so an endpoint without keys is not usable.
        val keys = endpoint.pubKeySet ?: return
        WebPushManager.storeSubscription(
            ctx = applicationContext,
            endpoint = endpoint.url,
            auth = keys.auth,
            p256dh = keys.pubKey,
            instance = instance,
        )
        // Tell the connected servers now. Waiting for the next registration meant enabling
        // push, or switching distributor, did nothing until the user reconnected.
        val vm = (applicationContext as? fail.terrible.dev.heidrun.HeidrunApp)?.ircViewModelOrNull
        runCatching { vm?.onPushEndpointChanged() }
    }

    override fun onMessage(message: PushMessage, instance: String) {
        // ZNC's push module posts plain form data to its own endpoint; nothing else may.
        if (instance == WebPushManager.ZNC_INSTANCE) {
            if (!message.decrypted) onZncPush(message.content)
            return
        }
        // A payload that failed to decrypt is either from a sender without our keys or a
        // corrupted delivery. Either way the bytes are meaningless, and notifying on them
        // would surface ciphertext to the user.
        if (!message.decrypted) return

        val line = runCatching { String(message.content, Charsets.UTF_8) }
            .getOrNull()
            ?.trimEnd('\r', '\n')
            ?.takeIf { it.isNotBlank() }
            ?: return
        val msg = parser.parse(line) ?: return

        val from = msg.prefixNick() ?: return

        // The spec allows servers to strip tags to fit the payload but never the msgid,
        // Correlate a pushed message with the same message seen over a connection.
        // null when a server sends one anyway, in which case the message simply is not deduped.
        val anchor = msg.tags["msgid"]?.takeIf { it.isNotBlank() }?.let { "msgid:$it" }

        // Notification settings
        val policy = PushNotifyPolicy.read(applicationContext)
        if (!policy.notificationsEnabled) return

        when (msg.command.uppercase()) {
            // Notices never alert over the live connection either, and nothing would
            // deduplicate them: services and bots send them on every reconnect.
            "PRIVMSG" -> {
                val target = msg.params.getOrNull(0) ?: return
                // A one-word message may arrive without the colon, as a plain last parameter.
                val body = (msg.trailing ?: msg.params.getOrNull(1))?.takeIf { it.isNotBlank() } ?: return
                val text = displayText(from, body) ?: return
                notifyMessage(from, target, text, anchor, policy, serverTimeMs = serverTimeTagMs(msg.tags),
                    said = saidIn(body), replyTo = msg.tags["+draft/reply"] ?: msg.tags["+reply"])
            }
            // Read through allParams: the channel is a trailing parameter only when the
            // server wrote it with a colon, and RFC 2812 does not.
            "INVITE" -> {
                val channel = msg.allParams.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return
                // An invite from someone whose invites are ignored isn't shown over the connection.
                if (policy.ignores("", from, IgnoreType.INVITES)) return
                notifyInvite(from, channel, anchor)
            }
            else -> Unit
        }
    }

    /**
     * A push from ZNC's push module: form data with our key, the network, the conversation and
     * the sender. Without the right key it's ignored. The message itself is sent and shown only
     * with Show message text in ZNC push on, as these pushes pass the push server unencrypted.
     */
    private fun onZncPush(content: ByteArray) {
        val form = runCatching { String(content, Charsets.UTF_8) }.getOrNull() ?: return
        val fields = parseZncPushForm(form)
        val key = fields["hxk"] ?: return
        val expected = WebPushManager.zncSecret(applicationContext)
        if (!java.security.MessageDigest.isEqual(key.toByteArray(), expected.toByteArray())) return
        val from = fields["n"]?.takeIf { it.isNotBlank() } ?: return
        val context = fields["c"]?.takeIf { it.isNotBlank() } ?: from
        val policy = PushNotifyPolicy.read(applicationContext)
        if (!policy.notificationsEnabled) return
        val isChannel = context.first() in LIKELY_CHANNEL_PREFIXES
        // Who and where, unless the text was asked for: it passed the push server readable,
        // so it's shown only with Show message text in ZNC push on.
        val text = fields["m"]?.takeIf { policy.zncPushText && it.isNotBlank() }
            ?.let { fail.terrible.dev.heidrun.stripIrcFormatting(it).take(1000) }
        val body = text ?: getString(if (isChannel) fail.terrible.dev.heidrun.R.string.push_znc_mention else fail.terrible.dev.heidrun.R.string.push_znc_private)
        val netId = fields["hxn"].orEmpty()
        val net = if (netId.isNotEmpty()) zncNetwork(netId, fields["zn"]) else null
        notifyMessage(from, if (isChannel) context else from, body, null, policy, net, said = text)
    }

    /** The network id and name a ZNC push belongs to; [zncNetwork] is ZNC's name, for a load covering the account. */
    private fun zncNetwork(netId: String, zncNetwork: String?): Pair<String, String> {
        val vm = (applicationContext as? fail.terrible.dev.heidrun.HeidrunApp)?.ircViewModelOrNull ?: return netId to (zncNetwork ?: "")
        return runCatching { vm.zncPushNetwork(netId, zncNetwork) }.getOrDefault(netId to "")
    }

    /**
     * What a pushed message body should show, or null when it isn't something to notify about.
     * A `/me` reads `* nick text`; other CTCP requests are skipped; an encrypted message, which
     * can't be decrypted here, shows as one.
     */
    private fun displayText(from: String, body: String): String? {
        if (body.startsWith("\u0001")) {
            val ctcp = body.trim('\u0001')
            if (!ctcp.startsWith("ACTION ")) return null
            return "* $from " + stripIrcFormatting(ctcp.removePrefix("ACTION "))
        }
        if (body.startsWith("?OTR")) {
            // Off-the-Record: a message, whole or its first piece, shows as encrypted. Its key
            // exchange, later pieces and errors make nothing, as its other protocol lines do.
            return if (OTR_DATA.containsMatchIn(body)) getString(fail.terrible.dev.heidrun.R.string.push_encrypted) else null
        }
        if (fail.terrible.dev.heidrun.crypto.E2eScheme.detect(body) != null) {
            return getString(fail.terrible.dev.heidrun.R.string.push_encrypted)
        }
        return stripIrcFormatting(body)
    }

    /** The words of a pushed message [body], an action's too, for a channel's filter; null when it's encrypted. */
    private fun saidIn(body: String): String? = when {
        body.startsWith("\u0001") -> body.trim('\u0001').removePrefix("ACTION ")
        body.startsWith("?OTR") || fail.terrible.dev.heidrun.crypto.E2eScheme.detect(body) != null -> null
        else -> body
    }

    /** Whether [replyTo] is one of your messages, a reply to which is a mention; true when that can't be known. */
    private fun mayAnswerMe(netId: String, buffer: String, replyTo: String?): Boolean {
        if (replyTo.isNullOrBlank()) return false
        val vm = (applicationContext as? fail.terrible.dev.heidrun.HeidrunApp)?.ircViewModelOrNull
        if (vm == null || netId.isBlank()) return true
        return runCatching { vm.isMyMessage(netId, vm.resolveBufferKey(netId, buffer), replyTo) }.getOrDefault(true)
    }

    private fun notifyMessage(
        from: String,
        target: String,
        text: String,
        msgAnchor: String?,
        policy: PushNotifyPolicy.Policy,
        /** The network id and name when the push said which, as ZNC's do. */
        knownNet: Pair<String, String>? = null,
        /** When the server says the message was sent, if the push says; ZNC's don't. */
        serverTimeMs: Long? = null,
        /** What was said, as it was sent, for the channel's filter; null when it isn't known. */
        said: String? = null,
        /** The message it replies to, by its msgid. */
        replyTo: String? = null,
    ) {
        val helper = NotificationHelper(applicationContext)
        // Shown at when it was sent, as over the connection, so one held while the phone was off
        // doesn't look new; never later than now, for a server clock ahead of the phone's.
        val nowMs = System.currentTimeMillis()
        val timeMs = serverTimeMs?.coerceAtMost(nowMs) ?: nowMs

        // A channel target means we were highlighted (the server only pushes messages of
        // interest), so the buffer to open is the channel. For a PM the target is our own
        // nick and the conversation lives under the sender's name.
        val isChannel = target.firstOrNull()?.let { it == '#' || it == '&' || it == '!' || it == '+' } == true
        val buffer = if (isChannel) target else from

        // A push carries no indication of which of the user's networks it came from, so
        // it is resolved against the live connections when this process still has them.
        val (netId, netName) = knownNet ?: resolvePushNetwork(buffer)

        // The user is looking at this conversation, so the message is already on screen.
        if (isBufferOnScreen(buffer, netId)) return

        // Someone ignored: the connection drops what they send, so there's nothing to alert for.
        if (policy.ignores(netId, from, if (isChannel) IgnoreType.CHANNEL else IgnoreType.PRIVATE)) return
        // Sender on the highlight-ignore list: the message still reaches the buffer over
        // the connection, it just raises no alert.
        if (policy.mutesNick(netId, from)) return
        if (policy.mutesBuffer(netId, buffer)) return
        // Hidden by the channel's own filter over the connection, which never hides a mention.
        if (isChannel && said != null && policy.hidesLine(netId, buffer, said) && !mayAnswerMe(netId, buffer, replyTo)) return
        // Heidrun's Do not disturb: still posted, but without sound or vibration.
        val dndQuiet = policy.dndHolds(from, isPrivate = !isChannel)
        fail.terrible.dev.heidrun.NotificationHelper.importantNicks = policy.dndAllowNicks

        // The sound gate, the connection's too: a push held while the phone was off is catching
        // up, and with the rest of a catch-up, or in a flood, it's posted silently. How old it is
        // goes by the server's clock where the connection knows it, as the phone's may be wrong.
        // Asked once it's known to be new, so a message the connection notified isn't counted twice.
        val vm = (applicationContext as? fail.terrible.dev.heidrun.HeidrunApp)?.ircViewModelOrNull
        // With Heidrun not running, nothing has given the gate Settings' spacing: as kept for pushes.
        if (vm == null) fail.terrible.dev.heidrun.SoundGate.shared.settings = policy.soundGate
        val serverNow = vm?.let { runCatching { it.knownServerNowMs(netId, nowMs) }.getOrNull() } ?: nowMs
        val ageMs = serverTimeMs?.let { (serverNow - it).coerceAtLeast(0L) }
        val gate = lazy {
            fail.terrible.dev.heidrun.SoundGate.shared.alert(ageMs).also { v ->
                if (!v.sound) vm?.let { runCatching { it.noteSound(if (isChannel) "MENTION" else "PRIVATE", "pushed, not played: ${v.why}") } }
            }
        }

        val posted = if (isChannel) {
            if (!policy.notifyHighlights) return
            helper.notifyHighlight(
                networkId = netId,
                buffer = buffer,
                text = if (text.startsWith("* $from ")) text else "$from: $text",
                playSound = policy.playSound,
                displayTitle = buffer,
                from = from,
                originalText = text,
                msgAnchor = msgAnchor,
                networkName = netName,
                body = text,
                timeMs = timeMs,
                silent = dndQuiet,
                gate = { gate.value },
            )
        } else {
            if (!policy.notifyPrivateMessages) return
            helper.notifyPm(
                networkId = netId,
                buffer = buffer,
                text = text,
                displayTitle = from,
                from = from,
                originalText = text,
                msgAnchor = msgAnchor,
                networkName = netName,
                body = text,
                timeMs = timeMs,
                silent = dndQuiet,
                gate = { gate.value },
            )
        }

        // Nothing was posted when the connection had already notified for this message,
        // and buzzing for it would be the second alert the dedupe exists to prevent.
        // A private message with its own pattern, as the connection vibrates for one.
        if (posted && policy.vibrate && !dndQuiet && gate.value.vibrate) vibrate(policy.vibrateIntensity, !isChannel)
    }

    private fun notifyInvite(from: String, channel: String, msgAnchor: String?) {
        // An invite names a channel we are not in, so there is no buffer to resolve
        // against and the notification is deliberately network-less. Only the master
        // notification switch applies; the highlight and PM toggles are about
        // conversations the user is already in. Not when the connection has alerted for it.
        if (!fail.terrible.dev.heidrun.data.NotifiedMessages.claim(applicationContext, msgAnchor)) return
        NotificationHelper(applicationContext).notifySimple(
            networkId = "",
            buffer = channel,
            title = channel,
            text = getString(fail.terrible.dev.heidrun.R.string.push_invite, from, channel),
        )
    }

    /**
     * The network id and display name holding [buffer], or a pair of empty strings.
     *
     * Reads the ViewModel only if the process already has one
     */
    private fun resolvePushNetwork(buffer: String): Pair<String, String> {
        val app = applicationContext as? fail.terrible.dev.heidrun.HeidrunApp ?: return "" to ""
        val vm = app.ircViewModelOrNull ?: return "" to ""
        return runCatching { vm.networkForPushTarget(buffer) }.getOrNull() ?: ("" to "")
    }

    /**
     * True when [buffer] is the conversation on screen in the foreground app.
     *
     * False whenever this process has no ViewModel
     */
    private fun isBufferOnScreen(buffer: String, netId: String): Boolean {
        val app = applicationContext as? fail.terrible.dev.heidrun.HeidrunApp ?: return false
        val vm = app.ircViewModelOrNull ?: return false
        return runCatching { vm.isBufferActivelyVisible(buffer, netId) }.getOrDefault(false)
    }

    override fun onUnregistered(instance: String) {
        // The distributor has dropped us. Clearing the stored subscription stops networks
        // re-sending a dead endpoint; the servers still holding it will find their pushes
        // rejected and expire it themselves.
        WebPushManager.clearSubscription(applicationContext, instance)
    }

    override fun onRegistrationFailed(reason: FailedReason, instance: String) {
        // Nothing to retry here. Resolves on the next register()  attempt
        WebPushManager.clearSubscription(applicationContext, instance)
    }
}

/** A znc-push url form body (field=value&...), decoded. A field with no name or a bad escape is left out. */
internal fun parseZncPushForm(form: String): Map<String, String> =
    form.trim().split('&').mapNotNull { pair ->
        val k = pair.substringBefore('=', "")
        if (k.isEmpty()) null
        else runCatching { k to java.net.URLDecoder.decode(pair.substringAfter('='), "UTF-8") }.getOrNull()
    }.toMap()

/** An OTR message piece, version 3 (`?OTR|sender|receiver,k,n,`) or 2 (`?OTR,k,n,`): k is its number. */
/**
 * An Off-the-Record message, whole or its first piece: after "?OTR:", its base64 starts with the
 * protocol version, 3 or 2, and type 3, a data message, as "AAMD" or "AAID". The key exchange's
 * messages are other types.
 */
private val OTR_DATA = Regex("^(?:\\?OTR(?:\\|[0-9a-fA-F]+\\|[0-9a-fA-F]+)?,0*1,\\d+,)?\\?OTR:AA[MI]D")
