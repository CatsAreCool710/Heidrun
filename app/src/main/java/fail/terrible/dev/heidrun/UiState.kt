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

import fail.terrible.dev.heidrun.data.ChannelListEntry
import fail.terrible.dev.heidrun.data.ChannelPrefs
import fail.terrible.dev.heidrun.data.NetworkProfile
import fail.terrible.dev.heidrun.data.ThemeMode
import kotlinx.collections.immutable.PersistentList

/** What happens when someone starts typing to you: nothing, a sound, it's said, or both. */
enum class TypingAlert { OFF, SOUND, SPEAK, BOTH }

/**
 * Which buffers' messages and events make their sound: the one on screen, the one you're in even
 * while Heidrun isn't on screen, or every buffer.
 */
/**
 * Heidrun's own sounds in the background while Android's Do Not Disturb, or a mode such as Sleep,
 * is on: [FOLLOW] stays quiet unless Heidrun is let through it in Android's settings, [PLAY]
 * plays anyway. They aren't on a channel Android's Do Not Disturb silences, so Heidrun asks it.
 */
enum class AndroidDndSounds { FOLLOW, PLAY }

enum class BufferSounds { ON_SCREEN, CURRENT, ALL }

/** Which comings and goings a line records, so runs of them can be folded into one. */
enum class Presence { JOIN, PART, QUIT }

enum class AppScreen { CHAT, LIST, SETTINGS, NETWORKS, NETWORK_EDIT, TRANSFERS, ABOUT, IGNORE, SCRIPTS, DCC_TRUSTED, MENTIONS, LINKS }

/**
 * UI-level message model. [id] must be unique within a buffer: it is the LazyColumn key, and
 * timestamps alone collide when several lines arrive in the same millisecond.
 */
/** The time [this] shows and is read with: the server's, or when it arrived, as [serverTime] chooses. */
fun UiMessage.shownTimeMs(serverTime: Boolean): Long =
    if (serverTime) echoedMs ?: timeMs else arrivedMs ?: timeMs

data class UiMessage(
    val id: Long,
    val timeMs: Long,
    val from: String?,
    val text: String,
    val isAction: Boolean = false,
    /** True for MOTD body lines (372) so the UI can auto-size them to fit in one line. */
    val isMotd: Boolean = false,
    /** Drawn at [NAMES_SHRUNK] of the text size, so /names's columns fit across the chat. */
    val shrunk: Boolean = false,
    /**
     * IRCv3 message-id (msgid tag). When non-null, used to deduplicate messages that arrive
     * both via echo-message and chathistory replay, or after a bouncer reconnect.
     */
    val msgId: String? = null,
    /**
     * IRCv3 +reply / +draft/reply tag: the msgid of the message this is a reply to.
     * When non-null, the UI shows a small quoted preview of the parent message above
     * this one.
     */
    val replyToMsgId: String? = null,
    /**
     * End-to-end encryption scheme used on the wire for this message, or null for
     * cleartext. The UI renders a per-scheme padlock indicator when set so the user
     * can verify at a glance that the message was actually encrypted (rather than
     * sent in clear and merely *intended* to be encrypted).
     */
    val encryption: fail.terrible.dev.heidrun.crypto.E2eScheme? = null,
    /** Sent unencrypted by someone else into a conversation that has encryption on. */
    val unencrypted: Boolean = false,
    /**
     * True when the server rejected the send after we had already echoed it locally (currently
     * only a FAIL BATCH MULTILINE_*). The UI dims the line and captions it so a message that
     * never reached the channel is not left looking delivered.
     */
    val failed: Boolean = false,
    /**
     * Marks the separator drawn where this session begins, so a second scrollback load for
     * the same buffer does not draw another one.
     */
    val isSessionDivider: Boolean = false,
    /** True for a line read back from the on-disk log rather than received from a server. */
    val fromLog: Boolean = false,
    /** True for a line the server replayed rather than one that happened while we watched. */
    val fromHistory: Boolean = false,
    /**
     * Reactions attached to this message, keyed by the reaction text and holding the nicks
     * who gave it.
     *
     * The text is whatever the sender chose. draft/react does not require an emoji and a
     * short word is a normal thing to send, so nothing here assumes a single glyph.
     */
    val reactions: Map<String, Set<String>> = emptyMap(),
    /**
     * True when the message arrived as (or was sent as) a single draft/multiline BATCH.
     * Only these fold behind "show more": a long MOTD or ASCII art is naturally multi-line
     * and folding it would hide content the sender laid out deliberately.
     */
    val multiline: Boolean = false,
    /** draft/oper-tag: the sender was marked as an IRC operator; rendered as a star before the nick. */
    val fromOper: Boolean = false,
    /** Bot Mode `bot` tag: the sender is a bot; rendered as a badge before the nick. */
    val fromBot: Boolean = false,
    /** draft/relaymsg: who relayed the message (a bridge); shown after the nick as "(via …)". */
    val relayedBy: String? = null,
    /**
     * +draft/channel-context: for a private message, the channel it was sent about; shown before
     * the text as "[#chan]", and kept apart from the text, which stays as sent.
     */
    val channelContext: String? = null,
    /** Set on join, part and quit lines, for Group joins, parts and quits. */
    val presence: Presence? = null,
    /** Someone's message that mentions you, marked in the chat and read as a mention. */
    val isMention: Boolean = false,
    /** When a live line from someone else arrived, by the phone's clock; null for one stamped here or replayed. */
    val arrivedMs: Long? = null,
    /** The server's time on the echo of a line we sent, once it comes back. */
    val echoedMs: Long? = null,
    /** Someone new asked for Off-the-Record here: the line's actions offer to accept it. */
    val otrRequest: Boolean = false,
)
data class UiBuffer(
    val name: String,
    /**
     * The buffer's messages together with the indices that recognise a repeat delivery.
     *
     * Every change to the message list goes through [BufferLog], which owns ordering,
     * deduplication and trimming as one unit. Reads still use [messages].
     */
    val log: BufferLog = BufferLog(),
    val unread: Int = 0,
    val highlights: Int = 0,
    val topic: String? = null,
    /** Channel mode LETTERS only, from 324 or a live delta, e.g. "+nst". Drives the ops toggles. */
    val modeString: String? = null,
    /**
     * Same modes but with their parameters, e.g. "+ntl 59", for the title bar. Kept apart
     * from [modeString] because the toggles want letters and only 324 is authoritative
     * about parameter values.
     */
    val modeDisplay: String? = null,
    /**
     * ISO 8601 timestamp of the last message the user has read, as confirmed by the server
     * via MARKREAD (draft/read-marker). Used to draw an unread separator in the chat view.
     * Null when the server hasn't sent a read marker for this buffer.
     */
    val lastReadTimestamp: String? = null,
    /**
     * Set of nicks currently showing a typing indicator (draft/typing CAP).
     * Cleared when the typing nick sends a message or emits "done" typing state.
     */
    val typingNicks: Set<String> = emptySet(),
    /** Time of our newest message the other person has confirmed reading (read receipts, queries only). */
    val peerReadAtMs: Long? = null,
    /** True while a CHATHISTORY BEFORE request for this buffer is in flight. Drives the spinner. */
    val historyLoading: Boolean = false,

    /**
     * True once the server answered a backfill with a short page, so the history has run out; hides
     * "load older". A full page that deduplicates to nothing doesn't set it.
     */
    val historyExhausted: Boolean = false,

    /**
     * True when a catch-up stopped with messages still missing between what this buffer
     * holds and the live conversation. Resumed the next time the buffer is opened.
     */
    val historyGapOpen: Boolean = false,
) {
    /** The buffer's messages, oldest first. */
    val messages: PersistentList<UiMessage> get() = log.messages
}

/**
 * Where the first unread line of [messages] is, or -1 with none: the first newer than
 * [lastReadTimestamp], else the last [unread]. The unread divider and /catchup both go by it.
 */
internal fun firstUnreadAt(messages: List<UiMessage>, lastReadTimestamp: String?, unread: Int): Int {
    val byCount = if (unread > 0 && messages.size >= unread) messages.size - unread else -1
    if (lastReadTimestamp == null) return byCount
    val lastReadMs = runCatching { java.time.Instant.parse(lastReadTimestamp).toEpochMilli() }.getOrNull()
        ?: return byCount
    // No line newer than the read marker, but the bouncer still reports unread ones: by count.
    return messages.indexOfFirst { it.timeMs > lastReadMs }.takeIf { it >= 0 } ?: byCount
}

enum class FontChoice { OPEN_SANS, INTER, MONOSPACE, ATKINSON_HYPERLEGIBLE, CUSTOM }

/** Default style applied to chat text (buffer + input). IRC formatting codes can still override this per-span. */
enum class ChatFontStyle { REGULAR, BOLD, ITALIC, BOLD_ITALIC }

/** How a timestamp is wrapped in the chat: [12:34], (12:34), 12:34 and so on. */
enum class TimestampStyle(val open: String, val close: String) {
    SQUARE("[", "]"),
    ROUND("(", ")"),
    ANGLE("<", ">"),
    CURLY("{", "}"),
    DASH("", " -"),
    NONE("", ""),
}

/** How the chat writes a line's time: as the phone does, 24- or 12-hour, or a pattern of your own. */
enum class TimeFormat { PHONE, H24, H12, CUSTOM }

/**
 * The pattern the chat writes times in, and reads them aloud in: [phone24] is whether the phone
 * uses the 24-hour clock, for As the phone does. With [withSeconds], seconds as the setting says.
 */
fun UiSettings.timePattern(phone24: Boolean, withSeconds: Boolean = timeSeconds): String {
    fun h24() = if (withSeconds) "HH:mm:ss" else "HH:mm"
    fun h12() = if (withSeconds) "h:mm:ss a" else "h:mm a"
    return when (timeFormat) {
        TimeFormat.CUSTOM -> timestampFormat
        TimeFormat.H24 -> h24()
        TimeFormat.H12 -> h12()
        TimeFormat.PHONE -> if (phone24) h24() else h12()
    }
}

