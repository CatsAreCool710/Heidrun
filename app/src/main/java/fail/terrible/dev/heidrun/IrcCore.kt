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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ChannelResult
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Socket
import java.security.SecureRandom
import java.time.Instant
import java.util.Locale
import javax.net.ssl.SSLSocket

/** Numerics refusing a PRIVMSG or NOTICE. The refused target is the second parameter. */
private val SEND_REFUSAL_CODES = setOf("401", "403", "404", "407", "477", "486", "489", "492", "531", "716")

/** Numerics answering a channel MODE query the server can't serve, naming the channel. */
private val MODE_QUERY_ERROR_CODES = setOf("401", "403", "442", "476", "479")

/**
 * Errors about a channel, shown as Where channel errors show says: 403 no such channel, 404 can't
 * send to it, 441 they aren't on it, 442 you aren't, 443 they're on it already, 467 its key is
 * set, 482 you aren't its operator. irssi shows these in the channel's window.
 */
internal val CHANNEL_ERROR_CODES = setOf("403", "404", "441", "442", "443", "467", "482")

/** App-provided localized-string lookup: (resId, args) -> formatted string. */
typealias StringLookup = (Int, Array<out Any?>) -> String
/** Quantity-aware lookup, backed by Resources.getQuantityString. */
typealias PluralLookup = (Int, Int, Array<out Any?>) -> String

class IrcClient(val config: IrcConfig) {
    /**
     * Localized string lookup, set by the app layer after construction (backed by
     * Context.getString). Lets the protocol engine emit translated status text without
     * depending on Android. Null only before wiring; tr() falls back to empty then.
     */
    var strings: StringLookup? = null
    /** Resolve a localized string resource with optional format args. */
    internal fun tr(id: Int, vararg args: Any?): String = strings?.invoke(id, args) ?: ""

    /** [tr] for how a command goes, when what was typed doesn't work, telling the app it didn't. */
    internal fun usage(id: Int, vararg args: Any?): String {
        commandEvents.trySend(IrcEvent.CommandProblem)
        return tr(id, *args)
    }

    /**
     * The phone's variables for your own CTCP replies and part messages, such as $model or
     * $battery, by name ([CLIENT_VAR_NAMES]); null where there's no value. Set by the app, which
     * has the Context they need.
     */
    @Volatile var deviceVars: ((String) -> String?)? = null
    /**
     * Quantity lookup, set alongside [strings]. Needed because languages with more
     * than two plural forms cannot be served by gluing a number onto a fixed noun.
     */
    var plurals: PluralLookup? = null
    /** Resolve a localized plural resource for [quantity], with optional format args. */
    internal fun trPlural(id: Int, quantity: Int, vararg args: Any?): String =
        plurals?.invoke(id, quantity, args) ?: ""
    /**
     * Raw protocol logging. Off by default and flipped at runtime by the user, so the
     * hot path costs one volatile read per line when it is off.
     */
    @Volatile var rawLogEnabled = false

    /** Try to switch back to the configured nick after registering on a fallback. Applied live. */
    @Volatile var nickRegainEnabled = false

    /** The nick being regained, while it is; a 435 clears it, which stops the regaining. */
    @Volatile internal var regainingNick: String? = null

    /** Told when whoever has [regainingNick] quits or changes nick, so it's asked for at once. */
    internal val nickFreed = Channel<Unit>(Channel.CONFLATED)

    /** How long regaining waits between tries; shorter in tests. */
    internal var nickRetryMs = ConnectionConstants.NICK_RECLAIM_RETRY_INTERVAL_MS

    /** How long registering may take, and the server may be silent, before the connection is given up; shorter in tests. */
    internal var registrationTimeoutMs = ConnectionConstants.REGISTRATION_TIMEOUT_MS
    internal var pingTimeoutMs = ConnectionConstants.PING_TIMEOUT_MS
    /** When set, the time between pings and before the first; for tests. */
    internal var pingIntervalForTestMs: Long? = null
    /** The notify list's ISON interval in a test; a minute otherwise. */
    internal var isonIntervalForTestMs: Long? = null

    /** Latched when the server refuses nick changes outright (Ergo strict nick-reservation). */
    @Volatile internal var nickChangeRefused = false
    /** The account you're logged in to on this connection, from 900; null until then, and after 901. */
    @Volatile internal var ownAccount: String? = null
    /** A channel MODE query on the wire, and whether the UI sent it. */
    private class ModeQuery(val chanFold: String, val silent: Boolean)

    /** Channel MODE queries in write order. A reply ends the oldest query for its channel. Guarded by itself. */
    private val modeQueries = ArrayDeque<ModeQuery>()

    /** Casefolded channel whose 324 was the last line read, while its 329 may still follow. Read loop only. */
    private var modeReplyOpen: String? = null

    /**
     * Ask for [channel]'s modes for the UI, in the background lane. The reply (324 and 329) updates
     * state without being printed.
     */
    suspend fun querySilentModes(channel: String) {
        enqueue(OutboundUnit(listOf("MODE $channel"), background = true, silentModeQuery = true))
    }

    /** Records a channel MODE query about to be written, so its reply can be told apart. */
    private fun noteModeQuery(line: String, silent: Boolean) {
        val start = if (line.startsWith("@")) line.indexOf(' ') + 1 else 0
        if (!line.regionMatches(start, "MODE ", 0, 5, ignoreCase = true)) return
        val words = line.split(' ').filter { it.isNotEmpty() }
        val parts = if (words.firstOrNull()?.startsWith("@") == true) words.drop(1) else words
        if (parts.size != 2 || !parts[0].equals("MODE", ignoreCase = true) || !isChannelName(parts[1])) return
        synchronized(modeQueries) {
            if (modeQueries.size >= MAX_PENDING_MODE_QUERIES) modeQueries.removeFirst()
            modeQueries.addLast(ModeQuery(casefold(parts[1]), silent))
        }
    }

    /** True when the 324 or 329 for [channel] answers a query the UI sent. */
    internal fun isSilentModeReply(channel: String): Boolean = synchronized(modeQueries) {
        val fold = casefold(channel)
        modeQueries.firstOrNull { it.chanFold == fold }?.silent == true
    }

    /** Ends the oldest query for the casefolded channel [fold]. */
    private fun finishModeQuery(fold: String) = synchronized(modeQueries) {
        val idx = modeQueries.indexOfFirst { it.chanFold == fold }
        if (idx >= 0) modeQueries.removeAt(idx)
    }

    /**
     * Ends a MODE reply the server finished without a 329: a 324 is followed by its 329 or by
     * nothing of the reply at all, so any other line after a 324 ends that query.
     */
    private fun closeModeReplyBefore(msg: IrcMessage) {
        val open = modeReplyOpen ?: return
        if (msg.command == "PING" || msg.command == "PONG") return
        if (msg.command == "329" && msg.allParams.getOrNull(1)?.let { casefold(it) } == open) return
        finishModeQuery(open)
        modeReplyOpen = null
    }

    /** Keys sent with outgoing JOINs, by casefolded channel, until the server confirms the join. */
    internal val joinKeys = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Channels an outgoing JOIN asked for, by casefolded name, until the server confirms the join. */
    internal val joinsSent: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Records each channel in an outgoing `JOIN <chans> [<keys>]` in [joinsSent], and the key for
     * each keyed one.
     */
    private fun rememberJoinKeys(line: String) {
        if (!line.startsWith("JOIN ", ignoreCase = true)) return
        val args = line.substring(5).trim().split(' ').filter { it.isNotEmpty() }
        val chans = args.getOrNull(0)?.split(',') ?: return
        chans.filter { it.isNotBlank() }.forEach { joinsSent += casefold(it.trim()) }
        val keys = args.getOrNull(1)?.split(',') ?: return
        chans.forEachIndexed { i, chan ->
            val key = keys.getOrNull(i)?.trim()
            if (chan.isNotBlank() && !key.isNullOrEmpty()) joinKeys[casefold(chan.trim())] = key
        }
    }

    /** One WHO on the wire. [buffer] is where replies are printed; null for the client's own queries. */
    internal class WhoRequest(val maskFold: String, val buffer: String?, val forChannel: Boolean)

    /** WHO requests in the order they were written, so replies can be matched to them. Guarded by itself. */
    private val whoRequests = ArrayDeque<WhoRequest>()

    /** A WHO for [mask] whose replies print in [buffer], or are handled silently with null. */
    internal fun whoFor(mask: String, buffer: String?) = WhoRequest(casefold(mask), buffer, isChannelName(mask))

    /** Records a WHO about to be written. */
    private fun trackWho(req: WhoRequest) {
        synchronized(whoRequests) {
            if (whoRequests.size >= MAX_PENDING_WHO) whoRequests.removeFirst()
            whoRequests.addLast(req)
        }
    }

    /**
     * The WHO a 352/354 reply belongs to: the oldest outstanding one that could have produced it.
     * A WHO for a channel only answers with that [channel]; any other WHO can name any channel.
     */
    internal fun currentWho(channel: String? = null): WhoRequest? = synchronized(whoRequests) {
        val fold = channel?.let { casefold(it) }
        whoRequests.firstOrNull { fold == null || !it.forChannel || it.maskFold == fold }
    }

    /** Completes the WHO for [mask], also dropping any earlier request the server never ended. */
    internal fun finishWho(mask: String): WhoRequest? = synchronized(whoRequests) {
        val idx = whoRequests.indexOfFirst { it.maskFold == casefold(mask) }
        if (idx < 0) return@synchronized whoRequests.removeFirstOrNull()
        repeat(idx) { whoRequests.removeFirst() }
        whoRequests.removeFirst()
    }

    private val parser = IrcParser()
    /**
     * One unit of outbound traffic, written back to back with nothing interleaved. A multiline
     * BATCH is one unit, since any other command inside it makes the server fail the batch. [paced]
     * false skips the flood delay, as for multiline batches, which servers exempt from their own
     * flood penalty.
     */
    private data class OutboundUnit(
        val lines: List<String>,
        val paced: Boolean = true,
        /** Sent only when nothing the user typed is waiting: automatic queries and refreshes. */
        val background: Boolean = false,
        /**
         * Said for the user rather than by them, by a script or an announcement: after what they
         * type, before the background queries. See [AutomaticSend].
         */
        val automatic: Boolean = false,
        /** A MODE query the UI makes, whose reply isn't printed. */
        val silentModeQuery: Boolean = false,
        /** The WHO these lines send, recorded as they are written. */
        val who: WhoRequest? = null,
        /** Messages these lines send that the server will echo, recorded as they are written. */
        val sends: List<SendTrack> = emptyList(),
        /** Called just before the lines are written, after any wait for their turn. */
        val onWrite: (() -> Unit)? = null,
    )

    /** Writes a line at once, ahead of the queue, while connected; for the QUIT. See [disconnect]. */
    @Volatile private var writeNow: (suspend (String) -> Unit)? = null

    /** Where the QUIT is written from, so a write stuck on a dead socket can be left behind. */
    private val quitScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Outbound queue for what the user sends, and everything else not marked background. */
    private val outbound = Channel<OutboundUnit>(capacity = 300)

    /** Outbound queue for what scripts and announcements say; drained when [outbound] is empty. */
    private val outboundAutomatic = Channel<OutboundUnit>(capacity = 300)

    /** Outbound queue for automatic queries; drained only when the other two are empty. */
    private val outboundBackground = Channel<OutboundUnit>(capacity = 300)

    /**
     * The writer's flood pacing, replayed as typed lines are queued, so a send can tell when it goes
     * out. Background units are left out: they wait for typed lines, not the other way round. On
     * the writer's clock, which only goes forward: by the phone's own, setting it back held off
     * typing notifications and overstated a paste's time until it caught up.
     */
    private val queuedPaceLock = Any()
    private var queuedFloodClock = 0L
    @Volatile private var queuedDueAtMs = 0L

    private fun noteQueued(unit: OutboundUnit) {
        if (unit.background || unit.automatic) return
        val now = monotonicMs()
        synchronized(queuedPaceLock) {
            if (!registered || unpaced) {
                queuedDueAtMs = maxOf(queuedDueAtMs, now)
                return
            }
            if (queuedFloodClock < now) queuedFloodClock = now
            queuedFloodClock += if (unit.paced) {
                floodPenaltyMs * unit.lines.size + unit.lines.sumOf { it.length } * floodPerCharMs
            } else {
                floodPenaltyMs
            }
            val earliest = if (unit.paced) queuedFloodClock - floodBurstMs else now
            queuedDueAtMs = maxOf(queuedDueAtMs, now, earliest)
        }
    }

    /**
     * How long until the last queued typed line is written, as flood pacing holds it back. A line
     * queued just before this call goes out about this far from now.
     */
    fun sendBacklogMs(): Long = (queuedDueAtMs - monotonicMs()).coerceAtLeast(0L)

    /**
     * How long typed lines of [lineLengths] characters would take to go out from now under flood
     * pacing, after anything already queued. Zero where pacing is off.
     */
    fun pacedSendEstimateMs(lineLengths: List<Int>): Long {
        if (!registered || unpaced) return 0L
        val now = monotonicMs()
        synchronized(queuedPaceLock) {
            var clock = maxOf(queuedFloodClock, now)
            for (len in lineLengths) clock += floodPenaltyMs + len * floodPerCharMs
            return (clock - floodBurstMs - now).coerceAtLeast(0L)
        }
    }

    /**
     * Marks the sends made in a coroutine as automatic, said for the user by a script or an
     * announcement rather than typed: they go after what the user types, as WeeChat's queues
     * do, so a busy script never holds up a reply.
     */
    class AutomaticSend : kotlin.coroutines.AbstractCoroutineContextElement(AutomaticSend) {
        companion object Key : kotlin.coroutines.CoroutineContext.Key<AutomaticSend>
    }

    // Outbound flood pacing (applied in the writer loop). IRC servers charge a per-line penalty of
    // roughly 2s + length/120s and cut you for "excess flood" once you get ~10s ahead of real time.
    // As the network's Sending pace says: by default 2.2 s a line plus about 8 ms a character
    // (length/120 s), up to 8 s ahead of real time.
    private val floodPenaltyMs get() = config.sendPace.penaltyMs      // base cost charged per outbound line
    private val floodPerCharMs get() = config.sendPace.perCharMs      // plus about its length
    private val floodBurstMs get() = config.sendPace.burstMs          // how far ahead we may burst before pacing

    /** No pacing: a bouncer paces for us, soju says it does (SAFERATE), or the pace is Off. */
    private val unpaced get() = isBouncer || safeRate || config.sendPace == SendPace.OFF
    private val rng = SecureRandom()

    /**
     * End-to-end encryption codec, set by the ViewModel: encrypts outgoing PRIVMSG/NOTICE/ACTION
     * text per target and decrypts incoming text. Null when no keys are configured on this network.
     */
    @Volatile var e2eCodec: fail.terrible.dev.heidrun.crypto.E2eCodec? = null

    /** Off-the-Record for this network's private conversations; kept by the ViewModel across reconnects. */
    @Volatile var otr: fail.terrible.dev.heidrun.crypto.OtrBridge? = null

    /**
     * Logs in again with [sasl] on a registered connection, as /sasl does. False when the server
     * didn't give us SASL or a login is already under way.
     */
    suspend fun reauthenticate(sasl: SaslConfig.Enabled): Boolean {
        if (!registered) return false
        val actions = sessionRef?.startReauth(sasl) ?: return false
        for (a in actions) when (a) {
            is IrcAction.Send -> sendRaw(a.line)
            is IrcAction.EmitStatus -> commandEvents.send(IrcEvent.Status(a.text))
            is IrcAction.EmitError -> commandEvents.send(IrcEvent.Error(a.text))
            else -> {}
        }
        return true
    }

    /** True while an OTR conversation with [target] is on or waiting to be ended. */
    internal fun otrActive(target: String): Boolean =
        !isChannelName(target) &&
            (otr?.state(target) ?: fail.terrible.dev.heidrun.crypto.OtrBridge.State.PLAINTEXT) != fail.terrible.dev.heidrun.crypto.OtrBridge.State.PLAINTEXT
    /**
     * True when a plain send to [target] is refused, as [privmsg] refuses it: an OTR conversation
     * with it has ended. It says so itself; nothing is shown as sent.
     */
    internal fun sendRefused(target: String): Boolean =
        !isChannelName(target) && otr?.state(target) == fail.terrible.dev.heidrun.crypto.OtrBridge.State.FINISHED

    /**
     * Bytes of text one PRIVMSG or NOTICE to [target] can carry and still reach it whole, once
     * the server adds our prefix: for a key, before it's encrypted. See [lineTextBudget].
     */
    internal fun textByteBudget(target: String): Int =
        lineTextBudget(serverLinelen ?: 512, currentNick, target, e2eCodec?.schemeFor(target))

    companion object {
        /** Pre-allocated CRLF terminator reused on every line send to avoid a ByteArray allocation per write. */
        private val CRLF = "\r\n".toByteArray(Charsets.US_ASCII)

        /**
         * How many open batches to track at once, bounding a server that never closes them.
         * Eviction is by oldest, so tracking keeps working rather than shutting off.
         */
        internal const val MAX_TRACKED_BATCHES = 64
        /** Outstanding WHOIS routes kept before the oldest is dropped. */
        private const val MAX_PENDING_WHOIS = 50
        /** Nicks whose user, host and account are remembered for building bans. */
        private const val MAX_KNOWN_USERS = 4000
        /** Raw lines kept for a debug report. */
        private const val RECENT_RAW_LINES = 300
        /** Outstanding WHO requests kept before the oldest is dropped. */
        private const val MAX_PENDING_WHO = 50
        /** Outstanding channel MODE queries kept before the oldest is dropped. */
        private const val MAX_PENDING_MODE_QUERIES = 64
        /** Sends awaiting their echo before the oldest is dropped; the outbound queue holds 300. */
        private const val MAX_AWAITING_ECHOES = 300
        /** Send ids, unique across connections so a reconnect never reuses one still awaited. */
        private val sendIdCounter = java.util.concurrent.atomic.AtomicLong()

        /**
         * CHATHISTORY selector timestamp format. See [historyTimestamp].
         */
        private val HISTORY_TS_FORMAT: java.time.format.DateTimeFormatter =
            java.time.format.DateTimeFormatter
                .ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
                .withZone(java.time.ZoneOffset.UTC)
    }

    @Volatile private var socket: Socket? = null
    @Volatile private var lastQuitReason: String? = null
    /**
     * Cause that goes with [lastQuitReason]. Set at every site that sets the reason, so
     * the post-loop Disconnected can report why we closed rather than guessing from text.
     */
    @Volatile private var lastQuitCode: DisconnectCode = DisconnectCode.USER_QUIT
    /**
     * Why we closed the socket ourselves without the user asking (ping timeout, registration
     * timeout, a failed write). The read loop then ends with EOF or "Socket closed", which says
     * nothing; this is reported instead.
     */
    @Volatile private var localCloseCause: Pair<String, DisconnectCode>? = null
    private var triedAltNick = false
    /** The last nick sent from the nick-in-use fallback below, before registration. */
    private var lastNickTried: String? = null
    /** A NICK was sent after registration and not yet answered, so a 433 is for it. */
    @Volatile private var nickChangeSent = false
    /** Set once a 432 has made us fall back to [SAFE_NICK_BASE], so retries keep to it. */
    private var usingSafeNick = false
    /** NICKLEN learned from a server cutting a nick we sent, before 005 can say. */
    private var observedNickLen: Int? = null
    // True once 001 (RPL_WELCOME) is received. After registration, 433 during pre-reg
    // IRCd's like Ergo sends the correct nick via 001 after SASL completes, so any
    // queued 433 responses for nicks tried before SASL finished should be ignored.
    @Volatile internal var registered = false

    // Tracks where a WHOIS was invoked from so we can route the numeric replies back
    // to that buffer (instead of always dumping them in the server buffer). Insertion
    // ordered, so [rememberWhoisBuffer] can drop the oldest entry when it fills.
    private val pendingWhoisBufferByNick = LinkedHashMap<String, String>()

    /**
     * Route the replies of a WHOIS for [fold] back to [buffer]. Removed when the reply ends (318,
     * 401, 406); at the cap the oldest entry is evicted.
     */
    internal fun rememberWhoisBuffer(fold: String, buffer: String) = synchronized(pendingWhoisBufferByNick) {
        // Re-inserted so a repeat WHOIS counts as the newest entry.
        pendingWhoisBufferByNick.remove(fold)
        if (pendingWhoisBufferByNick.size >= MAX_PENDING_WHOIS) {
            pendingWhoisBufferByNick.remove(pendingWhoisBufferByNick.keys.first())
        }
        pendingWhoisBufferByNick[fold] = buffer
    }

    @Volatile internal var currentNick: String = config.nick

    // Lag measurement (client PING -> server PONG RTT), on a clock that only goes forward, so
    // setting the phone's clock isn't taken for lag. The regular ping and one asked for now each
    // keep their own, so neither's answer is lost to the other.
    private class LagPing(val token: String, val sentAtMs: Long)
    @Volatile private var regularLagPing: LagPing? = null
    @Volatile private var askedLagPing: LagPing? = null
    @Volatile private var lastLagMs: Long? = null

    // Time of the last line received from the server, of ANY kind.
    // The stall detector keys off this rather than off our lag-ping token being echoed,
    // because older RFC-1459 daemons reply to a client PING without mirroring the token
    // On a clock that only goes forward and stops while the phone sleeps, as the wait between
    // pings does: by the phone's own clock, setting it forward, or a long sleep, made a quiet
    // but healthy connection look dead.
    @Volatile private var lastInboundAtMs: Long = 0L

    // ISUPPORT-derived server features (defaults are RFC1459-ish)
    @Volatile internal var chantypes: String = DEFAULT_CHANTYPES
    @Volatile internal var caseMapping: String = "rfc1459"
    @Volatile internal var statusMsg: String? = null
    @Volatile internal var chanModes: String? = null
    @Volatile internal var prefixModes: String = "qaohv"
    @Volatile internal var prefixSymbols: String = "~&@%+"
    @Volatile internal var prefixModeToSymbol: Map<Char, Char> = mapOf(
        'q' to '~', 'a' to '&', 'o' to '@', 'h' to '%', 'v' to '+'
    )
    /** True when the server advertises WHOX in ISUPPORT (005). */
    @Volatile internal var whoxSupported: Boolean = false
    /** WALLCHOPS in 005: ircu and the servers that came from it (Nefarious, snircd). */
    @Volatile internal var wallchops: Boolean = false

