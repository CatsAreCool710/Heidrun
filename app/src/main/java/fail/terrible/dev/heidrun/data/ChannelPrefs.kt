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

package fail.terrible.dev.heidrun.data

import fail.terrible.dev.heidrun.UiSettings
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Which channel events are left out of chat, and whether the smart filter is on. */
data class EventPrefs(
    val hideJoins: Boolean = false,
    val hideParts: Boolean = false,
    val hideQuits: Boolean = false,
    val hideNickChanges: Boolean = false,
    val hideTopicChanges: Boolean = false,
    val hideKicks: Boolean = false,
    val hideModeChanges: Boolean = false,
    /** Joins, parts, quits and nick changes show only for people who spoke recently. */
    val smartFilter: Boolean = false,
)

/** What a conversation reads aloud, overriding the app-wide Read messages aloud. */
enum class ChannelSpeech { ALL, MENTIONS, OFF }

/** Settings for one channel or query that apply on top of the app-wide ones. */
data class ChannelPrefs(
    /** No notifications from this buffer. Unread counts and highlight colours still show. */
    val muted: Boolean = false,
    /** Words that highlight here, in addition to the app-wide ones. */
    val highlightWords: List<String> = emptyList(),
    /** Event visibility for this channel, or null to follow the app-wide setting. */
    val events: EventPrefs? = null,
    /**
     * soju had this buffer muted (soju.im/muted) when the two last agreed. Tells which side
     * changed while they were apart: a server value that differs from it was changed by
     * another client, a local one by this device.
     */
    val syncedMute: Boolean = false,
    /** Notifications are silenced until this time (epoch ms), as from "Mute for 1 hour"; 0 when not. */
    val mutedUntilMs: Long = 0L,
    /** What this conversation reads aloud, or null to follow the app-wide setting. */
    val speech: ChannelSpeech? = null,
    /** When someone starts typing here, or null to follow the app-wide setting (private conversations only). */
    val typing: fail.terrible.dev.heidrun.TypingAlert? = null,
    /** Shown first among its network's conversations, after the server buffer. */
    val pinned: Boolean = false,
    /** soju had this buffer pinned (soju.im/pinned) when the two last agreed, as [syncedMute] is for mutes. */
    val syncedPin: Boolean = false,
    /** Where it comes among its network's pins, lowest first; kept here only, as soju has no order. */
    val pinOrder: Int = 0,
    /** Every message here notifies, not only mentions, unless the conversation is muted. */
    val notifyAll: Boolean = false,
    /** Say here what's playing when the track changes, as /np would. */
    val announceNowPlaying: Boolean = false,
    /** Told as you go away with /away and come back (channels only). */
    val tellAway: Boolean = false,
    /** Keep this conversation's history whatever Keep history says (true), never (false), or as it says (null). */
    val history: Boolean? = null,
    /** Log this conversation whatever Keep text logs says (true), never (false), or as it says (null). */
    val log: Boolean? = null,
    /**
     * When this private conversation was closed, as the server's time of its last line (epoch
     * ms), or 0. A bouncer's list of conversations with history brings it back only for a line
     * newer than that, so closing it stays closed until someone writes again.
     */
    val closedAtMs: Long = 0L,
    /** Patterns, as /filter has them, that hide others' messages here unless they mention you (channels only). */
    val lineFilters: List<String> = emptyList(),
) {
    val isDefault: Boolean get() = !muted && highlightWords.isEmpty() && events == null && !syncedMute && mutedUntilMs <= 0L && speech == null && typing == null &&
        !pinned && !syncedPin && !notifyAll && !announceNowPlaying && !tellAway && history == null && log == null && closedAtMs <= 0L && lineFilters.isEmpty()

    /** True when notifications from this buffer are silenced at [nowMs]. */
    fun isMutedAt(nowMs: Long): Boolean = muted || mutedUntilMs > nowMs
}

fun UiSettings.eventPrefs(): EventPrefs = EventPrefs(
    hideJoins = hideJoins,
    hideParts = hideParts,
    hideQuits = hideQuits,
    hideNickChanges = hideNickChanges,
    hideTopicChanges = hideTopicChanges,
    hideKicks = hideKicks,
    hideModeChanges = hideModeChanges,
    smartFilter = smartFilter,
)

fun UiSettings.withEventPrefs(p: EventPrefs): UiSettings = copy(
    hideJoins = p.hideJoins,
    hideParts = p.hideParts,
    hideQuits = p.hideQuits,
    hideNickChanges = p.hideNickChanges,
    hideTopicChanges = p.hideTopicChanges,
    hideKicks = p.hideKicks,
    hideModeChanges = p.hideModeChanges,
    smartFilter = p.smartFilter,
)

object ChannelPrefsCodec {