/** A formatter for [pattern], or for 24-hour time when [pattern] isn't one. */
fun timeFormatter(pattern: String): java.text.SimpleDateFormat =
    runCatching { java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()) }
        .getOrElse { java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()) }

/** How a sender's nick is marked in the chat: <nick>, [nick], nick: and so on. */
enum class NickStyle(val open: String, val close: String) {
    ANGLE("<", ">"),
    SQUARE("[", "]"),
    ROUND("(", ")"),
    CURLY("{", "}"),
    COLON("", ":"),
    NONE("", ""),
}

enum class VibrateIntensity { LOW, MEDIUM, HIGH }

/** Whether a message read aloud starts with the nick or with the message. */
enum class SpeechOrder { NICK_FIRST, MESSAGE_FIRST }

/** How emoji are read: as the screen reader reads them, with repeats counted, or left out. */
enum class SpeechSymbols { SCREEN_READER, COUNT, DROP }

/**
 * The audio channel the app's sounds play on, which decides their volume control and whether
 * vibrate, silent and Do Not Disturb quiet them: notification sounds are silenced by all three;
 * media and accessibility ignore the ringer mode; alarm plays through silent and, usually,
 * Do Not Disturb. Accessibility is the screen reader's own volume.
 */
enum class AppSoundStream { NOTIFICATION, MEDIA, ACCESSIBILITY, ALARM }

/**
 * How mention, highlight word and private message notifications sound while Heidrun isn't open:
 * on the app's Sound channel, or as Android has the category set (the ringer, Do Not Disturb).
 */
enum class BackgroundSoundRoute { SAME_AS_APP, ANDROID }

/**
 * How the app's vibrations are made. Haptic effects use the phone's own crisp effects where it
 * has them; pulses vary strength; on and off is plain buzzing, for phones without fine control.
 */
enum class HapticType { EFFECTS, PULSES, ON_OFF }

/** Where the time goes in a line read aloud. OFF is used while the chat hides timestamps. */
enum class SpeechTime { OFF, BEFORE, AFTER }

/** What's said with a message besides its line, each chosen under Also read with each message. */
enum class SpeechExtra { BOT, OPER, DISPLAY_NAME, READ, REACTIONS, POSITION, ENCRYPTION }

/**
 * What reads lines aloud: the screen reader, through accessibility announcements, or Android's
 * text-to-speech engine. Announcements are deprecated from Android 16 and a screen reader may
 * one day ignore them; text-to-speech doesn't depend on them.
 */
enum class SpeechEngine { SCREEN_READER, TEXT_TO_SPEECH }

/** The volume Heidrun's text-to-speech voice follows: the accessibility volume, or the media volume. */
enum class SpeechStream { ACCESSIBILITY, MEDIA }

/**
 * What's read aloud when Heidrun isn't open: mentions, private messages and notices written to
 * you; or the same as while it's open, as Read aloud from says.
 */
enum class BackgroundReads { MENTIONS, AS_WHEN_OPEN }

/**
 * Being away, in Settings, IRC, Away. Together in one for the reason [SpeechChoices] is; each is
 * saved under its own name. New away settings go here.
 */
data class AwayChoices(
    /** Mark away after the app has been in the background for [autoMinutes]. */
    val auto: Boolean = false,
    val autoMinutes: Int = 10,
    /** Away message for auto-away; blank uses the default. */
    val autoMessage: String = "",
    /** Also set auto-away on bouncer connections. */
    val autoOnBouncers: Boolean = false,
    /** Mark back as you send a message, an action or a reply, except when away for Do not disturb. */
    val backWhenTalking: Boolean = false,
    /** While away, answer each person's first private message with the away message. */
    val reply: Boolean = false,
    /** Minutes before someone's answered again; 0 for once until you're back. */
    val replyAgainMinutes: Int = 0,
    /** The most people answered in [replySeconds], so a flood of private messages doesn't make us flood the server. */
    val replyMax: Int = 4,
    val replySeconds: Int = 10,
    /** Messages older than this many minutes get no answer. */
    val replyAgeMinutes: Int = 5,
    /** Minutes before a channel told you're away, as its own settings choose, is told again; 0 for no limit. */
    val toldGapMinutes: Int = 5,
)

/**
 * Heidrun's own text-to-speech voice, in Settings, Accessibility, Voice. Together in one, as
 * [UiSettings] has as many fields as a JVM constructor takes; each is still saved under its own
 * name. New speech settings go here.
 */
data class SpeechChoices(
    /** Speed and pitch, 1 being the engine's normal. The screen reader keeps its own. */
    val rate: Float = 1f,
    val pitch: Float = 1f,
    /** The text-to-speech engine's package; blank for the phone's default engine. */
    val engine: String = "",
    /** The name of one of that engine's voices; blank for the engine's default voice. */
    val voice: String = "",
    /** How loud Heidrun's voice is, from 0.1 to 1, of the volume it follows. */
    val volume: Float = 1f,
    val stream: SpeechStream = SpeechStream.ACCESSIBILITY,
    /**
     * Read aloud when Heidrun isn't open: lines are read with text-to-speech once Heidrun is left,
     * whichever Speak with is, [backgroundReads] saying which; on the lock screen only with
     * [whileLocked].
     */
    val inBackground: Boolean = false,
    val backgroundReads: BackgroundReads = BackgroundReads.MENTIONS,
    val whileLocked: Boolean = false,
)

/**
 * How Heidrun's sounds are spaced out, in Settings, In-app sounds, under Many sounds at once; the
 * [SoundGate] keeps to them. Together in one, as [UiSettings] has as many fields as a JVM
 * constructor takes; each is still saved under its own name. New sound settings go here, as
 * Vibrate in the background has.
 */
data class SoundChoices(
    /** Time between sounds: after a message or event sound, others this soon are left out. 0 is off. */
    val soundGapMs: Long = 250L,
    /** Time between mentions and private messages, a gap of their own. 0 is off. */
    val alertGapMs: Long = 250L,
    /** Quiet floods of alerts: after [floodCount] mentions and private messages in [floodWindowSeconds], the rest are quiet. */
    val quietFloods: Boolean = true,
    val floodCount: Int = 8,
    /** When catching up on missed messages: one sound, none, or one for each. */
    val catchUp: CatchUpSound = CatchUpSound.ONE,
    /** Limit floods of sounds: off, nothing here holds a sound back. */
    val limitFloods: Boolean = true,
    /** Count as missed after: a mention or private message older than this when it comes is catching up. */
    val catchUpMinutes: Int = 2,
    /** The seconds [floodCount] alerts are counted in, and the lull that ends a flood. */
    val floodWindowSeconds: Int = 10,
    val floodLullSeconds: Int = 3,
    /** Always play important events, such as logging in or being kicked, however soon they come. */
    val importantAlways: Boolean = true,
    /**
     * Vibrate in the background: what can sound while Heidrun isn't on screen gives its in-app
     * vibration there too, instead of its notification's, whether or not it sounds. Off by default.
     */
    val vibrateInBackground: Boolean = false,
) {
    /** As the sound gate takes them. */
    val gate: SoundGateSettings get() = SoundGateSettings(
        soundGapMs = soundGapMs, alertGapMs = alertGapMs, quietFloods = quietFloods, floodCount = floodCount,
        catchUp = catchUp, enabled = limitFloods, catchUpAgeMs = catchUpMinutes * 60_000L,
        floodWindowMs = floodWindowSeconds * 1_000L, floodLullMs = floodLullSeconds * 1_000L,
        importantAlways = importantAlways,
    )

    companion object {
        /** The longest either gap can be: 5 seconds. */
        const val MAX_GAP_MS = 5_000L
        /** The most alerts Quiet floods of alerts can let sound before it's quiet. */
        const val MAX_FLOOD_COUNT = 10
        /** The longest a flood can be counted over, or a lull wait: a minute. */
        const val MAX_FLOOD_SECONDS = 60
        /** The oldest a message can be and still be new: 10 minutes, past which it's history anyway. */
        const val MAX_CATCH_UP_MINUTES = 10
    }
}

/**
 * Where a line for the network shows: the server buffer only; also the buffer you're in, so it's
 * seen where you are; or every channel and query of that network as well. For a line about a
 * channel, also that channel, or both it and the buffer you're in.
 */
enum class ShownWhere { SERVER, HERE, EVERYWHERE, CHANNEL, HERE_AND_CHANNEL }

/** A conversation with history kept and no buffer open: on [netId], named [network] while that's still here. */
data class ClosedConversation(val netId: String, val buffer: String, val network: String?)

/** How the chat marks a new day with a heading: Today, Yesterday or the date; irssi's "Day changed to" line; or not at all. */
enum class DayChange { HEADING, IRSSI, OFF }

/** How far Page Up and Page Down move: a whole screen, a screen keeping a line in view, or half a screen. */
enum class PageSize(val fraction: Float) { FULL(1f), KEEP_LINE(0.9f), HALF(0.5f) }

/** How logs are split into files: one for each conversation, or a new one each day or month. */
enum class LogSplit { NONE, DAY, MONTH }

/** What closing a conversation does with its kept history. */
enum class ClosedHistory { KEEP, DELETE, ASK }

/** A close waiting on what to do with the conversation's kept history: [key], already [parted] or not. */
data class CloseAsk(val key: String, val parted: Boolean)

/** An invite to [channel] on [netId] from [from], asking whether to join. */
data class InvitePrompt(val netId: String, val from: String, val channel: String)

/**
 * The terms of use, shown with Agree before something you typed is sent, or only to read when
 * [readOnly]. [pending] is what's sent once you agree, from a composer that has already let it go.
 */
