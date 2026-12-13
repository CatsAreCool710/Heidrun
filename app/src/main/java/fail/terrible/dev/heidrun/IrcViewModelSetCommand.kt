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

import fail.terrible.dev.heidrun.data.ChannelSpeech
import org.json.JSONArray
import org.json.JSONObject

/*
 * /set, /toggle and /chanset. Settings are named in snake_case from the keys they
 * are saved under (groupPresence is group_presence), so every setting can be read and changed
 * without a list to keep up to date. A change goes through the saved form and back, so a value
 * the setting can't take falls back the way a damaged settings file would, and is reported.
 */

/** Saved keys that are the app's own bookkeeping, not settings. */
private val NOT_SETTINGS = setOf(
    "welcomeCompleted", "termsAccepted", "permissionsStepDone", "helpStepDone", "setupStepsDone", "customFontPath",
    "customChatFontPath", "logFolderUri", "dccDownloadFolderUri", "bufferPaneFracLandscape",
    "nickPaneFracLandscape", "portraitNickPaneFrac",
)

private fun snake(key: String): String = key.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2").lowercase()
private fun folded(name: String): String = name.replace("_", "").replace("-", "").lowercase()

private fun shown(v: Any?): String = when (v) {
    is Boolean -> if (v) "ON" else "OFF"
    null, JSONObject.NULL -> ""
    // A decimal setting is held as a float, and saved wider: 1.1 comes back as 1.100000023841858.
    // Shown as the float it is.
    is Double -> if (v.toFloat().toDouble() == v) v.toFloat().toString() else v.toString()
    else -> v.toString()
}

private fun parseBool(s: String): Boolean? = when (s.lowercase()) {
    "on", "true", "yes", "1" -> true
    "off", "false", "no", "0" -> false
    else -> null
}

/** The settings /set can show and change, by saved key, with their current values. */
private fun IrcViewModel.settingValues(): Map<String, Any> {
    val o = repo.toSettingsJson(_state.value.settings)
    return o.keys().asSequence()
        .filter { it !in NOT_SETTINGS }
        .map { it to o.get(it) }
        .filter { (_, v) -> v !is JSONObject && v !is JSONArray }
        .toMap()
}

/** True when setting [key] keeps [value] as given, saved and read back. */
private fun IrcViewModel.keeps(key: String, value: String): Boolean {
    val probe = repo.toSettingsJson(_state.value.settings).put(key, value)
    return repo.toSettingsJson(repo.parseSettings(probe.toString())).opt(key) == value
}

/** /set [name [value]], /set -default <name>, /toggle <name> [on|off]. */
internal fun IrcViewModel.setCommand(args: String, toggle: Boolean, say: (String) -> Unit) {
    val values = settingValues()
    val words = args.trim()
    val reset = !toggle && words.startsWith("-default")
    val rest = if (reset) words.removePrefix("-default").trim() else words
    val name = rest.substringBefore(' ').trim()
    val value = rest.substringAfter(' ', "").trim()

    if (name.isEmpty()) {
        if (toggle) { say(appContext.getString(R.string.set_usage)); return }
        values.keys.sortedBy { snake(it) }.forEach { k -> say("${snake(k)} = ${shown(values[k])}") }
        // Then scripts' options, as script.option.
        for ((script, o) in scriptOptionsForSet()) say("$script.${o.name} = ${optionShown(o)}")
        return
    }
    // A script's option: script.option.
    if ('.' in name) { setScriptOptionCommand(name, value, toggle, reset, say); return }
    val key = values.keys.firstOrNull { folded(it) == folded(name) }
    if (key == null) {
        // No exact name: list the ones containing it.
        val matches = values.keys.filter { folded(it).contains(folded(name)) }.sortedBy { snake(it) }
        if (matches.isEmpty() || toggle || reset || value.isNotEmpty()) say(appContext.getString(R.string.set_unknown, name))
        else matches.forEach { k -> say("${snake(k)} = ${shown(values[k])}") }
        return
    }
    val current = values[key]
    if (!reset && !toggle && value.isEmpty()) { say("${snake(key)} = ${shown(current)}"); return }

    val newValue: Any = when {
        reset -> repo.toSettingsJson(UiSettings()).opt(key) ?: run { say(appContext.getString(R.string.set_unknown, name)); return }
        // Reading levels take changes: +JOINS -QUITS, plain names, ALL, NONE or DEFAULT.
        key == "speechLevels" && !toggle -> changeSpeechLevels(_state.value.settings.speechLevels, value)
            ?.let { speechLevelsText(it) }
            ?: run { say(appContext.getString(R.string.set_bad_value, value, snake(key))); return }
        current is Boolean -> when {
            toggle && value.isEmpty() -> !current
            else -> parseBool(value) ?: run { say(appContext.getString(R.string.set_bad_value, value, snake(key))); return }
        }
        toggle -> { say(appContext.getString(R.string.set_not_boolean, snake(key))); return }
        // One too big for the setting is refused, not wrapped round.
        current is Int || current is Long -> (if (current is Int) value.toIntOrNull() else value.toLongOrNull())
            ?: run { say(appContext.getString(R.string.set_bad_value, value, snake(key))); return }
        // NaN, Infinity and a number too big to hold, such as 1e999, read as numbers and can't be saved.
        // As the float the setting holds, so what's typed is compared with what was kept.
        current is Number -> value.toFloatOrNull()?.takeIf { it.isFinite() }?.toDouble()
            ?: run { say(appContext.getString(R.string.set_bad_value, value, snake(key))); return }
        // A choice such as SCREEN_READER is saved in capitals; let it be typed in any case. Known
        // by what it keeps, not its value: text that's in capitals stays text. A choice drops what
        // isn't one, and keeps the name in capitals.
        current is String && keeps(key, value.uppercase().replace(' ', '_')) && !keeps(key, "~") ->
            value.uppercase().replace(' ', '_')
        else -> value
    }

    val cur = _state.value.settings
    val saved = repo.toSettingsJson(cur)
    // Every setting is in the saved form; if one ever isn't, changing another this way would
    // reset it, so refuse instead.
    if (repo.parseSettings(saved.toString()) != cur) { say(appContext.getString(R.string.set_unavailable)); return }
    saved.put(key, newValue)
    val next = repo.parseSettings(saved.toString())
    val landed = repo.toSettingsJson(next).opt(key)
    if (shown(landed) != shown(newValue)) { say(appContext.getString(R.string.set_bad_value, value, snake(key))); return }
    updateSettings { next }
    say("${snake(key)} = ${shown(landed)}")
}

