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

import java.security.SecureRandom
import java.util.Locale

/**
 * Default [IrcConfig.username] for a new profile. The SASL authcid fallback treats it as unset and
 * uses the nick instead. Must match the default in the NetworkProfile constructor calls in
 * data/SettingsRepository.kt.
 */
private const val DEFAULT_USERNAME = "heidrun"

/**
 * Base64 backed by java.util.Base64 rather than android.util.Base64.
 *
 * The decoder is the MIME decoder, matching android.util.Base64.DEFAULT's tolerance of
 * line breaks and other non-alphabet characters that some servers emit.
 */
internal object B64 {
    fun encode(bytes: ByteArray): String = java.util.Base64.getEncoder().encodeToString(bytes)
    fun decode(s: String): ByteArray = java.util.Base64.getMimeDecoder().decode(s)
}

sealed class IrcAction {
    data class Send(val line: String) : IrcAction()
    data class EmitStatus(val text: String) : IrcAction()
    data class EmitError(val text: String) : IrcAction()
    /** CAP NEW: server dynamically advertised new capabilities after registration. */
    data class EmitCapNew(val caps: List<String>) : IrcAction()
    /** CAP DEL: server withdrew previously negotiated capabilities. */
    data class EmitCapDel(val caps: List<String>) : IrcAction()
    /**
     * SASL authentication failed in a way that won't recover by retrying with the
     * same credentials. Surfaces as IrcEvent.AuthFailed downstream so the viewmodel
     * can halt auto-reconnect (see authBlockedReconnect).
     */
    data class EmitAuthFailed(val reason: String) : IrcAction()
    /**
     * IRCv3 STS: the `sts` capability value was observed in CAP LS or CAP NEW.
     * The cap is never REQ'd; [port] matters on insecure connections (TLS upgrade
     * target), [durationSec] on secure connections (policy persistence; 0 = delete).
     */
    data class EmitSts(val port: Int?, val durationSec: Long?, val preload: Boolean) : IrcAction()
}

/**
 * Ergo names a device by "account@device" in the SASL PLAIN login, to track what each one missed
 * while always-on. Added only for a server that isn't a bouncer and offers draft/persistence
 * ([caps], from CAP LS), which in practice means Ergo: another server would refuse the login.
 */
internal fun ergoDeviceAuthcid(authcid: String, config: IrcConfig, caps: Set<String>): String {
    val device = config.bouncerClientId?.trim()?.takeIf { it.isNotEmpty() } ?: return authcid
    if (config.bouncerKind != BouncerKind.NONE || config.isBouncer) return authcid
    if (!caps.contains("draft/persistence") || '@' in authcid) return authcid
    return "$authcid@$device"
}

class IrcSession(private val config: IrcConfig, private val rng: SecureRandom) {
    /** Localized string lookup, set by IrcClient after construction. */
    var strings: StringLookup? = null
    /** Resolve a localized string resource with optional format args. */
    private fun tr(id: Int, vararg args: Any?): String = strings?.invoke(id, args) ?: ""
    private var capLsDone = false
    private var capEnded = false

    // Track how many CAP REQ chunks are still awaiting ACK/NAK so we do not send
    // CAP END prematurely when the initial request was split across multiple lines.
    private var pendingCapReqs = 0

    private val wantSasl = config.sasl is SaslConfig.Enabled
    private var saslInProgress = false
    /** The settings for a login started after registration, which may differ from those at connect. */
    private var saslOverride: SaslConfig.Enabled? = null
    private var saslDone = false
    /** AUTHENTICATE was started this session; if not, a bouncer still needs its PASS. */
    private var saslStarted = false
    /** True once the server has said the login succeeded (903). */
    private var saslSucceeded = false
    /** True once a SCRAM exchange has checked the server's signature, which proves it knows the password. */
    private var scramVerified = false

    /**
     * The mechanism this exchange is actually using. Normally the configured one, but
     * [chooseMechanism] may substitute when the server's advertised list (the value of
     * the `sasl` cap) does not include it. Null until SASL starts.
     */
    private var activeMechanism: SaslMechanism? = null
    /**
     * True once we've emitted [IrcAction.EmitAuthFailed] for this session. Bouncers (notably
     * soju forwarding upstream-IRC SASL outcomes after MOTD) can deliver a 90x SASL-fail
     * numeric a second time for the same conceptual auth failure; without dedup the user
     * sees the auth-fail buffer line twice. Reset isn't needed - one IrcSession is created
     * per connect, so a new session starts fresh.
     */
    private var saslAuthFailedEmitted = false

    // The capability sets are changed here, under the session's lock, and read without it from
    // the writer and from whatever thread sends, so they're concurrent: a CAP NEW or DEL while
    // another thread looks through them must not throw.
    private val serverCaps: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Ergo names a device by "account@device" in the SASL PLAIN login, to track what each one
     * missed while always-on. Added only for a server that isn't a bouncer and offers
     * draft/persistence, which in practice means Ergo: another server would refuse the login.
     */
    private fun withErgoDevice(authcid: String): String = ergoDeviceAuthcid(authcid, config, serverCaps)
    private val enabledCaps: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * True once EmitSts has been produced from CAP LS for this session, so a multi-line
     * LS carrying `sts` on an early chunk doesn't emit again on a later chunk. CAP NEW
     * deliberately bypasses this - a post-registration sts announcement is a fresh signal.
     */
    private var stsSignalled = false

    /**
     * Raw capability values from CAP LS / CAP NEW (name lowercased, value verbatim,
     * empty for valueless caps, as a concurrent map holds no null). Some caps are pure signals whose VALUE carries the
     * configuration - sts (handled separately), sasl mechanism lists, and
     * draft/account-registration's flags (before-connect, email-required,
     * custom-account-name). Exposed via [capValue] for the command layer.
     */
    private val capValues = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** True once the ISUPPORT request for draft/extended-isupport has been sent (ACKs arrive chunked). */
    private var isupportRequested = false

    /**
     * True once RPL_WELCOME (001) has been seen, set via [markRegistered] from the
     * core's 001 handler. Lets the CAP handling tell "before registration" from
     * "after": a draft/metadata-2 that arrives via CAP NEW post-registration can be
     * subscribed to immediately (before-connect only governs METADATA sent *during*
     * registration).
     */
    private var registered = false