    /** The key a buffer's settings are stored under: its buffer key, lowercased. */
    fun keyFor(bufferKey: String): String = bufferKey.lowercase(Locale.ROOT)

    fun encode(all: Map<String, ChannelPrefs>): String {
        val root = JSONObject()
        val now = System.currentTimeMillis()
        for ((key, stored) in all) {
            // A timed mute that has ended is not kept.
            val p = if (stored.mutedUntilMs in 1..now) stored.copy(mutedUntilMs = 0L) else stored
            if (p.isDefault) continue
            val o = JSONObject()
            if (p.muted) o.put("muted", true)
            if (p.syncedMute) o.put("syncedMute", true)
            if (p.pinned) o.put("pinned", true)
            if (p.pinned && p.pinOrder != 0) o.put("pinOrder", p.pinOrder)
            if (p.syncedPin) o.put("syncedPin", true)
            if (p.notifyAll) o.put("notifyAll", true)
            if (p.announceNowPlaying) o.put("announceNowPlaying", true)
            if (p.tellAway) o.put("tellAway", true)
            p.history?.let { o.put("history", it) }
            p.log?.let { o.put("log", it) }
            if (p.mutedUntilMs > 0L) o.put("mutedUntilMs", p.mutedUntilMs)
            if (p.closedAtMs > 0L) o.put("closedAtMs", p.closedAtMs)
            p.speech?.let { o.put("speech", it.name) }
            p.typing?.let { o.put("typing", it.name) }
            if (p.highlightWords.isNotEmpty()) o.put("highlightWords", JSONArray(p.highlightWords))
            if (p.lineFilters.isNotEmpty()) o.put("lineFilters", JSONArray(p.lineFilters))
            p.events?.let { e ->
                o.put("events", JSONObject().apply {
                    put("hideJoins", e.hideJoins)
                    put("hideParts", e.hideParts)
                    put("hideQuits", e.hideQuits)
                    put("hideNickChanges", e.hideNickChanges)
                    put("hideTopicChanges", e.hideTopicChanges)
                    put("hideKicks", e.hideKicks)
                    put("hideModeChanges", e.hideModeChanges)
                    put("smartFilter", e.smartFilter)
                })
            }
            root.put(key, o)
        }
        return root.toString()
    }

    fun decode(json: String?): Map<String, ChannelPrefs> {
        if (json.isNullOrBlank()) return emptyMap()
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyMap()
        val out = HashMap<String, ChannelPrefs>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val o = root.optJSONObject(key) ?: continue
            fun strings(name: String) = o.optJSONArray(name)?.let { arr ->
                (0 until arr.length()).mapNotNull { i -> arr.optString(i).trim().takeIf { it.isNotEmpty() } }
            }.orEmpty()
            val events = o.optJSONObject("events")?.let { e ->
                EventPrefs(
                    hideJoins = e.optBoolean("hideJoins", false),
                    hideParts = e.optBoolean("hideParts", false),
                    hideQuits = e.optBoolean("hideQuits", false),
                    hideNickChanges = e.optBoolean("hideNickChanges", false),
                    hideTopicChanges = e.optBoolean("hideTopicChanges", false),
                    hideKicks = e.optBoolean("hideKicks", false),
                    hideModeChanges = e.optBoolean("hideModeChanges", false),
                    smartFilter = e.optBoolean("smartFilter", false),
                )
            }
            val p = ChannelPrefs(
                muted = o.optBoolean("muted", false),
                highlightWords = strings("highlightWords"),
                lineFilters = strings("lineFilters"),
                events = events,
                syncedMute = o.optBoolean("syncedMute", false),
                pinned = o.optBoolean("pinned", false),
                pinOrder = o.optInt("pinOrder", 0),
                syncedPin = o.optBoolean("syncedPin", false),
                notifyAll = o.optBoolean("notifyAll", false),
                announceNowPlaying = o.optBoolean("announceNowPlaying", false),
                tellAway = o.optBoolean("tellAway", false),
                history = if (o.has("history")) o.optBoolean("history") else null,
                log = if (o.has("log")) o.optBoolean("log") else null,
                mutedUntilMs = o.optLong("mutedUntilMs", 0L),
                closedAtMs = o.optLong("closedAtMs", 0L),
                speech = o.optString("speech", "").takeIf { it.isNotBlank() }
                    ?.let { runCatching { ChannelSpeech.valueOf(it) }.getOrNull() },
                typing = o.optString("typing", "").takeIf { it.isNotBlank() }
                    ?.let { runCatching { fail.terrible.dev.heidrun.TypingAlert.valueOf(it) }.getOrNull() },
            )
            if (!p.isDefault) out[keyFor(key)] = p
        }
        return out
    }
}