    /**
     * ELIST=<chars> from ISUPPORT (005): which server-side LIST search extensions the server
     * supports. Each letter is a capability, most relevantly 'U' (filter by user count, e.g.
     * "LIST >50"), plus C/N/T/M (creation time / non-match mask / topic age / mask). Null until
     * 005 is seen. Stored uppercase. Used so the channel-list UI only offers server-side
     * filtering the server can actually honour, instead of having it silently ignored.
     */
    @Volatile internal var elistTokens: String? = null

    /**
     * MONITOR=<n> from ISUPPORT (005): maximum entries the server allows in this client's
     * watch list. Int.MAX_VALUE means "advertised with no value" = no limit. -1 (the
     * pre-005 default) means MONITOR support hasn't been confirmed. The /monitor dispatcher
     * uses this to surface a clear message in the server buffer when MONITOR is unsupported.
     */
    @Volatile internal var monitorLimit: Int = -1

    /**
     * Set when push was just registered on a server with draft/persistence: the next PERSISTENCE
     * STATUS says whether pushes can come at all (Ergo only pushes while always-on).
     */
    @Volatile internal var persistenceHintPending = false

    /** Most targets one PRIVMSG may name, from TARGMAX (or the older MAXTARGETS); no limit if unsaid. */
    @Volatile internal var privmsgTargetMax: Int = Int.MAX_VALUE

    /** PROTOCTL NAMESX/UHNAMES has been sent on this connection. */
    internal val protoctlAsked: MutableSet<String> = java.util.Collections.synchronizedSet(mutableSetOf())

    /** SILENCE=<n> from ISUPPORT, server-side ignore; -1 when not offered. */
    @Volatile internal var silenceLimit: Int = -1
    /** Masks the ignore list wants silenced, by lower case, and those the server has. Guarded by notifyLock. */
    internal val silenceWanted = LinkedHashMap<String, String>()
    internal val silenceSent = LinkedHashMap<String, String>()
    @Volatile internal var silenceGiven = false

    /** WATCH=<n> from ISUPPORT, the older notify list of UnrealIRCd and others; -1 when not offered. */
    @Volatile internal var watchLimit: Int = -1

