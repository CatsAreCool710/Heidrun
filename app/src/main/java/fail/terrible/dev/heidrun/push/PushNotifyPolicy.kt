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

import android.content.Context
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.VibrateIntensity
import fail.terrible.dev.heidrun.data.ChannelPrefs
import fail.terrible.dev.heidrun.data.ChannelPrefsCodec
import fail.terrible.dev.heidrun.data.IgnoreRules
import fail.terrible.dev.heidrun.data.IgnoreType
import fail.terrible.dev.heidrun.data.NetworkProfile
import fail.terrible.dev.heidrun.data.NotifyMasks
import org.json.JSONArray
import org.json.JSONObject

/**
 * The notification settings for pushed messages, mirrored into SharedPreferences so the push service can read them.
 */
object PushNotifyPolicy {

    private const val PREFS = "heidrun_push_policy"
    private const val KEY_ENABLED = "notifications_enabled"
    private const val KEY_HIGHLIGHTS = "notify_highlights"
    private const val KEY_PMS = "notify_pms"
    private const val KEY_SOUND = "play_sound"
    private const val KEY_VIBRATE = "vibrate"
    private const val KEY_INTENSITY = "vibrate_intensity"
    private const val KEY_MASKS = "mute_masks"
    private const val KEY_MUTED_BUFFERS = "muted_buffers"
    private const val KEY_MUTED_UNTIL = "muted_until"
    private const val KEY_BUBBLES = "bubbles"
    private const val KEY_BG_STREAM = "background_stream"
    private const val KEY_DND_UNTIL = "dnd_until"
    private const val KEY_ZNC_TEXT = "znc_text"
    private const val KEY_DND_PRIVATE = "dnd_private"
    private const val KEY_DND_NICKS = "dnd_nicks"
    private const val KEY_IGNORES = "ignores"
    private const val KEY_SOUND_GATE = "sound_gate"
    private const val KEY_LINE_FILTERS = "line_filters"

