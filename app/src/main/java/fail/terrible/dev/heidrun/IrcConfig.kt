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

import fail.terrible.dev.heidrun.connection.ConnectionConstants
import fail.terrible.dev.heidrun.data.AutoJoinChannel

enum class SaslMechanism { PLAIN, EXTERNAL, SCRAM_SHA_256, SCRAM_SHA_512, ECDSA_NIST256P_CHALLENGE }

sealed class SaslConfig {
    data object Disabled : SaslConfig()
    data class Enabled(
        val mechanism: SaslMechanism,
        val authcid: String?,
        val password: String?,
        /**
         * For ECDSA-NIST256P-CHALLENGE: signs the server's challenge with this network's key,
         * returning a DER signature. Null when there's no key.
         */
        val ecdsaSign: ((ByteArray) -> ByteArray)? = null,
    ) : SaslConfig()
}

data class CapPrefs(
    val messageTags: Boolean = true,
    val serverTime: Boolean = true,
    val echoMessage: Boolean = true,
    val labeledResponse: Boolean = true,
    val batch: Boolean = true,
    // draft/chathistory: still a work in progress, and only ever offered by that name.
    val draftChathistory: Boolean = true,
    val draftEventPlayback: Boolean = true,
    val utf8Only: Boolean = true,
    val accountNotify: Boolean = true,
    val awayNotify: Boolean = true,
    val chghost: Boolean = true,
    val extendedJoin: Boolean = true,
    val inviteNotify: Boolean = true,
    val multiPrefix: Boolean = true,
    val setname: Boolean = true,
    val userhostInNames: Boolean = false,
    val draftRelaymsg: Boolean = false,
    val draftReadMarker: Boolean = true,
    /** IRCv3 account-tag: include services account in PRIVMSG/NOTICE tags. */
    val accountTag: Boolean = true,
    /** draft/typing (+typing tag): show when other users are typing. */
    val typingIndicator: Boolean = true,
    /** soju.im/no-implicit-names: suppress automatic NAMES list on JOIN (bouncer only). */
    val sojuNoImplicitNames: Boolean = true,
    /**
     * IRCv3 standard-replies (FAIL/WARN/NOTE): structured error replies from modern IRCd.
     */
    val standardReplies: Boolean = true,
    /**
     * IRCv3 pre-away: allows sending AWAY before numeric 001.
     */
    val preAway: Boolean = true,
    /**
     * unrealircd.org/json-log: UnrealIRCd 6 attaches each server notice's event as JSON, for
     * IRC operators only. Only this connection's notices gain it; through a bouncer it isn't offered.
     */
    val unrealJsonLog: Boolean = true,
    /**
     * soju.im/read: soju's proprietary read-marker (parallel to draft/read-marker).
     * Requesting both ensures read position syncs on soju-based bouncers.
     */
    val sojuRead: Boolean = true,
    /**
     * WHOX: send WHO #chan %tuhsnfar,42 on join to obtain full ident/host/account for all
     * members. Only sent when the server advertises WHOX in ISUPPORT (005).
     */
    val whox: Boolean = true,

    /**
     * draft/channel-rename: handle RENAME commands so channel renames update the buffer
     * key and display name without a full re-join cycle.
     */
    val channelRename: Boolean = true,

    /**
     * extended-monitor: away, account, host and name changes for monitored nicks, even with
     * no channel in common. Ratified; soju also still offers draft/extended-monitor.
     */
    val extendedMonitor: Boolean = true,


    /**
     * draft/no-implicit-names: suppress automatic NAMES list on JOIN (generic form,
     * graduated from the draft). Parallel to soju.im/no-implicit-names.
     */
    val noImplicitNames: Boolean = false,

    /**
     * draft/multiline (also requested as `multiline`): receive a message delivered as a multiline
     * BATCH as one ChatMessage or Notice. `+draft/multiline-concat` on a line joins it without a
     * newline. Sending builds the same batches (see [buildMultilineWireLines]).
     */
    val multiline: Boolean = true,
    /** draft/message-redaction: negotiate the cap and offer "Delete message" for own messages. */
    val messageRedaction: Boolean = true,
    /** draft/account-registration: negotiate the cap and enable /register and /verify. */
    val accountRegistration: Boolean = true,
    /** draft/extended-isupport: fetch the ISUPPORT list before registration completes. */
    val extendedIsupport: Boolean = true,
    /** draft/metadata-2: user/channel metadata (display-name, avatar). Requires [batch]. */
    val metadata2: Boolean = true,
    /**
     * soju.im/FILEHOST uploads. the endpoint arrives via ISUPPORT, but grouped
     * with the per-network capability toggles so the attach button can be disabled per network.
     */
    val filehostUploads: Boolean = true,

    /**
     * draft/webpush (soju.im/webpush): lets the server deliver messages of interest as
     * Web Push notifications while no TCP connection is open. The push endpoint comes
     * from a UnifiedPush distributor on the device and is handed to the server with
     * WEBPUSH REGISTER.
     */
    val webPush: Boolean = true
)