    // The notify list, watched by MONITOR, WATCH or ISON polls (see IrcNotify.kt). Guarded by notifyLock.
    internal val notifyLock = Any()
    /** Watched nicks as given, by casefold. */
    internal val notifyWatched = LinkedHashMap<String, String>()
    /** Removed before the list was handed over, by casefold, so the saved list doesn't bring them back. */
    internal val notifyRemovedEarly = HashSet<String>()
    /** The ViewModel has handed over this connection's list. */
    @Volatile internal var notifyListGiven = false
    /** The list has gone to the server by its method. */
    @Volatile internal var notifyStarted = false
    /** The MOTD has ended, so every ISUPPORT line is in and the method is known. */
    @Volatile internal var notifyMotdDone = false
    /** ISON replies still due for the poll in flight, and the nicks they've named online so far. */
    internal var isonPending = 0
    /** A poll was asked for while one was in flight. */
    internal var isonAgain = false
    /** Who each ISON reply still due is for, in order: true for the poll, false for /ison typed. */
    internal val isonOwners = ArrayDeque<Boolean>()
    internal val isonSeen = HashSet<String>()
    /** Each watched nick's state at the last poll, by casefold: true online, false offline. */
    internal val isonOnline = HashMap<String, Boolean>()
    /** Asks the ISON poller to poll now rather than at its next turn. */
    internal val isonKick = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)

    /**
     * CLIENTTAGDENY from ISUPPORT: client-only tags this server won't relay. Null = no restriction.
     * Comma-separated; "*" denies all, "-name" re-allows one. Interpreted by [clientTagAllowed].
     */
    @Volatile internal var clientTagDeny: String? = null

    /**
     * soju.im/FILEHOST (or draft/FILEHOST) from ISUPPORT: HTTP endpoint for file
     * uploads, advertised by soju, Ergo (additional-isupport), and standalone
     * filehost servers. Null when the server offers none.
     */
    @Volatile internal var filehostUrl: String? = null

    /** ICON / draft/ICON ISUPPORT token: server-supplied icon URL. Null = none. */
    @Volatile internal var networkIconUrl: String? = null

    /** BOT ISUPPORT token: the user-mode letter that flags a bot (e.g. 'B'). Null = unset. */
    @Volatile internal var botModeChar: Char? = null

    /** Your own user modes as the server last said, their letters in order, "iwx"; empty for none. */
    @Volatile internal var userModes: String = ""

    /** BOUNCER_NETID ISUPPORT token: the soju network this connection is bound to. Null = unbound. */
    @Volatile internal var bouncerNetId: String? = null

    /**
     * soju.im/SAFERATE ISUPPORT token: the server delays a fast client rather than disconnecting
     * it, so our own flood pacing is off.
     */
    @Volatile internal var safeRate: Boolean = false

    /** What we last saw of a nick: ident, host and services account. */
    private data class KnownUser(val user: String? = null, val host: String? = null, val account: String? = null)

    /**
     * Last known user, host and account per casefolded nick, from message prefixes, WHO replies,
     * CHGHOST and account tags, so a ban can be built without a WHOIS. Least recently used entries
     * are dropped past [MAX_KNOWN_USERS].
     */
    private val knownUsers = object : LinkedHashMap<String, KnownUser>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, KnownUser>?) =
            size > MAX_KNOWN_USERS
    }

    /** Record what we know of [nick]. Null leaves a field unchanged; an [account] of "*" or "0" clears it. */
    internal fun noteUser(nick: String, user: String? = null, host: String? = null, account: String? = null) {
        if (nick.isBlank()) return
        val key = casefold(nick)
        synchronized(knownUsers) {
            val old = knownUsers[key] ?: KnownUser()
            knownUsers[key] = KnownUser(
                user = user?.takeIf { it.isNotBlank() } ?: old.user,
                host = host?.takeIf { it.isNotBlank() } ?: old.host,
                account = if (account == null) old.account else account.takeIf { it.isNotBlank() && it != "*" && it != "0" },
            )
        }
    }

    private fun knownUser(nick: String): KnownUser? = synchronized(knownUsers) { knownUsers[casefold(nick)] }

    /** The services account [nick] was last seen logged in to, or null when unknown or none. */
    fun accountOf(nick: String): String? = knownUser(nick)?.account

    /** The last seen `user@host` of [nick], or null when either part is unknown. */
    fun userHostOf(nick: String): String? {
        val k = knownUser(nick) ?: return null
        val user = k.user ?: return null
        val host = k.host ?: return null
        return "$user@$host"
    }

    /**
     * Asked before answering a CTCP request; true leaves it unanswered. Given the sender's nick
     * and `user@host` when known.
     */
    @Volatile var ctcpIgnored: ((nick: String, userHost: String?) -> Boolean)? = null
    /** Whether private messages from this sender are ignored: Off-the-Record doesn't answer them. */
    @Volatile var otrIgnored: ((nick: String, userHost: String?) -> Boolean)? = null

    /**
     * Given the server-time of each line the server sends live, of any kind and whether it's
     * shown or not, so catching up next time starts after it. Not for replayed lines: those
     * are one buffer's, and say nothing of the others.
     */
    @Volatile var onLiveServerTime: ((Long) -> Unit)? = null

    /**
     * Called with the newest second the server sent live lines in, epoch seconds, and a key for
     * each line in it, of any kind, shown or not: saved, so catching up can ask again from that
     * second's start and drop these. See [liveLineKey].
     */
    @Volatile var onLiveSecond: ((Long, Set<String>) -> Unit)? = null

    /** The newest second lines were sent live in, and their keys. */
    private var liveSecond = 0L
    /** Targets whose catch-up asked from the start of the saved second, until its reply ends. */
    private val overlapTargets: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val liveSecondKeys = LinkedHashSet<String>()

    /** Called once ZNC has played every buffer, so they're caught up to the live conversation. */
    @Volatile var onPlaybackDone: (() -> Unit)? = null

    /** Record the sender of [msg] from its `nick!user@host` prefix and account tag; a NICK carries over. */
    private fun noteSender(msg: IrcMessage) {
        val prefix = msg.prefix ?: return
        val bang = prefix.indexOf('!')
        val at = prefix.indexOf('@', bang + 1)
        if (bang <= 0 || at <= bang + 1 || at >= prefix.length - 1) return
        val nick = prefix.substring(0, bang)
        val user = prefix.substring(bang + 1, at)
        val host = prefix.substring(at + 1)
        // A replayed line is history: its address and account are from then, and would replace
        // the ones they have now, which a ban is made from.
        if (isReplayedLine(msg.tags)) return
        // Lines in a batch may be history, which says nothing of now.
        val live = "batch" !in msg.tags
        // With account tags on, a line without one is from someone logged out.
        val account = msg.tags["account"] ?: if (live && hasCap("account-tag")) "*" else null
        if (msg.command == "QUIT" && live) {
            // Whoever takes the nick next isn't them.
            synchronized(knownUsers) { knownUsers.remove(casefold(nick)) }
            return
        }
        noteUser(nick, user, host, account)
        if (msg.command == "NICK") {
            val newNick = msg.params.getOrNull(0) ?: msg.trailing
            if (!newNick.isNullOrBlank()) {
                val known = knownUser(nick)
                noteUser(newNick, user, host, known?.account ?: "*")
            }
        }
    }

    /**
     * The account ban for [account] in the server's syntax (account-extban): EXTBAN prefix plus
     * the ACCOUNTEXTBAN name, as in `$R:bob` or `~account:bob`. Without ACCOUNTEXTBAN, the `a`
     * extban when EXTBAN lists it, else the common `$a:` form. InspIRCd 3 has no ACCOUNTEXTBAN
     * either: its account extban is `R`, and its `a` is a mask and real name.
     */
    private fun accountBanMask(account: String): String {
        val prefix = extbanPrefix
        val name = accountExtban
        return when {
            prefix != null && name != null -> "$prefix$name:$account"
            prefix == "" && extbanTypes?.contains('R') == true -> "R:$account"
            prefix != null && extbanTypes?.contains('a') == true -> "${prefix}a:$account"
            else -> "\$a:$account"
        }
    }

    /** EXTBAN prefix (e.g. "~", or "" for no prefix). Null when the server has no EXTBAN token. */
    @Volatile internal var extbanPrefix: String? = null
    /** EXTBAN type letters. Null when unsupported. */
    @Volatile internal var extbanTypes: String? = null
    /** draft/account-extban letter (from ACCOUNTEXTBAN=<name>,<letter>). Null when unsupported. */
    @Volatile internal var accountExtban: String? = null

    /** CHATHISTORY ISUPPORT token: max messages the server returns per request. 0 = unset. */
    @Volatile internal var chatHistoryLimit: Int = 0

    /** Set when this network's own certificate couldn't be made or read, so none was presented. */
    @Volatile internal var netCertUnavailable = false

    /** Set when this connection created the network's certificate, which is announced once. */
    @Volatile internal var netCertCreated = false

    /** UTF8ONLY ISUPPORT token: the server only accepts UTF-8. */
    @Volatile internal var utf8OnlyServer: Boolean = false

    /**
     * VAPID ISUPPORT token (draft/webpush): the server's application-server public key,
     * URL-safe base64 of an uncompressed P-256 point. Handed to the UnifiedPush
     * distributor so it can reject push messages that are not signed by this server.
     * Null when the server offers no VAPID key.
     */
    @Volatile internal var vapidPublicKey: String? = null

    /**
     * Set when this 005 line introduced a VAPID key, so the event can be emitted after the
     * whole line is parsed rather than mid-token.
     */
    internal var vapidBecameReady: Boolean = false

    /**
     * MSGREFTYPES ISUPPORT token: the message-reference types the server accepts in
     * CHATHISTORY selectors (e.g. "timestamp", "msgid"). Empty = token absent, in which
     * case both are assumed per the spec default.
     */
    @Volatile internal var msgRefTypes: List<String> = emptyList()

    /**
     * The selector type used by the most recent CHATHISTORY request.
     *
     * A server that rejects one with INVALID_MSGREFTYPE is telling us it does not accept
     * that type, so it is dropped and the next request falls to the other.
     */
    @Volatile internal var lastHistoryRefType: String? = null

    /**
     * Reference types the server has rejected with INVALID_MSGREFTYPE.
     *
     * Held apart from [msgRefTypes], where an empty list is the sentinel for "the token was
     * absent, assume both are accepted": removing the last entry there would read as a
     * server that never restricted anything.
     */
    @Volatile internal var refusedRefTypes: Set<String> = emptySet()

    /** Max messages per CHATHISTORY request: the ISUPPORT token, else the capability's value. 0 = unknown. */
    private fun historyPageLimit(): Int {
        if (chatHistoryLimit > 0) return chatHistoryLimit
        val fromCap = capValue("draft/chathistory")
        return fromCap?.trim()?.toIntOrNull()?.takeIf { it > 0 } ?: 0
    }

    /** Clamp a desired CHATHISTORY count to the server's advertised limit, if any. */
    internal fun clampHistoryLimit(requested: Int): Int {
        val max = historyPageLimit()
        return if (max in 1 until requested) max else requested
    }

    /** True when timestamp= selectors are usable (token absent means "assume yes"). */
    private fun historyTimestampOk(): Boolean =
        "timestamp" !in refusedRefTypes && (msgRefTypes.isEmpty() || "timestamp" in msgRefTypes)

    /** True when msgid= selectors are usable (token absent means "assume yes"). */
    private fun historyMsgidOk(): Boolean =
        "msgid" !in refusedRefTypes && (msgRefTypes.isEmpty() || "msgid" in msgRefTypes)

    /**
     * Whether a CHATHISTORY selector on this server may carry a timestamp. False means an
     * anchor must be a message the server itself sent, since only those have a msgid.
     */
    fun acceptsHistoryTimestamps(): Boolean = historyTimestampOk()

    /**
     * Format [instant] as a CHATHISTORY timestamp: `YYYY-MM-DDThh:mm:ss.sssZ` with the milliseconds
     * always present, which `Instant.toString()` drops when they are zero.
     */
    internal fun historyTimestamp(instant: java.time.Instant): String =
        HISTORY_TS_FORMAT.format(instant)

    /** Lower bound for a CHATHISTORY range that means "everything the server holds". */
    private fun historyEpochTimestamp(): String = historyTimestamp(java.time.Instant.EPOCH)

    /**
     * Server-advertised length limits from ISUPPORT (TOPICLEN, KICKLEN, AWAYLEN,
     * QUITLEN, NICKLEN, MAXNICKLEN, CHANNELLEN, NAMELEN). Absent key = no known limit.
     */
    internal val lengthLimits = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** The advertised limit for [key] (uppercased ISUPPORT token), or 0 when unset. */
    fun isupportLengthLimit(key: String): Int = lengthLimits[key.uppercase()] ?: 0

    /**
     * Truncate free-text command payloads (topic, away, quit, kick reasons) to the
     * server's advertised limit so the local view matches what the server will store,
     * instead of letting the server silently cut it. A no-op when the limit is unset.
     * Servers count the limit in bytes, and most cut wherever it falls, even inside a
     * character; this keeps whole characters, counted in UTF-8, which a legacy encoding
     * never takes more bytes for.
     */
    internal fun clampLen(text: String, key: String): String {
        val lim = lengthLimits[key] ?: 0
        if (lim <= 0) return text
        var bytes = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            bytes += when {
                cp < 0x80 -> 1
                cp < 0x800 -> 2
                cp < 0x10000 -> 3
                else -> 4
            }
            if (bytes > lim) return text.substring(0, i)
            i += Character.charCount(cp)
        }
        return text
    }

    /**
     * ISUPPORT MODES: how many modes with a parameter one MODE may set; 0 for no limit, as MODES
     * without a value says. 3 until the server says, as modern.ircdocs.horse asks.
     */
    @Volatile internal var modesPerLine = 3

    /** KNOCK ISUPPORT token: server supports the KNOCK command for invite-only channels. */
    @Volatile internal var knockSupported = false

    /**
     * CHANLIMIT ISUPPORT token: max channels joinable per channel-type prefix
     * (e.g. "#:20"). Keyed by prefix char. Absent = no known limit.
     */
    internal val chanLimits = java.util.concurrent.ConcurrentHashMap<Char, Int>()

    /** Advertised channel-join limit for [chan]'s type prefix, or 0 when unknown. */
    internal fun channelLimitFor(chan: String): Int =
        chan.firstOrNull()?.let { chanLimits[it] } ?: 0

    /**
     * draft/account-registration: account name from the last REGISTER
     * VERIFICATION_REQUIRED response, so a bare `/verify <code>` targets the right
     * account without the user retyping it. Cleared on SUCCESS and per session.
     */
    @Volatile internal var pendingVerifyAccount: String? = null

    /**
     * True if [tag] may be sent as a client-only tag. Pass the bare name ("typing", not "+typing"):
     * the sigil is a marker, not part of the name, and CLIENTTAGDENY spells tags without it.
     *
     * Advisory per the spec, so only consulted for TAGMSG, whose sole tag being stripped leaves an
     * empty message. PRIVMSG keeps its text and is never gated on this.
     */
    /**
     * Whether a reaction gets through this server: message-tags, and CLIENTTAGDENY letting
     * through the react tag and a reply tag to say which message it's on. A server drops a
     * denied tag, and Ergo a TAGMSG left with none, so otherwise a reaction goes nowhere.
     */
    fun reactionsPass(): Boolean =
        hasCap("message-tags") && clientTagAllowed("draft/react") &&
            (clientTagAllowed("draft/reply") || clientTagAllowed("reply"))

    private fun clientTagAllowed(tag: String): Boolean {
        val policy = clientTagDeny ?: return true
        var allowed = true
        for (entry in policy.split(',')) {
            val e = entry.trim()
            if (e.isEmpty()) continue
            when {
                e == "*" -> allowed = false
                e.startsWith("-") -> if (e.drop(1) == tag) allowed = true
                e == tag -> allowed = false
            }
        }
        return allowed
    }
    /**
     * LINELEN from ISUPPORT 005: maximum bytes per IRC line including trailing CRLF.
     * RFC 1459 = 512; Ergo / InspIRCd often advertise 4096.
     * Null until the server sends 005 — callers should treat null as 512.
     */
    @Volatile var serverLinelen: Int? = null
        internal set

    // Track joined channels (original case preserved, keyed by casefold)
    // Written by the read loop, read by slash commands on another thread.
    internal val joinedChannelCases = java.util.concurrent.ConcurrentHashMap<String, String>()

    // Channel for emitting events from commands (merged into events() flow)
    internal val commandEvents = Channel<IrcEvent>(capacity = Channel.UNLIMITED)  // Or adjust capacity

    /**
     * Reference to the active IrcSession so that command handlers (handleSlashCommand, etc.)
     * can query negotiated capabilities without being inside the events() channelFlow scope.
     * Written on the IO thread when the session is created; read from any coroutine.
     */
    @Volatile internal var sessionRef: IrcSession? = null

    /** Returns true if the given IRCv3 capability was successfully negotiated with the server. */
    fun hasCap(cap: String): Boolean = sessionRef?.hasCap(cap) == true

    /** A bouncer, as set for this network or, with the default Server type, IRC server, as detected. */
    val isBouncer: Boolean get() = config.isBouncer || sessionRef?.detectedBouncer != null

    /** The bouncer detected (see IrcSession.detectedBouncer), or null. */
    val detectedBouncer: BouncerKind? get() = sessionRef?.detectedBouncer

    /** True for a PERSISTENCE GET Heidrun sends itself, whose reply only updates the network's state. */
    @Volatile internal var persistenceQuiet = false

    /** The capabilities enabled on this connection, sorted. */
    fun enabledCaps(): List<String> = sessionRef?.enabledCapsList().orEmpty()

    /**
     * The most recent raw lines both ways, as (time, outgoing, line), kept for debug reports.
     * Outgoing lines are stored with passwords already hidden.
     */
    private val recentRaw = ArrayDeque<Triple<Long, Boolean, String>>()

    /** The TLS version and cipher of this connection, "TLSv1.3, TLS_AES_128_GCM_SHA256"; null when plain. */
    @Volatile var tlsSummary: String? = null
        internal set

    /** The server's name and version from its 004 reply, "irc.example.org solanum-1.0". */
    @Volatile var serverVersion: String? = null
        private set

    /** Where /kline and /dline take a time before the mask here: the unit it wants, by [banTimeUnit]. */
    internal val banTimeFirst: String? get() = banTimeUnit(serverVersion?.substringAfter(' '), extbanPrefix, extbanTypes)

    /** Capabilities the server offered, sorted. */
    fun offeredCaps(): List<String> = sessionRef?.offeredCapsList().orEmpty()

    private fun noteRecentRaw(outgoing: Boolean, line: String) {
        if (!outgoing) {
            val words = line.split(' ').let { if (it.firstOrNull()?.startsWith("@") == true) it.drop(1) else it }
            if (words.size > 4 && words[1] == "004") serverVersion = "${words[3]} ${words[4]}"
        }
        synchronized(recentRaw) {
            recentRaw.addLast(Triple(System.currentTimeMillis(), outgoing, line))
            while (recentRaw.size > RECENT_RAW_LINES) recentRaw.removeFirst()
        }
    }

    /** Up to [max] of the most recent raw lines, oldest first, with passwords hidden. */
    fun recentRawLines(max: Int): List<Triple<Long, Boolean, String>> {
        val snapshot = synchronized(recentRaw) { recentRaw.toList() }
        return snapshot.takeLast(max.coerceAtLeast(0)).map { (t, out, line) -> Triple(t, out, if (out) line else redactRawLine(line)) }
    }

    /** Raw value of a capability from CAP LS/NEW (e.g. draft/account-registration flags). */
    fun capValue(cap: String): String? = sessionRef?.capValue(cap)

    /** True if either the graduated or draft chathistory cap is enabled. */
    internal fun hasChathistoryCap(): Boolean = hasCap("draft/chathistory")

    /** True if either the soju.im/read or draft/read-marker cap is enabled. */
    internal fun hasReadMarkerCap(): Boolean = hasCap("draft/read-marker") || hasCap("soju.im/read")

    /**
     * The command that sets a read marker: MARKREAD, or soju's older READ on a server offering
     * only soju.im/read. Both take "<target> timestamp=<ISO8601>". Null without either cap.
     */
    internal fun readMarkerVerb(): String? = when {
        hasCap("draft/read-marker") -> "MARKREAD"
        hasCap("soju.im/read") -> "READ"
        else -> null
    }

    /** True if either the graduated or draft pre-away cap is enabled. */

    /** True if either the graduated or draft standard-replies cap is enabled. */
    @Suppress("unused")
    private fun hasStandardRepliesCap(): Boolean = hasCap("standard-replies")

    /**
     * Generate a unique label for labeled-response correlation.
     * Labels are short alphanumeric strings; we use a simple monotonic counter
     * prefixed with "h" so they're valid as IRC parameter tokens.
     */
    private val labelCounter = java.util.concurrent.atomic.AtomicLong(0)
    // CTCP flood protection: last reply time per nick, so we answer at most once per
    // CTCP_RATE_LIMIT_MS per sender and cannot be flooded into a K-line.
    internal val ctcpLastReplyMs = mutableMapOf<String, Long>()
    internal val CTCP_RATE_LIMIT_MS = 5_000L

    /**
     * Drop reply times that are past the rate-limit window, so a flood from rotating nicks
     * cannot grow the map for the life of the connection.
     */
    internal fun pruneCtcpReplyTimes(now: Long) {
        if (ctcpLastReplyMs.size < 64) return
        ctcpLastReplyMs.entries.removeAll { now - it.value >= CTCP_RATE_LIMIT_MS }
    }

    /** When the latest CTCP replies to anyone went out, for a cap across every nick. */
    private val ctcpRecentReplies = ArrayDeque<Long>()
    private var ctcpFloodNotedAt = 0L
    internal val CTCP_GLOBAL_MAX = 4
    internal val CTCP_GLOBAL_WINDOW_MS = 10_000L

    /**
     * Whether another CTCP reply may go out now, whoever asked, recording it if so. Many nicks
     * asking at once, or a CTCP sent to a channel, could otherwise flood the server for us.
     */
    internal fun takeCtcpReplySlot(now: Long): Boolean {
        while (ctcpRecentReplies.isNotEmpty() && now - ctcpRecentReplies.first() >= CTCP_GLOBAL_WINDOW_MS) {
            ctcpRecentReplies.removeFirst()
        }
        if (ctcpRecentReplies.size >= CTCP_GLOBAL_MAX) return false
        ctcpRecentReplies.addLast(now)
        return true
    }

    /** Whether to say that CTCP replies are being held back: once per window, not per request. */
    internal fun noteCtcpFlood(now: Long): Boolean {
        if (now - ctcpFloodNotedAt < CTCP_GLOBAL_WINDOW_MS) return false
        ctcpFloodNotedAt = now
        return true
    }

    /**
     * MONITOR list entries (732) collected until 733 ends the list, then printed as one line. Reset
     * on each 733.
     */
    internal val monitorListBuffer = mutableListOf<String>()
    /** WATCH S's list (606), gathered until its end (607). */
    internal val watchListBuffer = mutableListOf<String>()
    internal fun nextLabel(): String = "h${labelCounter.incrementAndGet()}"

    /**
     * Build an optional `@label=<id>` tag prefix for use with labeled-response.
     * Returns empty string if the cap is not negotiated (so callers can always
     * prefix their sendRaw calls without an extra hasCap check).
     */
    private fun labelTag(): String = if (hasCap("labeled-response")) "@label=${nextLabel()} " else ""

	/**
	 * STATUSMSG targets (e.g. "@#chan") should be routed to the underlying channel buffer.
	 * See ISUPPORT STATUSMSG.
	 */
	internal fun normalizeMsgTarget(target: String): String {
		val t = target.trim()
		val sm = statusMsg
		return if (sm != null && t.length >= 2 && sm.indexOf(t[0]) >= 0 && chantypes.indexOf(t[1]) >= 0) {
			t.substring(1)
		} else {
			t
		}
	}

    internal fun isChannelName(name: String): Boolean =
        name.isNotEmpty() && chantypes.contains(name[0])

    /**
     * True if [nick] is a bouncer pseudo-user whose messages go to the server buffer instead of a
     * query: any nick starting with `*` (ZNC modules; no real user can hold such a nick) or soju's
     * `BouncerServ`, except on ZNC, where that's a nick anyone on the network can have. Used by
     * both the PRIVMSG and NOTICE handlers: ZNC's `*status` replies by PRIVMSG
     * (CClient::PutStatus), and modules may use either.
     */
    internal fun isBouncerPseudoUser(nick: String): Boolean {
        if (nick.isEmpty()) return false
        if (nick.startsWith("*")) return true
        return nick.equals("BouncerServ", ignoreCase = true) && effectiveBouncer != BouncerKind.ZNC
    }

    /**
     * Mask type for /ban, /kickban and /mute, chosen by a keyword after the nick: HOST `*!*@host`
     * (default), NICK `nick!*@*`, USER `*!user@*`, DOMAIN `*!*@*.domain`, ACCOUNT (the server's
     * account extban, see [accountBanMask]), RAW for a mask typed as-is.
     */
    internal enum class BanMaskType { NICK, USER, HOST, DOMAIN, ACCOUNT, RAW }

    /**
     * Parse an optional mask-type keyword: `n|nick`, `u|user|ident`, `h|host`, `d|domain`,
     * `a|acct|account`. Null when not recognised; callers then use [BanMaskType.HOST].
     */
    internal fun parseMaskType(kw: String?): BanMaskType? = when (kw?.lowercase()) {
        null, "" -> null
        "n", "nick" -> BanMaskType.NICK
        "u", "user", "ident" -> BanMaskType.USER
        "h", "host" -> BanMaskType.HOST
        "d", "domain" -> BanMaskType.DOMAIN
        "a", "acct", "account" -> BanMaskType.ACCOUNT
        else -> null
    }

    /**
     * True if [s] already looks like a ban mask rather than a plain nick: it has a character no
     * nick can, as in `*!*@host`, `bob*`, `$a:bob`, `~account:bob` and `m:bob!*@*`.
     */
    internal fun looksLikeRawMask(s: String): Boolean =
        s.any { it in "!@:*?" } || s.startsWith("$")

    /** A domain mask for [host], by [banDomainHost] on this network. */
    private fun buildDomainMask(host: String): String =
        "*!*@" + banDomainHost(host, listOfNotNull(config.host, serverVersion?.substringBefore(' ')))

    /**
     * A ban waiting for WHOIS to supply the host or account. [quiet] uses +q; [alsoKick] kicks with
     * [kickReason] after the mode; [queuedAtMs] ages out stale entries.
     */
    private data class PendingBan(
        val nick: String,
        val channel: String,
        val type: BanMaskType,
        val quiet: Boolean,
        val alsoKick: Boolean,
        val kickReason: String,
        /** Lifting the ban or mute rather than setting it, as /unban and /unmute do. */
        val remove: Boolean = false,
        val queuedAtMs: Long = System.currentTimeMillis(),
    )

    /**
     * Bans waiting on WHOIS, by casefolded nick; several can queue for one nick and all are applied
     * when the reply arrives. Entries older than [pendingBanTimeoutMs] are dropped, and said so.
     */
    private val pendingBansByNick = mutableMapOf<String, MutableList<PendingBan>>()

    /** Wakes the watchdog in [events] that says which waiting bans got no answer in time. */
    private val pendingBanQueued = Channel<Unit>(Channel.CONFLATED)

    /**
     * Bridge between 311 (RPL_WHOISUSER) and 330 (RPL_WHOISACCOUNT) for ACCOUNT-type
     * pending bans: 311 carries user/host, 330 carries the services account name, and
     * we need both pieces in [completePendingBans] to either build the `$a:account`
     * mask or fall back gracefully. Cleared on 330 or 318.
     */
    private val pendingWhoisHostByNick = mutableMapOf<String, Pair<String, String>>()

    // ── Read-loop state ──────────────────────────────────────────────────
    // State shared by the events() read loop and its dispatch methods. One IrcClient runs one
    // events() call, so this lives as long as the connection.

    /**
     * Channels we've requested CHATHISTORY for in this session, to avoid re-fetching on
     * rejoin. Keyed by [casefold]
     */
    internal val historyRequested = mutableSetOf<String>()

    /**
     * Channels we've explicitly requested NAMES for in this session (soju.im/no-implicit-names
     * / draft/no-implicit-names), to avoid re-fetching on rejoin. Keyed by [casefold].
     */
    internal val namesRequested = mutableSetOf<String>()

    /**
     * A PRIVMSG or NOTICE, or one multiline batch, sent with echo-message and awaiting the
     * server's answer: its echo, a refusal, or another reply.
     */
    internal class SendTrack(
        val id: Long,
        val notice: Boolean,
        /** The target as written. */
        val target: String,
        val targetFold: String,
        /** The text as written, compared formatting- and whitespace-insensitively when there is no label. */
        val text: String,
        val label: String?,
        /** The echo is dropped here: /msg, /notice and CTCP replies, which are printed when sent. */
        val suppress: Boolean,
        val multiline: Boolean,
    ) {
        /** When its lines were written, by the device's clock; 0 until then. */
        @Volatile var writtenAtMs: Long = 0L
    }

    /** Sends awaiting their answer, in write order. Guarded by itself. */
    private val awaitingEchoes = ArrayDeque<SendTrack>()

    /** A track for a message about to be queued, or null without echo-message, when no answer is coming. */
    private fun newSendTrack(
        notice: Boolean,
        target: String,
        text: String,
        label: String?,
        suppress: Boolean = false,
        multiline: Boolean = false,
    ): SendTrack? {
        if (!hasCap("echo-message")) return null
        return SendTrack(sendIdCounter.incrementAndGet(), notice, target, casefold(target), text, label, suppress, multiline)
    }

    /** Records [sends] as written. Called by the writer just before their lines go out. */
    private fun noteSendsWritten(sends: List<SendTrack>) {
        if (sends.isEmpty()) return
        val now = System.currentTimeMillis()
        synchronized(awaitingEchoes) {
            for (s in sends) {
                s.writtenAtMs = now
                if (awaitingEchoes.size >= MAX_AWAITING_ECHOES) awaitingEchoes.removeFirst()
                awaitingEchoes.addLast(s)
            }
        }
    }

    // ── The server's clock ────────────────────────────────────────────────────────────────
    // How far the server's clock is from the device's, so a line stamped a while ago by a slow
    // server isn't taken for a replay. The welcome, PING and PONG say it, as they
    // are never replayed. Behind a bouncer those are the bouncer's own while chat lines carry
    // the network's time, so the echo of a message we sent, stamped by the network and matched
    // to when we wrote it, says it better and is kept once there is one.

    /** The server's clock minus the device's, in ms. */
    @Volatile internal var serverClockOffsetMs: Long = 0L
    @Volatile private var serverClockFromEcho = false
    /** Whether [serverClockOffsetMs] has been learnt on this connection, rather than taken as nought. */
    @Volatile internal var serverClockKnown = false

    /** Now, by the server's clock as far as it's known. */
    internal fun serverNowMs(nowMs: Long = System.currentTimeMillis()): Long = nowMs + serverClockOffsetMs

    /** Notes the server's time on a welcome, PING or PONG outside any batch. */
    private fun noteServerClock(msg: IrcMessage) {
        if (serverClockFromEcho || msg.tags["batch"] != null) return
        if (msg.command != "001" && msg.command != "PING" && msg.command != "PONG") return
        val serverMs = parseServerTimeMs(msg.tags) ?: return
        serverClockOffsetMs = serverMs - System.currentTimeMillis()
        serverClockKnown = true
    }

    /** Notes the network's time on the echo of [send], halfway between writing it and now. */
    private fun noteEchoClock(send: SendTrack, serverMs: Long?) {
        if (serverMs == null || send.writtenAtMs == 0L) return
        val now = System.currentTimeMillis()
        serverClockOffsetMs = serverMs - (send.writtenAtMs + (now - send.writtenAtMs) / 2)
        serverClockFromEcho = true
        serverClockKnown = true
    }

    /** The label of a reply: its own tag, or that of the labeled batch it arrives in. */
    internal fun replyLabel(tags: Map<String, String?>): String? =
        tags["label"]?.takeIf { it.isNotBlank() } ?: tags["batch"]?.let { batchLabels[it] }

    /**
     * True when [echoed] is the server's copy of [sent], which it may have stripped of formatting or
     * trimmed, a multiline message line by line.
     */
    private fun echoTextMatches(sent: String, echoed: String): Boolean =
        sent == echoed || trimmedLines(stripIrcFormatting(sent)) == trimmedLines(stripIrcFormatting(echoed))

    private fun trimmedLines(text: String): List<String> = text.trim().split('\n').map { it.trim() }

    /**
     * Matches an echo of ours to its send: by label where the reply carries one, otherwise the
     * oldest unlabeled send of the same kind to the same target with the same text. The server
     * answers in order, so earlier sends to that target are finished too and reported delivered.
     * Returns the matched send, or null for a message sent from elsewhere.
     */
    internal suspend fun ProducerScope<IrcEvent>.confirmEcho(
        notice: Boolean,
        rawTarget: String,
        text: String,
        label: String?,
        serverTimeMs: Long? = null,
    ): SendTrack? {
        val earlier = ArrayList<Long>()
        val match = synchronized(awaitingEchoes) {
            val idx = if (label != null) {
                awaitingEchoes.indexOfFirst { it.label == label }
            } else {
                val fold = casefold(rawTarget)
                awaitingEchoes.indexOfFirst {
                    it.label == null && it.notice == notice && it.targetFold == fold && echoTextMatches(it.text, text)
                }
            }
            if (idx < 0) return@synchronized null
            val found = awaitingEchoes.removeAt(idx)
            val it = awaitingEchoes.iterator()
            var i = 0
            while (it.hasNext() && i < idx) {
                val s = it.next()
                if (s.targetFold == found.targetFold) {
                    it.remove()
                    if (!s.suppress) earlier += s.id
                }
                i++
            }
            found
        }
        if (earlier.isNotEmpty()) send(IrcEvent.SendResolved(earlier, failed = false))
        if (match != null) noteEchoClock(match, serverTimeMs)
        return match
    }

    /** Removes the send answered by [label], if one is awaiting it. */
    private fun takeSendByLabel(label: String): SendTrack? = synchronized(awaitingEchoes) {
        val idx = awaitingEchoes.indexOfFirst { it.label == label }
        if (idx >= 0) awaitingEchoes.removeAt(idx) else null
    }

    /**
     * The send that a refusal, ACK or FAIL answers: by label where the reply carries one,
     * otherwise the oldest unlabeled send matching [pick]. Removed from the awaiting list.
     */
    internal fun takeAnsweredSend(tags: Map<String, String?>, pick: (SendTrack) -> Boolean): SendTrack? {
        val label = replyLabel(tags)
        if (label != null) return takeSendByLabel(label)
        return synchronized(awaitingEchoes) {
            val idx = awaitingEchoes.indexOfFirst { it.label == null && pick(it) }
            if (idx >= 0) awaitingEchoes.removeAt(idx) else null
        }
    }

    /**
     * Finishes whatever this line answers among outstanding sends, MODE queries and WHOs: the
     * single labeled answer to a send (an ACK, an error, a notice), a refused message, an error
     * for a MODE query, or a server too busy for a command.
     */
    private suspend fun ProducerScope<IrcEvent>.noteQueryAnswer(msg: IrcMessage) {
        val cmd = msg.command
        val numeric = cmd.length == 3 && cmd.all { it.isDigit() }
        // A labeled command gets one answer. Its echo, a batch around several replies and a
        // FAIL for a multiline batch are matched where they are handled; anything else carrying
        // the label is the whole answer.
        val ownLabel = msg.tags["label"]?.takeIf { it.isNotBlank() }
        val ownEcho = (cmd == "PRIVMSG" || cmd == "NOTICE") && nickEquals(msg.prefixNick(), currentNick)
        val batchFail = cmd == "FAIL" && msg.params.firstOrNull().equals("BATCH", ignoreCase = true)
        if (ownLabel != null && cmd != "BATCH" && !ownEcho && !batchFail) {
            val sent = takeSendByLabel(ownLabel)
            if (sent != null) {
                val failed = cmd == "FAIL" || (numeric && cmd[0] in '4'..'5')
                if (!sent.suppress) send(IrcEvent.SendResolved(listOf(sent.id), failed))
                return
            }
        }
        if (!numeric) return
        val subject = msg.params.getOrNull(1)
        if (cmd in MODE_QUERY_ERROR_CODES && subject != null && isChannelName(subject)) {
            finishModeQuery(casefold(subject))
        }
        if (cmd == "263") {
            // RPL_TRYAGAIN: <me> <command> :Please wait. The oldest of that kind is dropped.
            when (val kind = subject?.uppercase(Locale.ROOT)) {
                "MODE" -> synchronized(modeQueries) { modeQueries.removeFirstOrNull() }
                "WHO" -> synchronized(whoRequests) { whoRequests.removeFirstOrNull() }
                "PRIVMSG", "NOTICE" -> {
                    val dropped = takeAnsweredSend(msg.tags) { it.notice == (kind == "NOTICE") }
                    if (dropped != null && !dropped.suppress) send(IrcEvent.SendResolved(listOf(dropped.id), failed = true))
                }
            }
            return
        }
        if (cmd in SEND_REFUSAL_CODES && subject != null) {
            val fold = casefold(subject)
            val refused = takeAnsweredSend(msg.tags) { it.targetFold == fold } ?: return
            if (!refused.suppress) send(IrcEvent.SendResolved(listOf(refused.id), failed = true))
        }
    }

    /**
     * Answer a CTCP request. [payload] is the CTCP body without the \u0001 framing, which is
     * added here so every reply site frames identically.
     */
    internal suspend fun sendCtcpReply(target: String, payload: String) {
        sendNotice(target, "\u0001$payload\u0001", suppressEcho = true)
    }

    /**
     * True when a notice the user typed to [target] can't be sent: Off-the-Record is on for it,
     * and it carries only messages, so a notice would go in the clear there.
     */
    internal fun noticeRefused(target: String): Boolean = otrActive(target)

    /**
     * Send a notice the user typed to [target], encrypted when it has a key: FiSH carries
     * a notice, and one that comes is decrypted as a message is. Its echo is dropped, since the
     * caller printed it. [noticeRefused] is checked first.
     */
    internal suspend fun sendTypedNotice(target: String, text: String) {
        val payload = e2eCodec?.encryptOutgoing(target, text, currentNick) ?: text
        sendNotice(target, payload, suppressEcho = true)
    }

    /** Send a NOTICE. With [suppressEcho], its echo is dropped, since the caller printed it. */
    internal suspend fun sendNotice(target: String, text: String, suppressEcho: Boolean) {
        val line = "NOTICE $target :$text"
        sendTracked(line, newSendTrack(notice = true, target = target, text = text, label = null, suppress = suppressEcho))
    }

    /** Per-buffer "history expected until" timestamp, anything older than this is treated as
     *  history rather than live, so we don't re-notify for already-seen messages.
     *  Keyed by [casefold] - see [historyRequested] for why lowercase() is not enough.
     *  By [monotonicMs], so setting the phone's clock doesn't move the window. */
    internal val historyExpectUntil = mutableMapOf<String, Long>()

    /** Server time of our latest live JOIN per channel, keyed by [casefold]. */
    internal val selfJoinServerMs = mutableMapOf<String, Long>()

    /** znc.in/playback last-seen timestamps. Key = [casefold]ed buffer name. Value = epoch seconds. */
    internal val zncLastSeen = mutableMapOf<String, Double>()

    /** Open IRCv3 znc.in/playback batch IDs — messages tagged with these are historical. */
    private val openPlaybackBatches = mutableSetOf<String>()

    /** Lines seen so far inside each open chathistory batch, keyed by batch id. */
    private val chathistoryBatchLines = mutableMapOf<String, Int>()
    /** Per open chathistory batch, the server-time and msgid of its newest line of any kind. */
    private val chathistoryBatchNewest = mutableMapOf<String, Pair<Long, String?>>()

    /**
     * Target channel of each open playback batch. A replayed QUIT carries no channel of its
     * own (QUIT never does), and the live path infers the affected channels from the current
     * nicklist, which is meaningless for someone who left before the replay. The CHATHISTORY
     * batch it arrives in names the channel, so record it and hand it to the event.
     */
    private val playbackBatchTargets = mutableMapOf<String, String>()

    /** Channel of the innermost open playback batch this message belongs to, if any. */
    internal fun playbackChannelFor(tags: Map<String, String?>): String? =
        tags["batch"]?.let { playbackBatchTargets[it] }

    /**
     * Target of each open CHATHISTORY batch, by batch id; a channel or a nick. Separate from
     * [playbackBatchTargets], which holds channels only.
     */
    private val chathistoryBatchTargets = mutableMapOf<String, String>()

    /**
     * Labeled-response label per open batch, inherited by nested batches. Lets the ViewModel
     * tell its own CHATHISTORY reply from an unrelated batch for the same target.
     */
    private val batchLabels = mutableMapOf<String, String>()

    /** soju.im/search requests in the order they went out. See [searchMessages]. */
    internal val pendingSearches = ArrayDeque<PendingSearch>()

    /** Open soju.im/search batches by id. Their lines are collected, not shown. */
    internal val searchBatches = mutableMapOf<String, SearchBatch>()
    /** Open soju.im/client-cert batches, with how many certificates each has listed so far. */
    internal val clientCertBatches = mutableMapOf<String, Int>()
    /** Until when (epoch ms) BouncerServ's "network status" lines are read, not shown: we asked for them. */
    @Volatile internal var quietSojuStatusUntilMs = 0L

    /** Open netsplit/netjoin batch IDs → "netsplit" / "netjoin". */
    internal val openNetsplitBatches = mutableMapOf<String, String>()

    /** Buffered JOIN/QUIT lines per netsplit batch ID, used to collapse the events on close. */
    internal val netsplitBuffer = mutableMapOf<String, MutableList<IrcMessage>>()

    /** The two servers each open netsplit/netjoin batch names, from its opening line. */
    internal val netsplitServers = mutableMapOf<String, String>()

    /**
     * ircu without CHGHOST shows a login's new host as QUIT ":Registered", then a JOIN to each
     * channel and the ops or voice back (s_user.c, hide_hostmask). Casefolded nick to when the
     * quit came, held for its rejoin; then to when the rejoin came, so the rest of it is dropped.
     */
    internal val registeredQuits = java.util.concurrent.ConcurrentHashMap<String, Long>()
    internal val registeredRejoins = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Whether [nick] rejoined after a "Registered" quit within [REGISTERED_REJOIN_MS]. */
    internal fun rejoinedAfterRegistered(nick: String): Boolean =
        registeredRejoins[casefold(nick)]?.let { System.currentTimeMillis() - it < REGISTERED_REJOIN_MS } == true

    /**
     * Whether [nick] is in [channel]'s member list as the app has it, so a JOIN there is part of
     * a "Registered" rejoin. Asked on the read loop; taken as true when the app doesn't say.
     */
    @Volatile var isOnChannel: ((nick: String, channel: String) -> Boolean)? = null

    internal fun wasOnChannel(nick: String, channel: String): Boolean =
        runCatching { isOnChannel?.invoke(nick, channel) }.getOrNull() ?: true

    /**
     * An open multiline batch: its target, the BATCH command's tags (authoritative for the merged
     * message), and the accumulated lines as (text, concat) pairs, where concat means no newline
     * before that line.
     */
    internal data class MultilineBatchState(
        val target: String,
        val command: String,        // PRIVMSG or NOTICE - inferred from the first inner line
        val openTags: Map<String, String?>,
        val openSenderPrefix: String?,  // From BATCH +<id> command, may be null
        val innerSenderPrefix: String? = null,  // From first inner PRIVMSG/NOTICE; preferred over BATCH prefix
        val parts: MutableList<Pair<String, Boolean>> = mutableListOf(),
        var bytes: Int = 0,
        var truncated: Boolean = false,
    )
    internal val openMultilineBatches = mutableMapOf<String, MultilineBatchState>()

    /** Hard ceilings on inbound batch state; a server that never closes a batch can't grow us without bound. */
    private val multilineMaxParts = 8192
    // 64 KiB: far past any server's multiline-max-bytes, and each finished message stays in
    // scrollback, so a hostile server can't fill memory a megabyte a line.
    private val multilineMaxBytes = 64 * 1024
    private val multilineMaxOpenBatches = 64

    /** Accept the tag with or without the client-only '+' and with or without the draft/ prefix. */
    internal fun hasConcatTag(tags: Map<String, String?>): Boolean =
        tags.keys.any {
            val k = it.removePrefix("+")
            k == "draft/multiline-concat" || k == "multiline-concat"
        }

    /** Append one inner line, enforcing the ceilings above. Silently stops once the batch is full. */
    internal fun appendMultilinePart(state: MultilineBatchState, text: String, concat: Boolean) {
        if (state.truncated) return
        if (state.parts.size >= multilineMaxParts || state.bytes + text.length > multilineMaxBytes) {
            state.truncated = true
            return
        }
        state.bytes += text.length
        state.parts.add(text to concat)
    }

    /** Heuristic: a message in [target] with [timeMs] should be treated as history if we're
     *  currently expecting history for that target and the message is older than ~now. */
    internal fun isHeuristicHistory(target: String?, timeMs: Long?, nowMs: Long): Boolean {
        if (target.isNullOrBlank() || timeMs == null) return false
        val key = casefold(target)
        // Expected for this buffer, or for all of them after ZNC's playback was asked for.
        val until = maxOf(historyExpectUntil[key] ?: 0L, historyExpectUntil[ALL_BUFFERS] ?: 0L)
        if (until < monotonicMs()) return false
        // Anything the server stamped before our join is a replay, whatever the device clock says.
        val joinedAt = selfJoinServerMs[key]
        return if (joinedAt != null) timeMs < joinedAt - 1_000L else timeMs < (serverNowMs(nowMs) - 15_000L)
    }

    /** Parse server-time tag from IRCv3 tags (legacy `t` from znc.in/server-time-iso, or
     *  modern `time` from server-time). Returns null if absent or malformed. */
    internal fun parseServerTimeMs(tags: Map<String, String?>): Long? = serverTimeTagMs(tags)

    /** True if the message is part of a currently-open znc.in/playback batch (i.e. history). */
    private fun isPlaybackHistory(tags: Map<String, String?>): Boolean {
        val batch = tags["batch"]
        return batch != null && openPlaybackBatches.contains(batch)
    }

    /**
     * True when this line is being replayed rather than happening now: either inside a
     * chathistory batch, or inside a znc.in/playback one.
     */
    internal fun isReplayedLine(tags: Map<String, String?>): Boolean {
        val batch = tags["batch"]
        return isPlaybackHistory(tags) || (batch != null && chathistoryBatchTargets.containsKey(batch))
    }

    /**
     * Count a line against the chathistory batch it belongs to, if any.
     *
     * Context lines are excluded: the spec says they "MUST NOT be counted towards the
     * message limit", so a batch of nothing but context carries no history.
     */
    private fun countChathistoryLine(tags: Map<String, String?>) {
        val batch = tags["batch"] ?: return
        if (!chathistoryBatchTargets.containsKey(batch)) return
        if (tags.containsKey("draft/chathistory-context")) return
        chathistoryBatchLines[batch] = (chathistoryBatchLines[batch] ?: 0) + 1
        parseServerTimeMs(tags)?.let { t ->
            val prev = chathistoryBatchNewest[batch]
            if (prev == null || t >= prev.first) chathistoryBatchNewest[batch] = t to tags["msgid"]
        }
    }

    /** Adds [msg], sent live at [timeMs], to the newest second's keys, starting afresh in a later second. */
    private fun noteLiveSecond(msg: IrcMessage, timeMs: Long) {
        val key = liveLineKey(msg) ?: return
        val sec = Math.floorDiv(timeMs, 1000L)
        if (sec < liveSecond) return
        if (sec > liveSecond) { liveSecond = sec; liveSecondKeys.clear() }
        if (liveSecondKeys.size >= MAX_LIVE_SECOND_KEYS || !liveSecondKeys.add(key)) return
        onLiveSecond?.invoke(sec, liveSecondKeys.toSet())
    }

    /**
     * Whether [msg], in the reply to a catch-up that asked from the saved second, was already sent live in the second saved before
     * this connection: catching up asks again from that second's start, as a store may keep only
     * whole seconds, as soju's log files do, so these come back.
     */
    private fun seenInLastSecond(msg: IrcMessage): Boolean {
        if (config.lastLiveSecondKeys.isEmpty() || overlapTargets.isEmpty()) return false
        val batch = msg.tags["batch"] ?: return false
        val target = chathistoryBatchTargets[batch] ?: return false
        if (casefold(target) !in overlapTargets) return false
        val t = parseServerTimeMs(msg.tags) ?: return false
        if (Math.floorDiv(t, 1000L) != config.lastLiveSecond) return false
        return liveLineKey(msg)?.let { it in config.lastLiveSecondKeys } == true
    }

    /**
     * Max age of a [PendingBan] before it's discarded. A nick's WHOIS normally completes
     * in < 1 s on a healthy connection; 10 s is generous enough to cover a bouncer
     * round-trip on flaky mobile networks without applying stale bans long after the
     * user has moved on.
     */
    @androidx.annotation.VisibleForTesting
    internal var pendingBanTimeoutMs = 10_000L

    /**
     * Drop [pendingBansByNick] entries older than [pendingBanTimeoutMs] and return them, for
     * [reportTimedOutBan]. Called by the watchdog in [events], and whenever a new entry is
     * queued or a WHOIS reply arrives.
     */
    private fun pruneExpiredPendingBans(): List<PendingBan> = synchronized(pendingBansByNick) {
        val cutoff = System.currentTimeMillis() - pendingBanTimeoutMs
        val expired = mutableListOf<PendingBan>()
        val toRemove = mutableListOf<String>()
        for ((fold, list) in pendingBansByNick) {
            list.removeAll { (it.queuedAtMs < cutoff).also { old -> if (old) expired += it } }
            if (list.isEmpty()) toRemove.add(fold)
        }
        for (k in toRemove) pendingBansByNick.remove(k)
        expired
    }

    /** Says a ban that waited on WHOIS too long was not made, rather than dropping it unsaid. */
    private suspend fun reportTimedOutBan(pb: PendingBan) {
        val said = if (pb.remove) R.string.core_unban_timed_out else R.string.core_ban_timed_out
        commandEvents.send(IrcEvent.Error(tr(said, pb.nick, pb.channel, pendingBanTimeoutMs / 1000)))
    }

    /** Time until the oldest waiting ban is due, or null when none is waiting. */
    private fun nextPendingBanDueMs(): Long? = synchronized(pendingBansByNick) {
        pendingBansByNick.values.flatten().minOfOrNull { it.queuedAtMs }
            ?.let { (it + pendingBanTimeoutMs - System.currentTimeMillis()).coerceAtLeast(0) }
    }

    /**
     * A parsed `/cmd [#channel] <target> [args...]`: [chan] is the explicit channel or the current
     * channel buffer, [target] the nick or mask, [tail] the remaining tokens.
     */
    internal data class ParsedChanTarget(
        val chan: String,
        val target: String?,
        val tail: List<String>,
    )

    /**
     * Parse a `/cmd [#channel] <target> [tail...]` invocation, shared by the channel-op commands
     * (/kick, /ban, /unban, /kb, /mute, /unmute and so on): an optional leading #channel, then a
     * target nick or mask, then command-specific arguments. Bad input emits a usage or
     * needs-a-channel notice via [commandEvents] and returns null; otherwise
     * [ParsedChanTarget.chan] satisfies [isChannelName].
     */
    internal suspend fun parseChanTargetCommand(
        parts: List<String>,
        cmd: String,
        usageHint: String,
        needsTarget: Boolean,
        currentBuffer: String,
    ): ParsedChanTarget? {
        val a1 = parts.getOrNull(1)
        if (a1.isNullOrBlank()) {
            commandEvents.send(IrcEvent.Notice(
                from = "*", target = currentBuffer,
                text = usage(R.string.core_usage_generic, cmd, usageHint), isPrivate = true,
            ))
            return null
        }
        val chan: String
        val target: String?
        val restIdx: Int
        if (isChannelName(a1)) {
            // Explicit channel arg.
            val t = parts.getOrNull(2)
            if (needsTarget && t.isNullOrBlank()) {
                commandEvents.send(IrcEvent.Notice(
                    from = "*", target = currentBuffer,
                    text = usage(R.string.core_usage_generic, cmd, usageHint), isPrivate = true,
                ))
                return null
            }
            chan = a1
            target = t
            restIdx = 3
        } else {
            // No explicit channel — use the current buffer if it is one.
            chan = currentBuffer
            target = a1
            restIdx = 2
        }
        if (!isChannelName(chan)) {
            commandEvents.send(IrcEvent.Notice(
                from = "*", target = currentBuffer,
                text = tr(R.string.core_needs_channel_first_arg, cmd),
                isPrivate = true,
            ))
            return null
        }
        return ParsedChanTarget(chan, target, parts.drop(restIdx))
    }

    /**
     * Apply a ban or mute now when the mask needs no remote data, otherwise queue a [PendingBan]
     * and send WHOIS. [nickOrMask] that already looks like a mask is used as-is. [quiet] mutes as
     * the server does ([muteChange]); [alsoKick] kicks after the mode. With [remove] the same mask
     * is lifted instead, so /unban and /unmute undo what /ban and /mute set.
     */
    internal suspend fun applyBanOrQueue(
        channel: String,
        nickOrMask: String,
        type: BanMaskType,
        quiet: Boolean,
        alsoKick: Boolean,
        kickReason: String,
        remove: Boolean = false,
    ) {
        val sign = if (remove) '-' else '+'
        // A server with no way to mute gets nothing sent: a ban would keep them out instead.
        if (quiet && muteChange(sign, "") == null) {
            commandEvents.send(IrcEvent.Error(tr(R.string.core_no_mute)))
            return
        }

        // Raw mask — bypass everything.
        if (type == BanMaskType.RAW || looksLikeRawMask(nickOrMask)) {
            sendRaw("MODE $channel ${banChange(quiet, nickOrMask, sign)}")
            // Raw masks don't have a single nick to KICK, so alsoKick is a no-op here.
            // If the user really wanted /kickban on a raw mask, they probably also want
            // to kick a specific nick separately.
            return
        }

        val nick = nickOrMask
        val known = knownUser(nick)
        val mask = when (type) {
            BanMaskType.NICK -> "$nick!*@*"
            BanMaskType.USER -> known?.user?.let { "*!$it@*" }
            BanMaskType.HOST -> known?.host?.let { "*!*@$it" }
            BanMaskType.DOMAIN -> known?.host?.takeIf { it.isNotBlank() }?.let { buildDomainMask(it) }
            BanMaskType.ACCOUNT -> known?.account?.let { accountBanMask(it) }
            BanMaskType.RAW -> null
        }

        if (mask != null) {
            sendRaw("MODE $channel ${banChange(quiet, mask, sign)}")
            if (alsoKick && !remove) {
                sendRaw(if (kickReason.isBlank()) "KICK $channel $nick" else "KICK $channel $nick :${clampLen(kickReason, "KICKLEN")}")
            }
            return
        }

        // Queue and WHOIS.
        pruneExpiredPendingBans().forEach { reportTimedOutBan(it) }
        val fold = casefold(nick)
        synchronized(pendingBansByNick) {
            pendingBansByNick.getOrPut(fold) { mutableListOf() }.add(
                PendingBan(
                    nick = nick,
                    channel = channel,
                    type = type,
                    quiet = quiet,
                    alsoKick = alsoKick,
                    kickReason = kickReason,
                    remove = remove,
                )
            )
        }
        pendingBanQueued.trySend(Unit)
        // Also stash the current buffer so WHOIS reply surfaces there.
        rememberWhoisBuffer(fold, channel)
        sendRaw("WHOIS $nick $nick")  // double-nick form gets idle + full info on most ircds
        commandEvents.send(IrcEvent.Status(tr(R.string.core_looking_up_ban, nick, type.name.lowercase())))
    }

    /**
     * True if the server's CHANMODES advertises `+q` as a list mode (mute/quiet), as Solanum and
     * charybdis do, and it isn't also a prefix mode. On UnrealIRCd, InspIRCd, Ergo and ngIRCd +q
     * is the channel owner, and muting is an extban ([quietExtban]).
     */
    internal fun supportsQuietMode(): Boolean {
        // CHANMODES is parsed into chanModes; its first segment lists type-A (list) modes.
        val cm = chanModes ?: return false
        val typeA = cm.substringBefore(',', cm)
        return typeA.contains('q') && 'q' !in prefixModes
    }

    /**
     * The quiet extban, with its prefix and colon, where EXTBAN lists it: `~q:` on UnrealIRCd and
     * Nefarious, `m:` on InspIRCd, Ergo and Plexus, which have no prefix, and `$m:` on Hybrid.
     * Null on a server without one.
     */
    internal fun quietExtban(): String? = quietExtbanFor(extbanPrefix, extbanTypes)

    /**
     * The mode change that mutes ([sign] '+') or unmutes ('-') [mask] here, as in `+q mask` or
     * `+b ~q:mask`: the +q list where there is one, else the quiet extban. Null where the server
     * has no way to mute.
     */
    internal fun muteChange(sign: Char, mask: String): String? = when {
        supportsQuietMode() -> "${sign}q $mask"
        else -> quietExtban()?.let { "${sign}b $it$mask" }
    }

    /**
     * The mode change that sets ([sign] '+') or lifts ('-') [mask] as a ban, or as a mute when
     * [quiet] (see [muteChange]).
     */
    private fun banChange(quiet: Boolean, mask: String, sign: Char = '+'): String =
        (if (quiet) muteChange(sign, mask) else null) ?: "${sign}b $mask"

    private val PendingBan.sign: Char get() = if (remove) '-' else '+'

    /**
     * Build the final mask from WHOIS data and apply a queued [PendingBan]. Called from
     * the 311 (RPL_WHOISUSER) handler for HOST/USER/DOMAIN, and from 330 (RPL_WHOISACCOUNT)
     * for ACCOUNT. 311 fires for every successful WHOIS; 330 only when the user is
     * logged in to services.
     */
    private suspend fun completePendingBans(nick: String, user: String?, host: String?, account: String?) {
        val fold = casefold(nick)
        val queued = synchronized(pendingBansByNick) { pendingBansByNick.remove(fold) } ?: return
        pruneExpiredPendingBans().forEach { reportTimedOutBan(it) }
        val now = System.currentTimeMillis()
        for (pb in queued) {
            if (now - pb.queuedAtMs > pendingBanTimeoutMs) { reportTimedOutBan(pb); continue }
            val mask = when (pb.type) {
                BanMaskType.USER    -> if (!user.isNullOrBlank()) "*!${user}@*" else null
                BanMaskType.HOST    -> if (!host.isNullOrBlank()) "*!*@${host}" else null
                BanMaskType.DOMAIN  -> if (!host.isNullOrBlank()) buildDomainMask(host) else null
                BanMaskType.ACCOUNT -> if (!account.isNullOrBlank()) accountBanMask(account) else null
                BanMaskType.NICK, BanMaskType.RAW -> "$nick!*@*"  // shouldn't reach here
            }
            if (mask == null) {
                val reason = when (pb.type) {
                    BanMaskType.ACCOUNT -> tr(R.string.core_ban_no_account, nick)
                    else -> tr(R.string.core_ban_no_host, nick)
                }
                commandEvents.send(IrcEvent.Error(tr(R.string.core_ban_fallback, pb.type.name.lowercase(), reason)))
                sendRaw("MODE ${pb.channel} ${banChange(pb.quiet, "$nick!*@*", pb.sign)}")
            } else {
                sendRaw("MODE ${pb.channel} ${banChange(pb.quiet, mask, pb.sign)}")
            }
            if (pb.alsoKick && !pb.remove) {
                sendRaw(if (pb.kickReason.isBlank()) "KICK ${pb.channel} $nick"
                        else "KICK ${pb.channel} $nick :${clampLen(pb.kickReason, "KICKLEN")}")
            }
        }
    }

    /**
     * Pass WHOIS replies (311/330/318) to [completePendingBans] when a ban is waiting on that nick.
     * Kept out of the events flow to keep its method under the JVM size limit.
     */
    private suspend fun handlePendingBanReply(msg: IrcMessage) {
        when (msg.command) {
            "311" -> {
                // RPL_WHOISUSER: <client> <nick> <user> <host> * :realname
                val nick = msg.params.getOrNull(1) ?: return
                val user = msg.params.getOrNull(2)
                val host = msg.params.getOrNull(3)
                val fold = casefold(nick)
                // HOST/USER/DOMAIN bans can complete from this reply alone.
                // ACCOUNT bans need 330 too, so we stash the user/host pair until then.
                val queuedHere = synchronized(pendingBansByNick) { pendingBansByNick[fold]?.toList() } ?: return
                val hasAccountQueued = queuedHere.any { it.type == BanMaskType.ACCOUNT }
                if (!hasAccountQueued) {
                    completePendingBans(nick, user, host, account = null)
                } else {
                    pendingWhoisHostByNick[fold] = (user ?: "") to (host ?: "")
                }
            }
            "330" -> {
                // RPL_WHOISACCOUNT: <client> <nick> <account> :is logged in as
                val nick = msg.params.getOrNull(1) ?: return
                val account = msg.params.getOrNull(2) ?: return
                val fold = casefold(nick)
                val (u, h) = pendingWhoisHostByNick.remove(fold) ?: ("" to "")
                completePendingBans(nick, u.ifBlank { null }, h.ifBlank { null }, account)
            }
            "318" -> {
                // RPL_ENDOFWHOIS: drain any still-pending bans for this nick. They either
                // succeeded above (and were removed from the map) or the server gave us no
                // useful data — surface the fallback "couldn't resolve" error now.
                val nick = msg.params.getOrNull(1) ?: return
                val fold = casefold(nick)
                val (u, h) = pendingWhoisHostByNick.remove(fold) ?: ("" to "")
                if (synchronized(pendingBansByNick) { pendingBansByNick.containsKey(fold) }) {
                    completePendingBans(nick, u.ifBlank { null }, h.ifBlank { null }, account = null)
                }
            }
        }
    }

    internal fun casefold(s: String): String = ircCasefold(s, caseMapping)

    internal fun nickEquals(a: String?, b: String?): Boolean {
        if (a == null || b == null) return false
        return casefold(a) == casefold(b)
    }

    @Volatile internal var userClosing: Boolean = false
    /**
     * One-shot guard against emitting [IrcEvent.Disconnected] more than once per
     * IrcClient lifecycle. ERROR :Closing Link triggers an explicit Disconnected
     * (so scheduleAutoReconnect doesn’t wait for the EOF that the server is
     * about to deliver), and the read loop then exits ~ms later on EOF and the
     * post-loop send fires a second Disconnected for the same logical disconnect.
     */
    @Volatile private var disconnectedEmitted: Boolean = false
    @Volatile internal var lastTlsInfo: String? = null

    /**
     * Emit [IrcEvent.Disconnected] only if no Disconnected has been emitted yet
     * for this IrcClient instance. Subsequent calls are no-ops.
     */
    internal suspend fun ProducerScope<IrcEvent>.sendDisconnectedOnce(
        reason: String,
        code: DisconnectCode,
    ) {
        if (disconnectedEmitted) return
        disconnectedEmitted = true
        send(IrcEvent.Disconnected(reason, code))
    }

    fun tlsInfo(): String? = lastTlsInfo

    /** This end's address on the connection to the server, or null when not connected. */
    fun localAddress(): java.net.InetAddress? = socket?.takeIf { it.isConnected && !it.isClosed }?.localAddress

	fun isConnectedNow(): Boolean {
		val s = socket ?: return false
		if (!s.isConnected || s.isClosed) return false
		// Additional check: try to peek at the input stream availability.
		// This helps detect half-open connections that Java's socket state doesn't catch.
		return try {
			// If the socket is truly connected, getting inputStream should work.
			// We're not reading from it, just checking it's accessible.
			s.isInputShutdown.not() && s.isOutputShutdown.not()
		} catch (_: Exception) {
			false
		}
	}

	/**
	 * Sends QUIT with [reason] and closes. [expandVars]: a default quit message from Settings has
	 * its variables, such as `$J` or `$model`, filled in; one typed after /quit goes as typed.
	 */
	suspend fun disconnect(reason: String, expandVars: Boolean = true) {
		userClosing = true
		lastQuitReason = reason.ifBlank { tr(R.string.core_disconnected) }
		lastQuitCode = DisconnectCode.USER_QUIT

		val why = (if (expandVars) expandClientVars(reason) { clientVar(it) } else reason)
			.replace(Regex("[\r\n\u0000]"), " ").trim()
		val quit = if (why.isBlank()) "QUIT" else "QUIT :${clampLen(why, "QUITLEN")}"
		// Written at once rather than queued, so it isn't held behind lines waiting out their pace,
		// and the socket closes as soon as it's out. For a while at most: a write stuck on a dead
		// socket is left behind and ends when the socket is closed below. Without a connection,
		// queued with trySend, as a suspending send on a full queue would never return.
		val write = writeNow
		if (write != null && socket != null) {
			val job = quitScope.launch { runCatching { write(quit) } }
			withTimeoutOrNull(1_500L) { job.join() }
		} else {
			runCatching { outbound.trySend(OutboundUnit(listOf(quit))) }
			delay(250)
		}

		// Close + null out the socket so isConnectedNow() becomes accurate immediately
		val s = socket
		socket = null
		writeNow = null
		runCatching { s?.close() }
	}

	/**
	 * Immediate hard close (no QUIT / no delay). Useful when reconnecting so we don't
	 * briefly end up with two live sockets during network handovers.
	 */
	fun forceClose(reason: String? = null) {
		userClosing = true
		if (reason != null) lastQuitReason = reason
		lastQuitCode = DisconnectCode.USER_QUIT

		val s = socket
		socket = null
		runCatching { s?.close() }
		runCatching { outbound.close() }
		runCatching { outboundAutomatic.close() }
		runCatching { outboundBackground.close() }
	}

    /**
     * Measures the lag now rather than at the next regular check: a PING with its own token, whose
     * PONG gives a fresh [IrcEvent.LagUpdated]. It goes by the usual send path, prompt when idle,
     * and is timed from when it's written, so a wait for its turn isn't counted as lag.
     */
    suspend fun checkLagNow() {
        val token = "heidrunlag-${System.currentTimeMillis()}"
        enqueue(OutboundUnit(listOf("PING :$token"), onWrite = { askedLagPing = LagPing(token, monotonicMs()) }))
    }

    suspend fun sendRaw(line: String) = sendLine(line)

    /** [sendRaw] for a message the server will echo, recorded as [track] when written. */
    private suspend fun sendTracked(line: String, track: SendTrack?) =
        sendLine(line, sends = listOfNotNull(track))

    internal suspend fun sendLine(line: String, who: WhoRequest? = null, sends: List<SendTrack> = emptyList()) {
        // Sanitize: Remove any embedded CR/LF to prevent protocol injection.
        // IRC uses CRLF as line delimiter; embedded newlines would be interpreted
        // as separate commands, causing "Unknown command" errors.
        val cleaned = line.replace("\r", "").replace("\n", " ").replace("\u0000", "")
        // Spaces at the end of a final parameter are part of it, such as a password's.
        val sanitized = if (cleaned.contains(" :")) cleaned.trimStart() else cleaned.trim()
        if (registered && sanitized.startsWith("NICK ", ignoreCase = true)) nickChangeSent = true
        rememberJoinKeys(sanitized)
        if (sanitized.isNotEmpty()) {
            // Dropped if the outbound channel is closed or full; see [enqueue].
            enqueue(OutboundUnit(listOf(sanitized), who = who, sends = sends))
        }
    }

    /**
     * Send [line] in the background lane, after anything the user has typed. For automatic
     * queries and refreshes, which can wait.
     */
    suspend fun sendBackground(line: String) = sendBackground(line, who = null)

    /**
     * Sends [command] to the ZNC module [module], such as `*status` or `*push`, as ZNC's own ZNC
     * command (see [zncCommandLine]). Unlike a PRIVMSG to the module, ZNC doesn't copy it to the
     * network's other clients, where it would open a query for the module.
     */
    suspend fun zncCommand(module: String, command: String) {
        zncCommandLine(module, command)?.let { sendRaw(it) }
    }

    private suspend fun sendBackground(line: String, who: WhoRequest?) {
        val sanitized = line.replace("\r", "").replace("\n", " ").replace("\u0000", "").trim()
        if (sanitized.isNotEmpty()) enqueue(OutboundUnit(listOf(sanitized), background = true, who = who))
    }

    /**
     * Send [lines] as one atomic unit: no pacing delay between them and no other command
     * interleaved. Used for multiline BATCHes. Servers that support multiline suspend their
     * own flood penalty for the duration of the batch (Ergo does), so skipping our pacing
     * inside the unit does not risk an excess-flood kill.
     */
    suspend fun sendRawAtomic(lines: List<String>) = sendAtomic(sanitizeAtomic(lines))

    // Spaces at the end of a final parameter are part of it, as in [sendLine]: a multiline
    // message's lines keep theirs, and a long line cut just after a space keeps the space.
    private fun sanitizeAtomic(lines: List<String>): List<String> = lines
        .map { it.replace("\r", "").replace("\n", " ").replace("\u0000", "") }
        .map { if (it.contains(" :")) it.trimStart() else it.trim() }
        .filter { it.isNotEmpty() }

    private suspend fun sendAtomic(sanitized: List<String>, sends: List<SendTrack> = emptyList()) {
        if (sanitized.isNotEmpty()) enqueue(OutboundUnit(sanitized, paced = false, sends = sends))
    }

    private suspend fun enqueue(queued: OutboundUnit) {
        // Sent under [AutomaticSend], as by a script: it waits for what the user types.
        val unit = if (!queued.background && currentCoroutineContext()[AutomaticSend] != null) queued.copy(automatic = true) else queued
        noteQueued(unit)
        val lane = when {
            unit.background -> outboundBackground
            unit.automatic -> outboundAutomatic
            else -> outbound
        }
        // trySend rather than send: forceClose() may already have closed the channel on a
        // disconnecting client. A line that can't be queued is dropped, since the connection is
        // gone or saturated.
        val result = lane.trySend(unit)
        if (result.isFailure && !result.isClosed) {
            // Channel is full (capacity=300) but still open - fall back to a
            // suspending send so legitimate bursts are not silently discarded.
            // This path is rare; the capacity guard above handles the common cases.
            runCatching { lane.send(unit) }
        }
    }

    /**
     * True when this connection negotiated chathistory and can serve backfill requests.
     * Public so the UI can show or hide "load older messages"
     */
    fun supportsChatHistory(): Boolean = hasChathistoryCap()

    /**
     * A CHATHISTORY request on the wire. [label] is what the reply batch will carry, null
     * without labeled-response. [limit] is the count sent after the server's ceiling, which
     * a short reply is measured against.
     */
    /** A history request sent: its label, its limit, and whether it was anchored on a msgid. */
    data class HistoryRequest(val label: String?, val limit: Int, val byMsgId: Boolean = false)

    /** True when a WHO can fetch every member's host and account in one WHOX reply. */
    fun whoxAvailable(): Boolean = whoxSupported && config.capPrefs.whox

    /**
     * Re-query [target], a channel's members or one nick, for away status and account changes.
     * WHOX where the server has it, plain WHO otherwise; the away flag is in the flags field of both.
     */
    suspend fun refreshChannelWho(target: String) {
        val who = whoFor(target, null)
        if (whoxSupported && config.capPrefs.whox) sendBackground("WHO $target %tuhsnfar,42", who)
        else sendBackground("WHO $target", who)
    }

    /**
     * Request older history for [target] with CHATHISTORY BEFORE, anchored on [beforeTimestamp]
     * where the server accepts timestamps, otherwise [beforeMsgId].
     */
    suspend fun requestChatHistoryBefore(
        target: String,
        beforeTimestamp: String?,
        beforeMsgId: String? = null,
        limit: Int = 50
    ): HistoryRequest? {
        if (!hasChathistoryCap()) return null
        val anchor = historySelector(beforeTimestamp, beforeMsgId) ?: return null
        return sendHistory("BEFORE", target, anchor, null, limit)
    }

    /**
     * A CHATHISTORY selector in the server's preferred reference type (MSGREFTYPES, most preferred
     * first), msgid when none is stated. Msgids paginate exactly where two messages can share a
     * timestamp.
     */
    private fun historySelector(timestamp: String?, msgId: String?): String? {
        val preference = msgRefTypes.ifEmpty { listOf("msgid", "timestamp") }
        return preference.firstNotNullOfOrNull { type ->
            when (type) {
                "msgid" -> msgId?.takeIf { historyMsgidOk() }?.let { lastHistoryRefType = "msgid"; "msgid=$it" }
                "timestamp" -> timestamp?.takeIf { historyTimestampOk() }
                    ?.let { lastHistoryRefType = "timestamp"; "timestamp=$it" }
                else -> null
            }
        }
    }

    /** Write one CHATHISTORY subcommand and report what went out. */
    private suspend fun sendHistory(
        sub: String,
        target: String,
        first: String,
        second: String?,
        limit: Int,
    ): HistoryRequest? {
        val effective = clampHistoryLimit(limit)
        if (effective <= 0) return null
        val label = if (hasCap("labeled-response")) nextLabel() else null
        val tag = if (label != null) "@label=$label " else ""
        val mid = if (second != null) "$first $second" else first
        sendBackground("${tag}CHATHISTORY $sub $target $mid $effective")
        return HistoryRequest(label, effective, byMsgId = first.startsWith("msgid="))
    }

    /**
     * Request messages either side of an anchor (CHATHISTORY AROUND).
     *
     * The server decides how to split [limit] between before and after. Useful for opening
     * on a single message, such as the target of a reply that is not in the loaded window.
     */
    suspend fun requestChatHistoryAround(
        target: String,
        timestamp: String? = null,
        msgId: String? = null,
        limit: Int = 50,
    ): HistoryRequest? {
        if (!hasChathistoryCap()) return null
        val anchor = historySelector(timestamp, msgId) ?: return null
        return sendHistory("AROUND", target, anchor, null, limit)
    }

    /**
     * Request the messages between two anchors (CHATHISTORY BETWEEN).
     *
     * Counting starts from and excludes the first selector and finishes on and excludes the
     * second, in either direction. This is what the spec recommends for filling a known gap,
     * such as between the last message of a previous session and the earliest of this one.
     */
    suspend fun requestChatHistoryBetween(
        target: String,
        fromTimestamp: String? = null,
        fromMsgId: String? = null,
        toTimestamp: String? = null,
        toMsgId: String? = null,
        limit: Int = 50,
        overlapsLastSecond: Boolean = false,
    ): HistoryRequest? {
        if (!hasChathistoryCap()) return null
        val a = historySelector(fromTimestamp, fromMsgId) ?: return null
        val b = historySelector(toTimestamp, toMsgId) ?: return null
        if (overlapsLastSecond && a.startsWith("timestamp=")) overlapTargets.add(casefold(target))
        return sendHistory("BETWEEN", target, a, b, limit)
    }

    /**
     * Request the unread history for [target] using CHATHISTORY AFTER, anchored on
     * [afterTimestamp] so we only fetch messages newer than what we already hold.
     *
     * Used after a reconnect or when the server notifies us via read-marker that messages
     * in this buffer haven't been seen yet.
     */
    suspend fun requestChatHistoryAfter(
        target: String,
        afterTimestamp: String?,
        afterMsgId: String? = null,
        limit: Int = 100,
        overlapsLastSecond: Boolean = false,
    ): HistoryRequest? {
        if (!hasChathistoryCap()) return null
        val anchor = historySelector(afterTimestamp, afterMsgId) ?: return null
        if (overlapsLastSecond && anchor.startsWith("timestamp=")) overlapTargets.add(casefold(target))
        return sendHistory("AFTER", target, anchor, null, limit)
    }

    /** True if either the draft or soju's vendored webpush cap is enabled. */
    fun hasWebPushCap(): Boolean = hasCap("draft/webpush") || hasCap("soju.im/webpush")

    /**
     * The server's VAPID public key, or null. Given to the UnifiedPush distributor so the push
     * service only accepts notifications signed by this server.
     */
    fun webPushVapidKey(): String? = vapidPublicKey

    /**
     * Register a Web Push endpoint (WEBPUSH REGISTER) with the subscription keys [auth] and
     * [p256dh] (URL-safe base64, unpadded). Re-registering replaces the keys; the server confirms
     * with its own WEBPUSH REGISTER ([IrcEvent.WebPushRegistered]) or FAIL WEBPUSH.
     */
    suspend fun webPushRegister(endpoint: String, auth: String, p256dh: String) {
        if (!hasWebPushCap()) return
        if (endpoint.isBlank() || auth.isBlank() || p256dh.isBlank()) return
        sendRaw("${labelTag()}WEBPUSH REGISTER $endpoint auth=$auth;p256dh=$p256dh")
    }

    /**
     * Drop a Web Push subscription (WEBPUSH UNREGISTER)
     */
    suspend fun webPushUnregister(endpoint: String) {
        if (!hasWebPushCap()) return
        if (endpoint.isBlank()) return
        sendRaw("${labelTag()}WEBPUSH UNREGISTER $endpoint")
    }

    /**
     * Request the most recent [limit] messages for [target] (CHATHISTORY LATEST *).
     */
    suspend fun requestChatHistoryLatest(target: String, limit: Int = 50): HistoryRequest? {
        if (!hasChathistoryCap()) return null
        // "*" means no restriction, so LATEST needs no reference type and works on a server
        // that accepts neither.
        return sendHistory("LATEST", target, "*", null, limit)
    }

    /**
     * Send a PRIVMSG, encrypted and labeled as configured. With echo-message, returns the id its
     * echo ([IrcEvent.ChatMessage.ownSendId]) or refusal ([IrcEvent.SendResolved]) will carry;
     * null when no answer is coming or nothing was sent. With [suppressEcho] the echo is dropped
     * here, for a message the caller has printed itself.
     */
    suspend fun privmsg(
        target: String,
        text: String,
        replyToMsgId: String? = null,
        suppressEcho: Boolean = false,
    ): Long? {
        // Several targets at once, as /msg sends: each check below is for one conversation, so
        // one that's encrypted, or refuses plaintext, goes on its own; the rest still go together.
        if (',' in target) {
            val targets = target.split(',').filter { it.isNotBlank() }
            val own = targets.filter { encrypts(it) || sendRefused(it) }
            if (own.isNotEmpty()) {
                val rest = targets - own.toSet()
                var firstId = if (rest.isNotEmpty()) privmsg(rest.joinToString(","), text, replyToMsgId, suppressEcho) else null
                for (t in own) privmsg(t, text, replyToMsgId, suppressEcho).let { if (firstId == null) firstId = it }
                return firstId
            }
        }
        // This is a safeguard in case callers don't pre-split multiline messages.
        val sanitizedText = text.replace("\r", "").replace("\n", " ")
        // Anything else sent to BouncerServ ends a background status read, so its answer, such
        // as a network status the user asked for, is shown (see quietSojuStatusUntilMs).
        if (target.equals("BouncerServ", ignoreCase = true)) quietSojuStatusUntilMs = 0L

        // Off-the-Record, while a conversation with [target] is on: sent in fragments that fit
        // a line once the server adds our prefix. The first fragment's echo settles the send;
        // the others' are dropped. Nothing goes out once they've ended it. A CTCP other than
        // ACTION, such as a DCC offer, is for their client to act on, so it goes in the clear.
        val clientCtcp = sanitizedText.startsWith("\u0001") && !sanitizedText.startsWith("\u0001ACTION ")
        if (!isChannelName(target) && !clientCtcp) {
            val fragmentSize = ((serverLinelen ?: 512) - 160).coerceIn(200, 4000)
            otr?.encrypt(target, sanitizedText, fragmentSize)?.let { parts ->
                if (parts.isEmpty()) return null
                var firstId: Long? = null
                parts.forEachIndexed { i, part ->
                    val track = newSendTrack(notice = false, target = target, text = part, label = null, suppress = suppressEcho || i > 0)
                    sendTracked("PRIVMSG $target :$part", track)
                    if (i == 0) firstId = track?.id
                }
                return firstId
            }
        }

        // Encrypt when a key is configured for [target]. For CTCP, only the payload is encrypted
        // and the \u0001 framing stays clear.
        val payload = e2eCodec?.let { codec ->
            if (sanitizedText.startsWith("\u0001") && sanitizedText.endsWith("\u0001") && sanitizedText.length > 2) {
                // CTCP. Split on the first space inside the framing: command stays clear,
                // arguments get encrypted. ACTION is the common case ("ACTION hello"); other
                // CTCP queries (VERSION, PING) typically have no user-content payload to
                // hide so encrypting them adds noise without benefit, but doing it
                // uniformly keeps the wire pattern less revealing than a "this client
                // encrypts ACTION but not VERSION" fingerprint would be.
                val inner = sanitizedText.substring(1, sanitizedText.length - 1)
                val spaceIdx = inner.indexOf(' ')
                // DCC offers stay clear: peers parse them before any decryption.
                if (spaceIdx > 0 && !inner.startsWith("DCC ", ignoreCase = true)) {
                    val cmd = inner.substring(0, spaceIdx)
                    val args = inner.substring(spaceIdx + 1)
                    val encArgs = codec.encryptOutgoing(target, args, currentNick)
                    if (encArgs === args) sanitizedText // no key, pass through
                    else "\u0001$cmd $encArgs\u0001"
                } else {
                    // CTCP with no args (e.g. \u0001VERSION\u0001) - nothing to encrypt.
                    sanitizedText
                }
            } else {
                codec.encryptOutgoing(target, sanitizedText, currentNick)
            }
        } ?: sanitizedText

        // One tag group ("@k1=v1;k2=v2 "); two separate '@' groups are malformed. Carries the label
        // and, for a reply, +draft/reply.
        val label: String? =
            if (hasCap("echo-message") && hasCap("labeled-response")) nextLabel() else null
        val tagPairs = buildList {
            if (label != null) add("label=$label")
            if (replyToMsgId != null && hasCap("message-tags")) {
                // Both the draft and the Feb 2026 ratified tag name: servers strip
                // whichever they don't relay, and receivers read either form.
                add("+draft/reply=${escapeIrcTagValue(replyToMsgId)}")
                add("+reply=${escapeIrcTagValue(replyToMsgId)}")
            }
        }
        val tag = if (tagPairs.isEmpty()) "" else tagPairs.joinToString(";", prefix = "@", postfix = " ")
        val track = newSendTrack(notice = false, target = target, text = payload, label = label, suppress = suppressEcho)
        sendTracked("${tag}PRIVMSG $target :$payload", track)
        return track?.id
    }

    /** Target of the last multiline BATCH sent, for a FAIL BATCH MULTILINE_* without echo-message. */
    @Volatile internal var lastMultilineTarget: String? = null

    /**
     * True when [target] can take a multiline BATCH: the capabilities are negotiated and the
     * conversation isn't encrypted, since each line would be a separate ciphertext.
     */
    fun multilineSendAvailable(target: String): Boolean {
        if (!hasCap("batch")) return false
        if (!hasCap("draft/multiline")) return false
        return !encrypts(target)
    }

    /** True when what's sent to [target] is encrypted: Off-the-Record or a key for it. */
    internal fun encrypts(target: String): Boolean {
        if (otrActive(target)) return true
        val codec = e2eCodec ?: return false
        // encryptOutgoing returns the argument identity-unchanged when no key is set.
        val probe = "\u0000probe"
        return codec.encryptOutgoing(target, probe, currentNick) !== probe
    }

    /**
     * Send [lines] to [target] as one message using a multiline BATCH. Null when the capabilities
     * are missing, the target is encrypted or nothing is sendable; the caller then sends line by
     * line. Otherwise one send id per batch (empty without echo-message), as [privmsg] returns
     * for one line.
     */
    suspend fun privmsgMultiline(target: String, lines: List<String>, replyToMsgId: String? = null): List<Long>? {
        if (lines.isEmpty()) return null
        if (!multilineSendAvailable(target)) return null

        // NOT a client-only tag: no leading '+'. The spec's own example sends
        // "@batch=123;draft/multiline-concat PRIVMSG ...", and Ergo answers a '+'-prefixed
        // form with FAIL BATCH MULTILINE_INVALID. The name still tracks the batch/cap name.
        val draft = hasCap("draft/multiline")
        val batchType = if (draft) "draft/multiline" else "multiline"
        val concatTag = if (draft) "draft/multiline-concat" else "multiline-concat"

        val labelled = hasCap("echo-message") && hasCap("labeled-response")

        // "@batch=<id>;<concatTag> PRIVMSG <target> :" plus CRLF.
        val lineOverhead = 18 + concatTag.length + 10 + target.length + 4

        val wire = buildMultilineWireLines(
            target = target,
            lines = lines,
            limits = parseMultilineLimits(capValue("draft/multiline")),
            // Budget for one inner line's payload: the server's line limit less the worst
            // plausible ":nick!user@host " relay prefix and our own framing.
            perLineBytes = ((serverLinelen ?: 512) - 100 - lineOverhead).coerceAtLeast(64),
            batchType = batchType,
            concatTag = concatTag,
            nextBatchId = { "hm${labelCounter.incrementAndGet()}" },
            // Called once per batch. Each batch is a separate labeled response, so each
            // needs its own label or the echoes of batches 2..n can't be correlated.
            openTagsFor = {
                buildList {
                    if (labelled) add("label=${nextLabel()}")
                    if (replyToMsgId != null && hasCap("message-tags")) {
                        add("+draft/reply=${escapeIrcTagValue(replyToMsgId)}")
                        add("+reply=${escapeIrcTagValue(replyToMsgId)}")
                    }
                }
            },
        )
        if (wire.isEmpty()) return null
        val sanitized = sanitizeAtomic(wire)
        val tracks = multilineBatchTexts(sanitized).mapNotNull { (label, text) ->
            newSendTrack(notice = false, target = target, text = text, label = label, multiline = true)
        }
        lastMultilineTarget = target
        sendAtomic(sanitized, tracks)
        return tracks.map { it.id }
    }

    /**
     * The network is BitlBee, as its ISUPPORT says (NETWORK=BitlBee), directly or through a
     * bouncer, which passes the network's ISUPPORT on. BitlBee has no message-tags, so typing
     * goes to and from its contacts as its own CTCP TYPING.
     */
    @Volatile internal var isBitlBee: Boolean = false

    /** Send a typing TAGMSG to [target]; [state] is "active", "paused" or "done". */
    suspend fun sendTypingStatus(target: String, state: String) {
        if (isBitlBee) {
            // To a contact only: not a channel, BitlBee's root or a bouncer's *status.
            if (isChannelName(target) || target.equals("root", ignoreCase = true) || target.startsWith("*")) return
            val n = bitlbeeTypingNumber(state) ?: return
            if (sendBacklogMs() > 0) return
            sendRaw("PRIVMSG $target :\u0001TYPING $n\u0001")
            return
        }
        // Typing is a client tag on message-tags; there is no typing capability to negotiate.
        if (!hasCap("message-tags")) return
        // A server that denies the tag strips it, leaving an empty TAGMSG the server then rejects.
        if (!clientTagAllowed("typing")) return
        // Behind flood pacing it would arrive stale and hold up the message being typed.
        if (sendBacklogMs() > 0) return
        sendRaw("@+typing=$state TAGMSG $target")
    }

    /** Tells [target] we have read their messages up to [msgId]. */
    suspend fun sendReadReceipt(target: String, msgId: String) {
        if (!hasCap("message-tags") || !clientTagAllowed(READ_RECEIPT_TAG)) return
        sendBackground("@+$READ_RECEIPT_TAG=${escapeIrcTagValue(msgId)} TAGMSG $target")
    }
    /**
     * Send a draft/message-reactions emoji reaction to [msgId] in [target].
     * Requires the message-tags cap (reactions use client-only tags).
     * Pass [remove] = true to un-react (sends +draft/unreact, plus +draft/react-removed for older receivers).
     * False when nothing was sent: no message-tags, or the server's CLIENTTAGDENY drops the tag,
     * which would leave an empty TAGMSG the server doesn't pass on.
     */
    suspend fun sendReaction(target: String, msgId: String, emoji: String, remove: Boolean = false): Boolean {
        if (!reactionsPass()) return false
        // Stripped react tag leaves an empty TAGMSG; the reply tag alone carries no reaction.
        // Removal: the react client-tag spec (Feb 2026) uses +draft/unreact; the older
        // message-reactions form is +draft/react-removed. Send every form the server's
        // CLIENTTAGDENY permits so either generation of receiver sees the removal
        // un-reacting twice is idempotent, so double delivery is harmless.
        val removalTags = if (remove) {
            listOf("draft/unreact", "draft/react-removed").filter { clientTagAllowed(it) }
        } else emptyList()
        if (if (remove) removalTags.isEmpty() else !clientTagAllowed("draft/react")) return false
        // Single IRCv3 tag group - the optional label, the react tag, and the reply
        // tag must share one '@...' prefix joined by ';'. Emitting "@label=… @+draft/…"
        // as two groups is malformed and strict servers reject it.
        val tagPairs = buildList {
            if (hasCap("labeled-response")) add("label=${nextLabel()}")
            val reaction = escapeIrcTagValue(emoji.trim())
            if (remove) {
                for (t in removalTags) add("+$t=$reaction")
            } else {
                add("+draft/react=$reaction")
            }
            add("+draft/reply=${escapeIrcTagValue(msgId)}")
            add("+reply=${escapeIrcTagValue(msgId)}")
        }
        sendRaw(tagPairs.joinToString(";", prefix = "@", postfix = " ") + "TAGMSG $target")
        return true
    }

    /**
     * draft/metadata-2 command helper. [target] is a nick or channel; "*" means
     * ourselves and is the required form before registration completes.
     */
    suspend fun sendMetadata(target: String, subcommand: String, args: String = "") {
        if (!hasCap("draft/metadata-2")) return
        val tail = args.trim()
        sendRaw("METADATA $target ${subcommand.uppercase(Locale.ROOT)}" + if (tail.isEmpty()) "" else " $tail")
    }

    /** Set (or, with a null/blank value, remove) one of our own metadata keys. */
    suspend fun setOwnMetadata(key: String, value: String?) {
        if (!hasCap("draft/metadata-2")) return
        val v = value?.trim()
        if (v.isNullOrEmpty()) sendRaw("METADATA * SET $key")
        else sendRaw("METADATA * SET $key :$v")
    }

    /**
     * draft/account-registration: register an account. Password is sent as the
     * trailing parameter so it may contain spaces. Account/email default to "*"
     * (server picks the nick / no email) when blank. Same wire form the /register
     * slash command builds; used by the guided registration dialog.
     */
    suspend fun sendRegister(account: String, email: String, password: String) {
        if (!hasCap("draft/account-registration")) return
        val acct = account.trim().ifBlank { "*" }
        val mail = email.trim().ifBlank { "*" }
        sendRaw("REGISTER $acct $mail :$password")
    }

    /** draft/account-registration: verify a pending account with an emailed code. */
    suspend fun sendVerify(account: String, code: String) {
        if (!hasCap("draft/account-registration")) return
        val acct = account.trim().ifBlank { pendingVerifyAccount ?: currentNick }
        sendRaw("VERIFY $acct :${code.trim()}")
    }

    suspend fun sendRedact(target: String, msgId: String, reason: String? = null) {
        if (!hasCap("draft/message-redaction")) return
        val tail = reason?.trim()?.takeIf { it.isNotEmpty() }?.let { " :$it" } ?: ""
        sendRaw("REDACT $target $msgId$tail")
    }

    /**
     * Ask for the targets with stored history (CHATHISTORY TARGETS), to find buffers, PMs
     * especially, that gained messages while offline. Replies arrive as [IrcEvent.HistoryTarget].
     * Only with draft/chathistory. Now goes first: the limit counts from the first bound, as
     * for BETWEEN, so the server keeps the most recently active targets, not the oldest.
     */
    suspend fun requestChatHistoryTargets(limit: Int = 50) {
        if (!hasChathistoryCap()) return
        if (!historyTimestampOk()) return
        val from = historyEpochTimestamp()
        val now = historyTimestamp(java.time.Instant.now())
        sendRaw("${labelTag()}CHATHISTORY TARGETS timestamp=$now timestamp=$from ${clampHistoryLimit(limit)}")
    }

    /** Send a CTCP request, framed in \u0001. Returns the send id as [privmsg] does. */
    suspend fun ctcp(target: String, payload: String): Long? = privmsg(target, "\u0001$payload\u0001")

    /** Run the slash command [cmdLine], given without its slash, as typed in [currentBuffer]. */
    suspend fun handleSlashCommand(cmdLine: String, currentBuffer: String) = runSlashCommand(cmdLine, currentBuffer)

    /**
     * Forgets what the server offered in ISUPPORT and what this connection sent it for the
     * notify list, SILENCE and PROTOCTL. Run for each connection, and again when a bouncer's own
     * connection to the network comes back, so the new 005 lines fill it fresh. The notify list
     * and SILENCE masks the app handed over stay, and go out again once the method is known.
     * CHANTYPES, CASEMAPPING and PREFIX stay too, as for a withdrawn token: changing them would
     * re-key buffers and member lists, and the new 005 sets them.
     */
    internal fun resetServerFeatures() {
        isBitlBee = false
        statusMsg = null
        chanModes = null
        serverLinelen = null
        whoxSupported = false
        wallchops = false
        elistTokens = null
        monitorLimit = -1
        privmsgTargetMax = Int.MAX_VALUE
        watchLimit = -1
        synchronized(notifyLock) {
            isonPending = 0
            isonAgain = false
            isonOwners.clear()
            isonSeen.clear()
            isonOnline.clear()
            silenceSent.clear()
        }
        notifyStarted = false
        notifyMotdDone = false
        silenceLimit = -1
        protoctlAsked.clear()
        clientTagDeny = null
        filehostUrl = null
        networkIconUrl = null
        botModeChar = null
        userModes = ""
        bouncerNetId = null
        safeRate = false
        extbanPrefix = null
        extbanTypes = null
        accountExtban = null
        chatHistoryLimit = 0
        utf8OnlyServer = false
        msgRefTypes = emptyList()
        refusedRefTypes = emptySet()
        vapidPublicKey = null
        vapidBecameReady = false
        lengthLimits.clear()
        knockSupported = false
        modesPerLine = 3
        chanLimits.clear()
    }

    /**
     * Time between our pings: 60 s direct, 90 s through a bouncer, stretched while backgrounded
     * ([ConnectionConstants.BACKGROUND_PING_INTERVAL_MS]) but kept under the read timeout.
     */
    internal fun pingIntervalMs(): Long = when {
        pingIntervalForTestMs != null -> pingIntervalForTestMs!!
        !AppVisibility.isForeground -> ConnectionConstants.BACKGROUND_PING_INTERVAL_MS
        isBouncer -> 90_000L
        else -> 60_000L
    }

    fun events(): Flow<IrcEvent> = channelFlow {
        send(IrcEvent.Status(tr(R.string.core_connecting)))

        val s = openSocketOrReport() ?: return@channelFlow

        socket = s

        // If TLS is enabled put TLS session info in the server buffer.
        tlsInfo()?.takeIf { it.isNotBlank() }?.let { info ->
            send(IrcEvent.ServerText("*** " + tr(R.string.core_tls, info)))
        }

        // Set up encoding-aware I/O using EncodingHelper
        val inputStream = s.getInputStream()
        val outputStream = s.getOutputStream()

        // Serialises every write to [outputStream]. See writeLine() below for why this is
        // needed. Local to this events() invocation so each new connection gets a fresh
        // mutex and we can't accidentally hold a stale lock across reconnects.
        val writeMutex = Mutex()

        // Wrap the raw socket InputStream in a BufferedInputStream so EncodingLineReader's
        // byte-by-byte read() loop draws from an 8 KB in-memory buffer instead of issuing
        // a JNI syscall per byte. On a busy channel this can be thousands of syscalls/sec.
        val bufferedInput = java.io.BufferedInputStream(inputStream, 8192)

        // Create line reader with encoding detection
        val lineReader = EncodingLineReader(bufferedInput, config.encoding)

        // Only notify about the encoding when a non-default encoding is explicitly configured.
        // Auto-detect mode is silent on connect - a notification fires later only if a
        // non-UTF-8 encoding is actually detected (see the encodingNotified block below).
        if (!config.encoding.equals("auto", ignoreCase = true) &&
            !config.encoding.equals("UTF-8", ignoreCase = true)) {
            send(IrcEvent.ServerText("*** " + tr(R.string.core_using_encoding, config.encoding)))
        }

        suspend fun writeLine(unsafe: String) = withContext(Dispatchers.IO) {
            // Registration, PONG and the nick-reclaim retries come here without sendLine's
            // cleaning, and carry the nick, real name and server password, which an imported
            // backup could hold with a line break in: one line only, always.
            val line = unsafe.replace("\r", "").replace("\n", " ").replace("\u0000", "")
            // Raw log, outgoing. Hooked here rather than in sendRaw so lines that bypass
            // the outbound queue (registration, PONG, the nick-reclaim retries) are logged
            val redacted = redactRawLine(line)
            if (rawLogEnabled) trySend(IrcEvent.RawLine(true, redacted))
            noteRecentRaw(true, redacted)
            // UTF8ONLY (ISUPPORT) overrides the connection's encoding, so a legacy profile
            // encoding never sends non-UTF-8 bytes to a server that rejects them.
            val utf8Only = config.capPrefs.utf8Only && utf8OnlyServer
            val enc = if (utf8Only) "UTF-8" else lineReader.encoding
            val bytes = EncodingHelper.encode(line, enc)
            // Combine payload + CRLF into one array so we issue a single write() syscall
            // instead of two, and avoid allocating a new CRLF ByteArray each time.
            val packet = ByteArray(bytes.size + CRLF.size)
            bytes.copyInto(packet)
            CRLF.copyInto(packet, destinationOffset = bytes.size)
            // Writes are serialised: several coroutines write on different threads, and interleaved
            // writes corrupt the line (or the TLS record). The mutex is FIFO, so PINGs aren't
            // starved by a burst of traffic.
            writeMutex.withLock {
                outputStream.write(packet)
                outputStream.flush()
            }
        }

        writeNow = { line -> writeLine(line) }

        val writerJob = launch(Dispatchers.IO) { runWriter(s) { writeLine(it) } }

        // Registration / SASL watchdog: if 001 has not arrived within
        // REGISTRATION_TIMEOUT_MS the server may be ignoring us or SASL has stalled.
        val registrationWatchdogJob = launch { watchRegistration(s) }

        val pingJob = launch { runPings(s) { writeLine(it) } }

        // Waiting bans that hear nothing in time are said to have failed. It sleeps until the
        // oldest is due and wakes only while one waits.
        launch {
            for (ignored in pendingBanQueued) {
                while (true) {
                    delay((nextPendingBanDueMs() ?: break) + 1)
                    pruneExpiredPendingBans().forEach { reportTimedOutBan(it) }
                }
            }
        }

        // Collect command events and forward to the flow
        launch {
            for (event in commandEvents) {
                send(event)
            }
        }

        val irc = IrcSession(config, rng).also { it.strings = strings }
        sessionRef = irc
        // Read-loop state lives in class fields so the handlers outside events() can reach it.
        // Reset it on every events() invocation (one IrcClient may technically be reused,
        // although in practice we create a fresh one per connect).
        resetReadLoopState()

        val numericHandlers = buildNumericHandlers(this, { writeLine(it) }, registrationWatchdogJob)

		try {
			sendRegistration { writeLine(it) }
			readLines(lineReader, irc, numericHandlers) { writeLine(it) }

			// If the user requested a disconnect, don't surface "EOF" as an error.
			if (userClosing) {
				sendDisconnectedOnce(
					lastQuitReason ?: tr(R.string.core_disconnected),
					lastQuitCode,
				)
			} else {
				val cause = localCloseCause
				if (cause != null) sendDisconnectedOnce(cause.first, cause.second)
				else sendDisconnectedOnce(tr(R.string.core_disconnected), DisconnectCode.EOF)
			}
		} catch (t: Throwable) {
			val msg = friendlyErrorMessage(t)
			val cause = localCloseCause
			if (userClosing) {
				sendDisconnectedOnce(lastQuitReason ?: tr(R.string.core_disconnected), lastQuitCode)
			} else if (cause != null) {
				// We closed the socket (watchdog or failed write): say why, not "Socket closed".
				sendDisconnectedOnce(cause.first, cause.second)
			} else if (t is java.net.SocketTimeoutException) {
				// Read timeout: socket silent for 150 s (Doze/NAT killed it).
				// Reconnect quietly without showing a red error banner.
				sendDisconnectedOnce(
					tr(R.string.core_err_connection_timed_out),
					DisconnectCode.READ_TIMEOUT,
				)
			} else {
				// One Disconnected event prefixed with "Connection error: …".
				sendDisconnectedOnce(
					tr(R.string.core_disconnect_connection_error, msg),
					errorCode(t),
				)
			}
		} finally {
			joinedChannelCases.clear()
			runCatching { writerJob.cancel() }
			// Nothing will write them out now: closed, so a send drops its line rather than wait
			// for room in a full queue for good. A reconnect makes a new client.
			runCatching { outbound.close() }
			runCatching { outboundAutomatic.close() }
			runCatching { outboundBackground.close() }
			// Nothing written on this connection will be answered now.
			synchronized(awaitingEchoes) { awaitingEchoes.clear() }
			synchronized(modeQueries) { modeQueries.clear() }
			synchronized(whoRequests) { whoRequests.clear() }
			modeReplyOpen = null
			runCatching { pingJob.cancel() }
			runCatching { registrationWatchdogJob.cancel() }
			// Attempt graceful SSL close_notify only when the connection ended cleanly
			// (i.e. the user requested a disconnect, not an error path). Calling
			// shutdownOutput() on a socket that already got an SSL_ERROR_SYSCALL or a
			// BoringSSL "Success" error causes a second SSLException that can confuse
			// the reconnect state machine on some devices. Safe to skip on error paths
			// because the server will time out the half-open session anyway.
			// Not on a socket disconnect() has already closed: setting a timeout on a closed TLS
			// socket aborts the whole app inside Conscrypt, past runCatching's reach.
			if (userClosing && !s.isClosed) {
				runCatching {
					(s as? SSLSocket)?.let { ssl ->
						ssl.soTimeout = 2_000  // don't hang waiting for close_notify echo
						runCatching { ssl.shutdownOutput() }
					}
				}
			}
			runCatching { s.close() }
			// The loops started for this connection, such as the notify list's poll and getting the
			// nick back, end with it. Left running they kept this flow open for good, and went on
			// writing to a socket that had gone.
			coroutineContext.cancelChildren()
		}
	}

    /**
     * Opens the socket for [events]. A failure is reported here, with the events its cause calls
     * for and one Disconnected, and gives null.
     */
    private suspend fun ProducerScope<IrcEvent>.openSocketOrReport(): Socket? {
        // Opening can't be interrupted. A socket that opens after the connection was closed, or
        // its job cancelled, as on a change of network, is closed at once: [forceClose] couldn't
        // reach it, and there must never be two live sockets.
        var opened: Socket? = null
        return try {
            val s = withContext(Dispatchers.IO) { openSocket().also { opened = it } }
            if (userClosing) {
                runCatching { s.close() }
                sendDisconnectedOnce(lastQuitReason ?: tr(R.string.core_disconnected), lastQuitCode)
                return null
            }
            s
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) {
                runCatching { opened?.close() }
                throw t
            }
            // TOFU pin mismatch gets its own structured event so the UI can show the
            // stored-vs-actual fingerprints and the user can make an informed choice
            // (legitimate cert renewal vs. suspected MITM).
            if (t is TlsFingerprintMismatchException) {
                send(IrcEvent.TlsFingerprintChanged(stored = t.stored, actual = t.actual))
                sendDisconnectedOnce(
                    tr(R.string.core_disconnect_tls_fingerprint_changed),
                    DisconnectCode.TLS_FINGERPRINT_CHANGED,
                )
                return null
            }
            if (t is TlsFingerprintUnconfirmedException) {
                send(IrcEvent.TlsFingerprintFirstSeen(t.actual))
                sendDisconnectedOnce(
                    tr(R.string.core_disconnect_tls_unconfirmed),
                    DisconnectCode.TLS_FINGERPRINT_UNCONFIRMED,
                )
                return null
            }
            if (t is TlsHostnameMismatchException) {
                send(IrcEvent.TlsHostnameMismatch(expected = t.expected, sans = t.identities))
                sendDisconnectedOnce(
                    tr(R.string.core_disconnect_tls_hostname_mismatch),
                    DisconnectCode.TLS_HOSTNAME_MISMATCH,
                )
                return null
            }
            val msg = friendlyErrorMessage(t)
            // One Disconnected event carrying the "Connect failed: …" prefix, which the ViewModel
            // renders with error styling. Mid-stream socket errors use a "Connection error: …"
            // prefix the same way.
            sendDisconnectedOnce(
                tr(R.string.core_disconnect_connect_failed, msg),
                connectFailureCode(t),
            )
            return null
        }
    }

    /**
     * The writer job of [events]: takes units off the outbound queues in order of priority, paces
     * them and writes their lines with [writeLine]. When a write fails it closes [s], so the read
     * loop notices.
     */
    @OptIn(ExperimentalCoroutinesApi::class)  // select's onTimeout
    private suspend fun runWriter(s: Socket, writeLine: suspend (String) -> Unit) {
        // flood pacing so bursts don't get us flood-disconnected mid-handshake.
        // Registration lines are exempt: servers are lenient before 001 and pacing them would
        // slow every connect. A `floodClock` tracks the virtual time by which the queued penalty
        // is "paid"; when it runs more than floodBurstMs ahead of now we wait for it to catch up.
        //
        // Bouncer connections are exempt.
        // On a clock that only goes forward: by the phone's own, setting it back held typed
        // lines until it caught up.
        var floodClock = monotonicMs()
        // A typed line that arrived while an automatic or background unit waited out its pacing,
        // and that unit, put back to go after it. One slot for each lane: a background unit held
        // back stays held while an automatic one is taken, and that can be held back in turn.
        var jumped: OutboundUnit? = null
        var heldAutomatic: OutboundUnit? = null
        var heldBackground: OutboundUnit? = null
        try {
            while (true) {
                // What the user typed, then what scripts and announcements say, then the
                // background queries: a held-back automatic line before another one.
                val unit = jumped?.also { jumped = null }
                    ?: outbound.tryReceive().getOrNull()
                    ?: heldAutomatic?.also { heldAutomatic = null }
                    ?: outboundAutomatic.tryReceive().getOrNull()
                    ?: heldBackground?.also { heldBackground = null }
                    ?: select<OutboundUnit?> {
                        // select favours the first clause, so typed lines go first.
                        outbound.onReceiveCatching { it.getOrNull() }
                        outboundAutomatic.onReceiveCatching { it.getOrNull() }
                        outboundBackground.onReceiveCatching { it.getOrNull() }
                    }
                    ?: break
                if (registered && !unpaced) {
                    val now = monotonicMs()
                    if (floodClock < now) floodClock = now
                    // Charge the whole unit, then write its lines back-to-back. Pacing
                    // between them would let other queued commands interleave, which is
                    // fatal inside a BATCH. An unpaced unit (multiline) costs one line's
                    // base penalty against later traffic but is never delayed.
                    val cost = if (unit.paced) {
                        floodPenaltyMs * unit.lines.size + unit.lines.sumOf { it.length } * floodPerCharMs
                    } else floodPenaltyMs
                    val ahead = if (unit.paced) floodClock + cost - now - floodBurstMs else 0L
                    if (ahead > 0) {
                        if (unit.background || unit.automatic) {
                            // Wait, but let a typed line that arrives meanwhile go first. A select
                            // takes the line or the timeout, never both: a receive cancelled by a
                            // timeout could take a line off the queue just as it ends, and lose it.
                            val typed = select<ChannelResult<OutboundUnit>?> {
                                outbound.onReceiveCatching { it }
                                onTimeout(ahead) { null }
                            }
                            if (typed != null) {
                                if (typed.isClosed) break
                                jumped = typed.getOrNull()
                                if (unit.background) heldBackground = unit else heldAutomatic = unit
                                continue
                            }
                        } else {
                            delay(ahead)
                        }
                    }
                    floodClock += cost
                }
                // Recorded before writing, so a reply can never arrive ahead of its record.
                unit.who?.let { trackWho(it) }
                noteSendsWritten(unit.sends)
                unit.onWrite?.invoke()
                // Whose each ISON is, in the order they go: the notify poll's wait in the
                // background lane, so one typed meanwhile can go ahead of them.
                for (line in unit.lines) if (line.startsWith("ISON ", ignoreCase = true)) {
                    synchronized(notifyLock) { isonOwners.addLast(unit.background) }
                }
                for (line in unit.lines) {
                    noteModeQuery(line, unit.silentModeQuery)
                    writeLine(line)
                }
            }
        } catch (t: Throwable) {
            // If writes start failing (common during network handovers or SSL close),
            // force-close the socket so the read loop can notice and emit Disconnected.
            if (!userClosing) {
                lastQuitReason = friendlyErrorMessage(t)
                lastQuitCode = errorCode(t)
                localCloseCause = (tr(R.string.core_disconnect_connection_error, lastQuitReason!!) to lastQuitCode)
                runCatching { s.close() }
            }
            // If userClosing, this is expected (socket was closed while a write was pending)
        }
    }

    /** The registration watchdog of [events]: closes [s] when 001 has not come in time. */
    private suspend fun ProducerScope<IrcEvent>.watchRegistration(s: Socket) {
        delay(registrationTimeoutMs)
        if (!registered && !userClosing) {
            lastQuitReason = tr(R.string.core_disconnect_registration_timeout)
            lastQuitCode = DisconnectCode.REGISTRATION_TIMEOUT
            localCloseCause = (lastQuitReason!! to lastQuitCode)
            send(IrcEvent.Error(
                tr(
                    R.string.core_error_registration_timeout,
                    registrationTimeoutMs / 1000,
                ),
                transient = true,
            ))
            runCatching { s.close() }
        }
    }

    /**
     * The ping job of [events]: sends our lag PING with [writeLine] every [pingIntervalMs], and
     * closes [s] when nothing at all has arrived for the ping timeout.
     */
    private suspend fun runPings(s: Socket, writeLine: suspend (String) -> Unit) {
        // Wait a moment so the socket is fully established.
        delay(pingIntervalForTestMs ?: 5_000)
        while (true) {
            // Recomputed every cycle, so foreground changes apply on the next ping. On the beat
            // every connection keeps, so their pings go out together and wake the radio once.
            delay(msUntilBeat(pingIntervalMs()))

            // Liveness is decided by whether ANY data has arrived recently, not by
            // whether our lag-ping token came back.A link is dead only when it has gone genuinely silent:
            // no PONG, no server PING, no message at all for PING_TIMEOUT_MS. We still
            // send our own PING below to elicit traffic on an otherwise-idle (but
            // healthy) connection so lastInboundAtMs keeps refreshing.
            val now = System.currentTimeMillis()
            if (!userClosing && monotonicMs() - lastInboundAtMs > pingTimeoutMs) {
                lastQuitReason = tr(R.string.core_disconnect_ping_timeout)
                lastQuitCode = DisconnectCode.PING_TIMEOUT
                localCloseCause = (lastQuitReason!! to lastQuitCode)
                runCatching { s.close() }
                continue
            }

            val token = "hexlag-$now"
            // Timed after the wait, so its jitter isn't counted, and before the write, so the
            // PONG can never come back before it's set.
            regularLagPing = LagPing(token, monotonicMs())
            val writeResult = runCatching { writeLine("PING :$token") }
            if (writeResult.isFailure && !userClosing) runCatching { s.close() }
        }
    }

    /** Clears the read-loop state held in class fields, at the start of each [events]. */
    private fun resetReadLoopState() {
        historyRequested.clear()
        namesRequested.clear()
        historyExpectUntil.clear()
        joinsSent.clear()
        selfJoinServerMs.clear()
        serverClockOffsetMs = 0L
        serverClockFromEcho = false
        serverClockKnown = false
        zncLastSeen.clear()
        openPlaybackBatches.clear()
        playbackBatchTargets.clear()
        openNetsplitBatches.clear()
        netsplitBuffer.clear()
        netsplitServers.clear()
        registeredQuits.clear()
        registeredRejoins.clear()
        monitorListBuffer.clear()
        watchListBuffer.clear()
        synchronized(notifyLock) {
            notifyWatched.clear()
            notifyRemovedEarly.clear()
            silenceWanted.clear()
        }
        notifyListGiven = false
        silenceGiven = false
        resetServerFeatures()
        lastHistoryRefType = null
        chathistoryBatchTargets.clear()
        batchLabels.clear()
        chathistoryBatchLines.clear()
        chathistoryBatchNewest.clear()
        overlapTargets.clear()
        synchronized(pendingSearches) { pendingSearches.clear() }
        searchBatches.clear()
        pendingVerifyAccount = null
        openMultilineBatches.clear()
    }

	/** Sends the registration lines with [writeLine]: PASS when there is one, CAP LS, NICK and USER. */
	private suspend fun ProducerScope<IrcEvent>.sendRegistration(writeLine: suspend (String) -> Unit) {
		send(IrcEvent.Status(tr(R.string.core_negotiating_caps)))
		// PASS goes first. The password gets a leading colon only when it contains a space or
		// starts with one, as some bouncers don't strip it. It is skipped for a bouncer when SASL
		// is also configured, since the bouncer would treat it as a second login attempt.
		val skipPass = config.sasl is SaslConfig.Enabled && config.isBouncer
		if (!skipPass) {
			// effectivePassLine prepends the bouncer username + network selector when
			// applicable (e.g. "alice/libera:secret") so the bouncer can route the
			// connection to the right upstream. For non-bouncer profiles or already-
			// hand-formatted passwords, this is a no-op pass-through.
			config.effectivePassLine(config.serverPassword)?.let { pw ->
				writeLine(if (pw.contains(' ') || pw.startsWith(':')) "PASS :$pw" else "PASS $pw")
			}
		}
		writeLine("CAP LS 302")
		writeLine("NICK ${config.nick}")
		writeLine("USER ${config.effectiveAuthIdentity(config.username)} 0 * :${config.realname}")
		send(IrcEvent.Connected("${config.host}:${config.port}"))
	}

	/**
	 * The read loop of [events]: reads lines from [lineReader] until the connection ends, and hands
	 * each parsed one to [handleLine].
	 */
	private suspend fun ProducerScope<IrcEvent>.readLines(
		lineReader: EncodingLineReader,
		irc: IrcSession,
		numericHandlers: Map<String, NumericHandler>,
		writeLine: suspend (String) -> Unit,
	) {
		// Track if we've notified about encoding detection
		var encodingNotified = false

		// Track oversize-line drops so we surface a single user-visible notice on
		// the first occurrence per connection. Further drops are silent to avoid
		// a torrent of status messages if a server is wedged emitting huge lines.
		var truncatedNotified = false
		var lastTruncatedCount = 0

		// Seed the liveness clock at connection time so a server that completes the
		// socket/TLS handshake but then says nothing still gets a full PING_TIMEOUT_MS
		// grace window before the stall detector acts (rather than tripping instantly
		// off the 0L default).
		lastInboundAtMs = monotonicMs()

		while (true) {
			val prevEncoding = lineReader.encoding
			val line = withContext(Dispatchers.IO) { lineReader.readLine() } ?: break

			// Raw log, incoming. Before parsing, so a line we fail to parse is still visible.
			if (rawLogEnabled && line.isNotEmpty()) send(IrcEvent.RawLine(false, redactRawLine(line)))
			if (line.isNotEmpty()) noteRecentRaw(false, line)

			// Any successful read proves the link is alive, stamp it before parsing so
			// every kind of inbound line (PONG with or without our token, server PING,
			// PRIVMSG, even a truncated oversize line) refreshes liveness. The ping
			// coroutine reads this instead of requiring our lag-ping token to be echoed.
			lastInboundAtMs = monotonicMs()

			// A truncated line returned as "" — skip parsing, but surface the fact
			// to the user once so they know something was dropped rather than
			// silently swallowed.
			if (lineReader.truncatedLineCount > lastTruncatedCount) {
				lastTruncatedCount = lineReader.truncatedLineCount
				if (!truncatedNotified) {
					truncatedNotified = true
					send(IrcEvent.ServerText(
						"*** " + tr(R.string.core_oversize_line_dropped)
					))
				}
				continue
			}

			// Notify user if encoding was auto-detected and changed
			if (!encodingNotified && lineReader.hasDetectedNonUtf8() && prevEncoding != lineReader.encoding) {
				// Give the detected encoding a friendly label (e.g. "Cyrillic (Windows-1251)")
				val enc = lineReader.encoding
				val label = when (enc.uppercase().replace("-", "").replace("_", "")) {
					"WINDOWS1251", "CP1251" -> tr(R.string.enc_cyrillic) + " (Windows-1251)"
					"WINDOWS1252", "CP1252" -> tr(R.string.enc_western) + " (Windows-1252)"
					"WINDOWS1256", "CP1256" -> tr(R.string.enc_arabic) + " (Windows-1256)"
					"WINDOWS1254", "CP1254" -> tr(R.string.enc_turkish) + " (Windows-1254)"
					"WINDOWS1253", "CP1253" -> tr(R.string.enc_greek) + " (Windows-1253)"
					"WINDOWS1255", "CP1255" -> tr(R.string.enc_hebrew) + " (Windows-1255)"
					"KOI8R" -> tr(R.string.enc_cyrillic) + " (KOI8-R)"
					"KOI8U" -> tr(R.string.enc_cyrillic) + " (KOI8-U)"
					"ISO88591" -> "Latin-1 (ISO-8859-1)"
					"ISO88592" -> tr(R.string.enc_central) + " (ISO-8859-2)"
					"ISO88597" -> tr(R.string.enc_greek) + " (ISO-8859-7)"
					"ISO88598" -> tr(R.string.enc_hebrew) + " (ISO-8859-8)"
					"ISO88599" -> tr(R.string.enc_turkish) + " (ISO-8859-9)"
					"GBK", "GB2312", "GB18030" -> tr(R.string.enc_chinese) + " ($enc)"
					"SHIFTJIS", "SHIFTJIS2004" -> tr(R.string.enc_japanese) + " (Shift_JIS)"
					"EUCJP" -> tr(R.string.enc_japanese) + " (EUC-JP)"
					"EUCKR" -> tr(R.string.enc_korean) + " (EUC-KR)"
					else -> enc
				}
				send(IrcEvent.ServerText("*** " + tr(R.string.core_legacy_encoding, label)))
				encodingNotified = true
			}

			send(IrcEvent.ServerLine(line))
			val msg = parser.parse(line) ?: continue
			if (searchBatches.isNotEmpty() && collectSearchLine(msg)) continue
			noteSender(msg)
			noteServerClock(msg)
			// A line a handler can't cope with is logged and skipped. It must not end the connection:
			// a bouncer would replay it after reconnecting, and the client would loop.
			try {
				handleLine(msg, irc, numericHandlers, writeLine)
			} catch (e: kotlinx.coroutines.CancellationException) {
				throw e
			} catch (e: kotlinx.coroutines.channels.ClosedSendChannelException) {
				throw e
			} catch (e: java.io.IOException) {
				throw e
			} catch (t: Throwable) {
				android.util.Log.w("IrcCore", "skipped a line that failed to process: ${msg.command}", t)
			}
		}
	}

	/**
	 * Handles one parsed line from the server: PING and PONG, the nick replies, the session's
	 * handshake, batches, and then the numerics and commands.
	 */
	private suspend fun ProducerScope<IrcEvent>.handleLine(
		msg: IrcMessage,
		irc: IrcSession,
		numericHandlers: Map<String, NumericHandler>,
		writeLine: suspend (String) -> Unit,
	) {
		// Count the line against its chathistory batch before anything decides
		// whether to display it. Whether a batch was empty is a fact about the wire,
		// not about how many of its lines we chose to show.
		countChathistoryLine(msg.tags)
		if (seenInLastSecond(msg)) return
		closeModeReplyBefore(msg)
		noteQueryAnswer(msg)

		if (msg.command == "PING") {
			val payload = msg.trailing ?: msg.params.firstOrNull() ?: ""
			writeLine("PONG :$payload")
			return
		}

		if (msg.command == "PONG") {
			// Liveness was already refreshed by lastInboundAtMs when this line was read;
			// the token only feeds the lag readout. Servers that don't echo our token just
			// show no lag figure.
			val payload = msg.trailing ?: msg.params.lastOrNull() ?: ""
			if (payload == ZNC_PLAYED_TOKEN) {
				onPlaybackDone?.invoke()
				return
			}
			val regular = regularLagPing?.takeIf { it.token == payload }
			val ping = regular ?: askedLagPing?.takeIf { it.token == payload }
			if (ping != null) {
				if (regular != null) regularLagPing = null else askedLagPing = null
				val lag = (monotonicMs() - ping.sentAtMs).coerceAtLeast(0L)
				lastLagMs = lag
				send(IrcEvent.LagUpdated(lag))
			}
			return
		}

		if (handleNickReply(msg, writeLine)) return

		runSessionActions(msg, irc, writeLine)

		// BATCH tracking (used for draft/chathistory, draft/event-playback, labeled-response).
		if (msg.command == "BATCH") {
			handleBatch(msg)
			return
		}

		handleReply(msg, irc, numericHandlers)
	}

	/**
	 * Handles the replies about our nick: a refused change, and a nick that is erroneous, in use or
	 * held, for which another is tried with [writeLine] before registration. True when [msg] was
	 * one of these and needs nothing more.
	 */
	private suspend fun ProducerScope<IrcEvent>.handleNickReply(msg: IrcMessage, writeLine: suspend (String) -> Unit): Boolean {
		// A hard refusal of a nick change. Some IRCd's answer /NICK with 400 ERR_UNKNOWNERROR
		// "NICK :You must use your account name as your nickname" when nick-reservation
		// is strict; other ircds use 447 ERR_CANTCHANGENICK. Retrying can never succeed
		// 435, banned on a channel, so no nick change while that lasts: stop regaining, as
		// ZNC's keepnick does. The server's reason is shown as it is.
		if (msg.command == "435" && regainingNick != null) {
			regainingNick = null
			nickFreed.trySend(Unit)
		}
		// The nick being regained refused outright: 432, reserved or not allowed, or 437, held,
		// as by services or a nick delay. Asking again would only bring the same error each time.
		// A 437 for a channel is a join, not this.
		if ((msg.command == "432" || msg.command == "437") &&
			regainingNick?.let { nickEquals(msg.params.getOrNull(1).orEmpty(), it) } == true) {
			regainingNick = null
			nickFreed.trySend(Unit)
		}

		if ((msg.command == "400" && msg.params.getOrNull(1).equals("NICK", true)) ||
			msg.command == "447"
		) {
			val already = nickChangeRefused
			nickChangeRefused = true
			if (!already) {
				val why = msg.trailing ?: msg.params.lastOrNull() ?: ""
				send(IrcEvent.Error(tr(R.string.core_nick_change_refused, why)))
			}
			return true
		}

		// 432 ERR_ERRONEUSNICKNAME before registration: the server won't take this nick at
		// all, so a suffix can't help. Try the alt nick, then a plain one any server accepts.
		if (msg.command == "432" && !registered) {
			// soju sends its login's name mismatches as 432 too ("Network name mismatch in
			// usernames"): a login problem, which another nick wouldn't fix.
			val why = msg.trailing.orEmpty()
			if (why.contains("mismatch in usernames", ignoreCase = true)) {
				send(IrcEvent.AuthFailed(reason = why, source = "SOJU_MISMATCH"))
				return true
			}
			val rejected = msg.params.getOrNull(1)?.takeIf { it != "*" } ?: lastNickTried ?: config.nick
			val alt = config.altNick
			if (!triedAltNick && !alt.isNullOrBlank() && alt != rejected) {
				triedAltNick = true
				lastNickTried = alt
				writeLine("NICK $alt")
				send(IrcEvent.Status(tr(R.string.core_nick_erroneous_next, rejected, alt)))
			} else if (!usingSafeNick) {
				usingSafeNick = true
				val next = SAFE_NICK_BASE + (1000 + rng.nextInt(9000)).toString()
				lastNickTried = next
				writeLine("NICK $next")
				send(IrcEvent.Status(tr(R.string.core_nick_erroneous_next, rejected, next)))
			} else {
				// No nick will do: stop here rather than wait for the server's timeout and
				// try the same again on every reconnect.
				send(IrcEvent.Error(tr(R.string.core_nick_erroneous_give_up, rejected)))
				send(IrcEvent.AuthFailed(reason = why.ifBlank { rejected }, source = "NICK"))
				writeLine("QUIT")
			}
			return true
		}

		// 437 ERR_UNAVAILRESOURCE before registration means the nick is held for now
		// (nick delay, or reserved by services), which is handled like a nick in use.
		// After registration, a 433 answering a /nick we sent is shown. Others, such as
		// Ergo's queued ones for nicks tried before SASL finished, are not.
		if (msg.command == "433" && registered) {
			if (nickChangeSent) {
				nickChangeSent = false
				val taken = msg.params.getOrNull(1)?.takeIf { it != "*" } ?: ""
				send(IrcEvent.Error(tr(R.string.core_nick_taken, taken)))
			}
			return true
		}
		if (msg.command == "433" || (msg.command == "437" && !registered)) {
			// Ignore 433 after successful registration — Ergo (and other servers with
			// SASL nick-reclaim) may send queued 433s for nicks tried pre-SASL after
			// the 001 welcome is already issued with the correct nick. Acting on them
			// would cause an endless collision loop.
			if (!registered) {
				// A server that cuts a long nick to its NICKLEN reports the cut nick, so a
				// suffix appended past that length would be cut off again on every retry.
				val sent = lastNickTried ?: config.nick
				val rejected = msg.params.getOrNull(1)?.takeIf { it != "*" }
				if (rejected != null && rejected.length < sent.length) observedNickLen = rejected.length
				val alt = config.altNick
				if (!triedAltNick && !alt.isNullOrBlank()) {
					triedAltNick = true
					lastNickTried = alt
					writeLine("NICK $alt")
					send(IrcEvent.Status(tr(R.string.core_nick_in_use_alt, alt)))
				} else {
					val suffix = "_" + (1000 + rng.nextInt(9000)).toString()
					val base = if (usingSafeNick) SAFE_NICK_BASE else alt?.takeIf { it.isNotBlank() } ?: config.nick
					val room = observedNickLen?.let { (it - suffix.length).coerceAtLeast(1) } ?: base.length
					val next = base.take(room) + suffix
					lastNickTried = next
					writeLine("NICK $next")
					send(IrcEvent.Status(tr(R.string.core_nick_in_use_next, next)))
				}
			}
			return true
		}

		return false
	}

	/** Gives [msg] to the session's handshake state machine and carries out what it asks for. */
	private suspend fun ProducerScope<IrcEvent>.runSessionActions(
		msg: IrcMessage,
		irc: IrcSession,
		writeLine: suspend (String) -> Unit,
	) {
		// Guard the session state machine: the SCRAM path can throw from the JCE
		// primitives. A failure is reported as an Error event rather than ending the
		// connect coroutine.
		val hsActions = runCatching { irc.onMessage(msg) }.getOrElse { t ->
			send(IrcEvent.Error(tr(R.string.core_sasl_handler_error, t.message ?: t.javaClass.simpleName)))
			emptyList()
		}
		for (a in hsActions) when (a) {
			is IrcAction.Send -> writeLine(a.line)
			is IrcAction.EmitStatus -> send(IrcEvent.Status(a.text))
			is IrcAction.EmitError -> send(IrcEvent.Error(a.text))
			is IrcAction.EmitCapNew -> send(IrcEvent.CapNew(a.caps))
			is IrcAction.EmitCapDel -> send(IrcEvent.CapDel(a.caps))
			is IrcAction.EmitSts -> send(IrcEvent.StsReceived(config.host, config.useTls, a.port, a.durationSec))
			is IrcAction.EmitAuthFailed -> send(IrcEvent.AuthFailed(reason = a.reason, source = "SASL"))
		}
	}

	/** Handles a BATCH line: [openBatch] for its start, [closeBatch] for its end. */
	private suspend fun ProducerScope<IrcEvent>.handleBatch(msg: IrcMessage) {
		// allParams, not params: any of these three can arrive as the trailing
		// parameter and mean exactly the same thing.
		val idToken = msg.allParams.getOrNull(0) ?: return
		if (idToken.startsWith("+")) {
			openBatch(msg, idToken.drop(1))
		} else if (idToken.startsWith("-")) {
			closeBatch(idToken.drop(1))
		}
	}

	/** Records the batch [id] that [msg] opens, by its type. */
	private suspend fun ProducerScope<IrcEvent>.openBatch(msg: IrcMessage, id: String) {
		val type = msg.allParams.getOrNull(1) ?: ""
		if (type.contains("chathistory", ignoreCase = true) ||
			type.contains("event-playback", ignoreCase = true) ||
			type.contains("playback", ignoreCase = true)
		) {
			openPlaybackBatches.add(id)
			msg.allParams.getOrNull(2)?.takeIf { isChannelName(it) }
				?.let { playbackBatchTargets[id] = it }
		}
		// A CHATHISTORY batch names its target in param 2, which may be a nick
		// as readily as a channel. Recorded and announced so the ViewModel can
		// tell an explicit backfill's reply from ordinary catch-up replay.
		// A server wrapping its reply in a labeled-response batch puts the label
		// on the wrapper, so the inner batch looks up to its parent.
		val batchLabel = msg.tags["label"]?.takeIf { it.isNotBlank() }
			?: msg.tags["batch"]?.let { batchLabels[it] }
		if (batchLabel != null) {
			if (batchLabels.size >= MAX_TRACKED_BATCHES) {
				batchLabels.remove(batchLabels.keys.first())
			}
			batchLabels[id] = batchLabel
		}
		if (type.equals("soju.im/search", ignoreCase = true)) openSearchBatch(id, batchLabel)
		if (type.equals("soju.im/client-cert", ignoreCase = true) && clientCertBatches.size < MAX_TRACKED_BATCHES) {
			clientCertBatches[id] = 0
		}
		if (type.contains("chathistory", ignoreCase = true)) {
			val histTarget = msg.allParams.getOrNull(2)?.takeIf { it.isNotBlank() }
			if (histTarget != null) {
				// Evict rather than refuse: refusing left the close event unsent.
				if (chathistoryBatchTargets.size >= MAX_TRACKED_BATCHES) {
					chathistoryBatchTargets.remove(chathistoryBatchTargets.keys.first())
				}
				chathistoryBatchTargets[id] = histTarget
				// draft/chathistory-end on the opener means this page is the last
				// one. Servers that probe limit+1 to detect truncation send a
				// complete final page of exactly the requested size, so page
				// length alone cannot tell the client when to stop asking.
				val complete = if (msg.tags.containsKey("draft/chathistory-end")) true else null
				send(IrcEvent.HistoryBatchStart(histTarget, batchLabel, complete))
			}
		}
		// Batches nest, and playback-ness is inherited: a multiline message
		// replayed through CHATHISTORY opens an inner draft/multiline batch tagged
		// with the outer one, and its lines reference the inner id. Record the
		// parent so those lines count as replay.
		val parentBatch = msg.tags["batch"]
		if (parentBatch != null && openPlaybackBatches.contains(parentBatch)) {
			openPlaybackBatches.add(id)
			playbackBatchTargets[parentBatch]?.let { playbackBatchTargets[id] = it }
		}
		// netsplit/netjoin: track so we can collapse the JOIN/QUIT flood.
		if (type.equals("netsplit", ignoreCase = true) || type.equals("netjoin", ignoreCase = true)) {
			openNetsplitBatches[id] = type.lowercase()
			// "BATCH +id netsplit irc.hub other.host": the servers are on the opening line.
			// A network hiding its links sends "*.net *.split" or "*.net *.join", no names at all.
			netsplitServers[id] = msg.allParams.drop(2).filter { it.isNotBlank() && !it.startsWith("*") }.joinToString(", ")
		}
		// IRCv3 multiline: BATCH +<id> draft/multiline <target>
		// Captures the target and the BATCH-level tags (server-time, msgid,
		// account, etc.); inner PRIVMSG/NOTICE lines tagged with batch=<id>
		// will be buffered instead of emitted, and flushed together when
		// BATCH -<id> closes.
		if (type.equals("draft/multiline", ignoreCase = true) ||
			type.equals("multiline", ignoreCase = true)
		) {
			val target = msg.allParams.getOrNull(2) ?: ""
			if (target.isNotBlank() && openMultilineBatches.size < multilineMaxOpenBatches) {
				openMultilineBatches[id] = MultilineBatchState(
					target = target,
					command = "PRIVMSG",  // overwritten on first inner line
					openTags = msg.tags,
					openSenderPrefix = msg.prefix,
				)
			}
		}
		// labeled-response: BATCH +<id> labeled-response - the reply batch for
		// a labeled outbound command (e.g. CHATHISTORY or PRIVMSG with echo-message).
		// We don't need to open any special state for it; incoming messages within
		// this batch already carry the label tag for correlation. The batch is
		// effectively a signal that the server is delivering a grouped reply.
		// We do NOT add it to openPlaybackBatches to avoid misclassifying the
		// echoed PRIVMSG reply as history.
	}

	/** Ends the batch [id]: forgets it, and sends what was held until it closed. */
	private suspend fun ProducerScope<IrcEvent>.closeBatch(id: String) {
		openPlaybackBatches.remove(id)
		playbackBatchTargets.remove(id)
		val closingLabel = batchLabels.remove(id)
		val closingLines = chathistoryBatchLines.remove(id) ?: 0
		val closingNewest = chathistoryBatchNewest.remove(id)
		chathistoryBatchTargets.remove(id)?.let {
			overlapTargets.remove(casefold(it))
			send(IrcEvent.HistoryBatchEnd(it, closingLabel, closingLines, closingNewest?.first, closingNewest?.second))
		}
		closeSearchBatch(this, id)
		// CLIENTCERT LIST answers with one batch, empty when nothing is pinned.
		if (clientCertBatches.remove(id) == 0) {
			send(IrcEvent.ServerText(tr(R.string.core_clientcert_none), code = "CLIENTCERT"))
		}
		// Flush a closing multiline batch as a single ChatMessage / Notice
		// event with the joined body. Per spec: lines without
		// +draft/multiline-concat get a "\n" separator; lines WITH it get
		// no separator (handles flood-control mid-paragraph splits).
		val mlState = openMultilineBatches.remove(id)
		if (mlState != null) flushMultilineBatch(mlState, closingLabel)
		// Flush buffered netsplit/netjoin events as a single collapsed status line.
		val batchType = openNetsplitBatches.remove(id)
		if (batchType != null) {
			val buffered = netsplitBuffer.remove(id)
			val servers = netsplitServers.remove(id).orEmpty()
			if (!buffered.isNullOrEmpty()) {
				// Everyone in it by nick, and the two servers, in words rather than an arrow.
				val verb = tr(if (batchType == "netsplit") R.string.core_netsplit_word else R.string.core_netjoin_word)
				val serverInfo = if (servers.isNotBlank()) " ($servers)" else ""
				val nicks = buffered.mapNotNull { it.prefixNick() }.distinct().joinToString(", ")
				send(IrcEvent.ServerText("*** " + tr(R.string.core_netsplit, verb, serverInfo, nicks), code = batchType.uppercase()))
			}
		}
	}

	/**
	 * Sends a closed multiline batch as one message or notice. [closingLabel] is the label the
	 * batch carried, which confirms our own echoed message.
	 */
	private suspend fun ProducerScope<IrcEvent>.flushMultilineBatch(mlState: MultilineBatchState, closingLabel: String?) {
		val joined = buildString {
			for ((idx, part) in mlState.parts.withIndex()) {
				if (idx > 0 && !part.second) append('\n')
				append(part.first)
			}
		}
		// Per spec, the BATCH command MAY carry a prefix but the
		// authoritative sender lives on each inner PRIVMSG/NOTICE line.
		// Prefer the inner-line prefix; fall back to the BATCH-line
		// prefix if for some reason the inner lines arrived unprefixed
		// (which would be a server bug, but we degrade gracefully).
		val effectivePrefix = mlState.innerSenderPrefix ?: mlState.openSenderPrefix
		val from = effectivePrefix?.substringBefore('!') ?: ""
		val mlUserHost = effectivePrefix?.substringAfter('!', "")?.takeIf { it.isNotEmpty() }
		if (from.isNotBlank() && joined.isNotEmpty()) {
			val tagsTime = parseServerTimeMs(mlState.openTags)
			val msgid = mlState.openTags["msgid"]
			val account = mlState.openTags["account"]
			val replyTo = mlState.openTags["+draft/reply"] ?: mlState.openTags["+reply"]
			// One to a channel's ops or voiced (STATUSMSG, "@#chan") is the channel's, as a single
			// line to them is.
			val mlTarget = normalizeMsgTarget(mlState.target)
			val isChan = isChannelName(mlTarget)
			// A PM's batch target is whoever received it, which for an incoming
			// message is us. Name the buffer after the other party, as the
			// single-line PRIVMSG path does, or the conversation opens against
			// our own nick.
			val convo = when {
				isChan -> mlTarget
				nickEquals(from, currentNick) -> mlState.target
				else -> from
			}
			val nowMs2 = System.currentTimeMillis()
			// Reuse the same is-history determination the per-message
			// path uses (msg-time + heuristic) so a multiline message
			// replayed via chathistory is still classified correctly.
			val isHistMl = isPlaybackHistory(mlState.openTags) ||
				isHeuristicHistory(mlTarget, tagsTime, nowMs2)
			// Each line of the batch is encrypted on its own, as single lines are:
			// decrypt each, and mark the message encrypted only when all were.
			val mlDecoded = mlState.parts.map { (part, _) ->
				e2eCodec?.decryptIncoming(convo, part, currentNick, replay = isHistMl, sender = from)
			}
			val mlText = if (mlDecoded.none { it?.outcome == fail.terrible.dev.heidrun.crypto.E2eCodec.Outcome.DECRYPTED }) joined
			else buildString {
				for ((idx, part) in mlState.parts.withIndex()) {
					if (idx > 0 && !part.second) append('\n')
					append(mlDecoded[idx]?.text ?: part.first)
				}
			}
			val mlEncryption = mlDecoded.firstOrNull()?.scheme?.takeIf {
				mlDecoded.all { d -> d?.outcome == fail.terrible.dev.heidrun.crypto.E2eCodec.Outcome.DECRYPTED }
			}
			val ownMl = if (nickEquals(from, currentNick) && !isPlaybackHistory(mlState.openTags)) {
				confirmEcho(
					notice = mlState.command.equals("NOTICE", ignoreCase = true),
					rawTarget = mlState.target,
					text = joined,
					label = closingLabel,
					serverTimeMs = parseServerTimeMs(mlState.openTags),
				)
			} else null
			if (mlState.command.equals("NOTICE", ignoreCase = true)) {
				send(IrcEvent.Notice(
					from = from,
					target = convo,
					text = mlText,
					isPrivate = !isChan,
					isServer = false,
					encryption = mlEncryption,
					timeMs = tagsTime,
					isHistory = isHistMl,
					msgId = msgid,
					replyToMsgId = replyTo,
					fromUserHost = mlUserHost,
				))
			} else {
				send(IrcEvent.ChatMessage(
					from = from,
					target = convo,
					text = mlText,
					isPrivate = !isChan,
					encryption = mlEncryption,
					isAction = false,  // multiline never carries CTCP wrapping
					multiline = true,
					timeMs = tagsTime,
					isHistory = isHistMl,
					msgId = msgid,
					replyToMsgId = replyTo,
					senderAccount = account,
					ownSendId = ownMl?.id,
					fromUserHost = mlUserHost,
				))
			}
		}
	}

	/**
	 * Handles a line that is neither handshake nor batch: shows a numeric's text, then runs its
	 * handler from [numericHandlers], or the command's.
	 */
	private suspend fun ProducerScope<IrcEvent>.handleReply(
		msg: IrcMessage,
		irc: IrcSession,
		numericHandlers: Map<String, NumericHandler>,
	) {
		val nowMs = System.currentTimeMillis()
		val serverTimeMs = parseServerTimeMs(msg.tags)
		val playbackHistory = isPlaybackHistory(msg.tags) ||
			(openPlaybackBatches.size == 1 && serverTimeMs != null && serverTimeMs < (serverNowMs(nowMs) - 15_000L))

		val isHistory = playbackHistory || isHeuristicHistory(null, serverTimeMs, nowMs) // Target will be set per-event
		// Stamped well before now is a playback without a batch, as ZNC's can be.
		if (!playbackHistory && serverTimeMs != null && serverTimeMs >= serverNowMs(nowMs) - 15_000L) {
			onLiveServerTime?.invoke(serverTimeMs)
			noteLiveSecond(msg, serverTimeMs)
		}

		// server numerics (MOTD/WHOIS/errors/etc)
		var numericText = formatNumeric(msg)

		// 718: someone was blocked by caller ID (+g). The line still shows below; this lets
		// the app offer to accept them. Not for replays, which are old news.
		if (msg.command == "718" && !playbackHistory) {
			msg.params.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { who ->
				send(IrcEvent.CallerIdBlocked(who, msg.params.getOrNull(2)?.takeIf { it.isNotBlank() }))
			}
		}

		// 464 ERR_PASSWDMISMATCH: the server PASS was rejected. Emit AuthFailed so the
		// ViewModel halts auto-reconnect instead of retrying the same password; the numeric
		// still renders below.
		if (msg.command == "464") {
			send(IrcEvent.AuthFailed(
				reason = msg.trailing ?: tr(R.string.core_password_incorrect),
				source = "PASS"
			))
		}

		// Bans waiting on a WHOIS for the target's user, host or account.
		if (pendingBansByNick.isNotEmpty()) handlePendingBanReply(msg)

		// Route WHOIS numerics back to the buffer where the WHOIS was invoked.
		val whoisTargetBuffer: String? = run {
			// Every numeric an ircd may answer WHOIS with. Anything missing here is
			// printed in the server buffer instead of beside the reply it belongs to.
			val whoisCodes = setOf(
				"275","276","301","307","310","311","312","313","317","318","319","320","330",
				"335","337","338","339","344","350","378","379","760",
				"616",
				"401","406",
				"671","672","673","674","675"
			)
			if (msg.command !in whoisCodes) return@run null
			val nick = msg.params.getOrNull(1) ?: return@run null
			val fold = casefold(nick)
			synchronized(pendingWhoisBufferByNick) {
				val buf = pendingWhoisBufferByNick[fold]
				// Not at 401: a server sends 318 after it all the same, as Solanum's
				// do_whois does, and that belongs here too.
				if (buf != null && (msg.command == "318" || msg.command == "406")) {
					pendingWhoisBufferByNick.remove(fold)
				}
				buf
			}
		}
		val specialNumericCodes = setOf(
			"303","512","600","601","602","604","605","606","607", // notify list: ISON and WATCH, see IrcNotify.kt
			"315",           // RPL_ENDOFWHO (sent after WHOX nicklist query; suppress from buffers)
			"324",
			"354",           // WHOX reply (handled silently; WhoxReply event emitted)
			"367","368", // ban list
			"346","347", // +I (invex) list
			"348","349", // +e (except) list
			"728","729", // +q (quiet) list
			"470","471","472","473","474","475","476","477"
		)
		// 324 and 329 answer a MODE <channel> query, including the one the channel-ops
		// drawer fires on open. Drop them for those, and otherwise route them to the
		// channel they describe rather than the status buffer.
		var modeNumericBuffer: String? = null
		if (msg.command == "329" || msg.command == "324") {
			val chan = msg.allParams.getOrNull(1)
			if (chan != null) {
				if (isSilentModeReply(chan)) numericText = null else modeNumericBuffer = chan
				// 329 ends the reply; after a 324 it may still follow.
				if (msg.command == "329") {
					finishModeQuery(casefold(chan))
					modeReplyOpen = null
				} else {
					modeReplyOpen = casefold(chan)
				}
			}
		}
		// An error about a channel, such as not being its operator, names the channel, so
		// the view model can show it there too, as Where channel errors show says.
		val channelErrorBuffer = if (msg.command in CHANNEL_ERROR_CODES) {
			msg.params.drop(1).firstOrNull { isChannelName(it) }
		} else null
		if (numericText != null && msg.command !in specialNumericCodes) {
			send(IrcEvent.ServerText(
				numericText,
				code = msg.command,
				bufferName = modeNumericBuffer ?: whoisTargetBuffer ?: channelErrorBuffer,
				isWhoisReply = whoisTargetBuffer != null,
				awayNick = if (msg.command == "301") msg.params.getOrNull(1) else null,
			))
		} else if (msg.command.length == 3 && msg.command.all { it.isDigit() }
			&& msg.command !in setOf(
				"001",
				"315",
				"321","322","323",
				// 324/329 are the MODE-query pair.
				"324","329",
				"332","333",
				"352","353","354","366",
				"367","368",
				"346","347",
				"348","349",
				"728","729",
				"433",
				"470","471","472","473","474","475","476","477",
				// draft/metadata-2 numerics: the metadata handlers already surface
				// these (761/766 update the nick display silently; 770/771/772 emit a
				// friendly status line; 774 retries the sync). Suppress the raw
				// "[NNN] ..." fallback so they don't also spam the server window.
				"761","766","770","771","772","774",
				// The notify list's WATCH and ISON answers, handled in IrcNotify.kt.
				"303","512","600","601","602","604","605","606","607",
				// SASL numerics: emitted as Status/Error by IrcSession's CAP state
				// machine. Suppress the raw-form fallback so the user sees each
				// event once, not twice.
				"902","903","904","905","906","907","908"
			)
		) {
			// surface unknown numerics in a readable form, even if raw server lines are hidden.
			val bodyParts = (msg.params.drop(1).map { stripIrcFormatting(it) } + listOfNotNull(msg.trailing?.let { stripIrcFormatting(it) }))
				.filter { it.isNotBlank() }
			val body = bodyParts.joinToString(" ")
			if (body.isNotBlank()) {
				send(IrcEvent.ServerText("[${msg.command}] $body", code = msg.command))
			}
		}

		if (msg.command.length == 3 && msg.command.all { it.isDigit() }) {
			val h = numericHandlers[msg.command]
			if (h != null) {
				h(msg, serverTimeMs, playbackHistory, nowMs)
				return
			}
		}

		handleMessageCommand(this, msg, irc, serverTimeMs, playbackHistory, nowMs)
	}

}