    /** True once the stored away message went out during registration under draft/pre-away. */
    @Volatile var preAwaySent = false
        private set

    /** Called when RPL_WELCOME arrives, so post-registration CAP handling behaves. */
    fun markRegistered() { registered = true }

    /** True once the session quit because the login wasn't made: the welcome is then not taken. */
    @Volatile var quitForLogin = false
        private set

    /** True once the initial draft/metadata-2 key subscription has been sent (ACKs arrive chunked). */
    private var metadataSubSent = false

    /**
     * True when the server is soju. Its draft/metadata-2 holds only soju's own per-target keys
     * and lists them only to a connection bound to a network, so the subscription waits until
     * BOUNCER_NETID shows the binding.
     */
    val sojuMetadata: Boolean get() = serverCaps.contains("soju.im/bouncer-networks")

    /**
     * With the default Server type, IRC server, the bouncer the server's capabilities show: ZNC by
     * its znc.in/ capabilities, soju by bouncer-networks. Null otherwise, or before CAP LS.
     * Ergo offers znc.in/playback and znc.in/self-message too, so a server showing Ergo's own
     * ergo.chat/nope or draft/persistence isn't taken for ZNC.
     */
    val detectedBouncer: BouncerKind? get() = when {
        !config.detectBouncer -> null
        serverCaps.any { it.startsWith("znc.in/") } &&
            !serverCaps.contains("ergo.chat/nope") && !serverCaps.contains("draft/persistence") -> BouncerKind.ZNC
        serverCaps.contains("soju.im/bouncer-networks") -> BouncerKind.SOJU
        else -> null
    }

    /** A bouncer, as set for the network or as detected. */
    val bouncer: Boolean get() = config.isBouncer || detectedBouncer != null

    /**
     * The initial draft/metadata-2 subscription line, once; null if the capability isn't enabled or
     * it was already sent. Keys are in preference order, since the server stops at its subscription
     * limit.
     */
    fun takeMetadataSubLine(): String? {
        if (metadataSubSent) return null
        if (!enabledCaps.contains("draft/metadata-2")) return null
        metadataSubSent = true
        // soju answers any other key with FAIL KEY_INVALID. soju.im/blocked stays off: soju
        // hides blocked users itself only from clients that don't subscribe to it.
        if (sojuMetadata) {
            // Only the buffer flags this network shares; with neither, nothing to subscribe to.
            val keys = listOfNotNull(
                "soju.im/muted".takeIf { config.sojuShareMutes },
                "soju.im/pinned".takeIf { config.sojuSharePins },
            )
            return if (keys.isEmpty()) null else "METADATA * SUB " + keys.joinToString(" ")
        }
        // Keys we actually render, in preference order. The server stops at the
        // max-subs limit, so the most visible keys lead: display-name and avatar,
        // then colour and status, then the tap-sheet extras. bio trails since it's
        // the largest and least essential.
        return "METADATA * SUB display-name avatar color status pronouns homepage bio"
    }

    /**
     * True when the server's draft/metadata-2 value carries the `before-connect`
     * token, i.e. it accepts METADATA commands during connection registration.
     * Without it the spec only permits METADATA after registration completes.
     */
    fun metadataBeforeConnect(): Boolean =
        (capValues["draft/metadata-2"] ?: "")
            .split(',')
            .any { it.trim().substringBefore('=').lowercase() == "before-connect" }

    fun capValue(name: String): String? = capValues[name.lowercase()]?.ifEmpty { null }

    /**
     * True when [name] was negotiated. Folded, because names are folded on the way in from
     * CAP LS, ACK and NEW.
     */
    fun hasCap(name: String): Boolean = enabledCaps.contains(name.lowercase())

    /** The capabilities enabled now, sorted. */
    fun enabledCapsList(): List<String> = runCatching { enabledCaps.toList().sorted() }.getOrDefault(emptyList())

    /** The capabilities the server offered, by name, sorted. */
    fun offeredCapsList(): List<String> = runCatching { capValues.keys.toList().sorted() }.getOrDefault(emptyList())
    private var scram: ScramSha256Client? = null
    /** ECDSA-NIST256P-CHALLENGE: the account name has gone, so the next payload is the challenge. */
    private var ecdsaNameSent = false

    // Buffer for incoming SASL AUTHENTICATE payloads (servers may split into 400-byte chunks).
    private var saslIncomingB64: StringBuilder? = null

    /**
     * Logs in again once registered, with [sasl] (the network's current settings), as IRCv3.2
     * allows. Null when the server didn't give us the sasl capability or a login is under way.
     */
    @Synchronized
    fun startReauth(sasl: SaslConfig.Enabled): List<IrcAction>? {
        if (!enabledCaps.contains("sasl") || saslInProgress) return null
        saslOverride = sasl
        val out = mutableListOf<IrcAction>()
        val chosen = chooseMechanism(out) ?: return out
        activeMechanism = chosen
        saslInProgress = true
        saslDone = false
        saslAuthFailedEmitted = false
        scram = null
        scramVerified = false
        saslIncomingB64 = null
        ecdsaNameSent = false
        out += IrcAction.EmitStatus(tr(R.string.session_starting_sasl))
        out += IrcAction.Send(startSasl(chosen))
        return out
    }