data class TermsPrompt(val readOnly: Boolean = false, val pending: PendingInput? = null)

/** Something typed, held until the terms of use are agreed to, then sent as [IrcViewModel.sendUserInput] would. */
data class PendingInput(val raw: String, val targetKey: String?, val pasteGuard: Boolean)

/**
 * [nick] on [netId], reported from [buffer]: a channel, a private conversation, or null from
 * elsewhere. [text] and [timeMs] are the message reported, if it's a message.
 */
data class ReportTarget(
    val netId: String, val buffer: String?, val nick: String, val text: String? = null, val timeMs: Long? = null,
    /** The message came encrypted, so it isn't quoted where the server can read it. */
    val encrypted: Boolean = false,
)

/** NickServ asking you to identify [nick] on a network with no login set: offered a password field. */
data class IdentifyPrompt(val netId: String, val nick: String)

/** /sysinfo's sizes: GB counted in 1024s, as it always was; in 1000s, as Android's Settings shows storage; or GiB. */
enum class SysinfoSizes { GB_1024, GB_1000, GIB }

/** /sysinfo's memory and storage: the total, or with used and free, or with their percentages too. */
enum class SysinfoAmounts { TOTAL, USED_FREE, PERCENT }

/** /sysinfo's times: "2d 3h 4m 5s", without seconds, or in words. */
enum class SysinfoUptime { SHORT, NO_SECONDS, LONG }

/** Between /sysinfo's parts: commas, bars or bullets. */
enum class SysinfoSeparator(val sep: String) { COMMAS(", "), BARS(" | "), BULLETS(" • ") }

/** When the screen stays on while Heidrun is on screen: never, while it reads aloud, or always. */
enum class KeepScreenOn { OFF, WHILE_READING, WHILE_OPEN }

/**
 * Accent colour for the Light, Dark and System themes. [DYNAMIC] follows the wallpaper on
 * Android 12 and later; [CUSTOM] uses [AppearanceChoices.themeColorCustomInt]. Matrix and Terminal keep
 * their own palettes.
 */
enum class ThemeColor(val seed: Long?) {
    DEFAULT(null),
    DYNAMIC(null),
    TEAL(0xFF14B8A6),
    GREEN(0xFF22C55E),
    PURPLE(0xFF8B5CF6),
    PINK(0xFFEC4899),
    ORANGE(0xFFF97316),
    RED(0xFFEF4444),
    CUSTOM(null),
}


/** How we initiate DCC SEND connections. */
enum class DccSendMode { AUTO, ACTIVE, PASSIVE }

/** How /names lists a channel's people. */
enum class NamesLayout {
    /** In columns, as many as fit across the chat, as irssi lists them. */
    COLUMNS,
    /** In columns, in smaller text when that fits more of them, as the MOTD's art is shrunk. */
    COLUMNS_SHRUNK,
    /** On one line that wraps, as WeeChat, HexChat and senpai list them. */
    ONE_LINE,
}

/**
 * The encryption choices in Settings, Privacy. Together in one, as [UiSettings] has as many
 * fields as a JVM constructor takes; each is still saved under its own name.
 */
data class EncryptionChoices(
    /** Read FiSH messages in its older, weaker ECB mode. */
    val acceptFishEcb: Boolean = false,
    /** Off-the-Record from someone new: asked about, answered automatically, or not answered. */
    val otrAnswer: fail.terrible.dev.heidrun.crypto.OtrAnswer = fail.terrible.dev.heidrun.crypto.OtrAnswer.ASK,
    /**
     * A FiSH or Off-the-Record message's text in its notification. Off, it says "Encrypted
     * message", so the text isn't on the lock screen, a watch or other apps that read notifications.
     */
    val notifyEncryptedText: Boolean = false,
)

/**
 * Appearance choices kept together in one, as [UiSettings] has as many fields as a JVM
 * constructor takes; each is still saved under its own name. New appearance settings go here.
 */
data class AppearanceChoices(
    /** ARGB seed for [ThemeColor.CUSTOM]. */
    val themeColorCustomInt: Int? = null,
    /** The theme before Accessibility's High contrast was turned on, put back when it's turned off. */
    val themeBeforeHighContrast: ThemeMode? = null,
    /** The app's font before Easier-to-read font was turned on, put back when it's turned off. */
    val fontBeforeReadable: FontChoice? = null,
    /** The chat's font before Easier-to-read font was turned on, put back when it's turned off. */
    val chatFontBeforeReadable: FontChoice? = null,
)