/** The fallback nick, plus four digits, after a 432: letters only, and nine characters in all. */
private const val SAFE_NICK_BASE = "Guest"

/** How long ircu's "Registered" quit waits for its rejoin, which comes in the same burst. */
internal const val REGISTERED_REJOIN_MS = 3_000L

/**
 * The quiet extban for a server whose EXTBAN gives [prefix] and [letters], with its prefix and
 * colon: `~q:` on UnrealIRCd and Nefarious, `m:` on InspIRCd, Ergo and Plexus, which have no
 * prefix, and `$m:` on Hybrid. Null where the server lists none.
 */
internal fun quietExtbanFor(prefix: String?, letters: String?): String? {
    val letter = when (prefix ?: return null) {
        "~" -> 'q'
        "", "$" -> 'm'
        else -> return null
    }
    return if (letters?.contains(letter) == true) "$prefix$letter:" else null
}

/**
 * Whether [mask], from a channel's ban list, is a quiet: it starts with [quietExtban] or that
 * extban's long name, `~quiet:` on UnrealIRCd or `mute:` on InspIRCd, as a server may list it.
 */
internal fun isQuietExtbanMask(mask: String, quietExtban: String): Boolean {
    val long = when (quietExtban) {
        "~q:" -> "~quiet:"
        "m:" -> "mute:"
        else -> null
    }
    return mask.startsWith(quietExtban, ignoreCase = true) || (long != null && mask.startsWith(long, ignoreCase = true))
}