    /**
     * The gate a pushed message passes through, with the highlight-ignore masks of every
     * configured network keyed by network id.
     */
    data class Policy(
        val notificationsEnabled: Boolean,
        val notifyHighlights: Boolean,
        val notifyPrivateMessages: Boolean,
        val playSound: Boolean,
        val vibrate: Boolean,
        val vibrateIntensity: VibrateIntensity,
        val muteMasks: Map<String, List<String>>,
        /** Muted buffers, as [ChannelPrefsCodec.keyFor] keys. */
        val mutedBuffers: Set<String> = emptySet(),
        /** Buffers muted for a while, with the time (epoch ms) each mute ends. */
        val mutedUntil: Map<String, Long> = emptyMap(),
        /** Heidrun's Do not disturb, as UiSettings has it. */
        val dndUntilMs: Long = 0L,
        val dndAllowPrivate: Boolean = false,
        val dndAllowNicks: Set<String> = emptySet(),
        /** Show a ZNC push's message text, when it carries one; see UiSettings.zncPushText. */
        val zncPushText: Boolean = false,
        /** Each network's ignore list, by network id: each entry with what it drops. */
        val ignores: Map<String, Map<String, Set<IgnoreType>>> = emptyMap(),
        /** How sounds are spaced out, for the sound gate when a push comes with Heidrun not running. */
        val soundGate: fail.terrible.dev.heidrun.SoundGateSettings = fail.terrible.dev.heidrun.SoundGateSettings(),
        /** Channels' own filters, and what counts as a mention, which they never hide. */
        val lineFilters: LineFilters = LineFilters(),
    ) {
        /**
         * True when [nick] is on [netId]'s ignore list for [type], as the connection drops what
         * they send. A push carries no host, so a host mask matches only as `nick!*@*` would.
         * An empty [netId] applies every network's list.
         */
        fun ignores(netId: String, nick: String?, type: IgnoreType): Boolean {
            val lists = if (netId.isBlank()) ignores.values else listOfNotNull(ignores[netId])
            return lists.any { list ->
                IgnoreRules.ignores(list.keys.toList(), list, nick, null, type) { it.lowercase(java.util.Locale.ROOT) }
            }
        }

        /** Whether Do not disturb keeps a message from [from] quiet: posted, without sound or vibration. */
        fun dndHolds(from: String?, isPrivate: Boolean, nowMs: Long = System.currentTimeMillis()): Boolean =
            fail.terrible.dev.heidrun.dndOn(dndUntilMs, nowMs) &&
                !fail.terrible.dev.heidrun.dndLetsThrough(dndAllowPrivate, dndAllowNicks, from, isPrivate)

        /**
         * True when [nick] is muted for [netId]. An empty [netId] (push not attributable to a
         * network) applies every network's masks.
         */
        fun mutesNick(netId: String, nick: String?): Boolean {
            val masks = if (netId.isBlank()) muteMasks.values.flatten() else muteMasks[netId].orEmpty()
            return NotifyMasks.mutesNick(masks, nick)
        }

        /**
         * True when [text], someone's message in the channel [buffer] on [netId], is hidden by the
         * channel's own filter: it matches, and has none of your nicks or highlight words. An empty
         * [netId] matches the channel's name, and your nicks, on any network.
         */
        fun hidesLine(netId: String, buffer: String, text: String): Boolean {
            if (buffer.isBlank()) return false
            val here = if (netId.isNotBlank()) {
                listOfNotNull(lineFilters.channels[ChannelPrefsCodec.keyFor(fail.terrible.dev.heidrun.bufferKey(netId, buffer))])
            } else {
                val suffix = ChannelPrefsCodec.keyFor("::$buffer")
                lineFilters.channels.filterKeys { it.endsWith(suffix) }.values.toList()
            }
            if (here.none { fail.terrible.dev.heidrun.lineFiltered(it.patterns, text) }) return false
            val nicks = if (netId.isNotBlank()) lineFilters.nicks[netId].orEmpty() else lineFilters.nicks.values.flatten()
            // The server's own case mapping isn't known here; this one folds the most.
            fun fold(s: String) = fail.terrible.dev.heidrun.ircCasefold(s, "rfc1459")
            val plain = fold(fail.terrible.dev.heidrun.stripIrcFormatting(text))
            return (nicks + lineFilters.words + here.flatMap { it.words }).none { fail.terrible.dev.heidrun.hasWholeWord(plain, fold(it.trim())) }
        }

        /**
         * True when [buffer] is muted on [netId]. An empty [netId] matches the buffer name on
         * any network.
         */
        fun mutesBuffer(netId: String, buffer: String, nowMs: Long = System.currentTimeMillis()): Boolean {
            if (buffer.isBlank()) return false
            val muted = mutedBuffers + mutedUntil.filterValues { it > nowMs }.keys
            if (muted.isEmpty()) return false
            if (netId.isNotBlank()) return ChannelPrefsCodec.keyFor(fail.terrible.dev.heidrun.bufferKey(netId, buffer)) in muted
            val suffix = ChannelPrefsCodec.keyFor("::$buffer")
            return muted.any { it.endsWith(suffix) }
        }
    }

    /** A channel's own filter: its patterns, and the channel's own highlight words. */
    data class ChannelFilter(val patterns: List<String>, val words: List<String>)