data class UiSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    /** The custom accent colour, and what High contrast and Easier-to-read font put back when turned off. */
    val appearance: AppearanceChoices = AppearanceChoices(),
    /** Accent colour for the Light, Dark and System themes. */
    val themeColor: ThemeColor = ThemeColor.DEFAULT,
    val compactMode: Boolean = false,
    // Buffer-drawer navigation. networkTabs replaces the vertical network tree with a
    // horizontal tab strip (one tab per network, showing that network's buffers below).
    // Which networks appear is controlled per-network by NetworkProfile.showInSidebar,
    // not a global setting.
    val networkTabs: Boolean = false,
    // Pin a network quick-switcher bar at the bottom of the chat, just above the message input,
    // independent of the drawer's tree/tabs mode. Tapping a network jumps to it.
    val networkTabsAtBottom: Boolean = false,
    val showTimestamps: Boolean = true,
    /** A line at the same time as the one before it leaves its time blank, in its place. */
    val timeOnlyWhenChanged: Boolean = false,
    /** How times are written; [timestampFormat] is the pattern for [TimeFormat.CUSTOM]. */
    val timeFormat: TimeFormat = TimeFormat.PHONE,
    /** Seconds in the time, for every format but a custom one. */
    val timeSeconds: Boolean = true,
    val timestampFormat: String = "HH:mm:ss",
    /** Brackets drawn around the timestamp. */
    val timestampStyle: TimestampStyle = TimestampStyle.SQUARE,
    /** How far Page Up and Page Down move through a conversation. */
    val pageSize: PageSize = PageSize.FULL,
    /** How a new day is marked between the lines of a conversation. */
    val dayChange: DayChange = DayChange.HEADING,
    /**
     * Show and read each line's time as the server stamped it, your own lines' from their echo,
     * Off by default: a live line shows when it arrived, by the phone's
     * clock, so a server whose clock is off doesn't put others' lines out of step with yours.
     * Replayed lines show the server's time either way.
     */
    val showServerTime: Boolean = false,
    /** ARGB colour for the timestamp, or null to use the message colour. */
    val timestampColorInt: Int? = null,
    /** Brackets drawn around the sender's nick. */
    val nickStyle: NickStyle = NickStyle.ANGLE,
    val fontScale: Float = 1.0f,
    val fontChoice: FontChoice = FontChoice.OPEN_SANS,
    val chatFontChoice: FontChoice = FontChoice.MONOSPACE,
    val customFontPath: String? = null,
    val customChatFontPath: String? = null,

    val chatFontStyle: ChatFontStyle = ChatFontStyle.REGULAR,

    /**
     * Space BETWEEN messages, as a fraction of the chat font size.
     * Tight 0.0, Normal 0.15, Relaxed 0.45. Does not affect the leading inside a
     * single wrapped message: that is [chatFontLineHeight].
     */
    val chatLineSpacing: Float = 0.15f,

    /**
     * Leading INSIDE one message, as a multiple of the chat font size, applied with
     * LineHeightStyle.Trim.None so the row pitch is the same for every font rather
     * than following each font's own ascent and descent.
     * Tight 1.0, Normal 1.15, Relaxed 1.35.
     */
    val chatFontLineHeight: Float = 1.15f,

    /**
     * Sp added to (or taken off) the nicklist's width-derived font size.
     */
    val nicklistFontOffset: Int = 0,
    val showTopicBar: Boolean = true,
    /** Switching to a conversation with unread messages lands on the first of them. */
    val openAtFirstUnread: Boolean = false,
    val hideMotdOnConnect: Boolean = false,
    /** The server's 005 lines, what it supports, are shown in the server buffer, as irssi shows them. */
    val showServerSupports: Boolean = false,
    /** The screen reader reads new messages in the open buffer aloud, as announcements. */
    val readMessagesAloud: Boolean = true,
    /** With [readMessagesAloud], the kinds of line read aloud; mentions always are. */
    val speechLevels: Set<SpeechLevel> = DEFAULT_SPEECH_LEVELS,
    /** With [readMessagesAloud], your own messages and actions are read too. */
    val readOwnMessagesAloud: Boolean = false,
    val speechOrder: SpeechOrder = SpeechOrder.NICK_FIRST,
    /** Read only while [showTimestamps] is on, in the format the chat shows (see [timePattern]). */
    val speechTime: SpeechTime = SpeechTime.BEFORE,
    val speechEngine: SpeechEngine = SpeechEngine.SCREEN_READER,
    /** Keeps the screen from turning off, so a long message or a run of them is read to the end. */
    val keepScreenOn: KeepScreenOn = KeepScreenOn.OFF,
    /** Heidrun's own voice: engine, voice, speed, pitch and volume. The screen reader keeps its own. */
    val speech: SpeechChoices = SpeechChoices(),
    /** Nicks and channels not read aloud (/speechignore); they still show. */
    val speechIgnore: List<String> = emptyList(),
    /** Scripts may speak (speak), while Heidrun is open and Do not disturb is off. */
    val scriptsCanSpeak: Boolean = true,
    /** Keep the links people post, for the Links list. Off by default. */
    val collectLinks: Boolean = false,
    /** With [collectLinks], keep the links you post too. */
    val collectOwnLinks: Boolean = false,
    /** Read a channel's topic, and who set it, as you join it yourself, even with events not read aloud. */
    val readTopicOnJoin: Boolean = true,
    /** When lines come faster than they can be read, read a count instead; mentions still read. Off by default. */
    val speechBusySummary: Boolean = false,
    /** While the app is open, read mentions from conversations not on screen. */
    val announceOtherConversations: Boolean = false,
    /**
     * While the app is open, read private messages and notices written to you, such as NickServ's
     * answers, from conversations not on screen; a service's, the first line of each burst.
     */
    val readOtherPrivate: Boolean = false,
    /** Keys chosen for chat actions, by ChatAction id: "ctrl+alt+47", or "" for none. Missing ones use their default. */
    val keyBindings: Map<String, String> = emptyMap(),
    /** The modifier held with the number keys to go to buffers 1 to 20. */
    val bufferNumberModifier: NumberModifier = NumberModifier.CTRL,
    /** The modifier held with the number keys to read the last 1 to 10 messages. */
    val reviewNumberModifier: NumberModifier = NumberModifier.CTRL_SHIFT,
    /** Swipe a message sideways to reply. Off by default, so scrolling can't start one; Reply is always in its actions. */
    val swipeToReply: Boolean = false,
    /**
     * In a channel, start a reply with the nick it answers, even when the reply tag is sent:
     * clients without IRCv3 replies show only the line.
     */
    val replyNamesNick: Boolean = true,
    /** Where replies aren't supported, a reply starts with a quote of the message it answers. */
    val replyQuoteUntagged: Boolean = false,
    /** A shape before each nick, the same for a nick every time, so people can be told apart without colour. */
    val nickMarkers: Boolean = false,
    /** How /names lists a channel's people. */
    val namesLayout: NamesLayout = NamesLayout.COLUMNS,
    /** A thicker focus outline, with a contrasting inner ring, for keyboard and switch users. */
    val thickFocus: Boolean = false,
    /** Secondary text (descriptions, timestamps, unsent messages) at full strength, not dimmed. */
    val fullStrengthText: Boolean = false,
    /** Blink the camera light for mentions and private messages while the app is open. */
    val cameraFlashOnMention: Boolean = false,
    /** Show a short caption for each in-app sound's event, for when sounds can't be heard. */
    val soundCaptions: Boolean = false,
    /** Ask before an irc:// or ircs:// link from another app connects or joins. */
    val confirmIrcLinks: Boolean = true,
    /** Touch targets of at least 56 dp instead of Material's 48, and taller small rows. */
    val largerTargets: Boolean = false,
    val readSuggestions: Boolean = true,
    /** The nicklist reads each nick before its role, "Jeremiah, owner", rather than after. */
    val nicklistNameFirst: Boolean = false,
    /** Enter on a physical keyboard sends; off, it starts a new line, and Send message's key sends. */
    val sendOnEnter: Boolean = true,
    /** The on-screen keyboard's Enter key is Send, and sends; off, it starts a new line. */
    val onScreenEnterSends: Boolean = false,
    /** Flash a frame round the screen for mentions and private messages while the app is open. */
    val flashOnMention: Boolean = false,
    /** How emoji in messages are read and brailled. */
    val speechSymbols: SpeechSymbols = SpeechSymbols.SCREEN_READER,
    /** The skin tone chosen in Insert emoji: 0 for none, as it starts, then 1 light to 5 dark. */
    val emojiSkinTone: Int = 0,
    /** Shorter joins, parts and quits for braille and speech: no user@host. */
    val speechBrief: Boolean = false,
    /** What's said with a message besides its line: in the list, in braille and by the review keys. */
    val speechExtras: Set<SpeechExtra> = SpeechExtra.entries.toSet(),
    /** Read-aloud says [speechExtras] too; off, a new message is read as its line alone. */
    val readAloudExtras: Boolean = false,
    /**
     * Transfer sizes, speeds and times read as words ("823 kilobytes per second"), not as shown
     * ("823 KB/s"). Off by default: many speech engines already say "KB/s" in full, and only some
     * spell it out.
     */
    val readUnitsInFull: Boolean = false,
    /** When someone starts typing in a private conversation; conversations can choose their own. */
    val typingAlert: TypingAlert = TypingAlert.OFF,
    /** When not blank, lays out messages read aloud with {time}, {nick} and {message}. */
    val speechTemplate: String = "",
    /** Leave the chat's brackets out of lines read aloud; when off, the screen reader's punctuation level decides. */
    val speechStripBrackets: Boolean = true,
    /** Fold three or more joins, parts and quits in a row into one line, such as "3 joined, 1 left". */
    val groupPresence: Boolean = false,
    /** A netsplit's quits, or a netjoin's joins, as one line naming everyone; off shows each as sent. */
    val foldNetsplits: Boolean = false,
    /** A long multi-line message shows its first lines and Show more; read in full either way. */
    val foldLongMessages: Boolean = true,
    /** Channel events left out of chat. Your own nick changes and kicks always show. */
    val hideJoins: Boolean = false,
    val hideParts: Boolean = false,
    val hideQuits: Boolean = false,
    val hideNickChanges: Boolean = false,
    val hideTopicChanges: Boolean = false,
    val hideKicks: Boolean = false,
    val hideModeChanges: Boolean = false,
    /** Joins, parts, quits and nick changes show only for people who spoke in the last [smartFilterMinutes]. */
    val smartFilter: Boolean = false,
    val smartFilterMinutes: Int = 10,
    /** Join, part and quit lines leave out the user@host. */
    val hideHostnames: Boolean = false,
    /** Colour channel-event lines (join, part, quit, kick, nick, mode). Display only. */
    val colorChannelEvents: Boolean = true,
    /**
     * Hide the "is away" / "is back" lines from away-notify. Away state is still tracked for the
     * nicklist.
     */
    val hideAwayNotify: Boolean = false,
    /** Someone's away message, which the server sends with each message to them, shown once until it changes. */
    val awayMessagesOnce: Boolean = true,
    val hideTopicOnEntry: Boolean = false,
    val defaultShowNickList: Boolean = true,
    val defaultShowBufferList: Boolean = true,

    // Landscape split-pane fractions, updated by draggable handles.
    val bufferPaneFracLandscape: Float = 0.22f,
    // Below the enforced minimum on purpose: the pane opens at its narrowest
    // on every screen width, and ChatScreen clamps this into range on read.
    val nickPaneFracLandscape: Float = 0.05f,

    val highlightOnNick: Boolean = true,
    val extraHighlightWords: List<String> = emptyList(),
    /** /filter's patterns: others' messages matching one aren't shown. */
    val lineFilters: List<String> = emptyList(),

    val notificationsEnabled: Boolean = true,
    val notifyOnHighlights: Boolean = true,
    val notifyOnPrivateMessages: Boolean = true,
    /** Someone reacting to one of your messages alerts you. */
    val notifyOnReactions: Boolean = false,
    val showConnectionStatusNotification: Boolean = true,
    val keepAliveInBackground: Boolean = true,
    /**
     * Let servers with the webpush extension notify through a UnifiedPush distributor while no
     * connection is open. Off by default; independent of [keepAliveInBackground].
     */
    val webPushEnabled: Boolean = false,
    /**
     * ZNC push sends the message text too. Off by default: it passes the push server (such as
     * ntfy) unencrypted, so it's only for a server you trust or run yourself.
     */
    val zncPushText: Boolean = false,
    /** With [zncPushText], how many characters of a message ZNC sends (znc-push's message_length). */
    val zncPushTextLength: Int = 300,
    /** Load ZNC's push module, when setting up push finds it missing, without asking first. */
    val zncAutoLoadPush: Boolean = false,
    /** Load ZNC's controlpanel module, when adding a network needs it, without asking first. */
    val zncAutoLoadControlpanel: Boolean = false,
    /**
     * Reconnect the networks marked auto-connect after the device reboots, without the
     * user opening the app. Off by default.
     */
    val connectOnBoot: Boolean = false,
    /**
     * Hold the connect-on-boot fan-out until Wi-Fi is up, rather than connecting over
     * whatever is available at boot, which is usually mobile data.
     */
    val connectOnBootWifiOnly: Boolean = false,
    val autoReconnectEnabled: Boolean = true,
    val autoReconnectDelaySec: Int = 10,
    /**
     * Connect the networks set to connect automatically when Heidrun starts. Off, they wait to
     * be connected by hand; a start for "Reconnect after device restart" still connects them.
     */
    val connectOnStart: Boolean = true,
    /**
     * When true, automatically rejoin a channel if the user is kicked from it. Off by
     * default because auto-rejoin can be perceived as rude on some servers (operators
     * may interpret it as ignoring the kick), and can cause a loop if the channel has
     * a set mode like +i that the user can't satisfy. The one-attempt behaviour avoids
     * the loop case: a second kick within [AUTO_REJOIN_SUPPRESS_MS] is NOT rejoined.
     */
    val rejoinOnKick: Boolean = false,
    /** Mentions notify with Heidrun's mention sound; off uses the silent highlight channel. */
    val playSoundOnHighlight: Boolean = true,
    val vibrateOnHighlight: Boolean = false,
    val vibrateIntensity: VibrateIntensity = VibrateIntensity.MEDIUM,
    /**
     * Sounds inside the app, for what notifications stay quiet about: the conversation on
     * screen, your own sent messages, and connections coming and going. Off by default.
     */
    val appSoundsEnabled: Boolean = false,
    /**
     * Heidrun's own sounds while it isn't on screen too, instead of notification sounds: those
     * that play wherever you are in Heidrun. Needs [keepAliveInBackground], as Android only lets
     * an app in the background play sound from a foreground service. Off by default.
     */
    val appSoundsInBackground: Boolean = false,
    /** What Heidrun's sounds in the background do while Android's Do Not Disturb, or a mode, is on. */
    val appSoundsAndroidDnd: AndroidDndSounds = AndroidDndSounds.FOLLOW,
    /**
     * How sounds are spaced out, and what catching up on missed messages sounds like. The last
     * field this class has room for: new settings go in a group such as this one.
     */
    val sounds: SoundChoices = SoundChoices(),
    /** Which buffers' message and event sounds play; see [BufferSounds]. The one on screen by default. */
    val bufferSounds: BufferSounds = BufferSounds.ON_SCREEN,
    /** Joins, parts, quits, nick changes and kicks that are hidden or smart-filtered still sound. */
    val soundsForHiddenEvents: Boolean = false,
    /**
     * Which buffers are read aloud while Heidrun is open, as for [bufferSounds]: lines from a buffer
     * not on screen say where they're from. The one on screen by default.
     */
    val speechBuffers: BufferSounds = BufferSounds.ON_SCREEN,
    /** Say "Is Caps Lock on?" after a message sent all in capitals. On by default. */
    val capsLockCheck: Boolean = true,
    /** [AppSound.toggle]s turned off; those in [AppSound.OFF_AT_FIRST] to start with. */
    val appSoundsOff: Set<String> = AppSound.OFF_AT_FIRST,
    /**
     * A mention or private message in the conversation on screen, which posts no notification,
     * still plays its sound (and vibration, with Vibrate on highlight), even with in-app sounds off.
     */
    val mentionSoundInView: Boolean = true,
    /** Post notifications for other conversations while Heidrun is open; when off, only their sound plays. */
    val notifyWhileOpen: Boolean = true,
    /** Show an invite in the buffer on screen too, not only in the server buffer. */
    /** Where an invite shows besides the server buffer; and whether it asks to join, while Heidrun is open. */
    val invitesShown: ShownWhere = ShownWhere.HERE,
    /** Where the server's errors show, such as Unknown command, besides the server buffer. */
    val errorsShown: ShownWhere = ShownWhere.HERE,
    /**
     * Where its errors about a channel show, such as You're not channel operator, besides the
     * server buffer: by default where you are and that channel, as irssi and HexChat show them there.
     */
    val channelErrorsShown: ShownWhere = ShownWhere.HERE_AND_CHANNEL,
    val askInvites: Boolean = false,
    /** Joins at once instead: off, as anyone can invite you anywhere. */
    val autoJoinInvites: Boolean = false,
    /** How mention, highlight word and private message notifications sound while Heidrun isn't open. */
    val backgroundSoundRoute: BackgroundSoundRoute = BackgroundSoundRoute.ANDROID,
    /** Events whose vibration is off, by the same names as [appSoundsOff]; separate, so one can vibrate without a sound. */
    val appHapticsOff: Set<String> = AppSound.OFF_AT_FIRST,
    /** Sounds the user picked in place of the theme's, by [AppSound.toggle], as content URIs. */
    val appSoundCustom: Map<String, String> = emptyMap(),
    /** The sound theme in use, by its folder; [HEIDRUN_THEME] for Heidrun's own sounds. */
    val soundTheme: String = HEIDRUN_THEME,
    /** The sounds last given to notification categories, as [soundsFingerprint]; empty if never. */
    val notifSoundsApplied: String = "",
    val appSoundVolume: Float = 0.5f,
    /** The audio channel the app's sounds play on. */
    val appSoundStream: AppSoundStream = AppSoundStream.NOTIFICATION,
    /** Vibrations for the same events as the app's sounds, with or without the sounds. */
    val appHapticsEnabled: Boolean = false,
    val appHapticType: HapticType = HapticType.EFFECTS,
    val appHapticStrength: VibrateIntensity = VibrateIntensity.MEDIUM,
    /** Vibrate even with the ringer on silent; off leaves a silenced phone still. */
    val appHapticWhenSilent: Boolean = false,

    val loggingEnabled: Boolean = false,
    val logServerBuffer: Boolean = false,
    /** A new log file each day or month, as irssi and HexChat can, or one for each conversation. */
    val logSplit: LogSplit = LogSplit.NONE,
    /** Joins, parts, quits, nick and mode changes and the like go in the logs too. */
    val logEvents: Boolean = true,
    /** Private conversations are logged, as well as channels. */
    val logQueries: Boolean = true,
    /** Colours, bold and the like are kept in the logs as IRC sends them, rather than taken out. */
    val logFormatting: Boolean = false,
    /** A log file not split by day gets irssi's "--- Day changed" line as a new day starts. */
    val logDayChanged: Boolean = true,
    val retentionDays: Int = 14,
    val logFolderUri: String? = null,
    val maxScrollbackLines: Int = 800,
    /** Conversations are kept on the phone, in app storage, to scroll back through. */
    val keepHistory: Boolean = false,
    /** Days of kept history; 0 keeps it all. */
    val historyDays: Int = 90,
    /** Events, such as joins and parts, go after [historyEventDays] rather than with the rest, and first under the size limit. */
    val historyEventsSooner: Boolean = false,
    val historyEventDays: Int = 7,
    /** The most the kept history may take, in MB; 0 is no limit. */
    val historyMaxMb: Int = 0,
    /** Scrolling back loads people's messages without the events between them. */
    val historyMessagesOnly: Boolean = false,
    /** Closing a conversation keeps its kept history, deletes it, or asks. */
    val closedHistory: ClosedHistory = ClosedHistory.KEEP,
    /** Parting a channel, with /part or /leave, closes its buffer too. */
    val partClosesBuffer: Boolean = false,
    /**
     * The channel list shows a channel's modes apart from its topic, where the server puts them
     * before it ("[+nt] topic", as UnrealIRCd does). Off, it's as sent, as other clients show it.
     */
    val listModesApart: Boolean = false,

    val ircHistoryLimit: Int = 50,
    val ircHistoryCountsAsUnread: Boolean = false,
    /** Log every protocol line to a per-network Raw buffer. Credentials are redacted. */
    val rawLog: Boolean = false,
    val ircHistoryTriggersNotifications: Boolean = false,

    val dccEnabled: Boolean = false,
    val dccSendMode: DccSendMode = DccSendMode.AUTO,
    val dccSecure: Boolean = false,      // SDCC: wrap transfers in TLS
    val dccIncomingPortMin: Int = 5000,
    val dccIncomingPortMax: Int = 5010,
    val dccDownloadFolderUri: String? = null,

    val quitMessage: String = "Heidrun, an accessible IRC client for Android - https://dev.terrible.fail/heidrun",
    val partMessage: String = "Leaving",
    /** Which parts /sysinfo sends and in what order, with {part} placeholders; blank for the usual line. */
    /** For buffers announcing what's playing: how long a track plays before it's announced, so a skipped one isn't. */
    val npAnnounceAfterSec: Int = 30,
    /** And at most once every this many minutes in each buffer. */
    val npAnnounceEveryMin: Int = 3,
    /** System info, in Extras: /sysinfo and the phone's variables send nothing while it's off, as it starts. */
    val sysinfoEnabled: Boolean = false,
    /** The parts /sysinfo sends, each switched on in its own screen; the usual ones to start with. */
    val sysinfoParts: Set<String> = SYSINFO_USUAL,
    /** How /sysinfo writes its values; each as it always was to start with. */
    val sysinfoSizes: SysinfoSizes = SysinfoSizes.GB_1024,
    val sysinfoDecimals: Int = 1,
    val sysinfoAmounts: SysinfoAmounts = SysinfoAmounts.PERCENT,
    val sysinfoUptime: SysinfoUptime = SysinfoUptime.SHORT,
    val sysinfoFahrenheit: Boolean = false,
    val sysinfoSeparator: SysinfoSeparator = SysinfoSeparator.COMMAS,
    /**
     * Server notices, by [ServerNoteKind.key]: those read aloud, those hidden, those with a sound,
     * those notified, and those shown, besides the server buffer, in the buffer you're in or in
     * every buffer of their network (see [ShownWhere]).
     */
    val snoteRead: Set<String> = SNOTE_USUAL_READ,
    val snoteHidden: Set<String> = emptySet(),
    /** Server notices read shortened, "Connect: bob", rather than as the server sent them. */
    val snoteShort: Boolean = false,
    val snoteSound: Set<String> = SNOTE_USUAL_SOUND,
    val snoteNotify: Set<String> = emptySet(),
    val snoteHere: Set<String> = emptySet(),
    val snoteEverywhere: Set<String> = emptySet(),
    /** Where wallops, globops, locops and operwall show besides the server buffer. */
    val wallopsShown: ShownWhere = ShownWhere.SERVER,
    /** Now playing, in Extras: /np, its variables and announcing say nothing while it's off, as it starts. */
    val nowPlayingEnabled: Boolean = false,
    /** What /np sends, with {track} and the other placeholders; blank for the default. */
    val nowPlayingFormat: String = "",
    /**
     * Scripts see messages in encrypted conversations: incoming lines, notices and what's typed.
     * Off in a new install; settings saved before it started off keep it on (see SettingsJson).
     */
    val scriptsReadEncrypted: Boolean = false,
    /** FiSH's ECB mode and Off-the-Record from someone new. */
    val encryption: EncryptionChoices = EncryptionChoices(),
    /** Messages in encrypted conversations are written to chat logs, decrypted. */
    val logEncrypted: Boolean = false,

    val colorizeNicks: Boolean = true,
    /**
     * Show a presence dot in the member list for nicks with no avatar, filling the space
     * their avatar would occupy. Red when away, green otherwise.
     */
    val showNickIcons: Boolean = true,
    /**
     * Answer CTCP VERSION, TIME, PING and the rest. Off means they are shown but never
     * replied to, so a stranger cannot learn the client, the platform or the clock.
     * Off in a new install; settings saved before it started off keep it on (see SettingsJson).
     */
    val ctcpRepliesEnabled: Boolean = false,
    /** Own CTCP VERSION reply; blank for Heidrun's. */
    val ctcpVersionReply: String = "",
    /** Own CTCP USERINFO and FINGER reply; blank for the real name. */
    val ctcpUserinfoReply: String = "",
    /** Switch back to the configured nick after connecting on a fallback. */
    val nickRegainEnabled: Boolean = false,
    /**
     * Custom colour for your own nick, stored as ARGB int (e.g. 0xFF_FF6600.toInt()).
     * Null means "Auto" - let [NickColors.colorForNick] pick a colour from the hash,
     * the same as any other nick.
     */
    val ownNickColorInt: Int? = null,

    val mircColorsEnabled: Boolean = true,
    val ansiColorsEnabled: Boolean = true,
    /**
     * Detect consecutive ASCII/ANSI art lines and render them as a shrunk-to-fit
     * block. Off means every message renders as normal chat text.
     */
    val artDetectionEnabled: Boolean = true,

    val welcomeCompleted: Boolean = false,
    /** Agreed to the terms of use, which sending anything you type needs; asked on the welcome screen or first send. */
    val termsAccepted: Boolean = false,
    /** The setup step after the welcome screen, asking for notifications. */
    val permissionsStepDone: Boolean = false,
    /** The last setup step, saying where to get help. */
    val helpStepDone: Boolean = false,
    /**
     * The setup steps after the welcome screen that are done, from [SetupStep]: Look and feel, then
     * Sounds and speech. One set, not a switch for each, as this class is at about the most
     * arguments the JVM allows its constructor.
     */
    val setupStepsDone: Set<String> = emptySet(),
    val appLanguage: String? = null,
    val portraitNicklistOverlay: Boolean = true,
    // Same intent as nickPaneFracLandscape: start at the narrowest allowed.
    val portraitNickPaneFrac: Float = 0.20f,

    /** Broadcast typing status to others (draft/typing CAP). Off by default for privacy. */
    val sendTypingIndicator: Boolean = false,
    /** Show typing indicators from others. Independent of sendTypingIndicator. */
    val receiveTypingIndicator: Boolean = true,
    /** Send and show read receipts in private messages. Off by default for privacy. */
    val readReceiptsEnabled: Boolean = false,
    /** Show Settings and the network editor as one continuous page instead of by category. */
    val settingsOnePage: Boolean = false,

    /** Show inline image and YouTube thumbnail previews in chat. */
    val imagePreviewsEnabled: Boolean = false,
    /** Fetch draft/metadata-2 avatars for the nicklist and notifications (unproxied networks only). */
    val avatarsEnabled: Boolean = false,
    /** Fetch the icon a network advertises (draft/ICON), to show beside its name (unproxied networks only). */
    val networkIconsEnabled: Boolean = false,
    /** Let .hex scripts load images from the internet. */
    val scriptImagesEnabled: Boolean = false,
    /** When true, only load previews on Wi-Fi to save mobile data. */
    val imagePreviewsWifiOnly: Boolean = true,
    /** Show the title of a linked web page under the message. Off by default. */
    val linkPreviewsEnabled: Boolean = false,

    /** Ask before sending text that would go out as more than [pasteGuardLines] lines. */
    val pasteGuardEnabled: Boolean = true,
    val pasteGuardLines: Int = 5,
    /**
     * Where "Upload as paste" sends text: a Paste site or api.php address, or a service that takes
     * the text as the request body and answers with its link. Blank uses the network's FILEHOST.
     */
    val pasteServiceUrl: String = PasteService.DEFAULT_SERVICE,

    /** Alert when someone on a network's notify list comes online. */
    val notifyListAlerts: Boolean = true,
    /** How many times to alert again for an unread mention or private message; 0 for never. */
    val repeatAlerts: Int = 0,
    /**
     * Heidrun's own Do not disturb ends at this time (epoch ms): 0 when off, [DND_UNTIL_OFF] for
     * until turned off. Kept, so a restart doesn't end it.
     */
    val dndUntilMs: Long = 0L,
    /** Whether the Do not disturb now on set you away; it marks you back when it ends. */
    val dndAwayNow: Boolean = false,
    /** Do not disturb sets you away while it's on, even without /dnd -a. */
    val dndSetAway: Boolean = false,
    /** Private messages get through Do not disturb. */
    val dndAllowPrivate: Boolean = false,
    /** Nicks whose messages get through Do not disturb; their notifications are marked important. */
    val dndAllowNicks: List<String> = emptyList(),

    /** Offer conversations as bubbles (Android 11 and later). */
    val bubblesEnabled: Boolean = true,

    /** Auto-away, and what else Heidrun does while you're away. */
    val away: AwayChoices = AwayChoices(),
    /** Command aliases, name to the command it runs: the defaults to start with, then yours. */
    val commandAliases: Map<String, String> = DEFAULT_ALIASES,
    /** The default aliases already offered, so one someone removed isn't put back. */
    val aliasDefaultsSeen: Set<String> = DEFAULT_ALIASES.keys,
)