/**
 * The channel mode for "only registered users may join" on a server whose CHANMODES is
 * [chanModes]: R where it's a plain mode, as on UnrealIRCd, InspIRCd, Hybrid, Bahamut and Ergo,
 * but not on ircu and the servers that came from it ([wallchops]), where R marks a channel
 * registered with services; else r, as on Solanum and ircu. Null with neither, or where R is a
 * list, as IRCnet's reop list is (its r is reop). r until CHANMODES is known.
 */
internal fun registeredOnlyMode(chanModes: String?, wallchops: Boolean): Char? {
    val groups = chanModes?.split(',') ?: return 'r'
    val plain = groups.getOrNull(3).orEmpty()
    return when {
        'R' in plain && !wallchops -> 'R'
        'R' in groups.getOrNull(0).orEmpty() -> null
        'r' in plain -> 'r'
        else -> null
    }
}

/**
 * How long until the next beat of [intervalMs] on a clock every connection shares, never more
 * than [intervalMs]: connections waiting on it act together, so their pings wake the radio once
 * rather than once each.
 */
internal fun msUntilBeat(intervalMs: Long, nowMs: Long = System.nanoTime() / 1_000_000): Long =
    intervalMs - Math.floorMod(nowMs, intervalMs)

/** Most lines kept from one second for [IrcClient.onLiveSecond]. */
private const val MAX_LIVE_SECOND_KEYS = 500