/** One change in a channel MODE line: [adding], the mode letter, and its argument when it takes one. */
data class ChannelModeChange(val adding: Boolean, val mode: Char, val arg: String?)

data class TlsClientCert(
    val pkcs12: ByteArray = ByteArray(0),
    val password: String? = null,
    /** An Android Keystore alias (see [NetworkCertificates]), used instead of [pkcs12]. */
    val keystoreAlias: String? = null,
)

/**
 * How fast lines go to a server when many are sent at once, so it doesn't disconnect for
 * flooding: [penaltyMs] a line plus [perCharMs] a character, with up to [burstMs] sent ahead
 * at once. Servers charge about 2 seconds a line plus its length over 120; irssi and Quassel
 * send a line every 2.2 seconds after a burst of 5, ZNC every 2 seconds after 9.
 */
enum class SendPace(val penaltyMs: Long, val perCharMs: Long, val burstMs: Long) {
    USUAL(2_200, 8, 8_000),
    CAREFUL(3_000, 10, 5_000),
    QUICK(1_500, 6, 8_000),
    OFF(0, 0, 0),
}

data class IrcConfig(
    val host: String,
    val port: Int,
    val useTls: Boolean,
    val allowInvalidCerts: Boolean,
    val nick: String,
    val altNick: String?,
    val username: String,
    val realname: String,
    val serverPassword: String? = null,
    val sasl: SaslConfig = SaslConfig.Disabled,
    /** Quit rather than end registration when SASL fails; a bouncer always does. */
    val saslDisconnectOnFail: Boolean = true,
    val clientCert: TlsClientCert? = null,
    val capPrefs: CapPrefs = CapPrefs(),
    val autoJoin: List<AutoJoinChannel> = emptyList(),
    val historyLimit: Int = 50,
    val connectTimeoutMs: Int = ConnectionConstants.SOCKET_CONNECT_TIMEOUT_MS,
    val readTimeoutMs: Int = ConnectionConstants.SOCKET_READ_TIMEOUT_MS,
    val tcpNoDelay: Boolean = false,  // Nagle coalescing is fine for IRC; disabling it causes extra radio wake-ups
    val keepAlive: Boolean = ConnectionConstants.TCP_KEEPALIVE,
    /**
     * Character encoding for this connection.
     * - "auto" = try UTF-8, auto-detect non-UTF-8 encodings
     * - Or explicit: "UTF-8", "windows-1251", "ISO-8859-1", etc.
     */
    val encoding: String = "auto",
    /** How fast lines go out; a bouncer's are never paced. */
    val sendPace: SendPace = SendPace.USUAL,
    /** True when connecting through a bouncer (ZNC, soju, etc). */
    val isBouncer: Boolean = false,
    /** The network's NickServ, as it calls it. */
    val nickServ: String = "NickServ",
    /**
     * Optional away message to set at connection time (pre-away).
     * When non-null and the pre-away CAP is negotiated, AWAY is sent before 001
     * so the server marks the user as away from session start.
     */
    val initialAwayMessage: String? = null,
    /** Answer CTCP queries. ACTION and DCC are unaffected: neither sends a reply. */
    val ctcpRepliesEnabled: Boolean = true,
    /** Own CTCP VERSION reply; blank for Heidrun's. */
    val ctcpVersionReply: String = "",
    /** Own CTCP USERINFO and FINGER reply; blank for the real name. */
    val ctcpUserinfoReply: String = "",
    /** The part message for /part without a reason and closing a channel; blank for none. */
    val partMessage: String = "",
    /**
     * TOFU certificate fingerprint (SHA-256, lowercase hex, colon-separated). Only used with
     * [allowInvalidCerts]: the first connect stops before logging in and reports it via
     * [IrcEvent.TlsFingerprintFirstSeen] to be trusted; later connects enforce only the pin
     * and refuse on mismatch ([IrcEvent.TlsFingerprintChanged]).
     * Without invalid certs, normal chain and hostname checks apply and any pin is ignored.
     */
    val tlsTofuFingerprint: String? = null,
    /**
     * Additional accepted TOFU fingerprints. Used for round-robin DNS hosts where the
     * connection lands on a different server (and thus a different cert) each time.
     * The verifier accepts any peer whose fingerprint is either [tlsTofuFingerprint] OR a
     * member of this set. Empty for the common single-server case. Same [allowInvalidCerts]
     * gating as [tlsTofuFingerprint] - dormant when invalid-certs is off.
     */
    val tlsTofuFingerprints: Set<String> = emptySet(),
    /**
     * Certificate identities the user has accepted for this profile after a hostname mismatch,
     * lowercased. The connection proceeds when the peer certificate's identity set is a subset
     * of this one. Only consulted when [allowInvalidCerts] is off.
     */
    val tlsAcceptedIdentities: Set<String> = emptySet(),
    /**
     * Bouncer protocol this profile targets, which sets the SASL authcid and USER syntax in
     * [effectiveAuthIdentity]: NONE direct; SOJU `user/network@clientid`; ZNC
     * `user@clientid/network`; GENERIC `user/network` with no client id. The order matters: the
     * wrong one routes to the wrong upstream or fails authentication.
     */
    val bouncerKind: BouncerKind = BouncerKind.NONE,
    /**
     * For bouncers using a network selector in the username: the upstream network name.
     * Composed into the auth identity per [bouncerKind]'s rules. Use [effectiveAuthIdentity]
     * at every send site rather than concatenating inline.
     */
    val bouncerNetworkName: String? = null,
    /**
     * For bouncers supporting per-client identification (ZNC clientbuffer, soju per-client
     * history): a short identifier for THIS device/client (e.g. "phone", "desktop").
     * Composed into the auth identity per [bouncerKind]'s rules. Leave null when not using
     * per-client buffers, or for bouncers that don't support the concept.
     */
    val bouncerClientId: String? = null,
    /** How ZNC's playback module is used; see [ZncPlayback]. */
    val zncPlayback: ZncPlayback = ZncPlayback.MISSED,
    /** After playing a buffer, ask ZNC to clear it, so it isn't kept on the bouncer. */
    val zncClearAfterPlayback: Boolean = false,
    /** On soju, keep buffer mutes in step with its other clients (soju.im/muted). */
    val sojuShareMutes: Boolean = true,
    /** On soju, keep pinned buffers in step with its other clients (soju.im/pinned). */
    val sojuSharePins: Boolean = true,
    /**
     * When each buffer was last seen, in epoch seconds, keyed by lower-cased buffer name.
     * Saved by the ViewModel between connections, so playback can start where it left off.
     */
    val zncLastSeen: Map<String, Double> = emptyMap(),
    /**
     * How far each buffer had caught up before this connection, in epoch seconds, keyed by
     * lower-cased buffer name: everything the server sent for it until then had arrived, joins
     * and nick changes too, so catching up starts no earlier.
     */
    val caughtUpTo: Map<String, Double> = emptyMap(),
    /**
     * The newest second, epoch seconds, the server had sent lines live in before this connection,
     * and a key for each of them ([liveLineKey]): catching up from it asks from its start and
     * drops these.
     */
    val lastLiveSecond: Long = 0L,
    val lastLiveSecondKeys: Set<String> = emptySet(),
    /**
     * SOCKS proxy to tunnel this connection through. Default [ProxyConfig] has
     * type NONE (direct connection)
     */
    val proxy: fail.terrible.dev.heidrun.connection.ProxyConfig = fail.terrible.dev.heidrun.connection.ProxyConfig(),
    /**
     * Network to bind this connection's socket (and, on the direct path, DNS) to, or null for
     * default routing. Pinning makes a Wi-Fi/cellular handoff drop the socket promptly, and lets
     * the ViewModel match its onLost callback to this connection.
     */
    val pinnedNetwork: android.net.Network? = null
) {
    /** Server type IRC server, the default: treated as a bouncer once its capabilities show one. */
    val detectBouncer: Boolean get() = !isBouncer && bouncerKind != BouncerKind.PLAIN

    /**
     * The authentication identity for this connection, with the bouncer network name and client id
     * added in [bouncerKind]'s syntax. Returned unchanged for NONE, when both fields are blank, or
     * when [base] already contains '/' (hand-assembled). A bare '@' is not treated as
     * hand-assembled, since usernames can be email addresses.
     *
     * SOJU libera/phone -> user/libera@phone; ZNC libera/phone -> user@phone/libera; GENERIC ->
     * user/libera.
     */
    fun effectiveAuthIdentity(base: String): String {
        if (bouncerKind == BouncerKind.NONE) return base

        val net = bouncerNetworkName?.takeIf { it.isNotBlank() }
        val cid = bouncerClientId?.takeIf { it.isNotBlank() }
        if (net == null && cid == null) return base

        // Legacy hand-rolled identity (`/` is the unambiguous bouncer-network separator).
        // Don't double up.
        if (base.contains('/')) return base

        return when (bouncerKind) {
            BouncerKind.NONE, BouncerKind.PLAIN -> base
            BouncerKind.SOJU -> when {
                net != null && cid != null -> "$base/$net@$cid"
                net != null -> "$base/$net"
                cid != null -> "$base@$cid"
                else -> base
            }
            BouncerKind.ZNC -> when {
                net != null && cid != null -> "$base@$cid/$net"
                net != null -> "$base/$net"
                cid != null -> "$base@$cid"
                else -> base
            }
            // Generic bouncers (kiwibnc, pounce single-network, anything not explicitly typed):
            // accept the soju-style `user/network` form. Ignore clientId since the convention
            // varies and we can't safely guess the order.
            BouncerKind.GENERIC -> if (net != null) "$base/$net" else base
        }
    }

    /**
     * The PASS value for this connection. For bouncer profiles with a network name or client id it
     * is `<authcid>:<password>`, with the authcid from [effectiveAuthIdentity]; direct connections
     * pass the password unchanged. Left alone when it already looks hand-assembled (a '/' before
     * the first colon). Null when [password] is blank, so no PASS line is sent.
     */
    fun effectivePassLine(password: String?): String? {
        val pw = password?.takeIf { it.isNotBlank() } ?: return null
        // user:password in PASS is ZNC's convention. soju takes PASS as the password alone and
        // reads user/network@client from USER, and an IRC server gets what was typed.
        if (bouncerKind != BouncerKind.ZNC && bouncerKind != BouncerKind.GENERIC) return pw

        val net = bouncerNetworkName?.takeIf { it.isNotBlank() }
        val cid = bouncerClientId?.takeIf { it.isNotBlank() }
        if (net == null && cid == null) return pw  // nothing to prepend

        // Hand-assembled detection: require a `/` before the first `:`. The `/` is the
        // unambiguous bouncer-network separator (no real IRC username may contain it),
        // so its presence is a strong signal the user typed the full identity themselves.
        // `@` is not used because it's common in passwords.
        val firstColon = pw.indexOf(':')
        if (firstColon > 0 && pw.substring(0, firstColon).contains('/')) return pw

        // Otherwise compose: <effective-authcid>:<password>.
        // Reuses effectiveAuthIdentity so SOJU vs ZNC ordering and clientId handling
        // stay in one place.
        return "${effectiveAuthIdentity(username)}:$pw"
    }
}