    /**
     * The channels with filters of their own, by [ChannelPrefsCodec.keyFor] key, with your nicks
     * by network id, none when they don't highlight, and the highlight words for every channel.
     */
    data class LineFilters(
        val channels: Map<String, ChannelFilter> = emptyMap(),
        val nicks: Map<String, List<String>> = emptyMap(),
        val words: List<String> = emptyList(),
    )

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Mirror the alert-gating fields of [settings] and [networks] for the push service. [nicks]:
     * the nick in use on each connected network, by its id, which can differ from its settings'.
     */
    fun store(
        ctx: Context,
        settings: UiSettings,
        networks: List<NetworkProfile>,
        channelPrefs: Map<String, ChannelPrefs> = emptyMap(),
        nicks: Map<String, String> = emptyMap(),
    ) {
        val masks = JSONObject()
        val ignores = JSONObject()
        for (net in networks) {
            val list = net.highlightIgnoreMasks.filter { it.isNotBlank() }
            if (list.isNotEmpty()) masks.put(net.id, JSONArray(list))
            // Each entry with its types, as the connection reads them.
            val ignored = JSONObject()
            for (m in net.ignoredNicks.filter { it.isNotBlank() }) {
                ignored.put(m, JSONArray(IgnoreRules.typesFor(net.ignoreLevels, m).map { it.name }))
            }
            if (ignored.length() > 0) ignores.put(net.id, ignored)
        }
        prefs(ctx).edit()
            .putBoolean(KEY_ENABLED, settings.notificationsEnabled)
            .putBoolean(KEY_HIGHLIGHTS, settings.notifyOnHighlights)
            .putBoolean(KEY_PMS, settings.notifyOnPrivateMessages)
            .putBoolean(KEY_BUBBLES, settings.bubblesEnabled)
            .putString(
                KEY_BG_STREAM,
                // The app's own channel, unless that's the notification one, which is Android's anyway.
                if (settings.backgroundSoundRoute == fail.terrible.dev.heidrun.BackgroundSoundRoute.SAME_AS_APP &&
                    settings.appSoundStream != fail.terrible.dev.heidrun.AppSoundStream.NOTIFICATION
                ) settings.appSoundStream.name else "",
            )
            .putBoolean(KEY_SOUND, settings.playSoundOnHighlight)
            .putBoolean(KEY_VIBRATE, settings.vibrateOnHighlight)
            .putLong(KEY_DND_UNTIL, settings.dndUntilMs)
            .putBoolean(KEY_ZNC_TEXT, settings.zncPushText)
            .putBoolean(KEY_DND_PRIVATE, settings.dndAllowPrivate)
            .putStringSet(KEY_DND_NICKS, settings.dndAllowNicks.toSet())
            .putString(KEY_INTENSITY, settings.vibrateIntensity.name)
            .putString(KEY_MASKS, masks.toString())
            .putString(KEY_IGNORES, ignores.toString())
            .putString(KEY_SOUND_GATE, encodeSoundGate(settings.sounds.gate))
            .putString(KEY_LINE_FILTERS, encodeLineFilters(settings, networks, channelPrefs, nicks))
            .putStringSet(KEY_MUTED_BUFFERS, channelPrefs.filterValues { it.muted }.keys.toSet())
            .putString(KEY_MUTED_UNTIL, encodeMutedUntil(
                channelPrefs.filterValues { it.mutedUntilMs > System.currentTimeMillis() }.mapValues { it.value.mutedUntilMs }
            ))
            .apply()
    }