/**
 * What identifies [msg] when it's sent again from history: its command, sender and what it said
 * or did, the same whether live or rebuilt from a log that kept only the text, as soju's does.
 * Null for a line history doesn't hold.
 */
internal fun liveLineKey(msg: IrcMessage): String? {
    val nick = msg.prefixNick()?.lowercase(java.util.Locale.ROOT) ?: return null
    val p = msg.allParams
    val detail = when (msg.command) {
        "PRIVMSG", "NOTICE", "TOPIC" -> p.lastOrNull() ?: return null
        "NICK", "JOIN", "PART" -> p.firstOrNull()?.lowercase(java.util.Locale.ROOT) ?: return null
        "KICK" -> p.take(2).joinToString(" ").lowercase(java.util.Locale.ROOT)
        "QUIT" -> ""
        "MODE" -> p.joinToString(" ")
        else -> return null
    }
    return "${msg.command} $nick $detail"
}

private val IPV4 = Regex("""\d+\.\d+\.\d+\.\d+""")

/**
 * What a ban by domain matches for [host]: the first label becomes `*`, as in `dyn1.isp.example`
 * → `*.isp.example`, and an address its block, a /24 such as `192.0.2.*` or, for IPv6, the /64 one
 * customer has. Never wider than the domain someone registered, by the public suffix list, so
 * `bob.me.uk` and `bob.duckdns.org` stay themselves rather than everyone under me.uk. A hidden
 * host that names an account, or is one of the network's own, by [networkHosts], stays itself
 * too: the rest of it is everyone hidden there.
 */