/** How the login is composed for a bouncer. PLAIN: an IRC server, never treated as a bouncer, even when it looks like one. */
enum class BouncerKind { NONE, SOJU, ZNC, GENERIC, PLAIN }

/**
 * The network editor's Server type, stored as [NetworkProfile.isBouncer] and [BouncerKind]. DETECT
 * treats the server as a bouncer once its capabilities show ZNC or soju; the others are as named.
 * A network with Bouncer Mode off is DETECT; with it on, its bouncer type (GENERIC or NONE as OTHER).
 */
enum class ServerType(val isBouncer: Boolean, val kind: BouncerKind) {
    DETECT(false, BouncerKind.NONE),
    PLAIN(false, BouncerKind.PLAIN),
    ZNC(true, BouncerKind.ZNC),
    SOJU(true, BouncerKind.SOJU),
    OTHER(true, BouncerKind.GENERIC);

    companion object {
        fun of(isBouncer: Boolean, kind: BouncerKind): ServerType = when {
            isBouncer && kind == BouncerKind.ZNC -> ZNC
            isBouncer && kind == BouncerKind.SOJU -> SOJU
            isBouncer -> OTHER
            kind == BouncerKind.PLAIN -> PLAIN
            else -> DETECT
        }
    }
}

/**
 * How a ZNC bouncer's playback module (znc.in/playback) is used. OFF doesn't request the
 * capability, so ZNC replays its buffers its own way. MISSED plays each channel and private
 * buffer from when it was last seen; ALL plays everything ZNC kept.
 */