/** Every installed script's options, by script name without .hex, as they're set now. */
private fun IrcViewModel.scriptOptionsForSet(): List<Pair<String, fail.terrible.dev.heidrun.script.ScriptOption>> =
    scriptManager.list().flatMap { s -> s.options.map { s.name.removeSuffix(".hex") to it } }

private fun optionShown(o: fail.terrible.dev.heidrun.script.ScriptOption): String =
    if (o.kind == fail.terrible.dev.heidrun.script.ScriptOption.Kind.SWITCH) (if (o.on) "on" else "off") else o.value

/** /set script.option [value], /set -default script.option, /toggle script.option. */
private fun IrcViewModel.setScriptOptionCommand(name: String, value: String, toggle: Boolean, reset: Boolean, say: (String) -> Unit) {
    val script = name.substringBefore('.').lowercase()
    val option = name.substringAfter('.')
    val o = scriptOptionsForSet().firstOrNull { (s, opt) -> s.lowercase() == script && opt.name.equals(option, ignoreCase = true) }?.second
        ?: return say(appContext.getString(R.string.set_unknown, name))
    val file = "$script.hex"
    val shownName = "$script.${o.name}"
    when {
        reset -> scriptManager.resetOption(file, o.name)
        value.isEmpty() && !toggle -> return say("$shownName = ${optionShown(o)}")
        o.kind == fail.terrible.dev.heidrun.script.ScriptOption.Kind.SWITCH -> {
            val on = if (toggle && value.isEmpty()) !o.on else parseBool(value)
                ?: return say(appContext.getString(R.string.set_bad_value, value, shownName))
            scriptManager.setOption(file, o.name, on)
        }
        toggle -> return say(appContext.getString(R.string.set_not_boolean, shownName))
        o.kind == fail.terrible.dev.heidrun.script.ScriptOption.Kind.NUMBER && value.toLongOrNull() == null ->
            return say(appContext.getString(R.string.set_bad_value, value, shownName))
        else -> scriptManager.setOptionValue(file, o.name, value)
    }
    refreshScripts()
    val now = scriptOptionsForSet().firstOrNull { (s, opt) -> s.lowercase() == script && opt.name == o.name }?.second ?: o
    say("$shownName = ${optionShown(now)}")
}