/**
 * The aliases Heidrun starts with: the shortcuts IRC clients have long shipped as aliases, which
 * anyone can change or remove with /alias, and bring back with /alias defaults. Real features are
 * built in; these only name another command.
 */
val DEFAULT_ALIASES: Map<String, String> = linkedMapOf(
    "j" to "/join \$*",
    "q" to "/query \$*",
    "w" to "/window \$*",
    "sb" to "/scrollback \$*",
    "win" to "/window \$*",
    "wc" to "/close",
    "n" to "/names \$*",
    "nicks" to "/names \$*",
    "m" to "/msg \$*",
    "leave" to "/part \$*",
    "bye" to "/quit \$*",
    "signoff" to "/quit \$*",
    "umode" to "/mode \$me \$*",
    "wi" to "/whois \$*",
    "wii" to "/whois \$1 \$1",
    "ww" to "/whowas \$*",
    "chat" to "/dcc chat \$*",
    "t" to "/topic \$*",
    "k" to "/kick \$*",
    "ub" to "/unban \$*",
    "c" to "/clear",
    "describe" to "/ctcp \$1 ACTION \$2-",
    "action" to "/ctcp \$1 ACTION \$2-",
    "onotice" to "/notice @\$channel \$*",
    "wallchops" to "/notice @\$channel \$*",
    "hop" to "/halfop \$*",
    "dehop" to "/dehalfop \$*",
    "anick" to "/allserv /nick \$*",
    "aaway" to "/allserv /away \$*",
    "shelp" to "/quote HELP \$*",
    "sv" to "/say Heidrun \$J",
    "eval" to "/hexeval \$*",
)