    /** Whether conversation notifications may offer a bubble. */
    fun bubblesEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_BUBBLES, true)

    /**
     * The channel mention, highlight word and private message notifications sound on while
     * Heidrun isn't open, or null to leave them to Android; see UiSettings.backgroundSoundRoute.
     */
    fun backgroundStream(ctx: Context): fail.terrible.dev.heidrun.AppSoundStream? =
        prefs(ctx).getString(KEY_BG_STREAM, null)?.takeIf { it.isNotBlank() }
            ?.let { runCatching { fail.terrible.dev.heidrun.AppSoundStream.valueOf(it) }.getOrNull() }

    /** Record that [bufferKey] is muted until [untilMs], without the rest of the policy. */
    fun setMutedUntil(ctx: Context, bufferKey: String, untilMs: Long) {
        val p = prefs(ctx)
        val now = System.currentTimeMillis()
        val map = decodeMutedUntil(p.getString(KEY_MUTED_UNTIL, null)).filterValues { it > now }.toMutableMap()
        map[ChannelPrefsCodec.keyFor(bufferKey)] = untilMs
        p.edit().putString(KEY_MUTED_UNTIL, encodeMutedUntil(map)).apply()
    }

    private fun decodeIgnores(json: String?): Map<String, Map<String, Set<IgnoreType>>> = runCatching {
        val obj = JSONObject(json.orEmpty().ifBlank { "{}" })
        buildMap {
            for (netId in obj.keys()) {
                val net = obj.optJSONObject(netId) ?: continue
                put(netId, buildMap {
                    for (mask in net.keys()) {
                        // Keyed as the connection keys an entry's types.
                        val arr = net.optJSONArray(mask) ?: continue
                        put(IgnoreRules.key(mask), (0 until arr.length()).mapNotNull { i ->
                            runCatching { IgnoreType.valueOf(arr.optString(i)) }.getOrNull()
                        }.toSet())
                    }
                })
            }
        }
    }.getOrDefault(emptyMap())

    private fun encodeLineFilters(
        settings: UiSettings, networks: List<NetworkProfile>, channelPrefs: Map<String, ChannelPrefs>, nicks: Map<String, String>,
    ): String? {
        val filtered = channelPrefs.filterValues { it.lineFilters.isNotEmpty() }
        if (filtered.isEmpty()) return null
        val channels = JSONObject()
        for ((key, p) in filtered) {
            channels.put(key, JSONObject().put("patterns", JSONArray(p.lineFilters)).put("words", JSONArray(p.highlightWords)))
        }
        val mine = JSONObject()
        if (settings.highlightOnNick) for (net in networks) {
            mine.put(net.id, JSONArray(listOfNotNull(net.nick, net.altNick, nicks[net.id]).filter { it.isNotBlank() }.distinct()))
        }
        return JSONObject().put("channels", channels).put("nicks", mine).put("words", JSONArray(settings.extraHighlightWords)).toString()
    }

    /** The channels' filters as kept; none when there are none, or what's kept is damaged. */
    private fun decodeLineFilters(json: String?): LineFilters = runCatching {
        val o = JSONObject(json.orEmpty().ifBlank { "{}" })
        fun strings(a: JSONArray?) = a?.let { (0 until it.length()).map { i -> it.optString(i) }.filter { s -> s.isNotBlank() } }.orEmpty()
        LineFilters(
            channels = o.optJSONObject("channels")?.let { all ->
                buildMap {
                    for (key in all.keys()) all.optJSONObject(key)?.let { put(key, ChannelFilter(strings(it.optJSONArray("patterns")), strings(it.optJSONArray("words")))) }
                }
            }.orEmpty(),
            nicks = o.optJSONObject("nicks")?.let { all -> buildMap { for (id in all.keys()) put(id, strings(all.optJSONArray(id))) } }.orEmpty(),
            words = strings(o.optJSONArray("words")),
        )
    }.getOrDefault(LineFilters())

    private fun encodeSoundGate(g: fail.terrible.dev.heidrun.SoundGateSettings): String = JSONObject()
        .put("soundGapMs", g.soundGapMs).put("alertGapMs", g.alertGapMs)
        .put("quietFloods", g.quietFloods).put("floodCount", g.floodCount).put("catchUp", g.catchUp.name)
        .put("enabled", g.enabled).put("catchUpAgeMs", g.catchUpAgeMs)
        .put("floodWindowMs", g.floodWindowMs).put("floodLullMs", g.floodLullMs)
        .put("importantAlways", g.importantAlways)
        .toString()

    /** The sound gate's settings as kept, each missing or damaged one as the gate starts. */
    private fun decodeSoundGate(json: String?): fail.terrible.dev.heidrun.SoundGateSettings {
        val d = fail.terrible.dev.heidrun.SoundGateSettings()
        val o = runCatching { JSONObject(json.orEmpty()) }.getOrNull() ?: return d
        return fail.terrible.dev.heidrun.SoundGateSettings(
            soundGapMs = o.optLong("soundGapMs", d.soundGapMs),
            alertGapMs = o.optLong("alertGapMs", d.alertGapMs),
            quietFloods = o.optBoolean("quietFloods", d.quietFloods),
            floodCount = o.optInt("floodCount", d.floodCount),
            catchUp = runCatching { fail.terrible.dev.heidrun.CatchUpSound.valueOf(o.optString("catchUp")) }.getOrDefault(d.catchUp),
            enabled = o.optBoolean("enabled", d.enabled),
            catchUpAgeMs = o.optLong("catchUpAgeMs", d.catchUpAgeMs),
            floodWindowMs = o.optLong("floodWindowMs", d.floodWindowMs),
            floodLullMs = o.optLong("floodLullMs", d.floodLullMs),
            importantAlways = o.optBoolean("importantAlways", d.importantAlways),
        )
    }

    private fun encodeMutedUntil(map: Map<String, Long>): String =
        JSONObject().apply { for ((k, v) in map) put(k, v) }.toString()

    private fun decodeMutedUntil(json: String?): Map<String, Long> = runCatching {
        val obj = JSONObject(json.orEmpty().ifBlank { "{}" })
        buildMap { for (k in obj.keys()) put(k, obj.optLong(k, 0L)) }
    }.getOrDefault(emptyMap())

    /**
     * The stored policy, or the app's own defaults when nothing has been mirrored yet.
     */
    fun read(ctx: Context): Policy {
        val p = prefs(ctx)
        val defaults = UiSettings()
        val masks = runCatching {
            val obj = JSONObject(p.getString(KEY_MASKS, "{}").orEmpty().ifBlank { "{}" })
            buildMap {
                for (netId in obj.keys()) {
                    val arr = obj.optJSONArray(netId) ?: continue
                    val list = (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
                    if (list.isNotEmpty()) put(netId, list)
                }
            }
        }.getOrDefault(emptyMap())

        return Policy(
            notificationsEnabled = p.getBoolean(KEY_ENABLED, defaults.notificationsEnabled),
            notifyHighlights = p.getBoolean(KEY_HIGHLIGHTS, defaults.notifyOnHighlights),
            notifyPrivateMessages = p.getBoolean(KEY_PMS, defaults.notifyOnPrivateMessages),
            playSound = p.getBoolean(KEY_SOUND, defaults.playSoundOnHighlight),
            vibrate = p.getBoolean(KEY_VIBRATE, defaults.vibrateOnHighlight),
            vibrateIntensity = runCatching {
                VibrateIntensity.valueOf(p.getString(KEY_INTENSITY, defaults.vibrateIntensity.name)!!)
            }.getOrDefault(defaults.vibrateIntensity),
            muteMasks = masks,
            mutedBuffers = runCatching { p.getStringSet(KEY_MUTED_BUFFERS, null)?.toSet() }.getOrNull().orEmpty(),
            mutedUntil = decodeMutedUntil(p.getString(KEY_MUTED_UNTIL, null)),
            dndUntilMs = p.getLong(KEY_DND_UNTIL, 0L),
            zncPushText = p.getBoolean(KEY_ZNC_TEXT, false),
            dndAllowPrivate = p.getBoolean(KEY_DND_PRIVATE, false),
            dndAllowNicks = runCatching { p.getStringSet(KEY_DND_NICKS, null)?.toSet() }.getOrNull().orEmpty(),
            ignores = decodeIgnores(p.getString(KEY_IGNORES, null)),
            soundGate = decodeSoundGate(p.getString(KEY_SOUND_GATE, null)),
            lineFilters = decodeLineFilters(p.getString(KEY_LINE_FILTERS, null)),
        )
    }
}