internal fun banDomainHost(host: String, networkHosts: List<String>): String {
    if ('/' in host) return host
    if (':' in host) return ipv6BanBlock(host)
    if (IPV4.matches(host)) return host.substringBeforeLast('.') + ".*"
    val labels = host.split('.')
    // account.users.undernet.org, and the same on QuakeNet and Nefarious.
    if (labels.getOrNull(1).equals("users", ignoreCase = true)) return host
    if (networkHosts.any { FilehostUpload.sameSite(host, it) }) return host
    val domain = FilehostUpload.registrableDomain(host.lowercase(Locale.ROOT)) ?: return host
    return if (labels.size <= domain.split('.').size) host else "*." + labels.drop(1).joinToString(".")
}

/** The /64 the IPv6 address [host] is in, as a mask of its text, or the same of a hidden one. */
private fun ipv6BanBlock(host: String): String {
    val groups = host.split(':')
    // A hidden address: its last part but IP stands for the /64, on UnrealIRCd and InspIRCd.
    if (groups.last().equals("ip", ignoreCase = true)) return if (groups.size >= 4) "*:${groups.takeLast(2).joinToString(":")}" else host
    // An IPv4 address written as IPv6.
    if ('.' in host) return host.substringBeforeLast('.') + ".*"
    val before = host.substringBefore("::").split(':').filter { it.isNotEmpty() }
    if (before.size >= 4) return before.take(4).joinToString(":") + ":*"
    if ("::" !in host) return host
    val after = host.substringAfter("::").split(':').filter { it.isNotEmpty() }
    // How many of the first four groups come after the zeros left out.
    val shown = (after.size - 4).coerceAtLeast(0)
    return host.substringBefore("::") + "::" + after.take(shown).joinToString("") { "$it:" } + "*"
}