    @Synchronized
    fun onMessage(m: IrcMessage): List<IrcAction> {
        val out = mutableListOf<IrcAction>()

        // A server without CAP answers it as an unknown command (421) and welcomes us with no
        // negotiation, so with no login: the same rule as any other way the login wasn't made.
        if (m.command == "001" && !registered && !capEnded) {
            quitNotLoggedIn(out)
            return out
        }

        if (m.command == "CAP" && m.params.getOrNull(1) == "LS") {
            // Cap list is the last param, so it may be a trailing or a middle. The "*" continuation
            // marker never is, hence m.params for that check.
            val capsPart = m.allParams.getOrNull(if (m.params.getOrNull(2) == "*") 3 else 2) ?: ""
            serverCaps.addAll(capsPart.split(' ')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .map { it.substringBefore('=') }
                .map { it.lowercase() })

            // Record cap values (sasl mech lists, account-registration flags, etc).
            for (tok in capsPart.split(' ')) {
                val t = tok.trim()
                if (t.isEmpty()) continue
                capValues[t.substringBefore('=').lowercase()] =
                    if (t.contains('=')) t.substringAfter('=') else ""
            }

            // IRCv3 STS: `sts` always carries a value and must never be REQ'd - just
            // observe it. Any LS chunk may carry it; emit once per session.
            // parseStsCapValue returns null for a valueless or invalid sts, which the
            // spec says to ignore.
            if (!stsSignalled) {
                val stsRaw = capsPart.split(' ')
                    .map { it.trim() }
                    .firstOrNull { it.substringBefore('=').lowercase() == "sts" }
                    ?.let { if (it.contains('=')) it.substringAfter('=') else null }
                parseStsCapValue(stsRaw)?.let { v ->
                    stsSignalled = true
                    out += IrcAction.EmitSts(v.port, v.durationSec, v.preload)
                }
            }

            // CAP LS multi-line: the continuation marker "*" is params[2] (after client-nick and "LS").
            // Using drop(2).any{} would match the client-nick "*" during pre-registration and
            // stall cap negotiation forever on some servers.
            val isContinuation = m.params.getOrNull(2) == "*"
            if (!isContinuation && !capLsDone) {
                capLsDone = true
                out += IrcAction.EmitStatus(tr(R.string.session_cap_ls_complete))
                val chunks = buildCapReqChunks()
                if (chunks.isEmpty()) {
                    // Nothing to request - end cap negotiation immediately.
                    if (!quitNotLoggedIn(out)) {
                        capEnded = true
                        out += IrcAction.Send("CAP END")
                    }
                } else {
                    pendingCapReqs = chunks.size
                    chunks.forEach { out += IrcAction.Send(it) }
                }
            }
            return out
        }

        // CAP NEW: server advertises new capabilities dynamically after registration (IRCv3.2).
        // Request any that we want and don't already have.
        if (m.command == "CAP" && m.params.getOrNull(1) == "NEW") {
            val newCaps = (m.allParams.getOrNull(2) ?: "").split(' ')
                .map { it.trim().substringBefore('=').lowercase() }
                .filter { it.isNotBlank() }
            serverCaps.addAll(newCaps)
            // Record/refresh cap values from CAP NEW too.
            for (tok in (m.allParams.getOrNull(2) ?: "").split(' ')) {
                val t = tok.trim()
                if (t.isEmpty()) continue
                capValues[t.substringBefore('=').lowercase()] =
                    if (t.contains('=')) t.substringAfter('=') else ""
            }
            // STS can also arrive via CAP NEW on a live connection (e.g. a secure
            // connection announcing or refreshing its policy after a services sync).
            val stsRawNew = (m.allParams.getOrNull(2) ?: "").split(' ')
                .map { it.trim() }
                .firstOrNull { it.substringBefore('=').lowercase() == "sts" }
                ?.let { if (it.contains('=')) it.substringAfter('=') else null }
            parseStsCapValue(stsRawNew)?.let { v ->
                out += IrcAction.EmitSts(v.port, v.durationSec, v.preload)
            }
            out += IrcAction.EmitStatus(tr(R.string.session_cap_new, newCaps.joinToString(" ")))
            out += IrcAction.EmitCapNew(newCaps)
            val want = buildCapReqList().filter { newCaps.contains(it) && !enabledCaps.contains(it) }
            // CAP NEW is post-registration; we don't send CAP END and the list is small enough
            // that we don't need to chunk it in practice.
            if (want.isNotEmpty()) out += IrcAction.Send("CAP REQ :${want.joinToString(" ")}")
            return out
        }

        // CAP DEL: server withdraws a capability (e.g., after services link-break).
        if (m.command == "CAP" && m.params.getOrNull(1) == "DEL") {
            val delCaps = (m.allParams.getOrNull(2) ?: "").split(' ')
                .map { it.trim().substringBefore('=').lowercase() }
                .filter { it.isNotBlank() }
            serverCaps.removeAll(delCaps.toSet())
            enabledCaps.removeAll(delCaps.toSet())
            // Values too: a re-advertisement without one would inherit the stale value.
            delCaps.forEach { capValues.remove(it) }
            out += IrcAction.EmitStatus(tr(R.string.session_cap_del, delCaps.joinToString(" ")))
            out += IrcAction.EmitCapDel(delCaps)
            return out
        }

        if (m.command == "CAP" && m.params.getOrNull(1) == "ACK") {
            val ack = (m.allParams.getOrNull(2) ?: "").split(' ')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .map { it.substringBefore('=') }
                .map { it.lowercase() }
            enabledCaps.addAll(ack)
            out += IrcAction.EmitStatus(tr(R.string.session_cap_ack, ack.joinToString(" ")))

            // draft/pre-away: set the stored away message before registration completes.
            val preAway = enabledCaps.contains("draft/pre-away")
            if (preAway && !preAwaySent && !registered && config.capPrefs.preAway) {
                config.initialAwayMessage?.takeIf { it.isNotBlank() }?.let {
                    preAwaySent = true
                    out += IrcAction.Send("AWAY :$it")
                }
            }

            // Decrement pending count; only proceed when all chunks are resolved.
            if (pendingCapReqs > 0) pendingCapReqs--

            // draft/extended-isupport: once enabled, ask for the full RPL_ISUPPORT list
            // right away so tokens (CLIENTTAGDENY, FILEHOST, NETWORK, ...) are known
            // before registration completes. The reply is plain 005s (in a
            // draft/isupport batch when batch is also enabled), which flow through the
            // normal ISUPPORT handling; the pre-registration form uses "*" as the
            // client parameter, which the 005 parser already skips.
            if (!isupportRequested && enabledCaps.contains("draft/extended-isupport")) {
                isupportRequested = true
                out += IrcAction.Send("ISUPPORT")
            }

            // draft/metadata-2: subscribe to the keys this client actually renders.
            // During registration this is only permitted when the server advertised
            // `before-connect`; otherwise the subscription is deferred to RPL_WELCOME
            // (see the "001" numeric handler). Once registered, METADATA is always
            // allowed, so a cap enabled later via CAP NEW subscribes here regardless.
            // soju's subscription waits for its binding instead (see [sojuMetadata]).
            // "*" is the required self-target before a nick has been assigned.
            if (!sojuMetadata && (metadataBeforeConnect() || registered)) {
                takeMetadataSubLine()?.let { out += IrcAction.Send(it) }
            }

            if (wantSasl && enabledCaps.contains("sasl") && !saslInProgress && !saslDone) {
                // IRCv3.2 servers advertise their mechanism list as the cap value
                // (sasl=PLAIN,EXTERNAL,SCRAM-SHA-256). Consult it before sending
                // AUTHENTICATE rather than discovering the mismatch from a 908 several
                // round-trips later, and with a much less useful message.
                val chosen = chooseMechanism(out)
                if (chosen == null) {
                    saslAbort(out)
                    return out
                }
                activeMechanism = chosen
                saslInProgress = true
                saslStarted = true
                out += IrcAction.EmitStatus(tr(R.string.session_starting_sasl))
                out += IrcAction.Send(startSasl(chosen))
                return out
            }

            maybeCapEnd(out)
            return out
        }

        if (m.command == "CAP" && m.params.getOrNull(1) == "NAK") {
            out += IrcAction.EmitError(tr(R.string.session_cap_nak, m.allParams.getOrNull(2) ?: ""))
            if (pendingCapReqs > 0) pendingCapReqs--
            // NB: must not end negotiation while an AUTHENTICATE exchange is in flight.
            // buildCapReqChunks() splits the request across several lines; an ACK on the
            // chunk carrying "sasl" starts SASL, and a NAK on a later chunk would
            // otherwise send CAP END mid-authentication, which the server reads as an
            // abort and completes registration unauthenticated. The remaining CAP END
            // is emitted by the 903/904-908 handlers once SASL settles.
            maybeCapEnd(out)
            return out
        }

        when (m.command) {
            "903" -> {
                saslDone = true; saslInProgress = false
                // SCRAM is chosen because it proves the server: a success before its signature was
                // checked comes from one that hasn't shown it knows the password, so it's a failed
                // login, as a signature that doesn't verify is.
                val scramMech = activeMechanism == SaslMechanism.SCRAM_SHA_256 || activeMechanism == SaslMechanism.SCRAM_SHA_512
                if (scramMech && !scramVerified) {
                    scram = null
                    saslIncomingB64 = null
                    out += IrcAction.EmitError(tr(R.string.session_scram_sig_failed))
                    if (!saslAuthFailedEmitted) {
                        saslAuthFailedEmitted = true
                        out += IrcAction.EmitAuthFailed(tr(R.string.session_scram_sig_failed))
                    }
                    maybeCapEnd(out)
                    return out
                }
                saslSucceeded = true
                out += IrcAction.EmitStatus(tr(R.string.session_sasl_success))
                maybeCapEnd(out)
                return out
            }
            "902", "904", "905", "906", "907" -> {
                saslDone = true; saslInProgress = false
                val reason = m.trailing ?: ""
                // 907: logged in already, so there's no login to be without.
                if (m.command == "907") saslSucceeded = true
                // 904/905/906 mean the credentials were rejected, so emit AuthFailed once (bouncers
                // can repeat the numeric). 907 is benign and excluded. 902 is a locked account, or
                // on BitlBee a SASL username other than the nick, which it sends with no 904 after.
                if (m.command != "907" && !saslAuthFailedEmitted) {
                    saslAuthFailedEmitted = true
                    out += IrcAction.EmitAuthFailed(
                        if (reason.isNotBlank()) "SASL: $reason" else tr(R.string.session_sasl_failed)
                    )
                    // Quit before registration ends, so no channel is joined without the login's
                    // cloak; a bouncer drops the connection itself.
                    if (config.saslDisconnectOnFail && !config.isBouncer && !capEnded) {
                        capEnded = true
                        out += IrcAction.Send("QUIT")
                        return out
                    }
                }
                maybeCapEnd(out)
                return out
            }
            // 908: server does not support our mechanism; it advertises alternatives.
            // Abort cleanly so CAP END is sent and the connection is not left stalled.
            "908" -> {
                // `<nick> <mechanisms> :are available SASL mechanisms` - the list is param 1 and
                // the trailing is prose, so read by index rather than reaching for trailing.
                val alternatives = m.allParams.getOrNull(1) ?: ""
                saslDone = true; saslInProgress = false
                out += IrcAction.EmitError(
                    if (alternatives.isNotBlank())
                        tr(R.string.session_sasl_mech_unsupported_list, alternatives)
                    else
                        tr(R.string.session_sasl_mech_unsupported)
                )
                maybeCapEnd(out)
                return out
            }
        }

        if (m.command == "AUTHENTICATE" && saslInProgress) {
            // May arrive as a middle ("+") or a trailing (":+"); allParams covers both.
            val payload = m.allParams.firstOrNull() ?: ""
            out += handleAuthenticate(payload)
            return out
        }

        return emptyList()
    }