enum class ZncPlayback { OFF, MISSED, ALL }

/**
 * How ZNC's push module was set up from Heidrun for a network: not at all, loaded for that
 * network alone, or loaded once for the whole ZNC account, which covers all its networks.
 */
enum class ZncPushMode { NONE, NETWORK, USER }

/**
 * Machine-readable cause of a disconnect, so reasons can be translated.
 * [IrcEvent.Disconnected].
 */
enum class DisconnectCode {
    /** No diagnosis available. Consumers fall back to their text heuristics. */
    UNKNOWN,

    /** The user, or the app on the user's behalf, closed the session. */
    USER_QUIT,

    /** Server closed the stream with no diagnosis. */
    EOF,

    /** Server sent ERROR :... immediately before dropping the link. */
    SERVER_ERROR,

    /** Never reached a usable session: the connect attempt itself failed. */
    CONNECT_FAILED,

    /** Host did not resolve, or nothing was listening on the configured port. */
    HOST_UNREACHABLE,

    /** TLS failure a retry will hit again: bad cert, no shared protocol, pin failure. */
    TLS_UNRECOVERABLE,

    /** Presented certificate no longer matches the stored TOFU fingerprint. */
    TLS_FINGERPRINT_CHANGED,

    /** A first connection stopped until the server's certificate fingerprint is trusted. */
    TLS_FINGERPRINT_UNCONFIRMED,