/** Servers whose KLINE and DLINE take the time before the mask, in minutes, by their version. */
private val MINUTES_FIRST = listOf("solanum", "charybdis", "ircd-seven", "ratbox", "hybrid", "plexus", "bahamut")

/**
 * The unit after the minutes on a server whose KLINE and DLINE take the time before the mask: none
 * on Solanum, Hybrid and the like, `m` on Ergo. Null where the mask comes first. Known by [version]
 * or, behind a bouncer that gives its own, by EXTBAN's [prefix] and [letters].
 */
internal fun banTimeUnit(version: String?, prefix: String?, letters: String?): String? {
    val v = version?.lowercase(Locale.ROOT).orEmpty()
    return when {
        v.startsWith("ergo") || v.startsWith("oragono") -> "m"
        MINUTES_FIRST.any { it in v } -> ""
        prefix == "$" -> ""
        prefix == "" && letters == "m" -> "m"
        else -> null
    }
}

private val BAN_TIME = Regex("""(?:\d{1,9}(?:mo|[smhdwy]))+""", RegexOption.IGNORE_CASE)
private val BAN_TIME_PART = Regex("""(\d+)(mo|[smhdwy])""", RegexOption.IGNORE_CASE)

/** A server ban's time [s], such as `1d`, `1h30m` or a number of minutes, in minutes rounded up, or null if it isn't one. */
internal fun banMinutes(s: String): Long? {
    if (s.length in 1..9 && s.all { it in '0'..'9' }) return s.toLong()
    if (!BAN_TIME.matches(s)) return null
    val seconds = BAN_TIME_PART.findAll(s).sumOf { m ->
        m.groupValues[1].toLong() * when (m.groupValues[2].lowercase(Locale.ROOT)) {
            "s" -> 1L
            "m" -> 60L
            "h" -> 3_600L
            "d" -> 86_400L
            "w" -> 7 * 86_400L
            "mo" -> 30 * 86_400L
            else -> 365 * 86_400L
        }
    }
    return (seconds + 59) / 60
}