data class NetConnState(
    val connected: Boolean = false,
    /** The server's CASEMAPPING, so names are compared as it compares them (see [fold]). */
    val caseMapping: String = "rfc1459",
    /** With the default Server type, IRC server, the bouncer found ("ZNC", "soju"), or null. */
    val detectedBouncer: String? = null,
    /** Ergo's always-on as in effect, or null when the server doesn't offer it. */
    val alwaysOn: Boolean? = null,
    /** soju offered soju.im/client-cert, so this phone's certificate can be pinned for login. */
    val sojuClientCert: Boolean = false,
    val connecting: Boolean = false,
    /**
     * The server has welcomed this connection (001). [connected] comes before, with the socket;
     * a connection turned away before the welcome was a failed connect, not one that was up.
     */
    val registered: Boolean = false,
    val status: String = "Disconnected",
    val myNick: String = "me",
    val lagMs: Long? = null,
    /**
     * Server-advertised *list* channel modes (from ISUPPORT CHANMODES group 1).
     * Common: b,e,I,q. Defaults to a permissive set until ISUPPORT arrives.
     */
    val listModes: String = "bqeI",
    /** The channel mode for registered users only: R or r by the server, null where it has none. */
    val registeredOnlyMode: Char? = 'r',
    /** The channel modes other than lists the server has, from CHANMODES; null until it says. */
    val channelModes: String? = null,
    /** Channel prefixes from ISUPPORT CHANTYPES. Until it arrives, every common prefix counts. */
    val chanTypes: String = LIKELY_CHANNEL_PREFIXES,
    /** PREFIX modes and their symbols from ISUPPORT, highest rank first. */
    val prefixModes: String = "qaohv",
    val prefixSymbols: String = "~&@%+",
    /** EXTBAN prefix (e.g. "~", or "" for no prefix); null when unsupported. */
    val extbanPrefix: String? = null,
    /** EXTBAN type letters; null when unsupported. */
    val extbanTypes: String? = null,
    /** draft/account-extban letter; null when unsupported. */
    val accountExtban: String? = null,
    /** True after 381 RPL_YOUREOPER is received for this connection */
    val isIrcOper: Boolean = false,
    /** True when the message-tags or draft/message-reactions cap is negotiated.
     *  Used by ChatScreen to decide whether to offer emoji reactions. */
    val hasReactionSupport: Boolean = false,
    /** True when draft/message-redaction (or the graduated name) is negotiated.
     *  Gates the "Delete message" context-sheet action for own messages. */
    val hasRedactionSupport: Boolean = false,
    /**
     * True from the moment a [IrcEvent.TlsFingerprintChanged] fires until the next successful
     * connection (or until the pin is cleared by the user). Drives the "Reset & re-pin" button
     * in NetworkEditScreen
     */
    val tlsPinMismatch: Boolean = false,
    /** A first connection's certificate fingerprint, waiting to be trusted before anything is sent. */
    val tlsPinFirstSeenFp: String? = null,
    /**
     * The actual fingerprint the server presented at the most recent mismatch, stashed so
     * the edit screen can offer "Trust this server too" without re-deriving it. Cleared on
     * next successful connect alongside [tlsPinMismatch]. Null when no mismatch is active.
     */
    val tlsPinMismatchActualFp: String? = null,
    /**
     * Identities the certificate claimed at the most recent hostname mismatch. Cleared on the
     * next successful connect. Null when no mismatch is active.
     */
    val tlsHostnameMismatchIdentities: List<String>? = null,
    /**
     * soju.im/FILEHOST upload endpoint from ISUPPORT, when the server offers one.
     * Non-null enables the attach button in the chat input row.
     */
    val filehostUrl: String? = null,
    /** ICON / draft/ICON ISUPPORT token: server-supplied icon URL. */
    val networkIconUrl: String? = null,
    /**
     * draft/metadata-2 display-name values, keyed by lowercased nick or channel.
     * Values are sanitised at ingest (see IrcViewModel.sanitizeMetadataValue).
     */
    val displayNames: Map<String, String> = emptyMap(),
    /** draft/metadata-2 avatar URLs, keyed by lowercased nick or channel. */
    val avatarUrls: Map<String, String> = emptyMap(),
    /**
     * draft/metadata-2 `color` values (6 hex digits, no leading #), keyed by
     * lowercased nick. Applied as the nick colour, below a manual own-nick override.
     */
    val nickColors: Map<String, String> = emptyMap(),
    /** draft/metadata-2 `status` text, keyed by lowercased nick. */
    val statuses: Map<String, String> = emptyMap(),
    /**
     * Every metadata key set on our OWN current nick, verbatim (post-sanitise),
     * keyed by lowercased key. Populated from a METADATA * LIST refresh and from
     * live updates for our nick; backs the metadata editor's pre-fill. Bounded to
     * a single target (us), so it cannot grow without limit like a per-nick store.
     */
    val ownMetadata: Map<String, String> = emptyMap(),
    /**
     * Extra text metadata (pronouns / homepage / bio) shown in the nick tap sheet,
     * keyed by lowercased nick then key. A bounded whitelist, so it stays small.
     */
    val extraMetadata: Map<String, Map<String, String>> = emptyMap(),
    /** Our own services account name when identified (RPL_LOGGEDIN / account-notify), else null. */
    val myAccount: String? = null,
    /** draft/account-registration progress for the guided registration dialog. */
    val regState: RegState = RegState(),
    /**
     * Lowercased nicks currently marked away (from away-notify / WHOX), mirrored from
     * the internal nickAwayState map so the member list can dim them reactively.
     */
    val awayNicks: Set<String> = emptySet(),
    /**
     * When each of [awayNicks] went away, in ms by the server's clock. Only those seen to go:
     * someone away before we could see has no time here.
     */
    val awaySince: Map<String, Long> = emptyMap(),
    /**
     * Lowercased nicks known to be bots, from the BOT mode letter in WHO/WHOX flags or
     * a `bot` message tag. Used to badge them in the member list and nick sheet.
     */
    val botNicks: Set<String> = emptySet(),
    /** Lowercased notify-list nicks MONITOR reports online on this connection. */
    val watchOnline: Set<String> = emptySet(),
    /** Lowercased notify-list nicks MONITOR reports offline on this connection. */
    val watchOffline: Set<String> = emptySet(),
    /** False once registered on a server that does not offer MONITOR. Null until known. */
    val monitorSupported: Boolean? = null,
)

