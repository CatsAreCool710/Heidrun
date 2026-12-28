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

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fail.terrible.dev.heidrun.BuildConfig
import fail.terrible.dev.heidrun.data.AutoJoinChannel
import fail.terrible.dev.heidrun.data.ChannelListEntry
import fail.terrible.dev.heidrun.data.ChannelPrefs
import fail.terrible.dev.heidrun.data.ChannelPrefsCodec
import fail.terrible.dev.heidrun.data.IgnoreRules
import fail.terrible.dev.heidrun.data.IgnoreType
import fail.terrible.dev.heidrun.data.NetworkProfile
import fail.terrible.dev.heidrun.data.SettingsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.net.Socket
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicLong

class IrcViewModel(
    internal val repo: SettingsRepository,
    context: Context
) : ViewModel() {
    /** Who spoke recently per channel, for the smart filter. Main thread only. */
    internal val smartFilter = SmartFilter()

    /** Buffers open in an expanded bubble, which count as on screen. */
    internal val bubblesShowing: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** The wake lock each network's connection took for its handshake, until it's let go. */
    internal val connectWakeLocks = java.util.concurrent.ConcurrentHashMap<String, android.os.PowerManager.WakeLock>()

    /** Whether the saved networks have been read: until then, what opened Heidrun waits for them. */
    internal val networksRead = MutableStateFlow(false)

    /** The network editor is being reopened, after Android ended Heidrun with it open (see reopenScreen). */
    @Volatile internal var reopeningEditor = false

    /**
     * Passwords, channel keys and commands typed in the network editor, held in memory only while
     * that edit lasts, so the editor made again within this run has them (see NetworkEditSecrets).
     */
    val networkEditSecrets = fail.terrible.dev.heidrun.ui.NetworkEditSecrets()

    /** Recent errors, oldest first, for the debug report. Guarded by itself. */
    internal val recentErrors = ArrayDeque<DebugError>()
    /** What was read aloud lately and how, oldest first, for /again and the debug report. Guarded by itself. */
    internal val speechNotes = ArrayDeque<SpeechNote>()
    /** Sounds asked for lately, and whether each played or why not, for the debug report. Guarded by itself. */
    internal val soundNotes = ArrayDeque<SpeechNote>()
    /** Each network's connections since Heidrun started, for the debug report. */
    internal val netHistory = java.util.concurrent.ConcurrentHashMap<String, NetHistory>()

    // ConcurrentHashMap used as a thread-safe set (touched from Main + IO).
    internal val scrollbackRequested: MutableSet<String> =
        java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())

    /** When each once-only sound last played, by network and sound (see playAppSoundOnce). */
    internal val soundOnceAtMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** When each buffer was made, until its first line: a private buffer's first live line says it's new. */
    internal val newBufferAtMs = java.util.concurrent.ConcurrentHashMap<String, Long>()


    // Start time of scrollback loading, used to insert an end-of-scrollback marker before any live messages that arrived during load.
    /**
     * Away message per network, restored on the next connection. Away is per-session on the
     * server, so it is otherwise lost on any disconnect.
     */
    internal val awayMessages: MutableMap<String, String> =
        java.util.concurrent.ConcurrentHashMap()

    /** When we went away on each network, by the clock since the phone started, until the server says we're back. */
    internal val ownAwaySince: MutableMap<String, Long> =
        java.util.concurrent.ConcurrentHashMap()

    /** Networks marked away with /away, by you or a script. */
    internal val awayByCommand: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** The channels told you went away on each network, to tell when you're back. */
    internal val awayToldIn: MutableMap<String, List<String>> = java.util.concurrent.ConcurrentHashMap()
    /** When each channel was last told you went away, by its buffer key, for the gap before it's told again. */
    internal val awayToldAt: MutableMap<String, Long> = java.util.concurrent.ConcurrentHashMap()
    /** Who's had your away message on each network since you went away, casefolded. */
    internal val awayAnswered: MutableMap<String, MutableMap<String, Long>> = mutableMapOf()
    /** When the latest away replies went out, for their limit. */
    internal val awayReplyTimes = ArrayDeque<Long>()
    /** Networks marked away by auto-away, which are the only ones it marks back. */
    internal val autoAwayNets: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** Waits out the background delay before auto-away. */
    internal var autoAwayJob: Job? = null
    /** Networks marked away by Do not disturb, which are the only ones it marks back. */
    internal val dndAwayNets: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** When scripts last spoke, for their rate limit. */
    internal val scriptSpeechTimes = ArrayDeque<Long>()
    /** When scripts last flashed, vibrated, sounded or notified, for their limits. */
    internal val scriptAlertTimes = java.util.concurrent.ConcurrentHashMap<String, ArrayDeque<Long>>()
    /** Ends a timed Do not disturb. */
    internal var dndEndJob: Job? = null
    /** Auto-away is in effect: the app has been in the background long enough. */
    @Volatile internal var autoAwayActive = false

    /**
     * Timestamp of the newest line the on-disk log already holds for each buffer.
     *
     * The log is append-only and in order, so a replay stamped at or before this is already
     * in the file. Seeded from the scrollback load, advanced by each write; absent means
     * nothing is known yet and nothing is suppressed.
     */
    internal val lastLoggedServerMs: MutableMap<String, Long> =
        java.util.concurrent.ConcurrentHashMap()

    /**
     * Per buffer, the newest line already logged when the current connection began, from the log
     * on disk or from earlier connections. A replayed line at or before it is on disk already; a
     * newer one, such as a bouncer playing back what it held while we were away, is not.
     */
    internal val loggedBeforeConnectMs: MutableMap<String, Long> =
        java.util.concurrent.ConcurrentHashMap()

    /** Per network, the server-time of the newest line its server sent live on this connection. */
    internal val liveServerMs: MutableMap<String, Long> =
        java.util.concurrent.ConcurrentHashMap()

    /** Per network, the server-time of the newest line its bouncer played back on this connection. */
    internal val playedServerMs: MutableMap<String, Long> =
        java.util.concurrent.ConcurrentHashMap()

    /** Buffers caught up on this connection: everything up to the live conversation has arrived. */
    internal val caughtUpBuffers: MutableSet<String> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** A disk scrollback read in progress. [key] follows the buffer if it is renamed meanwhile. */
    internal class ScrollbackLoad(val startedAtMs: Long, @Volatile var key: String)

    internal val scrollbackLoads: MutableMap<String, ScrollbackLoad> =
        java.util.concurrent.ConcurrentHashMap()

    /**
     * Newest timestamp of the disk block merged into each buffer. Lines placed out of order
     * stop below it rather than sinking into or above the logged stretch.
     */
    internal val scrollbackFloorMs: MutableMap<String, Long> =
        java.util.concurrent.ConcurrentHashMap()

    /**
     * Newest server-time seen on live traffic per network. Staleness is judged against this as
     * well as the server's clock, as the device clock may be set wrong and the server's isn't
     * known until the connection has said it.
     */
    internal val newestLiveServerTimeMs: MutableMap<String, Long> =
        java.util.concurrent.ConcurrentHashMap()

    /**
     * Replayed lines held while a buffer's disk scrollback is still being read.
     *
     * Server playback follows a join within milliseconds and the read does not, so without
     * this the playback fills an empty buffer and the log block is placed under it. Held
     * here, the log arrives first and the playback deduplicates and sorts against it.
     */
    internal val deferredReplays: MutableMap<String, MutableList<(String) -> Unit>> =
        java.util.concurrent.ConcurrentHashMap()

    /** Releases a buffer's held replays if its scrollback read never finishes. */
    internal val deferredReplayTimeouts: MutableMap<String, Job> =
        java.util.concurrent.ConcurrentHashMap()

    /**
     * CHATHISTORY requests in flight, the divider windows, and the catch-up throttle.
     *
     * Everything to do with asking a server for history and recognising the reply lives here.
     * The ViewModel keeps the parts that need its state and its IO: choosing an anchor,
     * sending, and merging a finished page into the buffer.
     */
    internal val chatHistory: ChatHistoryController by lazy {
        ChatHistoryController(
            scope = viewModelScope,
            onFinished = { result -> onBackfillFinished(result) },
            onCatchupPage = { page -> onCatchupPage(page) },
        )
    }

    @SuppressLint("StaticFieldLeak")
    internal val appContext: Context = context.applicationContext

    internal val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    /**
     * Incoming 322 LIST entries, flushed to state on a time throttle and once more at 323, rather
     * than copying state per entry. Cleared on ListStart.
     */
    internal val _channelListBuffer = ArrayList<ChannelListEntry>()
    /**
     * The network the channel list was last asked of. Another network's list, still coming in,
     * is left out, or it would fill and end this one, and choosing a channel from it would join
     * a channel of that name on this network.
     */
    internal var _channelListNetId: String? = null
    /**
     * Wall-clock (elapsedRealtime) of the last time the streaming LIST buffer was pushed to
     * [_state]. Flushing is time-throttled rather than per-N-items: on large networks (Libera)
     * each RPL_LIST line is consumed on the Main thread, and a UI flush triggers a recomposition
     * of the channel list.
     */
    internal var _channelListLastFlushMs = 0L
    internal companion object {
        /**
         * Every "* "-prefixed status line this client writes, read by [statusLineFirstWords];
         * add new banners here. In the companion rather than an instance field: the scrollback
         * reader calls that function from its own thread, which can start before the
         * constructor has worked through every property initialiser, and an instance field
         * read ahead of its initialiser is null.
         */
        val STATUS_LINE_BANNERS = intArrayOf(
            R.string.vm_deleted_message, R.string.vm_ev_back, R.string.vm_ev_has_joined,
            R.string.vm_ev_has_left, R.string.vm_ev_has_quit, R.string.vm_ev_host_now,
            R.string.vm_ev_has_joined_nohost, R.string.vm_ev_has_left_nohost, R.string.vm_ev_has_quit_nohost,
            R.string.vm_ev_invited_you, R.string.vm_ev_kicked, R.string.vm_ev_logged_out,
            R.string.vm_ev_nick_logged_in_as, R.string.vm_ev_now_away, R.string.vm_ev_now_away_msg,
            R.string.vm_ev_now_known_as, R.string.vm_ev_now_talking, R.string.vm_ev_realname_changed,
            R.string.vm_ev_topic_changed, R.string.vm_ev_topic_changed_by, R.string.vm_ev_topic_is,
            R.string.vm_ev_topic_set_by, R.string.vm_ev_you_kicked, R.string.vm_ev_you_left,
            R.string.vm_ev_you_logged_in_as, R.string.vm_ev_you_logged_out,
            R.string.vm_ev_you_now_known_as, R.string.vm_ev_your_host_now,
            R.string.vm_ev_your_realname_now, R.string.vm_invited_here, R.string.vm_mode_change,
        )

        /** Minimum gap between streaming LIST UI flushes. See [_channelListLastFlushMs]. */
        const val CHANNEL_LIST_FLUSH_INTERVAL_MS = 300L
        /** How many replayed lines one buffer holds while its scrollback is being read. */
        const val MAX_DEFERRED_REPLAYS = 400
        /** How long held replays wait for a scrollback read that has not reported back. */
        const val DEFERRED_REPLAY_TIMEOUT_MS = 12_000L
        /**
         * How far behind the server's clock, or the network's newest live server-time, a line
         * delivered as live must be to be handled as a replay for logging, unread and notifications.
         */
        const val STALE_LIVE_LINE_MS = 10 * 60_000L
        /**
         * How old by the server's clock a notice to you delivered without a batch must be to be
         * placed as a stored one: ZNC sends what it held for you that way.
         */
        const val STORED_NOTICE_MS = 2 * 60_000L
        /** Sent lines awaiting their echo per network; the outbound queue holds 300. */
        const val MAX_PENDING_OWN_ECHOES = 300
        /** Errors kept for the debug report. */
        const val MAX_DEBUG_ERRORS = 30
        /** Bound on reactions waiting for their message in one buffer. */
        const val MAX_PENDING_REACTIONS = 32
        /** Largest backwards step [settleLogOrder] will correct. */
        const val LOG_REORDER_WINDOW_MS = 60_000L
        /** How long after our own join a notice counts as that channel's entry notice. */
        const val ENTRY_NOTICE_WINDOW_MS = 15_000L
        /** How long a declined script file pick keeps refusing requests the user did not start. */
        const val SCRIPT_PICK_QUIET_MS = 60_000L
        /** Quiet time after the last replayed line before the replay summary is posted. */
        const val REPLAY_SUMMARY_QUIET_MS = 4_000L
        /** How long after registration a replay can begin and still be summarised. */
        const val REPLAY_SUMMARY_OPEN_MS = 60_000L
        /**
         * Default upper user-count bound for ELIST range queries when the user hasn't set a max
         * (see requestList).
         */
        const val DEFAULT_LIST_MAX_USERS = 10000
        /**
         * Capacity of the buffer that decouples the per-connection socket read loop from
         * Main-thread event handling (see the events().buffer(...) call). Sized far above any
         * realistic /LIST so a full channel-list burst never blocks the reader, while still
         * bounding memory and re-applying backpressure under a pathological flood. Each buffered
         * IrcEvent is small; the worst-case transient footprint is a few MB.
         */
        const val EVENT_DRAIN_BUFFER_CAPACITY = 65536
        /**
         * Delay between successive connectNetwork() calls when fanning out autoconnect or
         * restoring a set of keep-alive connections. ~500 ms is enough to satisfy typical
         * bouncer and IRCd "reconnect too fast" rate limits (soju defaults to one new TCP
         * per second per source IP) without being perceptible to the user.
         */
        const val CONNECT_FAN_OUT_DELAY_MS = 500L
        /**
         * Suppression window for auto-rejoin after a kick. A second kick on the same channel
         * within this window will NOT trigger another rejoin attempt - protects against
         * loops when the user can't satisfy a channel mode (+i, +k, +b) or is being
         * deliberately kick-banned by an op.
         */
        const val AUTO_REJOIN_SUPPRESS_MS = 60_000L
        /** Small delay before sending the rejoin so it doesn't feel adversarial to the kicker. */
        const val AUTO_REJOIN_DELAY_MS = 1500L
        /**
         * How long a local echo can suppress a bouncer's replay of the same message after a
         * reconnect. Only replayed lines are suppressed, never live ones.
         */
        const val SELF_SEND_RETAIN_MS = 15 * 60_000L

        /** Time allowed to resolve a server name when checking whether it is on the local network. */
        internal const val LAN_LOOKUP_TIMEOUT_MS = 5_000

        /** A picker MIME filter given to /dcc send: type/subtype, either part may be *. */
        val DCC_MIME_FILTER = Regex("^(\\*|[A-Za-z0-9][A-Za-z0-9.+-]*)/(\\*|[A-Za-z0-9][A-Za-z0-9.+-]*)$")

        /**
         * Matches the substitution tokens in a command-alias template: $channel, $chan,
         * $network, $net, $server, $nick, $me, $*, $1..$9, $$ (a literal dollar), and the
         * variables CTCP replies and quit messages have, such as $J, $model or $battery.
         */
        val ALIAS_VAR = Regex(
            "\\$\\$|\\$(channel|chan|network|net|server|nick|me|" + CLIENT_VAR_NAMES.joinToString("|") +
                "|[JNYZ]|\\*|[1-9]-?)(?![A-Za-z0-9])",
            RegexOption.IGNORE_CASE,
        )

        /**
         * Minimum gap between the newest logged line and the start of this session before a
         * scrollback divider is worth drawing.
         */
        const val SCROLLBACK_DIVIDER_MIN_GAP_MS = 5_000L

        /**
         * How often the visible channel is re-queried for away status.
         *
         * away-notify carries the transitions on servers that have it, so this is a safety
         * net rather than the primary source and does not need to be frequent.
         */
        const val AWAY_POLL_INTERVAL_MS = 120_000L

        /** Channels larger than this are not polled: the reply is too big to be worth it. */
        const val AWAY_POLL_MAX_MEMBERS = 300
        /** Largest channel that gets a member WHO as soon as it is joined. */
        const val WHO_ON_JOIN_MAX_MEMBERS = 150

        /** Shortest gap between away lookups for one nick's sheet. */
        const val NICK_AWAY_LOOKUP_GAP_MS = 60_000L

        /** Away states tracked per network before those of people we no longer see are dropped. */
        const val MAX_TRACKED_AWAY = 2000

        /** Max chained alias expansions before we give up (alias-invokes-alias loop guard). */
        const val MAX_ALIAS_DEPTH = 8
        /**
         * After a reconnect, how long self-JOIN echoes count as automatic rejoins that don't switch
         * the active buffer. An explicit /join still switches ([NetRuntime.pendingUserJoinSwitch]).
         */
        const val AUTO_JOIN_SWITCH_SUPPRESS_MS = 45_000L
    }

    internal data class NamesRequest(
        val replyBufferKey: String,
        val printToBuffer: Boolean = true,
        /** /names's -ops, -halfops, -voices, -normal and -count, without the dash. */
        val options: Set<String> = emptySet(),
        val names: LinkedHashSet<String> = linkedSetOf()
    )

    data class NetSupport(
        val chantypes: String = DEFAULT_CHANTYPES,
        val caseMapping: String = "rfc1459",
        val prefixModes: String = "qaohv",
        val prefixSymbols: String = "~&@%+",
        val statusMsg: String? = null,
        val chanModes: String? = null,
        /**
         * LINELEN from ISUPPORT 005: max bytes per IRC line including CRLF.
         * Null = server didn't advertise it; treat as the RFC 1459 default of 512.
         */
        val linelen: Int? = null,
        /**
         * ELIST token from ISUPPORT 005 (uppercased): supported server-side LIST filters.
         * Contains 'U' when "LIST >N" / "LIST <N" user-count filtering is available.
         */
        val elist: String? = null
    )

    internal data class NetRuntime(
        val netId: String,
        val client: IrcClient,
        var job: Job? = null,
        var suppressMotd: Boolean = false,
        var manualMotdAtMs: Long = 0L,
        /** Each person's away message last shown, by casefolded nick, for Show away messages once. */
        val awayShown: MutableMap<String, String> = mutableMapOf(),
        /** Who joined last, casefolded, and when, by the clock since the phone started. */
        var lastJoin: Pair<String, Long>? = null,
        var myNick: String = client.config.nick,
		val namesRequests: MutableMap<String, NamesRequest> = mutableMapOf(),
        /** Channels just joined whose member WHO waits for the join's member list, by names fold. */
        val whoAfterJoin: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet(),
        /** Channels too large for a WHO on join, which get one when their member list is shown. */
        val whoDeferred: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet(),
        var support: NetSupport = NetSupport(),
        // Manually-joined channels not covered by autoJoin, rejoined on reconnect.
        // Key = channel name (server casing), value = channel key or null.
        val manuallyJoinedChannels: MutableMap<String, String?> = mutableMapOf(),
        /** Queries whose read marker was requested on this connection, casefolded. */
        val queryReadMarkersRequested: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet(),
        // Channels the user EXPLICITLY asked to JOIN this session (join button or a typed
        // /join). A self-JOIN echo for one of these always switches the active buffer to it,
        // even inside the post-reconnect suppression window below. Folded channel names;
        // entries are consumed (removed) when the matching self-JOIN arrives.
        val pendingUserJoinSwitch: MutableSet<String> =
            java.util.concurrent.ConcurrentHashMap.newKeySet(),
        /**
         * Channels just joined, until their member list ends, which comes after the topic: true for
         * one you asked for. A topic for any other channel answers /topic.
         */
        val entering: MutableMap<String, Boolean> = java.util.concurrent.ConcurrentHashMap(),
        // Until this time, self-JOINs we didn't explicitly request (the rejoin burst after a
        // reconnect, including bouncer-replayed JOINs) don't switch the active buffer. Set only on
        // a reconnect, so a first connect still opens an autojoin channel.
        @Volatile var suppressAutoJoinSwitchUntilMs: Long = 0L,
        // The Network this connection's socket was established on (captured at Connected).
        // Used by the ConnectivityManager onLost callback to detect a Wi-Fi<->cellular
        // handoff: when the interface a live socket is riding goes away but other
        // connectivity remains (failover), the socket is dead yet readLine() would block
        // until SOCKET_READ_TIMEOUT_MS (150 s). Matching the lost Network against this lets
        // us drop and reconnect immediately instead of waiting out that timeout.
        @Volatile var boundNetwork: android.net.Network? = null,
        /** Bouncer network edits awaiting the bouncer's answer, oldest first. */
        val bouncerOps: ArrayDeque<BouncerOp> = ArrayDeque(),
        /** soju.im/muted values listed on this connection before the subscription was confirmed. */
        val muteSync: MuteSync = MuteSync(),
        /** soju.im/pinned values listed on this connection before the subscription was confirmed. */
        val pinSync: MuteSync = MuteSync(),
        /** The notify list has been sent with MONITOR on this connection. */
        @Volatile var notifyListSent: Boolean = false,
    )

    // These per-network maps and sets are read and written from each network's event coroutine
    // concurrently, so they are ConcurrentHashMap-backed; a plain HashMap can corrupt under
    // concurrent writes. Read-modify-write sequences still need their own care.
    internal val runtimes: MutableMap<String, NetRuntime> = java.util.concurrent.ConcurrentHashMap()

    internal val desiredConnected: MutableSet<String> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()
    internal var desiredNetworkIdsLoaded = false
    internal var desiredNetworkIdsApplied = false
    /** Made by the connection service as Android restarted it, so every wanted network is restored. */
    internal val restartedByAndroid = KeepAliveService.restartedByAndroid
    internal val autoReconnectJobs: MutableMap<String, Job> = java.util.concurrent.ConcurrentHashMap()
    internal val reconnectAttempts: MutableMap<String, Int> = java.util.concurrent.ConcurrentHashMap()
    /** Spaces the reconnect loops' dials, across networks. */
    internal val reconnectDialSpacing = DialSpacing(CONNECT_FAN_OUT_DELAY_MS)
    /**
     * Per-network jobs that fire after STABLE_CONNECTION_MS of uptime to reset the
     * reconnect backoff counter. Cancelled on disconnect so a short-lived connection
     * (e.g. a Z-lined or immediately-dropped session) never clears the backoff,
     * preserving exponential back-off across rapid connect/disconnect cycles.
     */
    internal val stableConnectionJobs: MutableMap<String, Job> = java.util.concurrent.ConcurrentHashMap()
    // Cache the last label/status sent to the foreground service notification so we can
    // skip the startService() Binder IPC when nothing has changed. Every setNetConn() call
    // (lag updates, status changes, etc.) goes through refreshConnectionNotification(),
    // which would otherwise fire an IPC and wake the NotificationManager on every ping.
    internal var lastNotifLabel: String? = null
    internal var lastNotifStatus: String? = null
    /** Whether [lastNotifLabel]/[lastNotifStatus] went to the service or to a plain notification. */
    internal var lastNotifViaService = false
    /** Pending keep-alive notification update: a burst of status changes posts only the last. */
    internal var keepAliveUpdateJob: Job? = null
    /** Waiting for the keep-alive service to be gone, to show the plain notification in its place. */
    internal var keepAliveStopWait: Job? = null
    internal val KEEPALIVE_UPDATE_COALESCE_MS = 300L
    /** The pending reconnect for connectivity coming back; see reconnectDesiredDisconnected. Main thread only. */
    internal var reconnectDesiredJob: Job? = null

    internal val manualDisconnecting: MutableSet<String> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()
    internal val noNetworkNotice: MutableSet<String> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Networks already told on their server buffer that the boot connect is waiting for Wi-Fi.
     * Separate from [noNetworkNotice] so the two notices don't suppress each other.
     */
    internal val waitingForWifiNotice: MutableSet<String> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Networks whose connect was held until connectivity, or Wi-Fi at boot, is available.
     * These are finished when the network returns even with auto-reconnect off, since
     * the connect was already asked for and never attempted.
     */
    internal val deferredConnects: MutableSet<String> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Networks Heidrun connects as it starts, from when it means to until each is dialled: they're
     * spaced out, and one paused for being unstable waits for its pause to end.
     */
    internal val startConnects: MutableSet<String> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Networks already told, on their server buffer, that the push subscription was
     * rejected. Cleared when a registration succeeds so the next failure is reported.
     */
    internal val webPushFailureNotice: MutableSet<String> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Per network, the bouncer's networks already said on its server buffer, with the state
     * said: soju resends the whole list on each connect, which isn't news. Kept across
     * reconnects, unlike the list itself.
     */
    internal val bouncerNetworksSaid = java.util.concurrent.ConcurrentHashMap<String, MutableMap<String, String?>>()

    /** The ids of the lines /lastlog wrote, which a later /lastlog leaves out. */
    internal val lastlogLines: MutableSet<Long> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Networks whose last attempt failed authentication (464, SASL 904/905/906). Auto-reconnect
     * skips them until the user reconnects, edits the profile or toggles autoConnect.
     */
    internal val authBlockedReconnect: MutableSet<String> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Changes [updateSettings] has made in the state that aren't saved yet. */
    internal val settingsWritesPending = java.util.concurrent.atomic.AtomicInteger()

    /** What's saved, read again once every change [updateSettings] made is saved, when it differs. */
    private val settingsReread = MutableSharedFlow<UiSettings>(extraBufferCapacity = 1)

    /** Changes [saveNetworkNow] has made to networks in the state that aren't saved yet. */
    internal val networkWritesPending = java.util.concurrent.atomic.AtomicInteger()

    /** Conversation settings [storeChannelPrefs] has put in the state that aren't saved yet. */
    internal val channelPrefsWritesPending = java.util.concurrent.atomic.AtomicInteger()

    /** By buffer key, the latest read marker sent to or heard from the server, as epoch ms. */
    internal val markReadSentMs: MutableMap<String, Long> = java.util.concurrent.ConcurrentHashMap()

    /**
     * Networks that have registered at least once in this process, so any later registration counts
     * as a reconnect and arms [NetRuntime.suppressAutoJoinSwitchUntilMs]. Not cleared on
     * disconnect; cleared only when the profile is removed.
     */
    internal val everRegisteredThisSession: MutableSet<String> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Replayed lines counted since registration, until the summary is posted. */
    internal class ReplayTally(val previousDisconnect: String?) {
        var lines = 0
        val buffers = HashSet<String>()
        var lastAtMs = 0L
        var job: Job? = null
    }

    /** Per network, the replay being counted for this connection. */
    internal val replayTallies: MutableMap<String, ReplayTally> =
        java.util.concurrent.ConcurrentHashMap()

    /** Per network, why the last connection that was up ended. */
    internal val previousDisconnect: MutableMap<String, String> =
        java.util.concurrent.ConcurrentHashMap()

    // Ping-timeout disconnect times per network for flap detection: FLAP_THRESHOLD within
    // FLAP_WINDOW_MS pauses auto-reconnect. Each inner deque is only touched from its own network's
    // ping loop.
    internal val pingTimeoutTimestamps: MutableMap<String, ArrayDeque<Long>> =
        java.util.concurrent.ConcurrentHashMap()

    // Flap-paused state is persisted via DataStore
    // DataStore is the rest of the app's persistence layer and is immune to the data-loss
    // bugs that SharedPreferences can exhibit under process death on certain OEM ROMs.
    //
    // In-memory set for fast synchronous checks during event handling; the DataStore copy
    // is the durable source of truth that survives process kills.
    internal val flapPaused: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    internal var flapPausedLoaded = false

    /**
     * The user's own metadata values, persisted per network id then key, and re-applied
     * on connect so they survive reconnects even on servers that don't store them.
     */
    internal val ownMetadataStore: MutableMap<String, MutableMap<String, String>> =
        java.util.concurrent.ConcurrentHashMap()
    internal var ownMetadataLoaded = false

    /**
     * Guards hydration and persistence of [ownMetadataStore].
     *
     * The editor saves one key per coroutine, so several run at once against a store that is
     * still being read from disk and a persisted blob covering every network.
     */
    internal val ownMetadataLock = Mutex()

    /**
     * IRCv3 STS policies keyed by lowercased hostname, hydrated lazily from DataStore
     * (see ensureStsPoliciesLoaded). While a host's entry is unexpired, every connection
     * to it is forced onto TLS with allowInvalidCerts overridden to false, per spec.
     */
    internal val stsPolicies: MutableMap<String, StsPolicyEntry> =
        java.util.concurrent.ConcurrentHashMap()
    internal var stsPoliciesLoaded = false

    /**
     * One-shot TLS ports learned mid-connection from an insecure CAP LS `sts port=<n>`.
     * Consumed by the immediate secure retry in connectNetworkInternal. Deliberately NOT
     * persisted: the durable policy is only written once the secure connection confirms
     * it by advertising a duration, per the spec's trust-on-verify flow.
     */
    internal val stsUpgradePorts: MutableMap<String, Int> = java.util.concurrent.ConcurrentHashMap()

    /**
     * The channels joined by hand on a connection ended to be made again (the network lost,
     * /reconnect, a move to the secure port), kept for the next connection to rejoin, as its
     * runtime is gone by then.
     */
    internal val carriedManualJoins: MutableMap<String, Map<String, String?>> = java.util.concurrent.ConcurrentHashMap()

    /**
     * Tracks a repeated connection-status line per network, so a repeat within
     * [CONN_STATUS_DEDUP_WINDOW_MS] updates the existing line with a "(×N)" count instead of adding
     * another.
     */
    internal data class ConnStatusDedupEntry(
        /** "$from|$text" identity key must match exactly for dedup. */
        val key: String,
        /** Original text without any "(×N)" suffix. Used to construct the updated string. */
        val baseText: String,
        /** Original sender field. Used together with [baseText] to find the message in the buffer. */
        val from: String?,
        /** Most-recent occurrence epoch ms. Drives the [CONN_STATUS_DEDUP_WINDOW_MS] window. */
        val lastSeenMs: Long,
        /** How many times we've seen this line so far (1 = original; subsequent hits >2). */
        val count: Int,
        /** Buffer the original message was appended to (always the *server* buffer in practice). */
        val bufferKey: String,
    )
    internal val lastConnStatusLine: MutableMap<String, ConnStatusDedupEntry> =
        java.util.concurrent.ConcurrentHashMap()
    internal val connStatusLock = Any()
    internal val CONN_STATUS_DEDUP_WINDOW_MS = 60_000L
    /**
     * When the user last typed a command. Local lines arriving just after it are that command's
     * result, read out whatever the read-aloud settings, as nothing else tells a blind user that
     * a command such as /find found nothing.
     */
    @Volatile internal var lastUserCommandAtMs = 0L
    /** Captions for sounds: "Joins: alice", shown briefly at the top of the screen. */
    val soundCaption = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** A mention or private message arrived, for Flash for mentions. */
    val mentionFlash = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /**
     * A line of ours the server refused, in the conversation on screen: its buffer key, its text,
     * and the input that sends it again. The chat screen says so with a Send again button.
     */
    val undelivered = kotlinx.coroutines.flow.MutableSharedFlow<Triple<String, String, String>>(extraBufferCapacity = 4)
    /** Conversations in the order the chat lists them, for /window and the Alt number keys. */
    @Volatile internal var conversationOrder: List<String> = emptyList()
    /** Reads lines aloud when the user chose text-to-speech over the screen reader. */
    internal val ttsSpeaker by lazy {
        TtsSpeaker(appContext).also { sp ->
            // Read aloud when Heidrun isn't open: its engine still can't start after a retry,
            // with Heidrun left, so nothing would say why messages aren't being read.
            sp.onCantStart = { if (!AppVisibility.isForeground) runCatching { notifier.notifySpeechCouldntStart() } }
            sp.onStarted = { runCatching { notifier.cancelSpeechCouldntStart() } }
        }
    }
    /** When the lines handed to the screen reader or Heidrun's voice should have been read: see noteReading. */
    internal val readingUntilMs = kotlinx.coroutines.flow.MutableStateFlow(0L)
    /** Whether the screen is kept on now, as Keep the screen on has it; the activity follows it. */
    internal val keepScreenOnNow: kotlinx.coroutines.flow.StateFlow<Boolean> by lazy { keepScreenOnFlow() }
    /** The app's vibrations, one for each kind of event. */
    internal val appHaptics by lazy { AppHaptics(appContext) }
    /** The app's own sounds, for the volume they follow; made as settings are read, with them on. */
    private var soundPlayer: Pair<AppSoundStream, AppSounds>? = null

    /** The sound player for [stream], replacing one made for another: its audio type is fixed. */
    @Synchronized
    internal fun appSoundsFor(stream: AppSoundStream): AppSounds {
        soundPlayer?.let { (s, p) -> if (s == stream) return p; p.release() }
        return AppSounds(appContext, stream).also { soundPlayer = stream to it }
    }
    /** A /notice just sent sounds as a notice, not again as the message line it echoes as. */
    @Volatile internal var ownSoundQuietUntilMs = Long.MIN_VALUE
    /** The connection alert last read aloud, keyed "netId|text", and when: see firstConnAlert. */
    internal val lastSpokenConnAlert = java.util.concurrent.atomic.AtomicReference<Pair<String, Long>?>(null)
    /**
     * The last server `ERROR :...` per network, as (text, epoch ms), so a disconnect with a generic
     * reason can recover the server's explanation (e.g. "SASL required"). Only used within
     * [SERVER_ERROR_DISCONNECT_CORRELATION_MS]; cleared on registration.
     */
    internal val lastServerErrorByNet: MutableMap<String, Pair<String, Long>> =
        java.util.concurrent.ConcurrentHashMap()
        internal val SERVER_ERROR_DISCONNECT_CORRELATION_MS = 5_000L

    /** Serialises loading and read-modify-write persistence of the flap-paused map. */
    internal val flapPausedLock = Mutex()

    /** Serialises loading of [stsPolicies], so no caller sees it before the read completes. */
    internal val stsLoadLock = Mutex()

    /** Serialises saving [stsPolicies], so the last save to run is of them as they are now. */
    internal val stsPersistLock = Mutex()

    /**
     * Per-network jobs that end a flap pause after FLAP_WINDOW_MS, so auto-reconnect resumes on its
     * own. The backoff counter is kept, so resuming stays gentle on the server.
     */
    internal val flapResumeJobs: MutableMap<String, kotlinx.coroutines.Job> =
        java.util.concurrent.ConcurrentHashMap()

    // Not persisted; resets to all-expanded on process restart.
    internal val _collapsedNetworkIds = MutableStateFlow<Set<String>>(emptySet())
    /**
     * The buffer-list search button: the same as typing `/find <query>` in the selected buffer, or
     * `/gsearch` across the network when [global].
     */
    fun searchFromToolbar(query: String, global: Boolean = false) {
        val q = query.trim()
        val st = _state.value
        val currentKey = st.selectedBuffer.takeIf { it.isNotBlank() } ?: return
        // Nothing typed finds your mentions here; everywhere needs something to find.
        if (!global) return startFind(currentKey, q)
        if (q.isBlank()) return
        val (netId, _) = splitKey(currentKey)
        val matches: List<UiMessage> = st.buffers
            .filter { (k, _) -> splitKey(k).first == netId }
            .flatMap { (_, buf) ->
                buf.messages.filter {
                    it.text.contains(q, ignoreCase = true) ||
                        it.from?.contains(q, ignoreCase = true) == true
                }
            }
            .sortedBy { it.timeMs }
        if (matches.isEmpty()) {
            append(currentKey, from = null, text = "*** " + appContext.getString(R.string.vm_no_matches, q), isLocal = true, doNotify = false)
            return
        }
        _state.update { st -> st.copy(
            findOverlay = FindOverlay(
                query = q,
                matchIds = matches.map { it.id },
                currentIndex = matches.lastIndex,
                bufferKey = "GLOBAL:$netId",
            )
        ) }
    }

    fun toggleNetworkExpanded(netId: String) {
        _collapsedNetworkIds.update { current ->
            if (current.contains(netId)) current - netId else current + netId
        }
    }

    /**
     * Collapse every network in the buffer drawer in one action. Triggered by the drawer's
     * top-bar "collapse all" button. If every network is already collapsed, expand them all
     * instead (toggle behaviour) so the same button does the right thing on a second tap.
     */
    fun collapseOrExpandAllNetworks() {
        val st = _state.value
        val allIds = st.networks.map { it.id }.toSet()
        if (allIds.isEmpty()) return
        _collapsedNetworkIds.update { current ->
            // If every network is currently collapsed, expand them all; otherwise collapse all.
            if (allIds.all { it in current }) emptySet() else allIds
        }
    }

    /**
     * Mark every buffer (across every network) as read: clear the unread + highlight counters
     * and stamp a fresh lastReadTimestamp matching the newest message in each buffer so the
     * unread separator lands at the bottom on next view. Triggered by the drawer's "clear
     * unread" button. No server-side MARKREAD is sent here, that's only emitted when the
     * user actually views a buffer; this is purely a local "I've seen everything" sweep.
     */
    fun markAllBuffersRead() {
        _state.update { st ->
            if (st.buffers.isEmpty()) return@update st
            val nowIso = java.time.Instant.ofEpochMilli(System.currentTimeMillis() + 1L).toString()
            val newBuffers = st.buffers.mapValues { (_, buf) ->
                if (buf.unread == 0 && buf.highlights == 0) buf
                else {
                    val lastTs = buf.messages.lastOrNull()?.timeMs
                    val newLastRead = if (lastTs != null) {
                        java.time.Instant.ofEpochMilli(lastTs + 1L).toString()
                    } else nowIso
                    buf.copy(unread = 0, highlights = 0, lastReadTimestamp = newLastRead)
                }
            }
            st.copy(buffers = newBuffers)
        }
    }

    internal val netOpLocks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
    /**
     * True while a boot-time connect is holding out for Wi-Fi.
     *
     * Set by [BootReceiver] before the ViewModel is constructed, because the decision
     * belongs to the boot path only: a connect the user asks for, on mobile data, is a
     * connect they meant.
     */
    internal var bootWifiWait = BootConnectGate.waitForWifi.also { BootConnectGate.waitForWifi = false }

    internal val desiredPersistLock = Mutex()

    // PART is sent when the user closes a buffer; the buffer is removed when we receive our own PART back.
    internal val pendingCloseAfterPart: MutableSet<String> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()

    @Volatile internal var appExitRequested: Boolean = false

    /** Set by [exitApp] for good: Heidrun is ending, and a second Exit meanwhile is left alone. */
    internal val exiting = java.util.concurrent.atomic.AtomicBoolean(false)

    // Per-channel nick prefix tracking. Outer key = bufferKey, inner key = case-folded nick.
    // chanNickCase / chanNickStatus / nickAwayState: outer maps are concurrent. Inner
    // maps stay as plain mutableMapOf because they're only mutated under per-channel
    // event sequences (NAMES/JOIN/PART/QUIT for one channel arrive serially from one
    // network's events flow, so the inner maps don't see concurrent writers in practice).
    internal val chanNickCase: MutableMap<String, MutableMap<String, String>> =
        java.util.concurrent.ConcurrentHashMap()
    internal val chanNickStatus: MutableMap<String, MutableMap<String, MutableSet<Char>>> =
        java.util.concurrent.ConcurrentHashMap()

    internal val nickAwayState: MutableMap<String, MutableMap<String, String>> =
        java.util.concurrent.ConcurrentHashMap()

    // Auto-rejoin throttle. Key = "$netId::${chan.lowercase()}", value = epoch-ms of the last
    // auto-rejoin attempt. Used to suppress repeat rejoins within AUTO_REJOIN_SUPPRESS_MS so a
    // user who is being kick-banned (or who can't satisfy +i / +k) doesn't get into an
    // immediate kick → rejoin → kick loop. One auto-rejoin per minute per channel is plenty.
    internal val recentKickRejoins: MutableMap<String, Long> = java.util.concurrent.ConcurrentHashMap()

    /**
     * When we last joined each buffer, so a service bot's welcome NOTICE arriving within a few
     * seconds can be attributed to that channel even when it doesn't name it.
     */
    internal val recentJoinAtMs: MutableMap<String, Long> = java.util.concurrent.ConcurrentHashMap()

    internal var autoConnectAttempted = false

    internal val notifier = NotificationHelper(appContext)
    internal val logs = LogWriter(appContext)
    /** The history kept to scroll back through; opened on first use, used on [historyLane] only. */
    internal val history by lazy { HistoryStore(appContext) }
    /** One at a time, in order: a line is kept before the next is looked up. */
    internal val historyLane = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(1)
    /**
     * Log writes run here one at a time, so lines reach each file in the order they arrived.
     * Declared before the init blocks: what they start can run while the view model is made.
     */
    internal val logLane = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(1)

    /**
     * The name a network's logs are under while it's being renamed, by network id: the old one
     * until they've moved, then the new one until the state has it. See [logNameOf].
     */
    internal val logNames: MutableMap<String, String> = java.util.concurrent.ConcurrentHashMap()
    /** Buffers whose kept history has been paged back to its start, so older lines come from the server. */
    internal val keptHistoryDone: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** Lines kept since the history's limits were last applied; touched on [historyLane] only. */
    internal var keptSinceTidy = 0
    /** Buffers whose older lines were asked for from More actions or a command, to say when they're in. */
    internal val sayOlderLoaded: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** Channels you parted yourself, until their part comes back, for Close the buffer when you part. */
    internal val ownParts: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** Closes asked about, waiting while another is. */
    internal val closeAsks = ArrayDeque<CloseAsk>()
    /** Channels closed with their history deleted, until their part comes back: lines that came between go too. */
    internal val deleteOnPartEcho: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** Per-conversation settings have been read, for scrollback to wait on. */
    @Volatile internal var channelPrefsLoaded = false
    /**
     * The network used last has been read, or one was picked before it was, so it takes over only
     * from the list's first choice.
     */
    @androidx.annotation.VisibleForTesting internal var lastNetworkRead = false
    /** How many times the Mentions list has been cleared, so a load begun before a clear is dropped. */
    @Volatile internal var mentionsCleared = 0
    /** The kept mentions have been added to the Mentions list since starting. */
    internal var mentionsFromHistory = false

    /**
     * Shared E2E keystore. One instance per ViewModel (and therefore per app process),
     * since per-target keys are persisted via SecretStore and need to be visible across
     * every network's IrcClient. The keystore lazily hydrates per-network from the
     * underlying SharedPreferences on first access, so networks that never use E2E
     * pay zero startup cost.
     */
    val e2eKeyStore = fail.terrible.dev.heidrun.crypto.E2eKeyStore(repo.secretStore)
    /**
     * The conversations that had +AGE or +AGM, both removed, and haven't yet said so. What the two
     * kept is deleted here, the first time, before any connection or key is read.
     */
    internal val removedEncryption = RemovedEncryption(appContext, repo.secretStore).also { it.migrate() }
    // Secure DCC certificates are pinned per person from the first one each sends.
    internal val dcc = DccManager(appContext).also { DccTls.pins = dccPins() }
    internal val dccPartials = DccResumeStore(appContext)

    internal data class DccChatSession(
        val netId: String,
        val peer: String,
        val bufferKey: String,
        val socket: Socket,
        val writer: BufferedWriter,
        val readJob: Job
    )

    internal val dccChatSessions: MutableMap<String, DccChatSession> =
        java.util.concurrent.ConcurrentHashMap()

    /** DCC chats still listening for, or dialling, the peer, by buffer key. */
    internal val dccChatPending = java.util.concurrent.ConcurrentHashMap<String, Job>()

    internal data class PendingPassiveDccSend(
        val target: String,
        val filename: String,
        val size: Long,
        val reply: CompletableDeferred<DccOffer>
    )

    internal val pendingPassiveDccSends: MutableMap<Long, PendingPassiveDccSend> =
        java.util.concurrent.ConcurrentHashMap()

    /** Networks waiting for ZNC's push endpoint before their push module can be set up. */
    internal val pendingZncPushSetup: MutableMap<String, ZncPushMode> = java.util.concurrent.ConcurrentHashMap()

    /** Networks told this run that ZNC push isn't set up for them, as it is for others on the account. */
    internal val zncPushReminded: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Networks whose ZNC push commands wait for the push address, and for which mode. */
    internal val pendingZncPushCommands: MutableMap<String, ZncPushMode> = java.util.concurrent.ConcurrentHashMap()

    /** [feedback] messages waiting to be shown as snackbars, oldest first. */
    internal val feedbackMessages = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 16)

    /** A bouncer whose answers are shown for a moment, by network: its nick, and until when. */
    internal val spokenReplies: MutableMap<String, Pair<String, Long>> = java.util.concurrent.ConcurrentHashMap()

    /** Commands sent to bouncers whose answers are awaited, oldest first (see [awaitBouncer]). */
    internal val bouncerRequests = java.util.concurrent.CopyOnWriteArrayList<BouncerRequest>()

    /** controlpanel commands that wait for ZNC to load the module, by network. */
    internal val zncControlpanelQueues: MutableMap<String, ZncControlpanelQueue> = java.util.concurrent.ConcurrentHashMap()

    /** ZNC push setups waiting on ZNC's answers, by network. */
    internal val zncPushSetups: MutableMap<String, ZncPushSetup> = java.util.concurrent.ConcurrentHashMap()

    /** Our passive DCC chat offers waiting for the peer's port, by token. */
    internal data class PendingPassiveDccChat(val target: String, val reply: CompletableDeferred<DccChatOffer>)

    /** Each conversation's repeated alerts in progress, by buffer key. */
    internal val repeatAlertJobs: MutableMap<String, kotlinx.coroutines.Job> =
        java.util.concurrent.ConcurrentHashMap()

    internal val pendingPassiveDccChats: MutableMap<Long, PendingPassiveDccChat> =
        java.util.concurrent.ConcurrentHashMap()

    /**
     * Jobs for in-progress outgoing DCC sends, keyed by [DccTransferState.Outgoing.id].
     * Stored so the user can cancel a send from the Transfers screen.
     */
    internal val outgoingSendJobs: MutableMap<String, kotlinx.coroutines.Job> =
        java.util.concurrent.ConcurrentHashMap()

    /**
     * Tracks in-flight DCC receive coroutines, keyed by the offer. Mirrors [outgoingSendJobs]
     * so the user can cancel an incoming transfer from the Transfers screen X button.
     * Cancelling the Job triggers [DccManager]'s `invokeOnCompletion` socket-close, which
     * unblocks the receive loop and aborts the transfer.
     */
    internal val incomingReceiveJobs: MutableMap<DccOffer, kotlinx.coroutines.Job> =
        java.util.concurrent.ConcurrentHashMap()

    /**
     * An outgoing DCC send waiting for its peer, keyed by `nick|baseName|size`, so an incoming DCC
     * RESUME can find it. [startOffset] receives the agreed offset once we have replied with DCC
     * ACCEPT.
     */
    internal data class LiveOutgoingSend(
        val target: String,
        val filename: String,
        val absolutePath: String,
        val size: Long,
        /** Active SEND's listening port, or 0 for passive sends. */
        val port: Int,
        /** Passive-DCC token, or null for active sends. */
        val token: Long?,
        /** Completes when peer sends DCC RESUME; surfaces the start offset to honour. */
        val resumeRequest: CompletableDeferred<Long> = CompletableDeferred()
    )
    internal val liveOutgoingSends: MutableMap<String, LiveOutgoingSend> =
        java.util.concurrent.ConcurrentHashMap()

    /**
     * Pending DCC RESUME requests *we* sent, keyed by `netId|peer.lowercase()|baseName|size`.
     * Completes when the peer replies with DCC ACCEPT confirming the offset.
     */
    internal val pendingResumeRequests: MutableMap<String, CompletableDeferred<DccAccept>> =
        java.util.concurrent.ConcurrentHashMap()

    internal val nextUiMsgId = AtomicLong(1L)

    internal val logTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /**
     * A line shown when we sent it, awaiting the server's answer to each of its [sendIds] (one per
     * multiline batch), which are removed as they are answered.
     */
    internal class PendingOwnEcho(
        val bufferKey: String,
        val text: String,
        val isAction: Boolean,
        val sendIds: MutableList<Long>,
    ) {
        val batches = sendIds.size
        /** The line's log entry, held until the server answers so it can carry the server's time. */
        var heldLog: HeldOwnLine? = null
    }

    /** Sent lines awaiting an answer per network, oldest first. Each deque guards itself. */
    internal val pendingOwnEchoes: MutableMap<String, ArrayDeque<PendingOwnEcho>> =
        java.util.concurrent.ConcurrentHashMap()

    /** One of our sent lines answered: [finished] when that was the last of its batches. */
    internal class OwnSendAnswer(val line: PendingOwnEcho, val finished: Boolean)

    /**
     * Per buffer, the (signature, insert time) of each local echo, used to drop a bouncer's replay
     * of our own messages after a reconnect (the replay's server time never matches the echo's
     * local time). Matching consumes the entry; entries expire after [SELF_SEND_RETAIN_MS] and are
     * capped per buffer.
     */
    internal val recentSelfSends: MutableMap<String, ArrayDeque<Pair<Long, String>>> =
        java.util.concurrent.ConcurrentHashMap()

    /** Pseudo-buffer holding the raw protocol log, alongside the existing "*server*". */
    internal val RAW_BUFFER = "*raw*"

    /**
     * Nicks we've recently held on each network, so our own messages replayed via CHATHISTORY are
     * recognised as ours after reconnecting on a fallback nick (e.g. "eck_" while a ghost session
     * still holds "eck"). Survives reconnect, expires after [SELF_SEND_RETAIN_MS], and is refreshed
     * on every self-send.
     */
    internal val recentOwnNicks: MutableMap<String, MutableMap<String, Long>> =
        java.util.concurrent.ConcurrentHashMap()

    // Declared above the init block, which registers the network callback: property initialisers
    // run in source order, and a callback firing during construction must find these initialised.
    internal var networkCallback: ConnectivityManager.NetworkCallback? = null
    /** Last-seen NET_CAPABILITY_VALIDATED per live Network handle, so onCapabilitiesChanged can
     *  act on the not-validated -> validated EDGE only (the callback also fires for signal
     *  strength and bandwidth churn). Entries are dropped in onLost. */
    internal val validatedNetworks = java.util.concurrent.ConcurrentHashMap<android.net.Network, Boolean>()

    /** Scope for teardown work that must outlive the ViewModel. */
    internal val appScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )

    /**
     * The graceful-quit hook this instance installed, kept so onCleared can withdraw exactly
     * the one it put there. A newer ViewModel may have replaced it in the meantime, and
     * clearing the field blindly would disarm the live one.
     */
    private val gracefulQuitHook: () -> Boolean = { onSwipedAway() }

    /** Your servers' hosts, which avatars and network icons may be fetched from at home. */
    private val ownHostsHook: () -> Set<String> = { _state.value.ownServerHosts() }

    /**
     * A saved password that can never be read again, as its Keystore key is gone, said where you
     * are and in its network's server buffer: connecting goes on without it.
     */
    private val passwordLostHook: (String, fail.terrible.dev.heidrun.data.SecretStore.Password) -> Unit = { netId, which ->
        val res = when (which) {
            fail.terrible.dev.heidrun.data.SecretStore.Password.SERVER -> R.string.vm_server_password_lost
            fail.terrible.dev.heidrun.data.SecretStore.Password.PROXY -> R.string.vm_proxy_password_lost
            fail.terrible.dev.heidrun.data.SecretStore.Password.NICKSERV -> R.string.vm_nickserv_password_lost
        }
        viewModelScope.launch(Dispatchers.Main) { feedback(appContext.getString(res), Feedback.ERROR, netId) }
    }

    /** Something copied while Heidrun is open, by its own buttons or from any text in it. */
    private val copiedHook = android.content.ClipboardManager.OnPrimaryClipChangedListener {
        if (AppVisibility.isForeground) playAppSound(AppSound.COPIED)
    }

    init {
        // Let KeepAliveService end Heidrun if the user swipes the app away while background
        // persistence is off (see onSwipedAway). Cleared in onCleared.
        KeepAliveService.gracefulQuitOnSwipe = gracefulQuitHook
        RemoteBitmaps.ownHosts = ownHostsHook
        appContext.getSystemService(android.content.ClipboardManager::class.java)?.addPrimaryClipChangedListener(copiedHook)
        repo.secretStore.onLost = passwordLostHook
        launchExpandedNetworkIdsSync()
        launchNotificationAvatarSync()
        // What's typed in the network editor's passwords is let go of as the edit ends, saved or
        // cancelled, or another network's begins. A trip to another screen mid-edit keeps it.
        viewModelScope.launch {
            _state.collect { st -> networkEditSecrets.dropUnlessFor(st.editingNetwork?.id) }
        }
        launchConnectionSounds()
        launchSpeechFollowsBuffer()
        launchSoundLoading()
        launchSoundGateSettings()
        startAwayPolling()
        // Hydrate flap-paused state from DataStore before any connections start.
        // This must be a suspend call, so we run it in viewModelScope. It completes almost
        // instantly (single DataStore read) and sets flapPausedLoaded=true so the lazy guard
        // in ensureFlapPausedLoaded() is a no-op on any subsequent call.
        launchLogged { ensureFlapPausedLoaded() }
        // Hydrate STS policies early too, so a startup auto-connect to a policy-covered
        // host is TLS-enforced from the very first attempt.
        launchLogged { ensureStsPoliciesLoaded() }
        // Expose "log folder is unreadable" to Settings: LogWriter's unreadable-URI set combined
        // with the saved log folder. A separate collector so the warning appears as soon as
        // LogWriter discovers the problem.
        viewModelScope.launch {
            logs.unreadableTreeUrisFlow.collect { unreadable ->
                _state.update { st ->
                    val current = st.settings.logFolderUri
                    val isUnreadable = !current.isNullOrBlank() && unreadable.contains(current)
                    if (st.logFolderUnreadable == isUnreadable) st
                    else st.copy(logFolderUnreadable = isUnreadable)
                }
            }
        }
        viewModelScope.launch {
            // Refused while what's saved can't be read: done at a later start, not a crash now.
            try {
                repo.migrateLegacySecretsIfNeeded()
                repo.turnOffUnusableTlsOnce()
                moveLanguageToPhoneOnce()
            } catch (e: java.io.IOException) {
                android.util.Log.w("IrcViewModel", "Couldn't move saved settings on", e)
            }
            var prevLogFolderUri: String? = null
            var lastPurgeKey: Triple<Boolean, Int, String?>? = null
            var lastHistoryPolicy: HistoryPolicy? = null
            merge(repo.settingsFlow, settingsReread).collect { saved ->
                // A change made here is in the state at once, and saved after. Until every one
                // is saved, what's read back can be from before a later change, which would
                // undo it for a moment, so the state keeps its own. Then what's saved is read
                // in again if it differs, as a save that landed meanwhile was left out.
                val s = if (_state.value.settingsLoaded && settingsWritesPending.get() > 0) _state.value.settings else saved
                val st = _state.value
                // Once the saved settings are in: a Do not disturb left on picks up its timer.
                if (!st.settingsLoaded) launch { resumeDnd() }
                NotificationHelper.importantNicks = s.dndAllowNicks.toSet()
                fail.terrible.dev.heidrun.crypto.E2eCodec.acceptEcb = s.encryption.acceptFishEcb
                val applyDefaults = st.settings == UiSettings()
                // Another log folder, as from a backup restored, is tried afresh. One chosen in
                // Settings, the same one again too, comes by way of logFolderChosen.
                val newLogUri = s.logFolderUri
                if (newLogUri != prevLogFolderUri) {
                    if (!newLogUri.isNullOrBlank()) logFolderChosen(newLogUri)
                    prevLogFolderUri = newLogUri
                }
                // Recompute the unreadable flag against the new settings.logFolderUri:
                // when the user picks a fresh folder we want the warning to clear
                // immediately, without waiting for the next LogWriter event.
                val currentUnreadable = logs.unreadableTreeUrisFlow.value
                val newUnreadable = !s.logFolderUri.isNullOrBlank() &&
                    currentUnreadable.contains(s.logFolderUri)
                val firstLoad = !_state.value.settingsLoaded
                logs.split = s.logSplit
                _state.update { st -> st.copy(
                    settings = s,
                    settingsLoaded = true,
                    logFolderUnreadable = newUnreadable,
                    // Only sync pane visibility to the new default if the user hasn't overridden it manually.
                    showNickList = when {
                        applyDefaults -> s.defaultShowNickList
                        s.defaultShowNickList != st.settings.defaultShowNickList &&
                            st.showNickList == st.settings.defaultShowNickList -> s.defaultShowNickList
                        else -> st.showNickList
                    },
                    showBufferList = when {
                        applyDefaults -> s.defaultShowBufferList
                        s.defaultShowBufferList != st.settings.defaultShowBufferList &&
                            st.showBufferList == st.settings.defaultShowBufferList -> s.defaultShowBufferList
                        else -> st.showBufferList
                    }
                ) }
                // Auto-reconnect turned off, as by a backup restored, ends the waits it was for.
                stopRetriesNotAllowed()
                // Retention sweep, off the collector's thread since on SAF it is several IPC calls
                // per file. Only runs when the policy or folder changes, because settings emit on
                // every preference change. With logging off too: logs kept from before still go
                // after their days.
                // Buffers made before Settings were read get their scrollback now.
                if (firstLoad) _state.value.buffers.keys.forEach { ensureBuffer(it) }
                val purgeKey = Triple(s.loggingEnabled, s.retentionDays, s.logFolderUri)
                if (purgeKey != lastPurgeKey) {
                    lastPurgeKey = purgeKey
                    launchLogged("removing old logs", logLane) {
                        logs.purgeOlderThan(s.retentionDays, s.logFolderUri)
                    }
                }
                // Kept history past its days goes too, when they change and once each start.
                val historyPolicy = s.historyPolicy
                if (historyPolicy != lastHistoryPolicy) {
                    lastHistoryPolicy = historyPolicy
                    launchLogged("tidying history", historyLane) { history.tidy(historyPolicy) }
                }
                // Applies live: flipping the switch starts or stops logging on connections
                // that are already up, which is the point of a debugging toggle.
                runtimes.values.forEach {
                    it.client.rawLogEnabled = s.rawLog
                    it.client.nickRegainEnabled = s.nickRegainEnabled
                }
                syncPushNotifyPolicy()
                if (st.settingsLoaded && s.bubblesEnabled != st.settings.bubblesEnabled) {
                    runCatching { notifier.refreshConversations() }
                }
                maybeAutoConnect()
                maybeRestoreDesiredConnections()
            }
        }
        viewModelScope.launch {
            repo.channelPrefsFlow.collect { prefs -> channelPrefsRead(prefs) }
        }
        viewModelScope.launch {
            repo.networksFlow.collect { saved ->
                // As an update, not a read and a write: a change made meanwhile on another
                // thread, such as a restore's result, would otherwise be put back.
                var chosen: String? = null
                val st = _state.getAndUpdate { st ->
                    // Changes made here and not yet saved are kept; see saveNetworkNow.
                    val nets = if (networkWritesPending.get() > 0) st.networks else saved
                    chosen = st.activeNetworkId ?: nets.firstOrNull()?.id
                    st.copy(networks = nets, activeNetworkId = chosen)
                }
                // As above, for a network's own Auto-reconnect.
                stopRetriesNotAllowed()
                val active = chosen
                active?.let { ensureServerBuffer(it) }
                if (st.selectedBuffer.isBlank() && active != null) {
                    // Networks is the first screen, unless one Heidrun was on before Android ended it is reopening.
                    _state.update { st -> st.copy(
                        selectedBuffer = serverKey(active),
                        screen = if (st.screen == AppScreen.CHAT && !reopeningEditor) AppScreen.NETWORKS else st.screen,
                    ) }
                }
                networksRead.value = true
                syncPushNotifyPolicy()
                maybeAutoConnect()
                maybeRestoreDesiredConnections()
            }
        }
        viewModelScope.launch {
            repo.lastNetworkIdFlow.collect { last -> lastNetworkReadIn(last) }
        }

        viewModelScope.launch {
            // Seeds the set from the last process only. After this the in-memory set is authoritative.
            desiredConnected.addAll(repo.desiredNetworkIdsFlow.first())
            desiredNetworkIdsLoaded = true
            refreshConnectionNotification()
            maybeRestoreDesiredConnections()
        }

        registerNetworkCallback()

        notifier.ensureChannels()
    }

    // ── IRC URI deep-link support ─────────────────────────────────────────────────

    internal data class IrcUri(
        val host: String,
        val port: Int,
        val useTls: Boolean,
        val channels: List<String>,
        val channelKey: String? = null,
        val serverPassword: String? = null,
        /** A person to talk to (irc://host/nick,isnick) rather than channels to join. */
        val nick: String? = null,
    )

    private val _logSearch = MutableStateFlow(LogSearchState())
    val logSearch: StateFlow<LogSearchState> = _logSearch
    private var logSearchJob: Job? = null

    /** Bouncer searches a log search is waiting on, by request id. */
    internal val serverSearchWaits: MutableMap<String, CompletableDeferred<IrcEvent.SearchResults>> =
        java.util.concurrent.ConcurrentHashMap()

    /**
     * Search the logs for [raw], in [bufferKey]'s log, its network's logs, or all of them. The
     * result arrives in [logSearch].
     */
    fun searchLogs(raw: String, chosenScope: LogSearchScope, chosenKey: String?) {
        logSearchJob?.cancel()
        val query = LogSearch.parse(raw)
        if (query.isEmpty) {
            _logSearch.value = LogSearchState(query = raw)
            return
        }
        val st = _state.value
        val chosenNet = chosenKey?.takeIf { it.contains("::") }?.let { splitKey(it).first }
        // in:#channel: that conversation, on the network searched, or of that name on every one.
        val inBuffer = query.inBuffer
        val scope = if (inBuffer != null && chosenScope != LogSearchScope.ALL && chosenNet != null) LogSearchScope.BUFFER else chosenScope
        val bufferKey = if (inBuffer != null && chosenNet != null) resolveBufferKey(chosenNet, inBuffer) else chosenKey
        val (netId, bufName) = bufferKey?.takeIf { it.contains("::") }?.let { splitKey(it) } ?: ("" to "")
        val netName = st.networks.firstOrNull { it.id == netId }?.name
        val networkFilter = if (scope == LogSearchScope.ALL || netName == null) null else netName
        val bufferFilter = inBuffer ?: if (scope == LogSearchScope.BUFFER && netName != null && bufName.isNotBlank()) bufName else null
        // Every network's conversation of that name, the bouncer's included, when searching everywhere.
        fun inIt(h: LogSearchHit) = inBuffer == null || h.buffer.equals(inBuffer, ignoreCase = true)
        val folder = st.settings.logFolderUri
        _logSearch.value = LogSearchState(running = true, query = raw)
        logSearchJob = viewModelScope.launch {
            val job = coroutineContext.job
            // A bouncer that keeps history is searched alongside the files.
            val server = ArrayList<ServerSearch>()
            try {
                server += startServerSearches(query, scope, bufferKey)
                val (logHits, logMore) = withContext(Dispatchers.IO) {
                    runCatching {
                        logs.search(query, networkFilter, bufferFilter, folder, cancelled = { !job.isActive })
                    }.getOrDefault(emptyList<LogSearchHit>() to false)
                }
                // The kept history too, less what the logs found already.
                val kept = searchKeptHistory(
                    query,
                    netId.takeIf { scope != LogSearchScope.ALL && it.isNotBlank() },
                    inBuffer ?: bufName.takeIf { scope == LogSearchScope.BUFFER && it.isNotBlank() },
                )
                val inLogs = logHits.mapTo(HashSet()) { it.networkDir.lowercase() + "\u0000" + it.buffer.lowercase() + "\u0000" + it.line }
                val keptNew = kept.filter { it.networkDir.lowercase() + "\u0000" + it.buffer.lowercase() + "\u0000" + it.line !in inLogs }
                val hits = LogSearch.newestFirst((logHits + keptNew).filter(::inIt), 300)
                val more = logMore || logHits.size + keptNew.size > 300
                if (!job.isActive) return@launch
                _logSearch.value = LogSearchState(
                    running = false, query = raw, hits = hits, truncated = more, searched = true,
                    serverRunning = server.isNotEmpty(),
                )
                if (server.isEmpty()) return@launch
                val (all, answered, truncated) = finishServerSearches(query, server, hits, more)
                if (job.isActive) {
                    _logSearch.value = LogSearchState(
                        running = false, query = raw, hits = all.filter(::inIt), truncated = truncated, searched = true,
                        serverSearched = answered,
                    )
                }
            } finally {
                server.forEach { serverSearchWaits.remove(it.id) }
            }
        }
    }

    fun clearLogSearch() {
        logSearchJob?.cancel()
        _logSearch.value = LogSearchState()
    }

    /** Whether [hit] can be opened: its network is still here. */
    fun canOpenLogSearchHit(hit: LogSearchHit): Boolean =
        hit.netId?.let { id -> _state.value.networks.any { it.id == id } } ?: (networkForLogDir(hit.networkDir) != null)

    /** The network a log folder belongs to, if a profile still has that name. */
    fun networkForLogDir(dir: String): NetworkProfile? =
        _state.value.networks.firstOrNull { logs.networkDirName(it.name).equals(dir, ignoreCase = true) }

    /**
     * Open the buffer [hit] was found in and scroll to its line, when that line is in the
     * scrollback. A hit from the bouncer's history is fetched there when it is not. Returns
     * false when no network has the hit's folder name.
     */
    fun openLogSearchHit(hit: LogSearchHit): Boolean {
        val net = hit.netId?.let { id -> _state.value.networks.firstOrNull { it.id == id } }
            ?: networkForLogDir(hit.networkDir) ?: return false
        val key = resolveBufferKey(net.id, hit.buffer)
        setActiveNetwork(net.id)
        openBuffer(key)
        val atMs = parseLogLineTimeMs(hit.line)
        val from = LogSearch.senderOf(hit.body)
        if (atMs != null && from != null) {
            val text = LogSearch.textOf(hit.body).take(80)
            _state.update { st -> st.copy(
                pendingHighlightAnchor = "ts:${atMs / 1000}|$from|$text",
                pendingHighlightSetAtMs = System.currentTimeMillis(),
                pendingHighlightBufferKey = key,
            ) }
            val loaded = _state.value.buffers[key]?.messages?.any { m ->
                kotlin.math.abs(m.timeMs - atMs) <= 3_000L && m.from.equals(from, ignoreCase = true) &&
                    stripIrcFormatting(m.text).startsWith(text, ignoreCase = true)
            } == true
            // Not loaded: the lines around it from the kept history, or the bouncer's.
            if (!loaded && hit.kept) loadKeptAround(key, atMs)
            else if (!loaded && hit.fromServer) loadMessageContext(key, hit.msgId, timeMs = atMs)
        }
        return true
    }

    /** Called by ChatScreen once the scroll-and-flash animation has run. */
    fun clearHighlightScroll() {
        _state.update { st -> st.copy(
            pendingHighlightAnchor = null,
            pendingHighlightBufferKey = null,
        ) }
    }

    fun consumeShareText() {
        _state.update { st -> st.copy(pendingShareText = null, pendingShareTarget = null) }
    }

    /** Opens Settings at [page], a category's name, and with [key] at that row, as /sysinfo settings does. */
    fun openSettingsAt(page: String, key: String? = null) {
        _state.update { it.copy(settingsRequest = SettingsRequest(page, key)) }
        goTo(AppScreen.SETTINGS)
    }

    /** Settings has opened the page asked for. */
    fun settingsRequestDone() {
        _state.update { it.copy(settingsRequest = null) }
    }

    /** Opens [screen]; the channel list asks the server with [listArgs] as typed, as "/list >50" does. */
    fun goTo(screen: AppScreen, listArgs: String? = null) {
        _state.update { st -> st.copy(screen = screen) }
        if (screen == AppScreen.LIST) requestList(typed = listArgs)
    }
    fun backToChat() {
        _state.update { st ->
            val key = st.selectedBuffer
            val buf = if (key.isNotBlank()) st.buffers[key] else null
            val needsClear = buf != null && (buf.unread > 0 || buf.highlights > 0)
            val nextBuffers = if (needsClear) {
                st.buffers + (key to buf.copy(unread = 0, highlights = 0))
            } else st.buffers
            st.copy(screen = AppScreen.CHAT, buffers = nextBuffers)
        }
    }

    fun openBuffer(key: String) = openBuffer(key, switchToChat = true)

    /**
     * Select [key] without bringing the chat screen forward, for the floating window: the
     * user is looking at another app, and the screen they left the app on should still be
     * there when they come back.
     */
    fun openBufferInBackground(key: String) = openBuffer(key, switchToChat = false)

    /** Newest msgid a read receipt was sent for, per query buffer. */
    internal val readReceiptSentFor: MutableMap<String, String> = java.util.concurrent.ConcurrentHashMap()
    /** Pending read receipts, per query buffer, so a burst of messages sends one. */
    internal val readReceiptJobs: MutableMap<String, Job> = java.util.concurrent.ConcurrentHashMap()
    internal val READ_RECEIPT_DELAY_MS = 1_500L
    /** The buffer whose newest message is on screen, as reported by the chat screen. */
    @Volatile internal var viewingLatestKey: String? = null

    /** Called by the chat screen when [bufferKey]'s newest message scrolls into or out of view. */
    fun onViewingLatest(bufferKey: String, atLatest: Boolean) {
        if (atLatest) {
            viewingLatestKey = bufferKey
            sendReadReceipt(bufferKey)
        } else if (viewingLatestKey == bufferKey) {
            viewingLatestKey = null
        }
    }

    fun toggleBufferList() {
        val show = !_state.value.showBufferList
        _state.update { st -> st.copy(showBufferList = show) }
        updateSettings { copy(defaultShowBufferList = show) }
    }

    /** /nlist asking the chat screen to show (true), hide (false) or switch (null) the nick list, however it shows it. */
    internal val nickListRequests = kotlinx.coroutines.flow.MutableSharedFlow<Boolean?>(extraBufferCapacity = 4)
    /** Where /nlist was typed, to say there what it did. */
    internal var nickListReplyKey: String? = null

    /** The nick list was shown or hidden for /nlist: said where it was typed, and read aloud. */
    fun nickListAnswered(shown: Boolean) {
        val said = appContext.getString(if (shown) R.string.vm_nlist_shown else R.string.vm_nlist_hidden)
        val key = nickListReplyKey ?: _state.value.selectedBuffer ?: return speakNow(said)
        append(key, from = null, text = "*** $said", isLocal = true, doNotify = false)
        speakNow(said)
    }

    fun toggleNickList() {
        val show = !_state.value.showNickList
        _state.update { st -> st.copy(showNickList = show) }
        updateSettings { copy(defaultShowNickList = show) }
    }

	/**
	 * Re-query the selected channel's modes so the ops drawer shows live server state.
	 * Marked silent first: this is a UI refresh, not something the user asked to see, so
	 * the 324/329 replies update state without printing anything.
	 */
	fun refreshChannelModesForSelectedBuffer() {
		val st = _state.value
		val key = st.selectedBuffer
		if (key.isBlank()) return
		val (netId, rawBuf) = splitKey(key)
		if (netId.isBlank()) return
		val buf = stripStatusMsgPrefix(netId, rawBuf)
		if (!isChannelOnNet(netId, buf)) return
		if (st.connections[netId]?.connected != true) return
		val rt = runtimes[netId] ?: return
		launchLogged { rt.client.querySilentModes(buf) }
	}

	/**
	 * Look up [nick]'s away status as their nick sheet opens, unless it is already current:
	 * away-notify keeps it so once the open channel's member WHO has run.
	 */
	fun lookUpNickAway(nick: String) {
		val st = _state.value
		val key = st.selectedBuffer.takeIf { it.isNotBlank() } ?: return
		val (netId, buffer) = splitKey(key)
		val base = nick.trim().takeIf { it.isNotEmpty() } ?: return
		if (st.connections[netId]?.connected != true || isMyNick(netId, base)) return
		val rt = runtimes[netId] ?: return
		val chan = stripStatusMsgPrefix(netId, buffer)
		// The member WHO on join runs only with WHOX.
		val snapshotTaken = isChannelOnNet(netId, chan) && rt.client.whoxAvailable() &&
			namesKeyFold(chan) !in rt.whoDeferred && namesKeyFold(chan) !in rt.whoAfterJoin
		if (snapshotTaken && rt.client.hasCap("away-notify")) return
		val lookupKey = "$netId::" + casefoldText(netId, base)
		val now = SystemClock.elapsedRealtime()
		val last = nickAwayLookups[lookupKey]
		if (last != null && now - last < NICK_AWAY_LOOKUP_GAP_MS) return
		if (nickAwayLookups.size > 512) nickAwayLookups.clear()
		nickAwayLookups[lookupKey] = now
		launchLogged { rt.client.refreshChannelWho(base) }
	}

	/**
	 * The nick list is being shown for the selected channel. Its people are kept up to date from
	 * the join's list and every join, part, quit, kick, nick and mode since, as irssi, HexChat and
	 * WeeChat keep theirs, so the server isn't asked for them again: through a bouncer the answer
	 * would go to its other clients too. A large channel's WHO, put off when it was joined, is sent
	 * now, the first time.
	 */
	fun refreshNicklistForSelectedBuffer() {
		val st = _state.value
		val key = st.selectedBuffer
		if (key.isBlank()) return
		val (netId, rawBuf) = splitKey(key)
		if (netId.isBlank()) return
		val buf = stripStatusMsgPrefix(netId, rawBuf)
		if (!isChannelOnNet(netId, buf)) return
		if (st.connections[netId]?.connected != true) return
		val rt = runtimes[netId] ?: return
		if (rt.whoDeferred.remove(namesKeyFold(buf))) {
			launchLogged { rt.client.refreshChannelWho(buf) }
		}
	}

    fun toggleChannelsOnly() { _state.update { st -> st.copy(channelsOnly = !st.channelsOnly) } }
    fun setListFilter(v: String) { _state.update { st -> st.copy(listFilter = v) } }
    fun setListSort(v: String)   { _state.update { st -> st.copy(listSort = v) } }

    fun closeFindOverlay() { _state.update { st -> st.copy(findOverlay = null) } }
    fun findNavigate(delta: Int) {
        val ov = _state.value.findOverlay ?: return
        // Back past the oldest match loaded: the next older one in the kept history.
        if (ov.currentIndex + delta < 0 && !ov.bufferKey.startsWith("GLOBAL:")) {
            val oldest = _state.value.buffers[ov.bufferKey]?.messages?.firstOrNull { !it.isSessionDivider }?.timeMs
            findOlderKept(ov.bufferKey, ov.query, oldest) { feedback(appContext.getString(R.string.find_no_older), Feedback.RESULT) }
            return
        }
        // Past the newest: said, as nothing moves.
        if (ov.currentIndex + delta > ov.matchIds.lastIndex) {
            feedback(appContext.getString(R.string.find_last_match), Feedback.RESULT)
            return
        }
        val newIdx = (ov.currentIndex + delta).coerceIn(0, ov.matchIds.lastIndex)
        _state.update { st -> st.copy(findOverlay = ov.copy(currentIndex = newIdx)) }
    }

    /**
     * Send a draft/message-reactions emoji reaction to [msgId] in the currently
     * selected buffer. No-op if the server doesn't support message-tags.
     */
    fun sendReaction(msgId: String, emoji: String, remove: Boolean = false) {
        val key = _state.value.selectedBuffer.takeIf { it.isNotBlank() } ?: return
        react(key, msgId, emoji, remove)
    }

    /**
     * Reacts to [msgId] in [key], or takes the reaction back. Once it's sent it's on the message
     * at once, so the message says it, as messaging apps show it: a server without echo-message
     * never sends it back, and with it the echo changes nothing. Said as Google Messages says
     * "Reacted with heart". When the server wouldn't pass it on, nothing is sent, and that's said.
     */
    internal fun react(key: String, msgId: String, emoji: String, remove: Boolean) {
        val (netId, bufferName) = splitKey(key)
        val rt = runtimes[netId] ?: return
        val reaction = emoji.trim()
        viewModelScope.launch {
            val sent = runCatching { rt.client.sendReaction(bufferName, msgId, reaction, remove) }.getOrDefault(false)
            if (!sent) {
                speakNow(appContext.getString(R.string.chat_reaction_not_sent))
                return@launch
            }
            val me = _state.value.connections[netId]?.myNick ?: rt.myNick ?: _state.value.myNick
            applyReaction(key, PendingReaction(msgId, reaction, me, adding = !remove, timeMs = null, isHistory = false))
            if (!remove) playAppSound(AppSound.OWN_REACTION)
            speakNow(appContext.getString(if (remove) R.string.chat_reaction_removed else R.string.chat_reacted_with, reaction))
        }
    }

    /**
     * Send [text] to [buffer] on [networkId] without switching buffers, for notification replies.
     * With reply-tag support and a known [msgId] the reply tag is attached; without it, the text is
     * prefixed with a quote of the original (and in a channel the sender's nick).
     */
    fun sendToBuffer(
        networkId: String,
        buffer: String,
        typed: String,
        from: String = "",
        originalText: String = "",
        msgId: String? = null,
    ) {
        // One line, as it goes on the wire, so what's shown is what was sent and matches its echo.
        val text = typed.replace("\r", "").replace("\n", " ")
        viewModelScope.launch {
            if (isDccChatBufferName(buffer)) {
                sendDccChatLine(findDccChatKey(networkId, buffer.removePrefix("DCCCHAT:")), text, isAction = false)
                return@launch
            }
            val key = resolveBufferKey(networkId, buffer)
            // Not connected, as after a drop: nothing is shown as sent, and the text goes back in
            // the message box, as it does for a notification's reply.
            val client = runtimes[networkId]?.client
            val connected = client != null && (client.isConnectedNow() || _state.value.connections[networkId]?.connected == true)
            if (client == null || !connected) {
                if (_state.value.buffers.containsKey(key)) {
                    append(key, from = null, text = "*** " + appContext.getString(R.string.vm_not_connected), isLocal = true, doNotify = false)
                }
                keepFailedReply(networkId, buffer, typed)
                return@launch
            }
            // Off-the-Record ended by the other side: nothing goes, and it says why, as for typing.
            // The reply waits in the message box, as it does when not connected.
            if (otrHoldsBack(networkId, key, buffer)) {
                keepFailedReply(networkId, buffer, typed)
                return@launch
            }
            backByTalking(networkId, buffer, client)
            val myNick = _state.value.connections[networkId]?.myNick ?: _state.value.myNick

            // draft/reply is a client-only tag ("+draft/reply")
            // It's permitted whenever message-tags is negotiated. Some servers also
            // whitelist it explicitly via CLIENTTAGDENY=*,-draft/reply but we don't
            // need to parse that. message-tags is the correct gate.
            val hasReplyTagCap = client.hasCap("message-tags")
            val isChannel      = buffer.isNotEmpty() && buffer[0] in LIKELY_CHANNEL_PREFIXES

            // The local echo mirrors the wire: one line per PRIVMSG, so each matches its echo and
            // any later replay of it.
            val sentChunks = mutableListOf<String>()

            val outText = when {
                // Server supports draft/reply AND we have a real server msgId: send a
                // reply-tagged message. Route through privmsg() (NOT a direct sendRaw)
                // so the E2E encryption hook applies - a raw send here would ship the
                // reply in cleartext while the local echo still shows a padlock. privmsg
                // also builds a single well-formed tag group (@label=…;+draft/reply=…).
                hasReplyTagCap && msgId != null -> {
                    val clean = text.replace("\r", "").replace("\n", " ")
                    // Named in a channel too, for clients that show a reply as a plain line.
                    val sanitised = if (isChannel && from.isNotBlank() && _state.value.settings.replyNamesNick &&
                        !clean.startsWith(from, ignoreCase = true)
                    ) "$from: $clean" else clean
                    // The reply tag goes on the first piece only: that is what the far
                    // side's quote points at.
                    val pieces = outgoingChunks(networkId, buffer, sanitised)
                    pieces.forEachIndexed { idx, chunk ->
                        val id = client.privmsg(
                            buffer,
                            chunk,
                            replyToMsgId = if (idx == 0) msgId else null,
                        )
                        // Recorded so the echo is consumed rather than shown twice.
                        recordLocalSend(networkId, key, chunk, isAction = false, sendIds = listOf(id))
                        sentChunks += chunk
                    }
                    sanitised
                }
                // Without reply-tag support, unless Quote the message is off: sent as typed, with
                // the nick first in a channel when Name who you're replying to is on.
                !_state.value.settings.replyQuoteUntagged ->
                    if (isChannel && from.isNotBlank() && _state.value.settings.replyNamesNick &&
                        !startsWithNick(text, from)) "$from: $text" else text
                // Channel without reply-tag support: prepend "Nick: (quote..) - reply"
                isChannel && from.isNotBlank() && originalText.isNotBlank() -> {
                    val quote = originalText.take(60).let { if (originalText.length > 60) "$it…" else it }
                    "$from: ($quote) - $text"
                }
                // Channel, no quote available but sender known, unless started with their nick already
                isChannel && from.isNotBlank() -> if (startsWithNick(text, from)) text else "$from: $text"
                // PM without reply-tag support: keep the quote so the counterparty can tell
                // which message this answers, but skip the nick prefix (pointless 1:1).
                !isChannel && originalText.isNotBlank() -> {
                    val quote = originalText.take(60).let { if (originalText.length > 60) "$it…" else it }
                    "($quote) - $text"
                }
                // No context available
                else -> text
            }

            // For all non-tag paths, use privmsg() which handles echo-message + label correctly.
            if (!(hasReplyTagCap && msgId != null)) {
                // The quote prefix above adds length, so this overflows more readily.
                for (chunk in outgoingChunks(networkId, buffer, outText)) {
                    val id = client.privmsg(buffer, chunk)
                    recordLocalSend(networkId, key, chunk, isAction = false, sendIds = listOf(id))
                    sentChunks += chunk
                }
            }

            // Pass replyToMsgId so our own local echo shows the reply quote UI,
            // matching what other clients will see when the tagged message arrives.
            // Mirror the wire-level encryption state into the local echo so the lock
            // icon shows up immediately instead of waiting for the echo-message round
            // trip. Look up the per-target key at send-time, NOT at append-time, so a
            // key cleared between send and echo doesn't retroactively mark the local
            // line as cleartext.
            val localEncryption = this@IrcViewModel.localEncryption(networkId, buffer)
            sentChunks.forEachIndexed { idx, chunk ->
                // A password in a reply to a service is hidden where it's shown, as a typed one is.
                append(key, from = myNick, text = redactServiceText(buffer, chunk), isLocal = true,
                    replyToMsgId = if (idx == 0 && hasReplyTagCap && msgId != null) msgId else null,
                    encryption = localEncryption)
            }
        }
    }
    /**
     * Apply [update] to the settings and persist the result.
     *
     * [update] runs twice: once against the in-memory copy for an immediate UI change, and
     * once inside the DataStore write against whatever is stored. It must therefore read
     * only captured values, never mutable state that the caller goes on to change.
     */
    fun updateSettings(update: UiSettings.() -> UiSettings) {
        // Apply immediately; DataStore confirms shortly after.
        val st = _state.value
        val next = st.settings.update()
        _state.update { st -> st.copy(settings = next) }
        if (next.dndUntilMs != st.settings.dndUntilMs || next.dndAwayNow != st.settings.dndAwayNow) onDndChanged(st.settings, next)
        // The connection notification and the keep-alive service follow these at once, not at
        // the next change of a connection.
        if (next.keepAliveInBackground != st.settings.keepAliveInBackground ||
            next.showConnectionStatusNotification != st.settings.showConnectionStatusNotification ||
            next.autoReconnectEnabled != st.settings.autoReconnectEnabled
        ) refreshConnectionNotification()
        if (st.settings.autoReconnectEnabled && !next.autoReconnectEnabled) stopRetriesNotAllowed()
        // Now playing back on: buffers set to announce say what's playing again.
        if (next.nowPlayingEnabled && !st.settings.nowPlayingEnabled) NowPlayingChanges.poke()

        settingsWritesPending.incrementAndGet()
        viewModelScope.launch {
            try {
                // Not saved: it stays on screen, and the person is told.
                runCatching { repo.updateSettings { it.update() } }
                    .onFailure { if (it is java.io.IOException) notSaved() }
            } finally {
                settingsWriteDone()
            }
        }
    }

    /**
     * Once the last change is saved, what's saved is read fresh: the last value the collector
     * was given can be from before that save, so it can't be used.
     */
    internal suspend fun settingsWriteDone() {
        if (settingsWritesPending.decrementAndGet() != 0) return
        val saved = runCatching { repo.savedSettings() }.getOrNull() ?: return
        if (settingsWritesPending.get() == 0 && saved != _state.value.settings) settingsReread.emit(saved)
    }

    internal fun lastNetworkReadIn(last: String?) {
        val st = _state.value
        if (last.isNullOrBlank()) return
        // Its first value is the network used last: it takes over from the first network on
        // the list, chosen while it was still being read, and that one's server buffer.
        val first = !lastNetworkRead
        lastNetworkRead = true
        val stand = st.activeNetworkId
        val replaces = first && stand != null && stand != last && st.networks.any { it.id == last }
        if (stand == null || replaces) {
            _state.update { s -> s.copy(
                activeNetworkId = last,
                selectedBuffer = if (s.selectedBuffer.isBlank() || (stand != null && s.selectedBuffer == serverKey(stand))) serverKey(last) else s.selectedBuffer,
            ) }
            ensureServerBuffer(last)
        }
    }

    fun setActiveNetwork(id: String) {
        val st = _state.value
        // A mounted script view is tied to the network/buffer it was opened
        // from, and its game state is global to the single script engine.
        if (id != st.activeNetworkId && _scriptView.value != null) closeScriptView()
        // Picked, so the network used last, if not read in yet, doesn't take over from it.
        lastNetworkRead = true
        _state.update { s -> syncActiveNetworkSummary(s.copy(activeNetworkId = id)) }
        ensureServerBuffer(id)
        launchLogged("saving the last network", Dispatchers.IO) { repo.setLastNetworkId(id) }
    }

    /**
     * Called from the WelcomeScreen to persist the chosen language and nick, mark welcome as done,
     * and apply the nick to all default network profiles.
     */
    fun completePermissionsStep() {
        updateSettings { copy(permissionsStepDone = true) }
    }

    fun completeHelpStep() {
        updateSettings { copy(helpStepDone = true) }
    }

    fun completeLookStep() {
        val again = chosenAgain()
        updateSettings { copy(setupStepsDone = setupStepsDone + SetupStep.LOOK) }
        if (again) openSettingsAt("APPEARANCE")
    }

    fun completeSoundStep() {
        val again = chosenAgain()
        updateSettings { copy(setupStepsDone = setupStepsDone + SetupStep.SOUNDS) }
        if (again) openSettingsAt("SOUNDS")
    }

    /**
     * Whether a setup step showing now was opened by Choose again in Settings, which it goes back
     * to: set up already, Permissions and all, a step a first setup comes to after these.
     */
    fun chosenAgain(): Boolean = _state.value.settings.permissionsStepDone

    /**
     * Once: a language set to the phone's own, as setup used to set it, is cleared, so Heidrun
     * follows the phone, region and all. One chosen apart from the phone's stays.
     */
    internal suspend fun moveLanguageToPhoneOnce() {
        if (!repo.claimLanguageMigration()) return
        val set = fail.terrible.dev.heidrun.ui.appLocaleTags(appContext)
            .ifEmpty { repo.settingsFlow.first().appLanguage.orEmpty() }
        if (set.isEmpty() || ',' in set || !fail.terrible.dev.heidrun.ui.isPhoneLanguage(set)) return
        fail.terrible.dev.heidrun.ui.applyLocale(appContext, "")
        updateSettings { copy(appLanguage = null) }
    }

    fun completeWelcome(languageCode: String?, nick: String, keepHistory: Boolean = false, keepLogs: Boolean = false, keepEncrypted: Boolean = false, termsAccepted: Boolean = false) {
        updateAllDefaultNetworkNicks(nick)
        updateSettings {
            copy(
                welcomeCompleted = true,
                termsAccepted = termsAccepted || this.termsAccepted,
                appLanguage = languageCode,
                keepHistory = keepHistory,
                loggingEnabled = keepLogs,
                logEncrypted = keepEncrypted && (keepHistory || keepLogs),
                // The Look and feel step comes next, offering the phone's own light or dark first.
                themeMode = if (SetupStep.LOOK in setupStepsDone) themeMode else fail.terrible.dev.heidrun.data.ThemeMode.SYSTEM,
            )
        }
    }

    fun startAddNetwork() {
        // Use UUID instead of currentTimeMillis() to avoid ID collisions when two
        // networks are created within the same millisecond (e.g. from a backup restore).
        val n = newNetworkProfile("net_" + java.util.UUID.randomUUID().toString().replace("-", ""))
        _state.update { st -> st.copy(screen = AppScreen.NETWORK_EDIT, editingNetwork = n, networkEditError = null) }
    }

    /** A network not yet saved, as Add network starts it, with [id]. */
    internal fun newNetworkProfile(id: String) =
        NetworkProfile(
            id = id,
            name = "New network",
            host = "irc.example.org",
            port = 6697,
            useTls = true,
            allowInvalidCerts = false,
            nick = "HeidrunUser",
            altNick = "HeidrunUser_",
            username = "heidrun",
            realname = "Heidrun IRC for Android",
            saslEnabled = false,
            saslMechanism = SaslMechanism.PLAIN,
            caps = CapPrefs(),
            autoJoin = emptyList()
        )

    fun startEditNetwork(id: String) {
        viewModelScope.launch { openNetworkEditor(id) }
    }

    /**
     * Opens the network editor on saved network [id], with its passwords, if it's [stillWanted] once
     * they're read; false when there's no such network.
     */
    internal suspend fun openNetworkEditor(id: String, stillWanted: () -> Boolean = { true }): Boolean {
        val st0 = _state.value
        val n = st0.networks.firstOrNull { it.id == id } ?: return false

        // Passwords/secrets are stored in SecretStore (Android Keystore). Load them for the edit
        // form only, off the main thread since Keystore operations can be slow.
        val (serverPass, saslPass, proxyPass) = withContext(Dispatchers.IO) {
            Triple(
                repo.secretStore.getServerPassword(id),
                repo.secretStore.getSaslPassword(id),
                repo.secretStore.getProxyPassword(id),
            )
        }
        val nickServPass = withContext(Dispatchers.IO) { repo.secretStore.getNickServPassword(id) }

        val withSecrets = n.copy(
            serverPassword = serverPass,
            saslPassword = saslPass,
            proxyPassword = proxyPass,
            nickServPassword = nickServPass,
        )

        if (!stillWanted()) return true
        _state.update { st1 -> st1.copy(
            screen = AppScreen.NETWORK_EDIT,
            editingNetwork = withSecrets,
            networkEditError = null
        ) }
        return true
    }

    fun cancelEditNetwork() { _state.update { st -> st.copy(screen = AppScreen.NETWORKS, editingNetwork = null, networkEditError = null) } }

    fun dismissLocalNetworkWarning() {
        _state.update { st -> st.copy(localNetworkWarningNetworkId = null) }
    }

    /** When each caller-ID notification was last shown, by network and nick, to show one a minute. */
    internal val callerIdNotifiedAt = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Networks whose lost connection has been alerted, so it's said once and Reconnected follows. */
    internal val connectionLostAlerted: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** An IRC link waiting for the user's answer. */
    @Volatile internal var pendingIrcLink: IrcUri? = null

    /** What to do once ACCESS_LOCAL_NETWORK is granted for a DCC accept, and if it's refused. */
    @Volatile internal var pendingDccLanAccept: Pair<() -> Unit, () -> Unit>? = null

    /**
     * Asks for ACCESS_LOCAL_NETWORK on behalf of a DCC accept, which [then] finishes if granted;
     * [denied] says why it can't go ahead, only once the answer is no (not while the system is
     * still asking).
     */
    internal fun askDccLanPermission(then: () -> Unit, denied: () -> Unit) {
        pendingDccLanAccept = then to denied
        _state.update { st -> st.copy(dccLanPermissionAsk = true) }
    }

    /** The answer to [askDccLanPermission]. */
    fun onDccLanPermissionResult(granted: Boolean) {
        val pending = pendingDccLanAccept
        pendingDccLanAccept = null
        _state.update { st -> st.copy(dccLanPermissionAsk = false) }
        if (granted) pending?.first?.invoke() else pending?.second?.invoke()
    }

    /** Called after the user has granted ACCESS_LOCAL_NETWORK - retry the connection. */
    fun retryAfterLocalNetworkPermission(netId: String) {
        _state.update { st -> st.copy(localNetworkWarningNetworkId = null) }
        // User-initiated retry (they just acted on the permission prompt) - clear the
        // auth block so a previously-halted reconnect can run again.
        connectNetwork(netId, clearAuthBlock = true)
    }

    fun dismissPlaintextWarning() {
        _state.update { st -> st.copy(plaintextWarningNetworkId = null) }
    }

    fun allowPlaintextAndConnect(netId: String) {
        viewModelScope.launch {
            if (_state.value.networks.none { it.id == netId }) return@launch
            // Not saved: the question stays, and nothing connects in plain text.
            if (!savedOrSaid { repo.updateNetworkProfile(netId) { it.copy(allowInsecurePlaintext = true) } }) return@launch
            _state.update { st -> st.copy(
                networks = st.networks.map { if (it.id == netId) it.copy(allowInsecurePlaintext = true) else it },
                plaintextWarningNetworkId = null
            ) }
            // User explicitly opted to connect insecurely; treat as manual retry and
            // clear the auth block. This path is only reachable from the Connect button,
            // so it opens the server buffer for the same reason that does.
            connectNetwork(netId, force = true, clearAuthBlock = true, openServerBuffer = true)
        }
    }

    /**
     * The fingerprint of [networkId]'s own certificate, creating it if needed (off the main
     * thread). Null when the Keystore can't make one.
     */
    suspend fun networkCertFingerprint(networkId: String): String? = withContext(Dispatchers.IO) {
        val alias = NetworkCertificates.aliasFor(networkId)
        runCatching { NetworkCertificates.ensure(alias) }
        NetworkCertificates.fingerprint(alias)
    }

    /** Networks whose account service is AuthServ (X3/srvx), learned from its notices. */
    internal val authServNetworks: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** When each network's Service auth command was last sent, so NickServ asking just after isn't answered twice. */
    internal val serviceAuthSentAtMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** Q's username and password, by network, waiting for Q's CHALLENGE to be answered with them. */
    internal val quakeNetLogins = java.util.concurrent.ConcurrentHashMap<String, Pair<String, String>>()
    /** Networks where identifying has been offered on this connection, so it's asked once. */
    internal val identifyOffered: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** Channels waiting to be joined until NickServ answers the Service auth command, by network. */
    internal val identifyWaits = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<Unit>>()
    /**
     * The user@host of the NickServ that first spoke on each connection: only it is answered by
     * identifying again, so someone taking the nick while services are away isn't sent the password.
     */
    internal val nickServUserHost = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** The account service to offer for [networkId]: AuthServ once it has spoken there, else NickServ. */
    fun accountService(networkId: String): String =
        if (networkId in authServNetworks) "AuthServ" else "NickServ"

    /**
     * Ask the account service ([service], NickServ or AuthServ) to add [fingerprint] to the account
     * the user is identified to on [networkId], so later logins can use SASL EXTERNAL. False when
     * that network isn't connected.
     */
    fun addCertToServices(networkId: String, fingerprint: String, service: String): Boolean {
        val rt = runtimes[networkId] ?: return false
        if (_state.value.connections[networkId]?.connected != true) return false
        val command = if (service.equals("AuthServ", ignoreCase = true)) "ADDCERTFP $fingerprint" else "CERT ADD $fingerprint"
        launchLogged { rt.client.sendRaw("PRIVMSG $service :$command") }
        return true
    }

    /** Clear the transient backup/restore result message (called after the UI has shown it). */
    fun clearBackupMessage() {
        _state.update { it.copy(backupMessage = null, backupIsError = false) }
    }

    /** Bytes used by logs kept in app storage. */
    suspend fun internalLogsSize(): Long =
        withContext(Dispatchers.IO) { runCatching { logs.internalLogsSize() }.getOrDefault(0L) }

    /**
     * The folder at [treeUri] was chosen for the logs. Choosing it gives access to it, so it's
     * tried at once, the same one again too: its warning in Settings goes, or stays if it still
     * can't be reached.
     */
    fun logFolderChosen(treeUri: String) {
        // In turn with the lines being logged, so the next one goes to the folder.
        viewModelScope.launch(logLane) { logs.retryFolder(treeUri) }
    }

    /**
     * Delete every log kept in app storage, then call [onDone] on the main thread. Runs in the
     * ViewModel's scope, so leaving Settings doesn't lose the result. Scrollback already loaded
     * stays in memory. On [logLane], so lines still waiting to be written go too, rather than
     * being written after.
     */
    fun deleteInternalLogs(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val ok = withContext(logLane) { runCatching { logs.deleteInternalLogs() }.getOrDefault(false) }
            logsToast(if (ok) R.string.setting_logs_deleted else R.string.setting_logs_delete_failed)
            onDone()
        }
    }

    /** Bytes the kept history takes: its database and the write-ahead files beside it. */
    suspend fun keptHistorySize(): Long = withContext(Dispatchers.IO) {
        val db = appContext.getDatabasePath(HistoryStore.FILE_NAME)
        listOf("", "-wal", "-shm", "-journal").sumOf { java.io.File(db.path + it).let { f -> if (f.isFile) f.length() else 0L } }
    }

    /**
     * Delete the whole kept history, then call [onDone] on the main thread. Lines already on
     * screen stay until their buffer closes.
     */
    fun deleteKeptHistory(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val ok = withContext(historyLane) { runCatching { history.forgetAll() }.isSuccess }
            keptHistoryDone.clear()
            logsToast(if (ok) R.string.setting_history_deleted else R.string.setting_history_delete_failed)
            onDone()
        }
    }

    /** Whether anything of [key] is kept in the history. */
    suspend fun hasKeptHistory(key: String): Boolean {
        val (netId, name) = splitKey(key)
        return runCatching { withContext(historyLane) { history.oldest(netId, name) != null } }.getOrDefault(false)
    }

    /** The conversations with history kept and no buffer open, by network then name. */
    suspend fun closedConversations(): List<ClosedConversation> {
        val kept = runCatching { withContext(historyLane) { history.conversations() } }.getOrDefault(emptyList())
        val st = _state.value
        val open = st.buffers.keys.map { k -> splitKey(k).let { (n, b) -> n to b.lowercase() } }.toSet()
        return kept.filter { it !in open }.map { (netId, buffer) ->
            ClosedConversation(netId, buffer, st.networks.firstOrNull { it.id == netId }?.name)
        }.sortedWith(compareBy({ it.network ?: it.netId }, { it.buffer }))
    }

    /** Opens a closed conversation with its kept history, when its network is still here. */
    fun openClosedConversation(c: ClosedConversation) {
        if (_state.value.networks.none { it.id == c.netId }) return
        setActiveNetwork(c.netId)
        openBuffer(resolveBufferKey(c.netId, c.buffer))
    }

    /** Deletes a closed conversation's kept history, then calls [onDone] on the main thread. */
    fun deleteClosedConversation(c: ClosedConversation, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val ok = withContext(historyLane) { runCatching { history.forget(c.netId, c.buffer) }.isSuccess }
            if (ok) feedback(appContext.getString(R.string.closed_deleted, c.buffer), Feedback.RESULT)
            else logsToast(R.string.setting_history_delete_failed)
            onDone()
        }
    }

    /**
     * Writes into [uri], a document the user chose to create, with [write] on [lane], then says
     * whether it worked with [done] or [failed].
     */
    private fun exportTo(uri: android.net.Uri, lane: kotlinx.coroutines.CoroutineDispatcher, done: Int, failed: Int, write: (java.io.OutputStream) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(lane) {
                runCatching {
                    appContext.contentResolver.openOutputStream(uri)?.use(write) ?: throw java.io.IOException("no output stream")
                }.onFailure { android.util.Log.w("IrcViewModel", "Export failed", it) }.isSuccess
            }
            logsToast(if (ok) done else failed)
        }
    }

    /** Writes one conversation's kept history into [uri] as text. */
    fun exportConversation(uri: android.net.Uri, netId: String, buffer: String) =
        exportTo(uri, historyLane, R.string.setting_history_exported, R.string.setting_history_export_failed) { writeConversationText(netId, buffer, it) }

    /** Writes the kept history [e] asks for into [uri]: a text file, or a zip, plain or encrypted. */
    fun exportHistory(uri: android.net.Uri, e: HistoryExport) =
        exportTo(uri, historyLane, R.string.setting_history_exported, R.string.setting_history_export_failed) { writeHistoryExport(e, it) }

    /** Every conversation with history kept, open or not, by network then name, to choose what to export. */
    suspend fun keptConversations(): List<ClosedConversation> {
        val kept = runCatching { withContext(historyLane) { history.conversations() } }.getOrDefault(emptyList())
        val st = _state.value
        return kept.map { (netId, buffer) -> ClosedConversation(netId, buffer, st.networks.firstOrNull { it.id == netId }?.name) }
            .sortedWith(compareBy({ it.network ?: it.netId }, { it.buffer }))
    }

    /** Zip every log kept in app storage into [uri]. */
    fun exportInternalLogs(uri: android.net.Uri) =
        exportTo(uri, Dispatchers.IO, R.string.setting_logs_exported, R.string.setting_logs_export_failed) { logs.exportInternalLogs(it) }

    /**
     * Write a backup of current settings and networks to [uri] (obtained from
     * ACTION_CREATE_DOCUMENT), without passwords. TLS client certificates are never included:
     * their keys are tied to this device's Android Keystore.
     */
    fun exportBackup(uri: android.net.Uri) = exportBackup(uri, null)

    /** Write a backup to [uri]; with a [passphrase], the network passwords go in encrypted with it. */
    fun exportBackup(uri: android.net.Uri, passphrase: String?) {
        val st = _state.value
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                val pass = passphrase?.takeIf { it.isNotEmpty() }?.toCharArray()
                val secrets = if (pass != null) repo.collectSecrets(st.networks) else emptyMap()
                val json = try {
                    repo.exportBackupJson(st.networks, st.settings, st.channelPrefs, secrets, pass)
                } finally {
                    pass?.fill('\u0000')
                }
                appContext.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: throw java.io.IOException(appContext.getString(R.string.vm_backup_no_output))
                appContext.getString(if (secrets.isNotEmpty()) R.string.vm_backup_saved_with_passwords else R.string.vm_backup_saved)
            }
            val msg = result.getOrElse { e -> appContext.getString(R.string.vm_backup_failed, e.message) }
            _state.update { it.copy(backupMessage = msg, backupIsError = result.isFailure) }
        }
    }

    /**
     * Read a backup file from [uri] (obtained from ACTION_OPEN_DOCUMENT) and restore
     * settings and networks.  Existing networks are replaced.
     *
     * On success, UI settings take effect on next DataStore emission. Passwords come back only
     * from a backup that holds them encrypted, once its passphrase is given.
     */
    fun importBackup(uri: android.net.Uri) = restoreBackup(uri, passphrase = null, withoutPasswords = false)

    /** Stop a restore that is waiting for its passphrase. */
    fun cancelRestore() {
        _state.update { it.copy(restorePassphraseUri = null, restorePassphraseWrong = false) }
    }

    /**
     * Reorder the network list after a drag-and-drop gesture.
     * [fromIndex] and [toIndex] are indices into the currently-displayed sorted list.
     * sortOrder values are reassigned sequentially so they remain stable after serialisation.
     */
    fun reorderNetworks(fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            val order = compareBy<NetworkProfile>({ !it.isFavourite }, { it.sortOrder }, { it.name })
            // The network as it's shown, moved among them as they're stored.
            val moved = _state.value.networks.sortedWith(order).getOrNull(fromIndex)?.id ?: return@launch
            savedOrSaid {
                repo.updateNetworks { nets ->
                    val sorted = nets.sortedWith(order).toMutableList()
                    val at = sorted.indexOfFirst { it.id == moved }
                    if (at < 0 || toIndex !in sorted.indices) return@updateNetworks nets
                    sorted.add(toIndex, sorted.removeAt(at))
                    sorted.mapIndexed { i, n -> n.copy(sortOrder = i) }
                }
            }
        }
    }

    /** Toggle the favourite flag for a network. Favourites sort before non-favourites. */
    fun toggleFavourite(netId: String) {
        viewModelScope.launch {
            savedOrSaid { repo.updateNetworkProfile(netId) { it.copy(isFavourite = !it.isFavourite) } }
        }
    }

    /** Set whether a network appears in the buffer drawer / channel switcher. */
    fun setNetworkShowInSidebar(netId: String, show: Boolean) {
        viewModelScope.launch {
            savedOrSaid { repo.updateNetworkProfile(netId) { it.copy(showInSidebar = show) } }
        }
    }

    /**
     * Ask a bouncer to resend its upstream network list: soju gets `BOUNCER LISTNETWORKS`; ZNC gets
     * `ListNetworks` sent to *status. No-op for other kinds.
     */
    fun refreshBouncerNetworks(parentNetId: String) = refreshBouncerNetworksImpl(parentNetId)

    /**
     * Create a profile for a bouncer-reported upstream by cloning [parentNetId]'s bouncer
     * connection with [bouncerNetworkName] set; [upstreamId] is its soju netid when known. Only
     * for soju and ZNC parents. A matching profile that already exists is reported instead;
     * [UiState.bouncerCloneMessage] reports the result either way.
     */
    fun cloneBouncerNetwork(parentNetId: String, bouncerNetworkName: String, upstreamId: String? = null) =
        cloneBouncerNetworkImpl(parentNetId, bouncerNetworkName, upstreamId)

    /** Import every named upstream of [parentNetId]'s bouncer that has no profile yet. */
    fun importAllBouncerNetworks(parentNetId: String) = importAllBouncerNetworksImpl(parentNetId)

    /**
     * Ask [parentNetId]'s soju to add an upstream network, then, with [importAfter], import it as
     * a profile. The outcome arrives in [UiState.bouncerCloneMessage].
     */
    fun addBouncerNetwork(parentNetId: String, draft: BouncerNetworkDraft, importAfter: Boolean) =
        addBouncerNetworkImpl(parentNetId, draft, importAfter)

    /** Ask [parentNetId]'s soju to change upstream [upstreamId] to match [draft]. */
    fun editBouncerNetwork(parentNetId: String, upstreamId: String, draft: BouncerNetworkDraft) =
        editBouncerNetworkImpl(parentNetId, upstreamId, draft)

    /**
     * Ask [parentNetId]'s soju to remove upstream [upstreamId]; with [deleteProfiles], the
     * profiles imported for it go too once the bouncer confirms.
     */
    fun deleteBouncerNetwork(parentNetId: String, upstreamId: String, deleteProfiles: Boolean) =
        deleteBouncerNetworkImpl(parentNetId, upstreamId, deleteProfiles)

    /** Clear the transient bouncer-clone status message after the UI has consumed it. */
    fun clearBouncerCloneMessage() {
        _state.update { it.copy(bouncerCloneMessage = null) }
    }

    // ── E2E encryption ──
    // Used by the encryption dialog and the input lock badge. Synchronous, so it can be called from
    // Compose handlers. Targets are lowercased by E2eKeyStore.

    /** Snapshot of the current encryption state for a target, for UI rendering. */
    data class E2eKeyInfo(
        val scheme: fail.terrible.dev.heidrun.crypto.E2eScheme,
        val fingerprint: String,
        /** Base64-encoded raw key bytes. Shown in the dialog so the user can copy/share. */
        val keyB64: String,
    )

    /** /lagcheck and /mylag waiting on a lag measurement, by network: where to say it, and whether to the channel. */
    internal val lagChecks = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Boolean>>()

    /** The Off-the-Record key and trusted fingerprints. */
    internal val otrKeys by lazy {
        // Said where it lasts, each network's server buffer, as well as at once.
        fun sayEverywhere(res: Int) {
            val text = appContext.getString(res)
            for (n in _state.value.networks) append(serverKey(n.id), from = null, text = "*** $text", isLocal = true, doNotify = false)
            feedback(text, Feedback.ERROR)
        }
        fail.terrible.dev.heidrun.crypto.OtrSecretKeyStore(
            repo.secretStore,
            onReplaced = { sayEverywhere(R.string.vm_otr_key_replaced) },
            onTrustLost = { sayEverywhere(R.string.vm_otr_trust_lost) },
        )
    }
    /** Each network's Off-the-Record conversations, kept across reconnects. */
    internal val otrBridges = java.util.concurrent.ConcurrentHashMap<String, fail.terrible.dev.heidrun.crypto.OtrBridge>()
    /** Each network's OTR fingerprint of ours, once its key exists. */
    internal val otrOurFingerprints = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** When each buffer on a ZNC network last had a line, for playback. */
    internal val zncLastSeen by lazy { fail.terrible.dev.heidrun.data.ZncLastSeenStore(appContext, viewModelScope) }

    // ──────────────────────────────────────────────────────────────────────────
    //  Script runtime owns the engine/manager and the bridge HeidrunScriptHost
    //  delegates to. Lazy: nothing is built until scripts are first touched. Call
    //  initScripts() once after startup so enabled scripts load and can handle events.
    // ──────────────────────────────────────────────────────────────────────────

    private val scriptHost: fail.terrible.dev.heidrun.script.ScriptHost by lazy {
        fail.terrible.dev.heidrun.script.HeidrunScriptHost(this)
    }
    internal val scriptEngineDelegate = lazy {
        fail.terrible.dev.heidrun.script.ScriptEngine(scriptHost, fail.terrible.dev.heidrun.script.HexScriptBackend())
    }
    val scriptEngine: fail.terrible.dev.heidrun.script.ScriptEngine by scriptEngineDelegate
    internal val scriptManager: fail.terrible.dev.heidrun.script.ScriptManager by lazy {
        fail.terrible.dev.heidrun.script.ScriptManager(
            appContext,
            scriptEngine,
            appContext.getSharedPreferences("heidrun_scripts", Context.MODE_PRIVATE),
        )
    }

    /** Reactive scripts state for the Scripts UI — updates on seed/install/toggle/remove/reload. */
    internal val _scriptsState = kotlinx.coroutines.flow.MutableStateFlow(
        fail.terrible.dev.heidrun.script.ScriptsUiState(emptyList(), "hex")
    )
    val scriptsState: kotlinx.coroutines.flow.StateFlow<fail.terrible.dev.heidrun.script.ScriptsUiState> = _scriptsState
    /** /timer's timers, by name. */
    internal val commandTimers = java.util.concurrent.ConcurrentHashMap<String, CommandTimer>()
    /** Browse scripts: the repositories' catalogues, read only when it's opened. */
    internal val _scriptCatalogue = kotlinx.coroutines.flow.MutableStateFlow(ScriptCatalogueState())
    val scriptCatalogue: kotlinx.coroutines.flow.StateFlow<ScriptCatalogueState> = _scriptCatalogue
    internal var scriptsStarted = false

    // ---- script-contributed launchers (a menu that appears when scripts register entries) ----
    data class ScriptLauncher(val id: String, val label: String, val command: String)
    internal val _scriptLaunchers = kotlinx.coroutines.flow.MutableStateFlow<List<ScriptLauncher>>(emptyList())
    val scriptLaunchers: kotlinx.coroutines.flow.StateFlow<List<ScriptLauncher>> = _scriptLaunchers
    // ---- script file picking -------------------------------------------------
    /** An outstanding request from a script for the user to choose a file. */
    data class ScriptFilePick(val id: String, val mimeFilter: String, val buffer: String?)

    internal val _scriptFilePick = kotlinx.coroutines.flow.MutableStateFlow<ScriptFilePick?>(null)
    val scriptFilePick: kotlinx.coroutines.flow.StateFlow<ScriptFilePick?> = _scriptFilePick

    internal var scriptPickCallback: ((fail.terrible.dev.heidrun.script.ScriptMediaRef?) -> Unit)? = null

    /** The script whose pick prompt is showing. */
    internal var scriptPickOwner: String? = null

    /** A file handed to [owner], addressed by an opaque token. */
    internal data class ScriptMediaGrant(val uri: android.net.Uri, val owner: String)

    /**
     * Files the user handed to scripts this session, keyed by an opaque token. Scripts get the
     * token, never the URI, and only the script that asked can use it. Dropped on script reload
     * and capped, since read permission on each lasts only as long as the process.
     */
    internal val scriptMediaTokens = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, ScriptMediaGrant>(16, 0.75f, false) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ScriptMediaGrant>) = size > 16
        }
    )

    /** Per script, when a declined pick stops refusing requests the user did not start. */
    internal val scriptPickQuietUntil = HashMap<String, Long>()

    internal val scriptUploadDirLock = Any()
    internal var scriptUploadDirSwept = false

    // ---- a mounted script view (e.g. the poker table), shown as an overlay ----
    internal val _scriptView = kotlinx.coroutines.flow.MutableStateFlow<fail.terrible.dev.heidrun.script.ScriptView?>(null)
    val scriptView: kotlinx.coroutines.flow.StateFlow<fail.terrible.dev.heidrun.script.ScriptView?> = _scriptView

    /** Whether the app was last reported in front, so APPACTIVE fires only on a change. */
    internal var appActiveForScripts: Boolean? = null

    /** Result of attempting to install a key entered by the user. */
    sealed class E2eImportResult {
        data class Success(val info: E2eKeyInfo) : E2eImportResult()
        data class Failure(val reason: String) : E2eImportResult()
    }

    /** Stored credentials for one connect attempt, read before it starts. */
    internal class ConnectSecrets(
        val profileId: String,
        val certId: String?,
        val sasl: fail.terrible.dev.heidrun.data.SecretStore.SecretResult,
        val server: String?,
        val proxy: String?,
        val cert: TlsClientCert?,
    )

    /**
     * Connect (or reconnect) a network.
     *
     * @param clearAuthBlock True only for user-initiated retries, which clear the auth-failure
     *   block; automated callers pass false.
     * @param openServerBuffer Switch to this network's server buffer once the attempt starts. Set
     *   only by the Connect button, never by automated paths.
     * @param byItself Why, when Heidrun does this by itself rather than as you ask: it's then done
     *   only if [mayConnectByItself] still has it so once its turn comes.
     */
    internal fun connectNetwork(
        netId: String,
        force: Boolean = false,
        clearAuthBlock: Boolean = false,
        openServerBuffer: Boolean = false,
        byItself: ByItself? = null,
    ) {
        if (clearAuthBlock) authBlockedReconnect.remove(netId)
        viewModelScope.launch {
            // Ensure flap state is loaded from DataStore before checking it.
            // In the normal case this is a no-op (init already loaded it); this guards
            // the race where a connect is requested before the init coroutine completes.
            ensureFlapPausedLoaded()
            // Connecting by hand ends a pause for being unstable: it's the person's own retry, and
            // the connection it makes is reconnected as usual when it next drops.
            if (byItself == null && (clearAuthBlock || openServerBuffer) && netId in flapPaused) {
                clearFlapPaused(netId)
                pingTimeoutTimestamps.remove(netId)
            }
            ensureStsPoliciesLoaded()
            var started = false
            withNetLock(netId) {
                // An automated connect to an auth-blocked network is refused, leaving the "Auth
                // failed - reconnect halted" status in place.
                if (!clearAuthBlock && netId in authBlockedReconnect) return@withNetLock
                if (byItself != null && !mayConnectByItself(netId, byItself)) {
                    if (netId in flapPaused) waitOutPause(netId)
                    return@withNetLock
                }
                connectNetworkInternal(netId, force)
                started = true
            }
            if (openServerBuffer && started) {
                // connectNetworkInternal bails out and raises a dialog for a plaintext
                // host or a missing local-network permission.
                val st = _state.value
                if (st.plaintextWarningNetworkId == null && st.localNetworkWarningNetworkId == null) {
                    openBuffer(serverKey(netId), switchToChat = true, sound = false)
                }
            }
        }
    }

    fun reconnectActive() {
        val netId = _state.value.activeNetworkId ?: return
        val cur = _state.value.connections[netId]
        // If we were never connected / no runtime exists, treat reconnect as a connect. This is also
        // the usual state during a long auto-reconnect backoff so we MUST clear the backoff/flap/auth state here too.
        if ((cur?.connected != true && cur?.connecting != true) && runtimes[netId] == null) {
            autoReconnectJobs.remove(netId)?.cancel()
            reconnectAttempts.remove(netId)
            clearFlapPaused(netId)
            pingTimeoutTimestamps.remove(netId)
            connectNetwork(netId, force = true, clearAuthBlock = true)
            return
        }
        reconnectNetwork(netId)
    }

    fun disconnectActive() {
        val netId = _state.value.activeNetworkId ?: return
        disconnectNetwork(netId)
    }

    /**
     * Disconnect [netId]. The optional [reasonOverride] is sent to the server as
     * the QUIT message; if null or blank, the persisted `settings.quitMessage`
     * (or "Client disconnect" if that's also blank) is used. This is what makes
     * `/quit Going to lunch, back in an hour` actually send "Going to lunch,
     * back in an hour" on the wire instead of the user's default quit message.
     */
    fun disconnectNetwork(netId: String, reasonOverride: String? = null): kotlinx.coroutines.Job {
        val typed = reasonOverride?.trim()?.takeIf { it.isNotBlank() }
        // A reason typed goes as typed; the default quit message has its variables filled in.
        val quitMsg = typed ?: _state.value.settings.quitMessage.ifBlank { "Client disconnect" }
        return viewModelScope.launch {
            withNetLock(netId) {
            rescheduleStsOnClose(netId)
            val removedDesired = desiredConnected.remove(netId)
            if (removedDesired) persistDesiredNetworkIds()
            manualDisconnecting.add(netId)
            // Disconnected on purpose: a Connection lost alert still showing no longer applies.
            if (connectionLostAlerted.remove(netId)) runCatching { notifier.cancelAlert(AlertEvent.CONNECTION_LOST, netId) }
            deferredConnects.remove(netId)
            startConnects.remove(netId)
            pendingUriJoins.remove(netId)
            reconnectAttempts.remove(netId)  // Clear reconnect backoff
            autoReconnectJobs.remove(netId)?.cancel()
            cleanupNetworkMaps(netId, resetReconnectState = true)

            val oldRt = runtimes.remove(netId)
            runCatching { oldRt?.client?.disconnect(quitMsg, expandVars = typed == null) }
            // Ensure we hard-close even if QUIT can't be delivered (e.g., during network handover).
            runCatching { oldRt?.client?.forceClose() }
            runCatching { oldRt?.job?.cancel() }

            val wasUp = _state.value.connections[netId]?.connected == true
            tidyAfterConnection(netId, quitMsg)
            // Deleted meanwhile: its record and buffers are gone, and stay gone.
            if (netId in deletedNetworkIds) return@withNetLock

            val status = appContext.getString(R.string.vm_status_disconnected)
            _state.update { st ->
                val prev = st.connections[netId] ?: NetConnState()
                syncActiveNetworkSummary(st.copy(connections = st.connections + (netId to prev.copy(connected = false, connecting = false, status = status))))
            }
            // Whichever network is on screen: the last one disconnected takes the service and
            // its notification with it, as Quit on the notification disconnects them all.
            clearConnectionNotification()
            // Still connected above, the Disconnected event was dropped with the cancelled job, as when
            // the server's goodbye takes longer than QUIT's wait: said here, as that handler would.
            // After the state is written, so the line isn't overwritten by an older copy.
            if (wasUp) {
                appendConnStatus(netId, "*** " + status, broadcast = true)
                speakConnectionChange(netId,
                    appContext.getString(R.string.vm_status_disconnected_from, networkDisplayName(netId)),
                    inViewSaysIt = true)
            }
        }
            }
    }

    /**
     * On returning to the foreground, re-check connection state and reconnect wanted networks that
     * dropped while backgrounded. Networks already connecting or with a reconnect queued are
     * skipped.
     */
    fun resyncConnectionsOnResume() {
        val st = _state.value
        // Whether each network shown wrongly is up, applied to the state as it is at the end.
        val corrected = mutableMapOf<String, Boolean>()
        val networksToReconnect = mutableListOf<String>()

        for (net in st.networks) {
            val rt = runtimes[net.id]
            val cur = st.connections[net.id] ?: NetConnState()

            // Don't touch anything that is already mid-connect or has a reconnect scheduled -
            // isConnectedNow() is unreliable during the handshake and we'd create a double-reconnect.
            if (cur.connecting) continue
            if (autoReconnectJobs.containsKey(net.id)) continue

            val actual = rt?.client?.isConnectedNow() == true

            // Socket is alive but UI thinks we're disconnected - correct the UI.
            if (actual && !cur.connected) corrected[net.id] = true

            // Socket is gone but UI thinks we're connected - correct the UI and maybe reconnect.
            if (!actual && cur.connected) {
                corrected[net.id] = false
                if (desiredConnected.contains(net.id)) networksToReconnect.add(net.id)
            }

            // Not connected, not connecting, but should be - reconnect.
            if (!actual && !cur.connected && desiredConnected.contains(net.id)) {
                if (!networksToReconnect.contains(net.id)) networksToReconnect.add(net.id)
            }
        }

        if (corrected.isNotEmpty()) {
            val up = appContext.getString(R.string.vm_status_connected)
            val down = appContext.getString(R.string.vm_status_disconnected)
            _state.update { s ->
                val conns = s.connections.toMutableMap()
                for ((id, connected) in corrected) {
                    conns[id] = (conns[id] ?: NetConnState()).copy(connected = connected, connecting = false, status = if (connected) up else down)
                }
                syncActiveNetworkSummary(s.copy(connections = conns))
            }
        }

        networksToReconnect.retainAll { mayComeBack(it) }
        if (networksToReconnect.isNotEmpty() && hasInternetConnection()) {
            viewModelScope.launch {
                delay(500) // Brief delay to let UI settle
                ensureFlapPausedLoaded()
                for (netId in networksToReconnect) {
                    // Re-check: a reconnect job may have been scheduled in the meantime.
                    if (autoReconnectJobs.containsKey(netId)) continue
                    // Or it was disconnected, or is paused for being unstable and waits that out.
                    if (!mayConnectByItself(netId)) continue
                    val cur = _state.value.connections[netId]
                    if (cur?.connecting == true || cur?.connected == true) continue
                    append(serverKey(netId), from = null, text = "*** " + appContext.getString(R.string.status_resuming), doNotify = false)
                    // Not forced: a connect of yours started meanwhile is left to finish.
                    connectNetwork(netId, byItself = ByItself.RETRY)
                }
            }
        }
    }

    // Sending

    /**
     * Record that the user has read up to the current last message in [bufferKey], updating
     * [UiBuffer.lastReadTimestamp] and sending MARKREAD to the server if the cap is available.
     * Passing an explicit [timestamp] overrides the last-message lookup (used for server-driven
     * read marker updates, e.g. from a bouncer).
     */
    fun markBufferRead(bufferKey: String, timestamp: String? = null, fromServer: Boolean = false) {
        if (timestamp != null) {
            // Explicit timestamp from server - apply directly.
            val (netId, bufferName) = splitKey(bufferKey)
            val rt = runtimes[netId] ?: return
            val st = _state.value
            val buf = st.buffers[bufferKey]
            if (buf != null) {
                _state.update { st -> st.copy(buffers = st.buffers + (bufferKey to buf.copy(lastReadTimestamp = timestamp))) }
            }
            // A value the server gave us needs no echoing back: it already holds it, and the
            // spec has it ignore anything not newer than what it has.
            if (fromServer) return
            val verb = rt.client.readMarkerVerb()
            if (verb != null && !isPseudoBuffer(bufferName)) {
                viewModelScope.launch { rt.client.sendBackground("$verb $bufferName timestamp=$timestamp") }
            }
        } else {
            // No explicit timestamp: anchor to the last message's own time.
            stampReadMarker(bufferKey)
        }
    }

    // --- Outgoing draft/typing indicator ---
    // typingLastKey stores the FULL buffer key (netId::bufferName) so that cross-network
    // "done" is sent to the correct connection when the user switches between buffers on
    // different networks (e.g. #general on net-A and #general on net-B).
    internal var typingDoneJob: kotlinx.coroutines.Job? = null
    internal var typingLastKey: String? = null

    /** When a typing notification last went to each buffer key; draft/typing requires 3 s between them. */
    internal val typingSentAtMs: MutableMap<String, Long> = java.util.concurrent.ConcurrentHashMap()
    /** "done" notifications held back by that spacing, per buffer key. */
    internal val pendingTypingDone: MutableMap<String, kotlinx.coroutines.Job> =
        java.util.concurrent.ConcurrentHashMap()
    internal val TYPING_MIN_INTERVAL_MS = 3_000L

    // Auto-expiry jobs for *received* typing indicators, keyed "$bufferKey/$nick".
    internal val receivedTypingExpiryJobs: MutableMap<String, kotlinx.coroutines.Job> =
        java.util.concurrent.ConcurrentHashMap()

    /**
     * Called by the UI whenever the input text changes. Sends "active" at most once every 3 s
     * while composing, "paused" after 6 s without changes and "done" 24 s after that, or when
     * the input is cleared. A slash command doesn't count as composing.
     *
     * No-op unless [UiSettings.sendTypingIndicator] is on.
     */
    fun notifyTypingChanged(text: String) {
        val st = _state.value

        // Privacy gate: user must explicitly opt in to broadcasting typing status.
        if (!st.settings.sendTypingIndicator) return

        val currentKey = st.selectedBuffer
        if (currentKey.isBlank()) return
        val (netId, bufferName) = splitKey(currentKey)
        val rt = runtimes[netId] ?: return
        // BitlBee has no message-tags; its contacts take typing as its own CTCP TYPING.
        if (!rt.client.hasCap("draft/typing") && !rt.client.hasCap("typing")
            && !rt.client.hasCap("message-tags") && !rt.client.isBitlBee) return
        // DCC: A pseudo-buffer name is not a nick or a channel, so a typing TAGMSG addressed to it comes straight back as 401.
        // Also bounces back as ERR_NOSUCHNICK. Skip silently.
        if (isPseudoBuffer(bufferName)) return
        if (isDccChatBufferName(bufferName)) return

        typingDoneJob?.cancel()

        val isCommand = SlashInput.isCommand(SlashInput.stripLeadingFormatting(text.trimStart()))
        if (text.isEmpty() || isCommand) {
            typingLastKey?.let { sendTypingDone(it) }
            typingLastKey = null
            return
        }

        typingLastKey?.takeIf { it != currentKey }?.let { sendTypingDone(it) }
        typingLastKey = currentKey
        pendingTypingDone.remove(currentKey)?.cancel()

        if (System.currentTimeMillis() - (typingSentAtMs[currentKey] ?: 0L) >= TYPING_MIN_INTERVAL_MS) {
            sendTypingNow(currentKey, "active")
        }

        typingDoneJob = viewModelScope.launch {
            delay(6_000L)
            sendTypingNow(currentKey, "paused")
            delay(24_000L)
            sendTypingNow(currentKey, "done")
            typingLastKey = null
        }
    }

    fun sendInput(raw: String, targetKey: String? = null) = sendInputInternal(raw, 0, targetKey)

    /**
     * Send what the user typed in the input box. `on INPUT` script handlers see it first and may
     * rewrite or halt it; lines sent by scripts, buttons and menus use [sendInput] and skip them.
     * [pasteGuard] is false for composers outside the main screen, which cannot show its dialog.
     */
    fun sendUserInput(raw: String, targetKey: String? = null, pasteGuard: Boolean = true) {
        onAutoAwayInteraction()
        val st = _state.value
        if (raw.isBlank()) return
        // Typed for a conversation that's gone, as a bubble's is once the other person changes
        // nick: not sent, and never to the conversation on screen instead.
        if (!targetKey.isNullOrBlank() && !st.buffers.containsKey(targetKey)) {
            feedback(appContext.getString(R.string.vm_conversation_gone_not_sent), Feedback.ERROR)
            return
        }
        val key = targetKey?.takeIf { it.isNotBlank() } ?: st.selectedBuffer
        if (key.isBlank()) return
        // Nothing you type is sent before you've agreed to the terms of use; it's held till then.
        if (!st.settings.termsAccepted) return askTerms(PendingInput(raw, targetKey, pasteGuard))
        val (netId, bufferName) = splitKey(key)
        // Kept out of encrypted conversations, INPUT handlers don't see a message typed there;
        // commands still reach them.
        val result = if (isTypedMessage(raw) && !st.settings.scriptsReadEncrypted && isEncryptedConversation(netId, bufferName)) {
            fail.terrible.dev.heidrun.script.TextResult(raw, false)
        } else {
            scriptEngine.onInput(fail.terrible.dev.heidrun.script.InputEvent(netId, bufferName, raw))
        }
        if (result.halted) return
        sendInputInternal(result.text, 0, targetKey, fromUser = true, pasteConfirmed = !pasteGuard)
    }

    fun joinChannel(channel: String) {
        val netId = _state.value.activeNetworkId ?: return
        val rt = runtimes[netId] ?: return
        // Mark as an explicit user join so the self-JOIN echo switches the buffer even if a
        // reconnect suppression window is active. (openBuffer below also switches us there
        // immediately; this keeps the two switch paths consistent.)
        channel.split(",").forEach { ch ->
            ch.trim().takeIf { it.isNotBlank() }?.let { rt.pendingUserJoinSwitch.add(casefoldText(netId, it)) }
        }
        viewModelScope.launch { rt.client.sendRaw("JOIN $channel") }
        openBuffer(resolveBufferKey(netId, channel), switchToChat = true, joining = true)
    }

    /**
     * Request the channel list. With ELIST user-count filtering (ELIST=...U) a range is always
     * sent, from [minUsers] (at least ">0") to [maxUsers] or [DEFAULT_LIST_MAX_USERS]; otherwise a
     * plain LIST filtered client-side. [typed] arguments, as in "/list >50", are sent as they are.
     */
    fun requestList(minUsers: Int? = null, maxUsers: Int? = null, typed: String? = null) {
        val netId = _state.value.activeNetworkId ?: return
        val rt = runtimes[netId] ?: return
        val supportsUserFilter = rt.support.elist?.contains('U') == true

        val listCmd = if (!typed.isNullOrBlank()) {
            "LIST $typed"
        } else if (supportsUserFilter) {
            val lo = (minUsers ?: 0).coerceAtLeast(0)
            val hi = maxUsers?.takeIf { it > 0 } ?: DEFAULT_LIST_MAX_USERS
            "LIST >$lo,<$hi"
        } else {
            "LIST"
        }

        _channelListNetId = netId
        viewModelScope.launch {
            _channelListBuffer.clear()
            _channelListLastFlushMs = 0L
            _state.update {
                it.copy(
                    listInProgress = true,
                    channelDirectory = emptyList(),
                    listElistUserFilter = supportsUserFilter
                )
            }
            rt.client.sendRaw(listCmd)
        }
    }

    fun whois(nick: String) {
        // Route through the slash-command path so WHOIS replies can be routed
        // back to the current buffer (channel/query) instead of always the server buffer.
        sendInput("/whois $nick")
    }

    // Ignore list

    // IRC event handling

    /**
     * Networks deleted this run: what their closing connection still says, such as Disconnected,
     * is dropped, or it would bring back a server buffer and connection for a network that's gone.
     */
    internal val deletedNetworkIds: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    internal fun handleEvent(netId: String, ev: IrcEvent) {
        if (netId in deletedNetworkIds) return
        when (ev) {
            is IrcEvent.Status, is IrcEvent.Connected, is IrcEvent.LagUpdated,
            is IrcEvent.Disconnected, is IrcEvent.RawLine, is IrcEvent.SendResolved,
            is IrcEvent.MultilineSendFailed, is IrcEvent.Error, is IrcEvent.AuthFailed, is IrcEvent.PersistenceStatus,
            is IrcEvent.TlsFingerprintFirstSeen, is IrcEvent.TlsHostnameMismatch,
            is IrcEvent.TlsFingerprintChanged, is IrcEvent.ServerLine, is IrcEvent.ServerText,
            is IrcEvent.JoinError, is IrcEvent.ChannelModeIs, is IrcEvent.YoureOper,
            is IrcEvent.YoureDeOpered, is IrcEvent.BanListItem, is IrcEvent.BanListEnd,
            is IrcEvent.QuietListItem, is IrcEvent.QuietListEnd, is IrcEvent.ExceptListItem,
            is IrcEvent.ExceptListEnd, is IrcEvent.InvexListItem, is IrcEvent.InvexListEnd,
            is IrcEvent.ISupport, is IrcEvent.StsReceived, is IrcEvent.Registered,
            is IrcEvent.NickChanged -> handleServerEvent(netId, ev)
            is IrcEvent.DccOfferEvent, is IrcEvent.DccResumeRequest, is IrcEvent.DccAcceptResponse,
            is IrcEvent.DccChatOfferEvent, is IrcEvent.NotOnChannel, is IrcEvent.ChatMessage,
            is IrcEvent.Notice, is IrcEvent.CtcpReply -> handleMessageEvent(netId, ev)
            is IrcEvent.ChannelModeLine, is IrcEvent.Names, is IrcEvent.NamesEnd, is IrcEvent.Joined,
            is IrcEvent.Parted, is IrcEvent.Kicked, is IrcEvent.Quit, is IrcEvent.TopicReply,
            is IrcEvent.TopicWhoTime, is IrcEvent.Topic, is IrcEvent.ChannelUserMode,
            is IrcEvent.ChannelListStart, is IrcEvent.ChannelListItem, is IrcEvent.ChannelListEnd,
            is IrcEvent.TryAgain -> handleChannelEvent(netId, ev)
            is IrcEvent.Chghost, is IrcEvent.AccountChanged, is IrcEvent.Setname,
            is IrcEvent.InviteReceived, is IrcEvent.ServerError, is IrcEvent.AwayChanged,
            is IrcEvent.CapNew, is IrcEvent.CapDel, is IrcEvent.BouncerNetwork, is IrcEvent.SojuNetworkStatus,
            is IrcEvent.MonitorStatus, is IrcEvent.CallerIdBlocked, is IrcEvent.ReadMarker, is IrcEvent.HistoryRequestFailed,
            is IrcEvent.SelfAwayChanged, is IrcEvent.HistoryBatchStart, is IrcEvent.HistoryBatchEnd,
            is IrcEvent.JoinHistoryWanted, is IrcEvent.HistoryTarget, is IrcEvent.OutgoingEcho,
            is IrcEvent.CtcpExchange, is IrcEvent.WebPushVapidReady, is IrcEvent.WebPushRegistered,
            is IrcEvent.WebPushUnregistered, is IrcEvent.WebPushFailed, is IrcEvent.TypingStatus,
            is IrcEvent.WhoxReply, is IrcEvent.ChannelRenamed, is IrcEvent.MessageReaction,
            is IrcEvent.MetadataChanged, is IrcEvent.AccountRegUpdate, is IrcEvent.MessageRedacted,
            is IrcEvent.ChannelModeChanged, is IrcEvent.ReadReceipt, is IrcEvent.ChannelModeChanges,
            is IrcEvent.CtcpRequest, is IrcEvent.OpenQueryBuffer, is IrcEvent.CommandProblem, is IrcEvent.BouncerCommandResult,
            is IrcEvent.SearchResults, is IrcEvent.MetadataSubscribed -> handleStateEvent(netId, ev)
        }
    }

    /** Buffers whose replay batch ended while its lines were still held. */
    internal val dividerAfterFlush: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Oldest message of the last page each buffer received, anchoring the next request. The spec
     * pages from the previous reply, not from the screen: a page that deduplicated to nothing
     * leaves the buffer unchanged, and anchoring on it would repeat the request forever.
     */
    internal val historyAnchors: MutableMap<String, UiMessage> =
        java.util.concurrent.ConcurrentHashMap()

    /**
     * Oldest message each buffer saw arrive live this session, which is the far end of any
     * gap a catch-up has to fill. Dropped with the rest of a network's history state on
     * registration, since it describes the connection that ended.
     */
    internal val sessionFirstLive: MutableMap<String, UiMessage> =
        java.util.concurrent.ConcurrentHashMap()

    /** A reaction whose message is not loaded yet. */
    internal data class PendingReaction(
        val parentId: String?,
        val reaction: String,
        val fromNick: String,
        val adding: Boolean,
        val timeMs: Long?,
        val isHistory: Boolean,
    )

    internal enum class ReactionResult { ATTACHED, UNCHANGED, MISSING }

    /** Reactions waiting on a fetch of their message, per buffer. Main thread only. */
    internal val pendingReactions = HashMap<String, ArrayDeque<PendingReaction>>()

    /** The message id each buffer's reaction fetch asked for. Main thread only. */
    internal val reactionFetchFor = HashMap<String, String>()

    /** Where each buffer's catch-up has reached, for the next page and for resuming a gap. */
    internal val catchupCursor: MutableMap<String, UiMessage> = java.util.concurrent.ConcurrentHashMap()

    /** The first message id of each network's current connection. */
    internal val historySessionStartId: MutableMap<String, Long> = java.util.concurrent.ConcurrentHashMap()

    /** The first message id of each channel's current membership. */
    internal val joinStartId: MutableMap<String, Long> = java.util.concurrent.ConcurrentHashMap()

    /** When we last left each channel this session, by the server's clock where given. */
    internal val leftChannelAtMs: MutableMap<String, Long> = java.util.concurrent.ConcurrentHashMap()

    /** Channels whose join catch-up waits for their saved log, with the page size to use. */
    internal val pendingJoinCatchups: MutableMap<String, Int> = java.util.concurrent.ConcurrentHashMap()

    /** The day the logs were last swept of lines past their days. */
    @Volatile internal var lastLogSweepDay: java.time.LocalDate? = null
    /** The day each conversation's log was last written on, for its "Day changed" line; on [logLane]. */
    internal val lastLoggedDay = HashMap<String, java.time.LocalDate>()

    /** When each nick's away status was last looked up for its nick sheet, by network and nick. */
    internal val nickAwayLookups: MutableMap<String, Long> = java.util.concurrent.ConcurrentHashMap()

    /** Channels from an irc:// link to join once each network has registered. */
    internal val pendingUriJoins: MutableMap<String, List<AutoJoinChannel>> = java.util.concurrent.ConcurrentHashMap()

    /** Where each buffer's last catch-up request was anchored, to tell progress from a loop. */
    internal val catchupAnchorMs: MutableMap<String, Long> = java.util.concurrent.ConcurrentHashMap()

    /** The line marking each buffer's unfilled gap, so it can be taken out again. */
    internal val gapMarkers: MutableMap<String, Long> = java.util.concurrent.ConcurrentHashMap()

    /**
     * Unsent composer text per buffer. Delegated to [DraftStore] rather than held as
     * another map on this class.
     */
    internal val draftStore = fail.terrible.dev.heidrun.data.DraftStore()

    /** The saved draft for [bufferKey], or an empty one. Read when the composer switches buffer. */
    fun draftFor(bufferKey: String): fail.terrible.dev.heidrun.data.Draft = draftStore.get(bufferKey)

    /**
     * Save the composer's current text and caret offset for [bufferKey]. Blank text
     * discards the draft.
     */
    fun saveDraft(bufferKey: String, text: String, cursor: Int) =
        draftStore.put(bufferKey, text, cursor)

    /**
     * Put an inline reply that could not be sent into [buffer]'s message box, after anything
     * already typed there.
     */
    fun keepFailedReply(netId: String, buffer: String, text: String) {
        val key = resolveBufferKey(netId, buffer)
        val existing = draftStore.get(key).text
        val merged = if (existing.isBlank()) text else "$existing $text"
        draftStore.put(key, merged, merged.length)
        // The open conversation's composer reads its draft only when switched to.
        if (_state.value.selectedBuffer == key) {
            _state.update { it.copy(pendingShareText = merged, pendingShareTarget = key) }
        }
    }

    // Web Push (draft/webpush)

    /**
     * Choose [distributor] and subscribe through it, bound to a connected webpush-capable network's
     * VAPID key. With none connected, the subscription is made keyless and [maybeRegisterWebPush]
     * resubscribes once a key is available.
     */
    fun selectPushDistributor(distributor: String) {
        val vapid = runtimes.values
            .firstOrNull { it.client.hasWebPushCap() && it.client.webPushVapidKey() != null }
            ?.client?.webPushVapidKey()
        fail.terrible.dev.heidrun.push.WebPushManager.selectDistributor(appContext, distributor, vapid)
    }

    /**
     * Apply a change to the Web Push setting. Turning it off unregisters from every connected
     * server first, since the endpoint can't be named once the local subscription is gone.
     */
    fun applyWebPushSetting(enabled: Boolean) {
        if (enabled) {
            // ZNC push's address went with the rest when this was turned off. Asked for again;
            // each network set up for it is told the new one when it comes.
            val pm = fail.terrible.dev.heidrun.push.WebPushManager
            if (pm.zncEndpoint(appContext) == null && _state.value.networks.any { it.zncPushMode != ZncPushMode.NONE }) {
                pm.registerZnc(appContext)
            }
            for (netId in runtimes.keys.toList()) maybeRegisterWebPush(netId)
            return
        }

        // ZNC's push, which can't be told to forget an address as a server's can, is unloaded.
        stopZncPush()
        val targets = runtimes.entries.toList().filter { (_, rt) -> rt.client.hasWebPushCap() }
        for ((netId, _) in targets) webPushFailureNotice.remove(netId)

        // One coroutine rather than one per network plus a synchronous end, so the
        // UNREGISTER lines exist before the distributor drops the endpoint. Each server is
        // told its own endpoint, as each key has its own.
        viewModelScope.launch {
            for ((_, rt) in targets) {
                val sub = fail.terrible.dev.heidrun.push.WebPushManager.subscription(appContext, rt.client.webPushVapidKey())
                if (sub != null) runCatching { rt.client.webPushUnregister(sub.endpoint) }
            }
            fail.terrible.dev.heidrun.push.WebPushManager.unregister(appContext)
        }
    }

    /** The log entry of one of our own lines, held until the server answers it. */
    internal class HeldOwnLine(
        val bufferKey: String,
        val from: String?,
        val text: String,
        val isAction: Boolean,
        val localTs: Long,
    )

    internal enum class ChannelEventKind { JOIN, PART, QUIT, NICK, TOPIC, KICK, MODE }

    // ---- DCC send file picking -----------------------------------------------
    /** A DCC send waiting for the user to choose its file. */
    data class DccSendPick(
        val id: String,
        val netId: String,
        val nick: String,
        val networkName: String,
        val mimeFilter: String,
        /** Show a prompt naming the recipient before the picker opens. */
        val confirm: Boolean,
        /** Buffer for the send's status lines; null picks the query or server buffer. */
        val statusKey: String? = null,
        /** The picker has been opened for this request. */
        val launched: Boolean = false,
    )

    internal val _dccSendPick = MutableStateFlow<DccSendPick?>(null)
    val dccSendPick: StateFlow<DccSendPick?> = _dccSendPick

    internal data class PreparedDccSend(val file: File, val offerName: String)

    /**
     * Upload a picked document to the network's soju.im/FILEHOST endpoint; [onDone] gets (url,
     * error) on the main thread, exactly one non-null. Credentials are the connection's SASL PLAIN
     * identity and password, or the server password for PASS-authenticated bouncers; SCRAM and
     * EXTERNAL passwords are never sent. Refused on proxied networks, since the upload would bypass
     * the proxy.
     */
    fun uploadFileToFilehost(netId: String, uri: android.net.Uri, onDone: (url: String?, error: String?) -> Unit) {
        uploadToFilehost(
            netId = netId,
            describe = {
                val name = queryDisplayName(uri)
                    ?: runCatching { java.net.URLDecoder.decode(uri.lastPathSegment ?: "", "UTF-8") }.getOrNull()
                val size = try {
                    appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val idx = c.getColumnIndex(OpenableColumns.SIZE)
                            if (idx >= 0 && !c.isNull(idx)) c.getLong(idx) else -1L
                        } else -1L
                    } ?: -1L
                } catch (_: Throwable) { -1L }
                val mime = runCatching { appContext.contentResolver.getType(uri) }.getOrNull()
                Triple(name, mime, size)
            },
            open = { appContext.contentResolver.openInputStream(uri) },
            onDone = onDone,
        )
    }

    /** Upload [bytes] as a file named [fileName] to the network's FILEHOST endpoint. See [uploadFileToFilehost]. */
    fun uploadBytesToFilehost(
        netId: String,
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        onDone: (url: String?, error: String?) -> Unit,
    ) {
        uploadToFilehost(
            netId = netId,
            describe = { Triple(fileName, mimeType, bytes.size.toLong()) },
            open = { java.io.ByteArrayInputStream(bytes) },
            onDone = onDone,
        )
    }

    /**
     * Ask the server to delete one of our own messages (draft/message-redaction).
     * The buffer is updated when the server relays the REDACT back to us.
     */
    fun redactMessage(netId: String, target: String, msgId: String) {
        launchLogged("deleting a message") {
            runtimes[netId]?.client?.sendRedact(target, msgId)
        }
    }

    /** True when an unexpired IRCv3 STS policy is stored for [host]. */
    fun hasActiveStsPolicy(host: String): Boolean {
        val key = host.trim().lowercase()
        if (key.isBlank()) return false
        return stsPolicies[key]?.isActive(System.currentTimeMillis()) == true
    }

    /**
     * User-requested escape hatch: forget the stored STS policy for [host], e.g.
     * when a server published a policy and then moved or broke its TLS listener
     * before the policy expired. The next connection follows the profile settings
     * again (and will simply re-learn the policy if the server still advertises it).
     */
    fun clearStsPolicy(host: String) {
        val key = host.trim().lowercase()
        if (stsPolicies.remove(key) != null) {
            persistStsPolicies()
        }
    }

    // Sharing

	internal var cachedGpu: String? = null

    /** A recent error, for debug reports. */
    internal class DebugError(val timeMs: Long, val netId: String, val text: String)
    /** [said]: really read aloud, so /again can say it again; not what was held back, skipped or a repeat. */
    internal class SpeechNote(val timeMs: Long, val how: String, val text: String, var said: Boolean = false)
    internal class NetHistory {
        @Volatile var upSinceMs = 0L
        @Volatile var connects = 0
        @Volatile var lastDrop: String? = null
        @Volatile var lastDropAtMs = 0L
        /** The couldn't-connect sound has played since it last connected: once, not for every retry. */
        @Volatile var failSounded = false
        /** Lag high has sounded, and Lag back to normal not since. */
        @Volatile var lagHigh = false
    }

    /** How many of Heidrun's sounds have loaded, when its sounds have been made. */
    internal fun soundsLoaded(): String? = soundPlayer?.second?.loadedSummary()

    /**
     * Stops text-to-speech and drops what's waiting, as when the app goes to the background, and
     * asks the screen reader to stop too (/stfu, a script's stfu, the Stop speaking key).
     */
    fun stopSpeaking() {
        ttsSpeaker.stop()
        val manager = appContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager
        if (manager?.isEnabled == true) runCatching { manager.interrupt() }
    }

    /**
     * As Heidrun is left: the voice engine stops reading. The screen reader isn't asked to stop,
     * as [stopSpeaking] does, since by now it's reading the app you went to.
     */
    fun stopReadingOnLeaving() {
        // Read aloud when Heidrun isn't open: the voice reads on, and its engine is kept for it.
        if (_state.value.settings.speech.inBackground) return
        ttsSpeaker.stop()
        ttsSpeaker.releaseWhenIdle()
    }

    /**
     * Back in Heidrun: with Speak with the screen reader, the voice that read while Heidrun was
     * left stops at once, and the screen reader reads again, so nothing is read by both.
     */
    fun backInHeidrun() {
        val s = _state.value.settings
        if (s.speech.inBackground && s.speechEngine == SpeechEngine.SCREEN_READER) ttsSpeaker.stop()
    }

    override fun onCleared() {
        super.onCleared()
        appContext.getSystemService(android.content.ClipboardManager::class.java)?.removePrimaryClipChangedListener(copiedHook)
        ttsSpeaker.shutdown()
        soundPlayer?.second?.release()
        flushHeldOwnLines()
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        networkCallback?.let { cb -> runCatching { cm?.unregisterNetworkCallback(cb) } }
        networkCallback = null
        validatedNetworks.clear()
        // Withdraw the swipe hook, but only while it is still ours: a replacement ViewModel
        // installs its own, and clearing that one would leave a swipe with no clean QUIT.
        // A stale hook holds this instance alive and runs teardown against its dead runtimes.
        if (KeepAliveService.gracefulQuitOnSwipe === gracefulQuitHook) {
            KeepAliveService.gracefulQuitOnSwipe = null
        }
        if (RemoteBitmaps.ownHosts === ownHostsHook) RemoteBitmaps.ownHosts = { emptySet() }
        if (repo.secretStore.onLost === passwordLostHook) repo.secretStore.onLost = { _, _ -> }
        // Stops the script engine's worker threads. Skipped when nothing ever touched
        // scripts, since reading the property would build the engine only to tear it down.
        if (scriptEngineDelegate.isInitialized()) {
            runCatching { scriptEngine.shutdown() }
        }
        // Flush and close all open log file handles so the last few lines written via the
        // BufferedWriter cache are not lost when the ViewModel is destroyed.
        logs.closeAll()
    }

    // Last in the class, below every property: what these start reads fields such as
    // _scriptLaunchers and the script fields, which must be made first however it's run.
    // Posted rather than run inline, so it starts once construction has finished.
    init { viewModelScope.launch(Dispatchers.Main) { initScripts() } }

    // Says what's playing in buffers set to; idle unless one is.
    init { startNowPlayingAnnouncer() }
}

/**
 * Whether [text] starts by naming [nick]: the nick, in any case, then the end or something no nick
 * has in it, such as ':' or ','. "Bobby said hi" doesn't name bob.
 */
internal fun startsWithNick(text: String, nick: String): Boolean {
    if (!text.startsWith(nick, ignoreCase = true)) return false
    val next = text.getOrNull(nick.length) ?: return true
    return !(next.isLetterOrDigit() || next in "[]\\`_^{|}-")
}