    /**
     * The full set of capabilities we *want* to request (unfiltered by what the server supports).
     * Used both by buildCapReqChunks (initial negotiation) and CAP NEW (dynamic re-request).
     */
    private fun buildCapReqList(): List<String> {
        val req = mutableListOf<String>()

        // Core IRCv3 capabilities
        if (config.capPrefs.messageTags) req += "message-tags"
        if (config.capPrefs.serverTime) req += "server-time"
        if (config.capPrefs.echoMessage) req += "echo-message"
        if (config.capPrefs.labeledResponse && config.capPrefs.batch) req += "labeled-response"
        if (config.capPrefs.batch) req += "batch"
        // UTF8ONLY is an ISUPPORT token, not a capability: it's read from 005 (see IrcCore).

        // History / playback. Still a work in progress, and its spec forbids the unprefixed
        // names; Ergo, soju and UnrealIRCd all offer draft/chathistory.
        if (config.capPrefs.draftChathistory && config.capPrefs.batch) req += "draft/chathistory"
        if (config.capPrefs.draftEventPlayback) req += "draft/event-playback"

        // User state notifications
        if (config.capPrefs.accountNotify) req += "account-notify"
        if (config.capPrefs.awayNotify) req += "away-notify"
        if (config.capPrefs.chghost) req += "chghost"

        // Enhanced JOIN / NAMES
        if (config.capPrefs.extendedJoin) req += "extended-join"
        if (config.capPrefs.multiPrefix) req += "multi-prefix"
        if (config.capPrefs.userhostInNames) req += "userhost-in-names"

        // Invite / name changes
        if (config.capPrefs.inviteNotify) req += "invite-notify"
        if (config.capPrefs.setname) req += "setname"

        // SASL (only if configured)
        // Asked for whenever offered: harmless without logging in, and it lets /sasl log in later.
        req += "sasl"

        // Optional / draft
        if (config.capPrefs.draftRelaymsg) req += "draft/relaymsg"
        if (config.capPrefs.draftReadMarker) req += "draft/read-marker"
        // Lets /persistence ask the server to keep us connected while no client is.
        req += "draft/persistence"

        // MONITOR is an ISUPPORT token, not a capability: it's read from 005.

        // account-tag: include services account name in PRIVMSG/NOTICE message tags
        if (config.capPrefs.accountTag) req += "account-tag"

        // No typing cap is requested: typing is a client tag carried by message-tags, and whether
        // the server relays it is advertised via CLIENTTAGDENY (see IrcCore.clientTagAllowed).

        // IRCv3 standard-replies (FAIL/WARN/NOTE): ratified, and only ever offered by its own name.
        if (config.capPrefs.standardReplies) req += "standard-replies"

        // pre-away: allows AWAY before 001 welcome. Still a work in progress: draft name only.
        if (config.capPrefs.preAway) req += "draft/pre-away"
        if (config.capPrefs.unrealJsonLog) req += "unrealircd.org/json-log"

        // Message ids (the msgid tag) aren't a capability: they come with message-tags.

        // Bouncer-specific CAPs
        if (bouncer) {
            // Old ZNC (< 1.7) offers only znc.in/server-time-iso. Newer ZNC offers both, as one
            // setting under two names, so the old one is asked for only when the standard one
            // isn't offered, and never with server-time turned off.
            val serverSupportsStandardTime = serverCaps.contains("server-time")
            val wantStandardTime = config.capPrefs.serverTime
            if (wantStandardTime && !serverSupportsStandardTime) {
                req += "znc.in/server-time-iso"
            }
            // ZNC native playback: lets us request only messages since we were last seen,
            // rather than receiving a fixed replay window every connect. Not asked for when
            // it's off, so ZNC replays its buffers its own way.
            if (config.zncPlayback != ZncPlayback.OFF) req += "znc.in/playback"
            // What you send from your other clients, private messages included, so a
            // conversation reads the same on every device.
            req += "znc.in/self-message"
        }

        // soju's own capabilities, asked for whenever offered: only soju offers them, so a soju
        // network gets network management and read sync without being marked as a bouncer by
        // hand. (Flood pacing is unchanged: soju says when it's safe to send faster, with
        // soju.im/SAFERATE.)
        // soju/pounce: multi-upstream network context (lets us show per-upstream trees).
        req += "soju.im/bouncer-networks"
        req += "soju.im/bouncer-networks-notify"
        // soju.im/no-implicit-names: suppress automatic NAMES list on JOIN.
        // With this cap, soju does NOT send 353/366 on join unless we explicitly ask.
        // This avoids a full names re-download on every bouncer reconnect.
        if (config.capPrefs.sojuNoImplicitNames) req += "soju.im/no-implicit-names"
        // soju.im/read: proprietary read markers (parallel to draft/read-marker)
        if (config.capPrefs.sojuRead) req += "soju.im/read"
        // soju.im/client-cert: pin this connection's certificate for SASL EXTERNAL, on request.
        req += "soju.im/client-cert"

        // soju.im/search: SEARCH over the bouncer's stored history, used by the log search.
        if (config.capPrefs.batch) req += "soju.im/search"

        // draft/channel-rename: handle RENAME commands without a re-join cycle.
        if (config.capPrefs.channelRename) req += "draft/channel-rename"

        // extended-monitor: ratified; away, account, host and name changes for monitored nicks
        // outside your channels. soju also still offers the draft name.
        if (config.capPrefs.extendedMonitor) {
            req += "draft/extended-monitor"
            req += "extended-monitor"        // graduated: registry lists the bare name
        }

        // Reactions aren't a capability: +draft/react is a client tag, carried by message-tags.

        // draft/no-implicit-names: generic graduated form (not just soju).
        if (config.capPrefs.noImplicitNames) {
            req += "draft/no-implicit-names"
            req += "no-implicit-names"       // graduated: registry lists the bare name
        }

        // draft/metadata-2: user/channel key-value metadata (display names, avatars).
        // The spec REQUIRES the batch capability, and forbids requesting metadata-notify
        // alongside it (Heidrun never requests the deprecated metadata-notify at all).
        // Draft name only, same MUST NOT-unprefixed clause as the other WIP specs.
        if (config.capPrefs.metadata2 && config.capPrefs.batch) req += "draft/metadata-2"

        // draft/extended-isupport: ISUPPORT metadata before registration completes.
        // Its spec also carries the MUST NOT-use-unprefixed-name clause, so only the
        // draft form is requested.
        if (config.capPrefs.extendedIsupport) req += "draft/extended-isupport"

        // draft/account-registration: unlike most drafts here, its spec explicitly says
        // implementations MUST NOT use the unprefixed name while work-in-progress, so
        // only the draft form is requested (no forward-compat bare REQ).
        if (config.capPrefs.accountRegistration) req += "draft/account-registration"

        // Still a work in progress: draft name only, as its spec requires.
        if (config.capPrefs.messageRedaction) req += "draft/message-redaction"

        // multiline: receive messages longer than 512 bytes/containing line breaks as a single grouped BATCH.
        // Still a work in progress: draft name only.
        if (config.capPrefs.multiline && config.capPrefs.batch) req += "draft/multiline"

        // Web Push: lets the server deliver messages of interest while no TCP connection
        // is open. soju shipped this as a vendored extension before the draft existed and
        // still advertises the vendored name, so both are requested.
        if (config.capPrefs.webPush) {
            req += "draft/webpush"
            req += "soju.im/webpush"
        }

        return req
    }