/** A highlight kept for the Mentions view. */
data class MentionEntry(
    val netId: String,
    val bufferKey: String,
    val from: String,
    val text: String,
    val timeMs: Long,
    /** Server msgid, when the message had one. */
    val msgId: String? = null,
)

/** A link kept for the Links list: what, who, where and when, and the line it came in. */
data class LinkEntry(
    val netId: String,
    val bufferKey: String,
    val from: String,
    val url: String,
    val text: String,
    val timeMs: Long,
    /** Server msgid, when the message had one. */
    val msgId: String? = null,
)

/** Text held by the paste guard until the user decides how to send it. */
data class PasteGuardRequest(
    val bufferKey: String,
    val text: String,
    /** How many lines it would go out as. */
    val lines: Int,
    /** Estimated time to send every line under flood pacing. */
    val waitMs: Long,
    /** Sent as one multiline message, which other modern clients show as a block. */
    val batched: Boolean,
    /** An upload service is available for this network. */
    val canUpload: Boolean,
    /** Where Upload would send the text, by its host name, such as pastebin.cloud; null when it can't. */
    val uploadSite: String? = null,
    /** Setting a paste service would make uploading possible: none is set and the network is not proxied. */
    val suggestPasteService: Boolean = false,
    /** An upload is running. */
    val uploading: Boolean = false,
    /** Set when the text is a reply to a message. */
    val reply: PasteReply? = null,
)

/** The message a held reply answers. */
data class PasteReply(val from: String, val originalText: String, val msgId: String?)

/** Something shared from another app, waiting for the user to pick where it goes. */
data class PendingShare(
    val text: String? = null,
    /** content:// URIs of shared files. */
    val uris: List<String> = emptyList(),
    val mimeType: String? = null,
)

/** Phase of a draft/account-registration flow, for the registration dialog. */
enum class RegPhase { IDLE, VERIFY_REQUIRED, SUCCESS, FAILED }

/** Structured snapshot of a draft/account-registration exchange. */
data class RegState(
    val phase: RegPhase = RegPhase.IDLE,
    val account: String? = null,
    val message: String? = null,
)

data class BanEntry(
    val mask: String,
    val setBy: String? = null,
    val setAtMs: Long? = null
)

/**
 * One upstream network reported by a bouncer (soju.im/bouncer-networks, or a row of ZNC's
 * ListNetworks), as opposed to a configured [NetworkProfile]. [id] is the bouncer's stable netid.
 */
data class BouncerUpstreamInfo(
    val id: String,
    /** Attributes as last reported, keyed by lower-cased name. */
    val attrs: Map<String, String> = emptyMap(),
    /** Epoch-ms of the most recent BOUNCER NETWORK update for this upstream. */
    val lastSeenMs: Long = 0L,
) {
    val name: String? get() = attrs["name"]
    val host: String? get() = attrs["host"]
    /** ZNC's: the name of the server it's connected to, which it gives instead of an address. */
    val server: String? get() = attrs["server"]
    /** "connected", "connecting" or "disconnected", or null when unknown or cleared. */
    val state: String? get() = attrs["state"]
    val port: Int? get() = attrs["port"]?.toIntOrNull()
    /** Null when the bouncer didn't say. */
    val tls: Boolean? get() = when (attrs["tls"]) { "1" -> true; "0" -> false; else -> null }
    val nickname: String? get() = attrs["nickname"]
    val username: String? get() = attrs["username"]
    val realname: String? get() = attrs["realname"]
    /** Why the bouncer's last connection to this network failed, if it did. */
    val error: String? get() = attrs["error"]
}

/** A soju upstream network as edited in the add and edit dialog. Blank fields are left unset. */
data class BouncerNetworkDraft(
    val name: String = "",
    val host: String = "",
    val port: String = "",
    val tls: Boolean = true,
    val nickname: String = "",
    val username: String = "",
    val realname: String = "",
    /** The upstream server password. soju never reports it, so blank keeps the current one. */
    val pass: String = "",
)

/**
 * State for the /find search overlay in ChatScreen.
 * [query] is the search term, [matchIds] are UiMessage.id values of all matches
 * in chronological order, [currentIndex] is which one is focused (0 = oldest).
 * [bufferKey] ties the overlay to the buffer where /find was invoked.
 */
data class FindOverlay(
    val query: String,
    val matchIds: List<Long>,
    val currentIndex: Int = matchIds.lastIndex.coerceAtLeast(0),
    val bufferKey: String,
)

/** Where a log search looks. */
enum class LogSearchScope { BUFFER, NETWORK, ALL }

/** The log search in progress or last finished. */
data class LogSearchState(
    val running: Boolean = false,
    val query: String = "",
    val hits: List<LogSearchHit> = emptyList(),
    /** More matched than [hits] holds; only the newest are kept. */
    val truncated: Boolean = false,
    /** A search has finished for [query]. */
    val searched: Boolean = false,
    /** The bouncer's history (soju.im/search) is still being searched. */
    val serverRunning: Boolean = false,
    /** Conversations whose bouncer history was searched and answered. */
    val serverSearched: Int = 0,
)

/** A settings page for the settings screen to open, by its category's name, and the row to go to on it. */
data class SettingsRequest(val page: String, val key: String? = null)