    /** Certificate is valid but was not issued for the host we connected to. */
    TLS_HOSTNAME_MISMATCH,

    /** Registration did not complete within REGISTRATION_TIMEOUT_MS. */
    REGISTRATION_TIMEOUT,

    /** No inbound traffic for PING_TIMEOUT_MS: the link is dead. */
    PING_TIMEOUT,

    /** Socket read timed out after SOCKET_READ_TIMEOUT_MS (Doze/NAT killed it). */
    READ_TIMEOUT,

    /** Peer reset the connection, or the pipe broke mid-stream. */
    CONNECTION_RESET,

    /** Any other mid-stream socket or TLS failure. */
    CONNECTION_ERROR;

    /**
     * Dead-socket class that feeds flap detection. Deliberately excludes
     * [CONNECTION_ERROR]: a generic mid-stream failure is not evidence of an unstable
     * link the way a timeout or reset is, and counting it would pause auto-reconnect
     * on networks that are merely noisy.
     */
    val isDeadSocket: Boolean
        get() = this == PING_TIMEOUT || this == READ_TIMEOUT || this == CONNECTION_RESET

    /** True when we never had a working session, so flap detection must not count it. */
    val isConnectAttemptFailure: Boolean
        get() = this == CONNECT_FAILED || this == HOST_UNREACHABLE || this == TLS_UNRECOVERABLE

    /**
     * True for disconnects the UI renders with error styling rather than a plain status line.
     * [READ_TIMEOUT] stays a plain status line.
     */
    val stylesAsError: Boolean
        get() = isConnectAttemptFailure || this == CONNECTION_ERROR || this == CONNECTION_RESET
}