    /**
     * Build the CAP REQ lines for the supported capabilities, split so each stays well under the
     * 512-byte line limit. Empty when nothing matches (the caller sends CAP END).
     */
    private fun buildCapReqChunks(): List<String> {
        val filtered = buildCapReqList().filter { serverCaps.contains(it.lowercase()) }
        if (filtered.isEmpty()) return emptyList()

        val lines = mutableListOf<String>()
        val chunk = StringBuilder()
        for (cap in filtered) {
            val toAdd = if (chunk.isEmpty()) cap else " $cap"
            if (chunk.length + toAdd.length > 400) {
                lines += "CAP REQ :$chunk"
                chunk.clear()
                chunk.append(cap)
            } else {
                chunk.append(toAdd)
            }
        }
        if (chunk.isNotEmpty()) lines += "CAP REQ :$chunk"
        return lines
    }

    private fun startSasl(mechanism: SaslMechanism): String = "AUTHENTICATE " + wireName(mechanism)

    private fun wireName(mechanism: SaslMechanism): String = when (mechanism) {
        SaslMechanism.PLAIN -> "PLAIN"
        SaslMechanism.EXTERNAL -> "EXTERNAL"
        SaslMechanism.SCRAM_SHA_256 -> "SCRAM-SHA-256"
        SaslMechanism.SCRAM_SHA_512 -> "SCRAM-SHA-512"
        SaslMechanism.ECDSA_NIST256P_CHALLENGE -> "ECDSA-NIST256P-CHALLENGE"
    }