data class UiState(
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val status: String = "Disconnected",
    val myNick: String = "me",

    val screen: AppScreen = AppScreen.NETWORKS,

    /** Stable anchor for scrolling to a notified message. Set by handleIntent() when the user
     *  taps a highlight/PM notification. Format: "msgid:<ircId>" or "ts:<sec>|<nick>|<text>". */
    val pendingHighlightAnchor: String? = null,
    /** Text shared from another app via ACTION_SEND. ChatScreen pre-fills the input with this
     *  and clears it once consumed. */
    val pendingShareText: String? = null,
    /** The buffer [pendingShareText] must go to, or null for whichever is open. */
    val pendingShareTarget: String? = null,
    /** A share from another app with no target yet; the chooser is shown while set. */
    val pendingShare: PendingShare? = null,
    /**
     * Files shared straight to a conversation shortcut, waiting for the user to agree to upload
     * them: the conversation's buffer key and the share.
     */
    val pendingShareConfirm: Pair<String, PendingShare>? = null,
    /** Highlights for the Mentions view, newest last. */
    val mentions: List<MentionEntry> = emptyList(),
    /** Links posted this session, oldest first, when collecting links is on. */
    val links: List<LinkEntry> = emptyList(),
    /** What the Links list is filtered by: a buffer, nick or part of a link. */
    val linksFilter: String = "",
    /** Highlights since the Mentions view was last opened. */
    val unseenMentions: Int = 0,
    /** Text held by the paste guard, or null. */
    val pasteGuard: PasteGuardRequest? = null,
    /** Epoch-ms when pendingHighlightAnchor was last set; used to time-out the scroll attempt. */
    val pendingHighlightSetAtMs: Long = 0L,
    /** The buffer key that pendingHighlightAnchor belongs to. */
    val pendingHighlightBufferKey: String? = null,

    /** Non-null while the /find overlay is open. */
    val findOverlay: FindOverlay? = null,

    val connections: Map<String, NetConnState> = emptyMap(),
    val buffers: Map<String, UiBuffer> = emptyMap(),
    val selectedBuffer: String = "",
    val nicklists: Map<String, List<String>> = emptyMap(),

    // Channel metadata
    val banlists: Map<String, List<BanEntry>> = emptyMap(),
    val banlistLoading: Map<String, Boolean> = emptyMap(),

    // Channel mode lists (common across ircu/unrealircd/nefarious/inspircd)
    val quietlists: Map<String, List<BanEntry>> = emptyMap(),
    val quietlistLoading: Map<String, Boolean> = emptyMap(),
    val exceptlists: Map<String, List<BanEntry>> = emptyMap(),
    val exceptlistLoading: Map<String, Boolean> = emptyMap(),
    val invexlists: Map<String, List<BanEntry>> = emptyMap(),
    val invexlistLoading: Map<String, Boolean> = emptyMap(),

    val showBufferList: Boolean = true,
    val showNickList: Boolean = false,
    /** A close asking what to do with the conversation's kept history. */
    val closeAsk: CloseAsk? = null,
    /** A page a command asked Settings to open, until it has. */
    val settingsRequest: SettingsRequest? = null,
    val channelsOnly: Boolean = false,

    // /LIST UI (active network only)
    val listInProgress: Boolean = false,
    /** RPL_TRYAGAIN notice for the channel list (e.g. SECURELIST cooldown), else null. */
    val listTryAgainMessage: String? = null,
    val channelDirectory: List<ChannelListEntry> = emptyList(),
    val listFilter: String = "",
    /** Sort order for the channel list: "size_desc", "size_asc", "name_asc", "name_desc". */
    val listSort: String = "size_desc",
    /**
     * True when the active network advertises ELIST=...U, i.e. it can filter LIST by user
     * count server-side ("LIST >N"). When true the channel-list min/max user fields are sent
     * to the server on refresh (smaller, faster result that avoids the slow-reader cutoff on
     * huge networks); when false they only filter the already-received list client-side.
     */
    val listElistUserFilter: Boolean = false,

    val collapsedNetworkIds: Set<String> = emptySet(),
    val settings: UiSettings = UiSettings(),
    /** Per-buffer settings, keyed by [fail.terrible.dev.heidrun.data.ChannelPrefsCodec.keyFor]. */
    val channelPrefs: Map<String, fail.terrible.dev.heidrun.data.ChannelPrefs> = emptyMap(),
    // Prevents a one-frame default-value flicker before DataStore loads.
    val settingsLoaded: Boolean = false,
    val networks: List<NetworkProfile> = emptyList(),
    val activeNetworkId: String? = null,
    val editingNetwork: NetworkProfile? = null,

    val networkEditError: String? = null,

    /**
     * Upstream networks reported by each bouncer connection, keyed by our network id and then the
     * bouncer's netid. Kept in sync with BOUNCER NETWORK and cleared when the connection drops.
     */
    val bouncerNetworks: Map<String, Map<String, BouncerUpstreamInfo>> = emptyMap(),
    /** By bouncer profile, the names (lowercased) of the soju networks BouncerServ says are turned off. */
    val sojuNetworksOff: Map<String, Set<String>> = emptyMap(),
    /** ZNC modules Heidrun would load, each waiting for the user to agree; the first is shown. */
    val zncLoadPrompts: List<ZncLoadPrompt> = emptyList(),

    val plaintextWarningNetworkId: String? = null,
    /** Non-null when a connect attempt was blocked because ACCESS_LOCAL_NETWORK is not granted (API 37+). */
    val localNetworkWarningNetworkId: String? = null,
    /** A DCC offer from a peer on the local network was accepted without ACCESS_LOCAL_NETWORK: ask for it. */
    val dccLanPermissionAsk: Boolean = false,
    /** The question about an IRC link from another app, shown while it waits for an answer. */
    val ircLinkPrompt: String? = null,
    /** Invites asking whether to join, with Ask to join on: the first is shown. */
    val invitePrompts: List<InvitePrompt> = emptyList(),
    /** NickServ asking you to identify, on networks with no login set: the first is shown. */
    val identifyPrompts: List<IdentifyPrompt> = emptyList(),
    /** The terms of use, shown to agree to before sending, or just to read. */
    val termsPrompt: TermsPrompt? = null,
    /** Someone, or a message of theirs, being reported. */
    val reportTarget: ReportTarget? = null,

    val dccOffers: List<DccOffer> = emptyList(),
    val dccChatOffers: List<DccChatOffer> = emptyList(),
    val dccTransfers: List<DccTransferState> = emptyList(),

    val backupMessage: String? = null,
    /** True when [backupMessage] reports a failed backup or restore. */
    val backupIsError: Boolean = false,
    /** The backup being restored while its passwords' passphrase is asked for. */
    val restorePassphraseUri: String? = null,
    /** The passphrase last given for [restorePassphraseUri] was wrong. */
    val restorePassphraseWrong: Boolean = false,

    /**
     * Transient toast/feedback after a bouncer-network discover-and-clone import attempt.
     * Set by [IrcViewModel.cloneBouncerNetwork] / [IrcViewModel.refreshBouncerNetworks];
     * cleared by the screen via [IrcViewModel.clearBouncerCloneMessage] once shown.
     */
    val bouncerCloneMessage: String? = null,

    /**
     * True when the saved log folder has become unreadable (SecurityException), so log I/O for it
     * is skipped and Settings shows a re-pick warning. Usually a backup restored on a fresh
     * install, since SAF grants don't survive a reinstall.
     */
    val logFolderUnreadable: Boolean = false,

    /**
     * Incremented whenever an E2E key changes, so the chat screen can re-derive the buffer's
     * encryption state without keys ever entering UI state.
     */
    val e2eKeyVersion: Int = 0,
)

/**
 * Asking before loading ZNC's [module], push or controlpanel, on [netId]'s ZNC: nothing is loaded
 * on a server without the user's say. [forAccount]: push for the whole ZNC account.
 */
data class ZncLoadPrompt(val netId: String, val module: String, val forAccount: Boolean = false, val id: Long = nextZncLoadPromptId())

private val zncLoadPromptIds = java.util.concurrent.atomic.AtomicLong()
private fun nextZncLoadPromptId(): Long = zncLoadPromptIds.incrementAndGet()

/**
 * The settings keys of [netId]'s pinned buffers that are open, in their order: the pins the list
 * shows. A pin kept for a buffer that's closed, or one soju shares that was never opened here,
 * isn't among them, so moving a pin never swaps it with one that can't be seen.
 */
fun UiState.openPins(netId: String): List<String> {
    val prefix = fail.terrible.dev.heidrun.data.ChannelPrefsCodec.keyFor("$netId::")
    val open = buffers.keys.mapTo(HashSet()) { fail.terrible.dev.heidrun.data.ChannelPrefsCodec.keyFor(it) }
    return channelPrefs.filter { (k, p) -> p.pinned && k.startsWith(prefix) && k in open }
        .entries.sortedWith(compareBy({ it.value.pinOrder }, { it.key })).map { it.key }
}

/** [name] as this network's server compares names: `[` and `{` alike under rfc1459, and so on. */
fun NetConnState.fold(name: String): String = ircCasefold(name, caseMapping)

/** Whether MONITOR says [nick] is online (true) or offline (false), or null when it hasn't said. */
fun NetConnState.watchStatus(nick: String): Boolean? = when (fold(nick)) {
    in watchOnline -> true
    in watchOffline -> false
    else -> null
}

/** The key of buffer [name] on network [netId], as buffers, prefs and notifications are kept by. */
fun bufferKey(netId: String, name: String): String = "$netId::$name"

/** The name of each network's server buffer, where its status and server text go. */
const val SERVER_BUFFER = "*server*"

/** The key of [netId]'s server buffer. */
fun serverKey(netId: String): String = bufferKey(netId, SERVER_BUFFER)

/** Channel types until the server's ISUPPORT says, as the protocol has them: # and &. */
const val DEFAULT_CHANTYPES = "#&"

/** Every channel type in use, for guessing at a name with no server to ask, as in a notification. */
const val LIKELY_CHANNEL_PREFIXES = "#&!+"

/** The mode prefixes a member list puts before a nick: owner, admin, op, half-op, voice. */
const val NICK_PREFIXES = "~&@%+"

/** This nick without the member-list prefixes before it: "@alice" as "alice". */
fun String.withoutNickPrefix(): String = trimStart(*NICK_PREFIXES.toCharArray())

/** [key] as its network id and buffer name; "unknown" stands for a key with no network. */
fun splitBufferKey(key: String): Pair<String, String> {
    val idx = key.indexOf("::")
    return if (idx <= 0) ("unknown" to key) else (key.take(idx) to key.drop(idx + 2))
}

/**
 * The icon [netId]'s server advertises (ICON or draft/ICON), to fetch: only with Show network icons on,
 * over https, and on a network without a proxy, as fetching it goes around one. Null otherwise.
 */
/**
 * The hosts of your networks' servers, in lower case, for [RemoteBitmaps.ownHosts]. Where a server
 * keeps uploads (FILEHOST) is the server's to say, so it's only yours on one of these hosts.
 */
fun UiState.ownServerHosts(): Set<String> =
    networks.map { it.host.trim().trim('[', ']').lowercase() }.filter { it.isNotEmpty() }.toSet()

fun UiState.networkIconFor(netId: String): String? {
    if (!settings.networkIconsEnabled) return null
    // A {size} template is filled in with a size, as a literal {size} may not be served.
    val url = connections[netId]?.networkIconUrl?.replace("{size}", "64") ?: return null
    if (!url.startsWith("https://")) return null
    val unproxied = networks.firstOrNull { it.id == netId }?.proxyType == fail.terrible.dev.heidrun.connection.ProxyType.NONE
    return if (unproxied) url else null
}