/** /chanset [name [value]] for the conversation in [bufferKey]: speech, mute, highlight, typing, pin, history, log. */
internal fun IrcViewModel.chansetCommand(bufferKey: String, args: String, say: (String) -> Unit) {
    val p = channelPrefsFor(bufferKey)
    val name = args.trim().substringBefore(' ').lowercase()
    val value = args.trim().substringAfter(' ', "").trim()
    fun speechShown() = p.speech?.name ?: "DEFAULT"
    fun historyShown() = p.history?.let { shown(it) } ?: "DEFAULT"
    fun logShown() = p.log?.let { shown(it) } ?: "DEFAULT"
    fun showAll() {
        say("speech = ${speechShown()}")
        say("mute = ${shown(p.muted)}")
        say("highlight = ${p.highlightWords.joinToString(" ")}")
        say("typing = ${p.typing?.name ?: "DEFAULT"}")
        say("pin = ${shown(p.pinned)}")
        say("history = ${historyShown()}")
        say("log = ${logShown()}")
    }
    when (name) {
        "" -> showAll()
        "speech" -> {
            if (value.isEmpty()) { say("speech = ${speechShown()}"); return }
            val sp = when (value.lowercase()) {
                "default" -> null
                "all", "on" -> ChannelSpeech.ALL
                "mentions" -> ChannelSpeech.MENTIONS
                "off" -> ChannelSpeech.OFF
                else -> { say(appContext.getString(R.string.set_bad_value, value, "speech")); return }
            }
            setChannelPrefs(bufferKey, p.copy(speech = sp))
            say("speech = ${sp?.name ?: "DEFAULT"}")
        }
        "mute" -> {
            if (value.isEmpty()) { say("mute = ${shown(p.muted)}"); return }
            // A length, such as 8h or 1w, mutes for that long.
            parseMuteLength(value)?.let { ms ->
                val until = System.currentTimeMillis() + ms
                setChannelPrefs(bufferKey, p.copy(muted = false, mutedUntilMs = until))
                say("mute = " + appContext.getString(R.string.channel_settings_muted_until, untilText(appContext, until)))
                return
            }
            val on = parseBool(value) ?: run { say(appContext.getString(R.string.set_bad_value, value, "mute")); return }
            setChannelPrefs(bufferKey, p.copy(muted = on, mutedUntilMs = 0L))
            say("mute = ${shown(on)}")
        }
        "highlight" -> {
            if (value.isEmpty()) { say("highlight = ${p.highlightWords.joinToString(" ")}"); return }
            // Default is no words of its own.
            val list = if (value.equals("default", ignoreCase = true)) emptyList()
                else value.split(Regex("[\\s,]+")).filter { it.isNotBlank() }
            setChannelPrefs(bufferKey, p.copy(highlightWords = list))
            say("highlight = ${list.joinToString(" ")}")
        }
        "typing" -> {
            if (value.isEmpty()) { say("typing = ${p.typing?.name ?: "DEFAULT"}"); return }
            val t = if (value.equals("default", true)) null
                else runCatching { TypingAlert.valueOf(value.uppercase()) }.getOrNull()
                    ?: run { say(appContext.getString(R.string.set_bad_value, value, "typing")); return }
            setChannelPrefs(bufferKey, p.copy(typing = t))
            say("typing = ${t?.name ?: "DEFAULT"}")
        }
        "pin" -> {
            if (value.isEmpty()) { say("pin = ${shown(p.pinned)}"); return }
            val on = parseBool(value) ?: run { say(appContext.getString(R.string.set_bad_value, value, "pin")); return }
            setChannelPrefs(bufferKey, p.copy(pinned = on))
            say("pin = ${shown(on)}")
        }
        "history" -> {
            if (value.isEmpty()) { say("history = ${historyShown()}"); return }
            val h = if (value.equals("default", true)) null
                else parseBool(value) ?: run { say(appContext.getString(R.string.set_bad_value, value, "history")); return }
            setChannelPrefs(bufferKey, p.copy(history = h))
            say("history = ${h?.let { shown(it) } ?: "DEFAULT"}")
        }
        "log" -> {
            if (value.isEmpty()) { say("log = ${logShown()}"); return }
            val l = if (value.equals("default", true)) null
                else parseBool(value) ?: run { say(appContext.getString(R.string.set_bad_value, value, "log")); return }
            setChannelPrefs(bufferKey, p.copy(log = l))
            say("log = ${l?.let { shown(it) } ?: "DEFAULT"}")
        }
        else -> say(appContext.getString(R.string.set_unknown, name))
    }
}

/** A mute length such as 30m, 8h, 1d or 2w, in milliseconds, or null when [value] isn't one. At most a year. */
internal fun parseMuteLength(value: String): Long? {
    val m = Regex("^(\\d{1,3})([mhdw])$").find(value.trim().lowercase()) ?: return null
    val n = m.groupValues[1].toLong().takeIf { it > 0 } ?: return null
    val unit = when (m.groupValues[2]) { "m" -> 60_000L; "h" -> 3_600_000L; "d" -> 86_400_000L; else -> 604_800_000L }
    return (n * unit).takeIf { it <= 366 * 86_400_000L }
}