    private fun isScram(m: SaslMechanism) = m == SaslMechanism.SCRAM_SHA_256 || m == SaslMechanism.SCRAM_SHA_512

    /**
     * Choose the SASL mechanism from the server's advertised list; null (after an error naming what
     * the server offers) when nothing usable remains, so SASL is aborted rather than stalling.
     *   - No list advertised: use the configured mechanism.
     *   - Configured mechanism advertised: use it.
     *   - PLAIN configured, SCRAM offered: upgrade to SCRAM-SHA-512, else SCRAM-SHA-256.
     *   - One SCRAM configured, only the other offered: use the other.
     *   - SCRAM configured, only PLAIN offered: fall back to PLAIN over TLS with an error line;
     *     refused on a plaintext connection.
     *   - EXTERNAL is never substituted in either direction.
     */
    private fun chooseMechanism(out: MutableList<IrcAction>): SaslMechanism? {
        val configured = (saslOverride ?: config.sasl as SaslConfig.Enabled).mechanism
        val advertised = capValues["sasl"]
            ?.split(',')
            ?.map { it.trim().uppercase(Locale.ROOT) }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()

        if (advertised.isEmpty()) return configured
        if (advertised.contains(wireName(configured))) return configured

        val offered = advertised.joinToString(", ")

        val bestScram = when {
            advertised.contains("SCRAM-SHA-512") -> SaslMechanism.SCRAM_SHA_512
            advertised.contains("SCRAM-SHA-256") -> SaslMechanism.SCRAM_SHA_256
            else -> null
        }
        if ((configured == SaslMechanism.PLAIN || isScram(configured)) && bestScram != null) {
            out += IrcAction.EmitStatus(tr(R.string.session_sasl_mech_upgraded, offered))
            return bestScram
        }

        if (isScram(configured) && advertised.contains("PLAIN")) {
            if (!config.useTls) {
                out += IrcAction.EmitError(tr(R.string.session_sasl_mech_no_downgrade_cleartext, offered))
                return null
            }
            // With invalid certificates allowed, the server isn't proven to be the real one, so
            // PLAIN could hand the password to whoever is in the middle; SCRAM never sends it.
            if (config.allowInvalidCerts) {
                out += IrcAction.EmitError(tr(R.string.session_sasl_mech_no_downgrade_unverified, offered))
                return null
            }
            out += IrcAction.EmitError(tr(R.string.session_sasl_mech_downgraded, offered))
            return SaslMechanism.PLAIN
        }

        out += IrcAction.EmitError(
            tr(R.string.session_sasl_mech_unavailable, wireName(configured), offered)
        )
        return null
    }

    /**
     * Servers may split SASL AUTHENTICATE payloads into 400-byte chunks.
     * Returns the full base64 payload once complete, otherwise null.
     */
    private fun consumeSaslServerB64Chunk(payload: String): String? {
        if (payload == "*") {
            saslIncomingB64 = null
            return null
        }

        if (payload == "+") {
            val buf = saslIncomingB64
            saslIncomingB64 = null
            // Return whatever was accumulated (possibly empty string), not null.
            // null means "not yet complete"; "" means "complete with empty payload".
            return buf?.toString() ?: ""
        }

        val buf = saslIncomingB64 ?: StringBuilder().also { saslIncomingB64 = it }
        buf.append(payload)

        // Final chunk is shorter than 400 bytes.
        if (payload.length < 400) {
            val full = buf.toString()
            saslIncomingB64 = null
            return full
        }
        return null
    }

    private fun handleAuthenticate(serverPayload: String): List<IrcAction> {
        val out = mutableListOf<IrcAction>()
        val s = saslOverride ?: config.sasl as? SaslConfig.Enabled ?: return out

        // activeMechanism, not s.mechanism: chooseMechanism() may have substituted one
        // the server actually supports, and the rest of the exchange has to follow it.
        when (activeMechanism ?: s.mechanism) {
            SaslMechanism.PLAIN -> when (serverPayload) {
                "+" -> {
                    if (!config.useTls) {
                        out += IrcAction.EmitError(tr(R.string.session_sasl_plain_no_tls))
                        out += IrcAction.Send("AUTHENTICATE *")
                        // Abort locally so CAP END is still sent when the server doesn't reply with
                        // 906 (the spec says SHOULD, not MUST).
                        saslAbort(out)
                        return out
                    }
                    // Pre-flight: refuse to send PLAIN when we have no password. Sending an
                    // empty pass would just earn a 904 from the server, but failing fast here
                    // with a clear actionable message is much better UX than the cryptic
                    // "SASL: Authentication failed" the server returns. Common trigger: backup
                    // restore on a fresh install (secrets don't survive uninstall by design).
                    if (s.password.isNullOrEmpty()) {
                        out += IrcAction.EmitError(tr(R.string.session_sasl_plain_no_pw))
                        out += IrcAction.Send("AUTHENTICATE *")
                        saslAbort(out)
                        return out
                    }
                    // authcid fallback when none is set explicitly: the connection username, then
                    // the nick. An empty authcid is rejected by most servers. For bouncers the
                    // username is the bouncer login, which SASL must use; for direct servers it
                    // usually matches the nick anyway. The literal default username ("heidrun")
                    // counts as unset, so a profile that never changed it authenticates as the
                    // nick. effectiveAuthIdentity then appends /network and @clientid as the
                    // bouncer kind requires.
                    val baseAuthcid = s.authcid?.takeIf { it.isNotBlank() }
                        ?: config.username.takeIf { it.isNotBlank() && it != DEFAULT_USERNAME }
                        ?: config.nick
                    val authcid = withErgoDevice(config.effectiveAuthIdentity(baseAuthcid))
                    // Sent as typed. RFC 4616 has the server prepare both what it stores and what
                    // it's given; Atheme, Anope, Ergo, ZNC and soju compare the password as it was
                    // set, so a client's SASLprep would turn a correct one with a fullwidth digit
                    // or a Roman numeral into a wrong one, and refuse a Hebrew word ending in digits.
                    // Only a NUL can't go, as it would end its field early.
                    if ('\u0000' in authcid || '\u0000' in s.password) {
                        out += IrcAction.EmitError(tr(R.string.session_sasl_prep_failed, "NUL"))
                        out += IrcAction.Send("AUTHENTICATE *")
                        saslAbort(out)
                        return out
                    }
                    val msg = "\u0000$authcid\u0000${s.password}"
                    val b64 = B64.encode(msg.toByteArray(Charsets.UTF_8))
                    out += chunkAuthenticate(b64)
                }
                "*" -> {
                    // Server aborted the exchange.
                    out += IrcAction.EmitError(tr(R.string.session_sasl_plain_aborted))
                    saslAbort(out)
                }
                else -> {
                    // PLAIN is a single-round mechanism; the server should only send "+"
                    // or a numeric. Any other payload is unexpected. abort cleanly so
                    // CAP END is still sent and the connection does not stall.
                    out += IrcAction.EmitError(tr(R.string.session_sasl_plain_unexpected, serverPayload))
                    out += IrcAction.Send("AUTHENTICATE *")
                    saslAbort(out)
                }
            }
            // The account name first, then a signature of the server's 32-byte challenge.
            SaslMechanism.ECDSA_NIST256P_CHALLENGE -> {
                val sign = s.ecdsaSign
                if (sign == null) {
                    out += IrcAction.EmitError(tr(R.string.session_sasl_ecdsa_no_key))
                    out += IrcAction.Send("AUTHENTICATE *")
                    saslAbort(out)
                    return out
                }
                if (serverPayload == "+" && !ecdsaNameSent) {
                    ecdsaNameSent = true
                    val account = s.authcid?.takeIf { it.isNotBlank() } ?: config.nick
                    out += chunkAuthenticate(B64.encode(config.effectiveAuthIdentity(account).toByteArray(Charsets.UTF_8)))
                    return out
                }
                val fullB64 = consumeSaslServerB64Chunk(serverPayload) ?: return out
                val signature = try {
                    sign(B64.decode(fullB64))
                } catch (t: Throwable) {
                    out += IrcAction.EmitError(tr(R.string.session_sasl_ecdsa_failed, t.message ?: t.javaClass.simpleName))
                    out += IrcAction.Send("AUTHENTICATE *")
                    saslAbort(out)
                    return out
                }
                out += chunkAuthenticate(B64.encode(signature))
            }
            SaslMechanism.EXTERNAL -> when (serverPayload) {
                "+" -> out += IrcAction.Send("AUTHENTICATE +")
                "*" -> {
                    out += IrcAction.EmitError(tr(R.string.session_sasl_external_aborted))
                    saslAbort(out)
                }
                else -> {
                    out += IrcAction.EmitError(tr(R.string.session_sasl_external_unexpected, serverPayload))
                    out += IrcAction.Send("AUTHENTICATE *")
                    saslAbort(out)
                }
            }
            SaslMechanism.SCRAM_SHA_256, SaslMechanism.SCRAM_SHA_512 -> {
                // Server sends "+" to prompt the client for the first message.
                if (serverPayload == "+" && scram == null && (saslIncomingB64?.isNotEmpty() != true)) {
                    // No password (typically a profile restored from backup, since secrets don't
                    // survive a reinstall): report it and abort SASL, so registration continues and
                    // the user can read why. SCRAM can't key its HMAC with an empty password.
                    val pass = s.password
                    if (pass.isNullOrEmpty()) {
                        out += IrcAction.EmitError(tr(R.string.session_sasl_scram_no_pw))
                        out += IrcAction.Send("AUTHENTICATE *")
                        saslAbort(out)
                        return out
                    }
                    // authcid fallback: as for PLAIN above.
                    val baseAuthcid = s.authcid?.takeIf { it.isNotBlank() }
                        ?: config.username.takeIf { it.isNotBlank() && it != DEFAULT_USERNAME }
                        ?: config.nick
                    val authcid = config.effectiveAuthIdentity(baseAuthcid)
                    val clientNonce = randomNonce()
                    // SASLprep runs in the client's constructor and rejects prohibited
                    // codepoints; abort cleanly rather than letting the exception escape
                    // into the read loop and kill the connection.
                    scram = try {
                        ScramSha256Client(authcid, pass, clientNonce,
                            hash = if ((activeMechanism ?: s.mechanism) == SaslMechanism.SCRAM_SHA_512) "SHA-512" else "SHA-256")
                    } catch (e: SaslPrepException) {
                        out += IrcAction.EmitError(tr(R.string.session_sasl_prep_failed, e.message ?: ""))
                        out += IrcAction.Send("AUTHENTICATE *")
                        saslAbort(out)
                        return out
                    }
                    val first = scram!!.clientFirstMessage()
                    val b64 = B64.encode(first.toByteArray(Charsets.UTF_8))
                    out += chunkAuthenticate(b64)
                    return out
                }

                // Server payloads may be chunked into 400-byte AUTHENTICATE messages.
                val fullB64 = consumeSaslServerB64Chunk(serverPayload) ?: return out

                val decoded = try {
                    String(B64.decode(fullB64), Charsets.UTF_8)
                } catch (_: Throwable) {
                    out += IrcAction.EmitError(tr(R.string.session_sasl_decode_fail))
                    out += IrcAction.Send("AUTHENTICATE *")
                    // Defensive abort: server SHOULD reply with 904/906 after our `*` but
                    // some implementations stall instead. Force-end CAP locally.
                    saslAbort(out)
                    return out
                }

                val sc = scram ?: return listOf(IrcAction.EmitError(tr(R.string.session_scram_state_missing)))
                // The SCRAM steps can throw on degenerate input or from a device's PBKDF2/HMAC
                // provider; treat that as a SASL failure rather than letting it end the connection
                // coroutine.
                val next = try {
                    sc.onServerMessage(decoded)
                } catch (t: Throwable) {
                    out += IrcAction.EmitError(tr(R.string.session_sasl_scram_aborted, t.message ?: t.javaClass.simpleName))
                    out += IrcAction.Send("AUTHENTICATE *")
                    saslAbort(out)
                    return out
                }
                when (next) {
                    is ScramNext.SendClientFinal -> {
                        val b64 = B64.encode(next.clientFinal.toByteArray(Charsets.UTF_8))
                        out += chunkAuthenticate(b64)
                    }
                    is ScramNext.Done -> if (next.verified) {
                        // Server signature verified@ emit a status so it's visible in logs.
                        // The server-final came as a challenge, so it needs an empty response
                        // ("+") before the server sends 903, which is what sets saslDone = true
                        // and sends CAP END. If 903 never arrives (broken server), the SASL
                        // timeout watchdog will abort the connection.
                        out += IrcAction.EmitStatus(tr(R.string.session_scram_sig_verified))
                        out += IrcAction.Send("AUTHENTICATE +")
                        scram = null
                        scramVerified = true
                    } else {
                        // Server signature verification failed (or server sent an "e=" error).
                        // Abort so the server doesn't hang waiting for our client-final, and
                        // also abort locally in case the server itself stalls waiting for our
                        // next AUTHENTICATE rather than responding with 904.
                        out += IrcAction.EmitError(tr(R.string.session_scram_sig_failed))
                        out += IrcAction.Send("AUTHENTICATE *")
                        saslAbort(out)
                    }
                }
            }
        }
        return out
    }

    /** The PASS line for a bouncer that logs in by password after all: its server password, else the SASL one. */
    private fun passForBouncer(): String? {
        val pw = config.serverPassword?.takeIf { it.isNotBlank() } ?: (config.sasl as? SaslConfig.Enabled)?.password
        val line = config.effectivePassLine(pw) ?: return null
        return if (line.contains(' ') || line.startsWith(':')) "PASS :$line" else "PASS $line"
    }

    /**
     * Send CAP END only once every CAP REQ chunk is answered and no SASL exchange is running. Every
     * path that ends negotiation goes through here.
     */
    private fun maybeCapEnd(out: MutableList<IrcAction>) {
        if (capEnded) return
        if (pendingCapReqs > 0) return
        if (saslInProgress) return
        if (wantSasl && !saslDone && enabledCaps.contains("sasl")) return
        // A bouncer set to log in by SASL skips PASS, so one that turned out not to take SASL
        // (ZNC before 1.10, or without saslplainauth) gets it now, before registration ends.
        if (quitNotLoggedIn(out)) return
        if (config.isBouncer && wantSasl && !saslStarted) passForBouncer()?.let { out += IrcAction.Send(it) }
        capEnded = true
        out += IrcAction.Send("CAP END")
    }

    /**
     * Quits in place of ending negotiation when the network is to be disconnected if the login
     * fails and SASL hasn't succeeded, however it ended: stopped here (no password, PLAIN without
     * TLS, a mechanism the server lacks), stopped by the server, or never offered. Registering
     * would join channels without the login's cloak. A bouncer drops the connection itself.
     * True when it quit.
     */
    private fun quitNotLoggedIn(out: MutableList<IrcAction>): Boolean {
        if (!wantSasl || saslSucceeded || registered) return false
        if (!config.saslDisconnectOnFail || config.isBouncer) return false
        if (!enabledCaps.contains("sasl")) {
            out += IrcAction.EmitError(tr(R.string.session_sasl_not_offered))
        }
        if (!saslAuthFailedEmitted) {
            saslAuthFailedEmitted = true
            out += IrcAction.EmitAuthFailed(tr(R.string.session_sasl_not_logged_in))
        }
        capEnded = true
        quitForLogin = true
        out += IrcAction.Send("QUIT")
        return true
    }

    /**
     * Mark SASL as done (failed) and send CAP END if we haven't already.
     * Call this whenever an unexpected condition aborts the exchange mid-flight
     * so the connection is never left stalled waiting for a 903/904 that won't come.
     */
    private fun saslAbort(out: MutableList<IrcAction>) {
        saslDone = true
        saslInProgress = false
        scram = null
        saslIncomingB64 = null
        maybeCapEnd(out)
    }

    private fun chunkAuthenticate(b64: String): List<IrcAction> {
        val out = mutableListOf<IrcAction>()
        var i = 0
        while (i < b64.length) {
            val end = minOf(i + 400, b64.length)
            out += IrcAction.Send("AUTHENTICATE ${b64.substring(i, end)}")
            i = end
        }
        if (b64.length % 400 == 0) out += IrcAction.Send("AUTHENTICATE +")
        return out
    }

    private fun randomNonce(): String {
        val bytes = ByteArray(18)
        rng.nextBytes(bytes)
        return B64.encode(bytes).replace("=", "")
    }
}
