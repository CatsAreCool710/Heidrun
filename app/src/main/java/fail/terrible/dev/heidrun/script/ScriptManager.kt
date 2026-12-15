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

package fail.terrible.dev.heidrun.script

import android.content.Context
import android.content.SharedPreferences
import java.io.File

data class ScriptInfo(
    val name: String,            // filename, e.g. "poker.hex"
    val ext: String,             // "hex"
    val enabled: Boolean,
    val error: String?,          // null = loaded OK; else the load/parse error
    /** The catalogue version it was installed or last updated as; null for one imported or pasted. */
    val catalogueVersion: String? = null,
    /** Changed since it came from the catalogue, so an update would replace someone's edits. */
    val edited: Boolean = false,
    /**
     * The index.json address of the repository it came from, which alone may update it; null for
     * one not from a catalogue, or installed before Heidrun kept this.
     */
    val catalogueRepo: String? = null,
    /** What it is, from its header's @category lines (see scriptCategories). */
    val categories: List<String> = emptyList(),
    /** The switches its header offers (see scriptOptions), with how each is set now. */
    val options: List<ScriptOption> = emptyList(),
) {
    val ok: Boolean get() = error == null
}

/** Data-down state for ScriptsScreen. */
data class ScriptsUiState(
    val scripts: List<ScriptInfo>,
    val backendName: String,     // the active engine's extension, for the "add" hint
)

/**
 * on-disk store for user scripts: one file per script under `<filesDir>/scripts`.
 *
 * loaded alphabetically on start.
 */
class ScriptStore(context: Context, private val ext: String = "js") {

    private val dir: File = File(context.filesDir, "scripts").apply { mkdirs() }
    private val dotExt: String = ".$ext"

    /** All scripts, name -> source, sorted by filename for deterministic load order. */
    fun loadAll(): List<Pair<String, String>> =
        (dir.listFiles { f -> f.isFile && f.name.endsWith(dotExt) } ?: emptyArray())
            .sortedBy { it.name.lowercase() }
            .map { it.name to it.readText() }

    fun read(name: String): String? {
        val f = File(dir, sanitise(name))
        return if (f.isFile) f.readText() else null
    }

    fun write(name: String, source: String) {
        File(dir, sanitise(name)).writeText(source)
    }

    fun delete(name: String): Boolean = File(dir, sanitise(name)).delete()

    /**
     * Unsaved text from the editor, one file per script, in a folder of its own so a draft is
     * never loaded as a script.
     */
    private val drafts: File = File(context.filesDir, "script_drafts")

    fun readDraft(name: String): String? = File(drafts, sanitise(name)).takeIf { it.isFile }?.readText()

    fun writeDraft(name: String, text: String) {
        drafts.mkdirs()
        File(drafts, sanitise(name)).writeText(text)
    }

    fun deleteDraft(name: String) {
        File(drafts, sanitise(name)).delete()
    }

    /** The name [name] is saved under. */
    fun fileName(name: String): String = sanitise(name)

    fun list(): List<String> =
        (dir.listFiles { f -> f.isFile && f.name.endsWith(dotExt) } ?: emptyArray())
            .map { it.name }
            .sortedBy { it.lowercase() }

    /**
     * Keep filenames inside [dir] — strip path separators and parent refs so a
     * crafted name can't escape the scripts directory.
     */
    private fun sanitise(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = base.replace("..", "").ifBlank { "script" }
        return if (cleaned.endsWith(dotExt)) cleaned else "$cleaned$dotExt"
    }
}

/**
 * Installs/enables/reloads user scripts and surfaces load status to the Scripts UI.
 */
class ScriptManager(
    context: Context,
    private val engine: ScriptEngine,
    private val prefs: SharedPreferences,
) {
    private val store = ScriptStore(context, engine.scriptExtension)
    private val assetCtx: Context = context
    private val errors = HashMap<String, String?>()

    private fun disabledSet(): MutableSet<String> =
        prefs.getStringSet(KEY_DISABLED, emptySet())!!.toMutableSet()

    /**
     * What the catalogue installed, per script: the version, the SHA-256 of the source as it
     * came, so a copy someone has edited since is told from one they haven't, and the repository
     * it came from, which a record from before it was kept doesn't have.
     */
    private fun catalogueRecord(name: String): Triple<String, String, String?>? {
        val v = prefs.getString(KEY_CATALOGUE_PREFIX + name, null) ?: return null
        val rest = v.substringAfter(' ', "")
        return Triple(v.substringBefore(' '), rest.substringBefore(' '), rest.substringAfter(' ', "").ifEmpty { null })
    }

    /**
     * Install [source] as [name] from the catalogue, at [version], from the repository whose
     * index.json is at [repo]: switched off when it's new, so it's read and turned on by choice;
     * as it was when it's an update. Then reload.
     */
    fun installFromCatalogue(name: String, source: String, version: String, repo: String? = null) {
        val real = ensureExt(name)
        val isNew = store.read(real) == null
        store.write(real, source)
        val record = "$version ${sha256(source)}" + if (repo != null) " $repo" else ""
        val ed = prefs.edit().putString(KEY_CATALOGUE_PREFIX + real, record)
        if (isNew) ed.putStringSet(KEY_DISABLED, disabledSet().apply { add(real) })
        ed.apply()
        reloadAll()
    }

    /** Install [source] as [name], switched off, from a link someone gave: not from a catalogue. */
    fun installOff(name: String, source: String) {
        val real = ensureExt(name)
        store.write(real, source)
        prefs.edit()
            .putStringSet(KEY_DISABLED, disabledSet().apply { add(real) })
            .remove(KEY_CATALOGUE_PREFIX + real)
            .apply()
        reloadAll()
    }

    /** The repositories someone added, as (index.json address, name); Heidrun's own isn't among them. */
    fun repos(): List<Pair<String, String>> {
        val a = runCatching { org.json.JSONArray(prefs.getString(KEY_REPOS, "[]")) }.getOrDefault(org.json.JSONArray())
        return (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { it.optString("url") to it.optString("name") } }
            .filter { it.first.isNotBlank() }
    }

    fun addRepo(url: String, name: String) {
        if (repos().any { it.first == url }) return
        val a = org.json.JSONArray()
        for ((u, n) in repos() + (url to name)) a.put(org.json.JSONObject().put("url", u).put("name", n))
        prefs.edit().putString(KEY_REPOS, a.toString()).apply()
    }

    fun removeRepo(url: String) {
        val a = org.json.JSONArray()
        for ((u, n) in repos()) if (u != url) a.put(org.json.JSONObject().put("url", u).put("name", n))
        prefs.edit().putString(KEY_REPOS, a.toString()).apply()
    }

    /** SHA-256 of a script source, hex-encoded. */
    private fun sha256(s: String): String {
        val d = java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(d.size * 2)
        for (b in d) { val v = b.toInt() and 0xff; sb.append("0123456789abcdef"[v ushr 4]); sb.append("0123456789abcdef"[v and 0xf]) }
        return sb.toString()
    }

    /** Current installed scripts with enabled + last-load status. */
    fun list(): List<ScriptInfo> {
        val disabled = disabledSet()
        return store.list().map { name ->
            val source = store.read(name).orEmpty()
            val record = catalogueRecord(name)
            ScriptInfo(name, engine.scriptExtension, enabled = name !in disabled, error = errors[name],
                catalogueVersion = record?.first, edited = record != null && record.second != sha256(source),
                catalogueRepo = record?.third,
                categories = scriptCategories(source), options = scriptOptions(source).map { o ->
                    if (o.kind == ScriptOption.Kind.SWITCH) o.copy(on = optionOn(name, o)) else o.copy(value = savedOption(name, o.name) ?: o.value)
                })
        }
    }

    fun state(): ScriptsUiState = ScriptsUiState(list(), engine.scriptExtension)

    /** Drop everything and re-load all enabled scripts; refresh per-script status; fire LOAD. */
    fun reloadAll() {
        // `on UNLOAD {}` runs before the scripts go, as LOAD runs after they come back.
        engine.dispatch("UNLOAD", EventData(network = "", buffer = ""))
        engine.resetHandlers()
        errors.clear()
        val disabled = disabledSet()
        for ((name, source) in store.loadAll()) {
            if (name in disabled) continue
            errors[name] = engine.loadScript(name, source)   // null = ok
            // An option never switched reads as its header says; one switched is saved, so loaded already.
            for (o in scriptOptions(source)) if (savedOption(name, o.name) == null) engine.setGlobal(o.name, o.defaultValue)
        }
        // `on LOAD {}` runs once after (re)load — this is where scripts register sidebar
        // launchers, set up channels, etc. Without it none of that startup code ever runs.
        engine.dispatch("LOAD", EventData(network = "", buffer = ""))
    }

    /** Switch [script]'s option [option], kept as its saved variable, and tell the script at once. */
    fun setOption(script: String, option: String, on: Boolean) {
        val o = savedOf(script)
        o.put(option, "\"$on\"")
        savedVars.edit().putString(script, o.toString()).apply()
        if (script !in disabledSet()) engine.setGlobal(option, on.toString())
    }

    /** Saved variables, as the script host keeps them: a JSON object per script, each value JSON. */
    private val savedVars: SharedPreferences get() = assetCtx.getSharedPreferences("script_vars", Context.MODE_PRIVATE)

    private fun savedOf(script: String): org.json.JSONObject =
        runCatching { org.json.JSONObject(savedVars.getString(script, null) ?: "{}") }.getOrDefault(org.json.JSONObject())

    /** [script]'s saved [option], as text; null when it was never set. */
    private fun savedOption(script: String, option: String): String? {
        val raw = savedOf(script).optString(option, "").takeIf { it.isNotEmpty() } ?: return null
        return runCatching { org.json.JSONTokener(raw).nextValue()?.toString() }.getOrNull() ?: raw.trim('"')
    }

    /** Set [script]'s text or number [option] to [value], kept as its saved variable, and tell the script at once. */
    fun setOptionValue(script: String, option: String, value: String) {
        val o = savedOf(script)
        o.put(option, org.json.JSONObject.quote(value))
        savedVars.edit().putString(script, o.toString()).apply()
        if (script !in disabledSet()) engine.setGlobal(option, value)
    }

    /** Put [script]'s [option] back as its header starts it. */
    fun resetOption(script: String, option: String) {
        val o = savedOf(script)
        o.remove(option)
        savedVars.edit().putString(script, o.toString()).apply()
        val default = store.read(script)?.let { src -> scriptOptions(src).firstOrNull { it.name == option } } ?: return
        if (script !in disabledSet()) engine.setGlobal(option, default.defaultValue)
    }

    private fun optionOn(script: String, o: ScriptOption): Boolean =
        savedOption(script, o.name)?.let { it == "true" || it == "1" || it == "on" } ?: o.on

    fun setEnabled(name: String, enabled: Boolean) {
        val d = disabledSet()
        if (enabled) d.remove(name) else d.add(name)
        prefs.edit().putStringSet(KEY_DISABLED, d).apply()
        reloadAll()
    }

    /**
     * Add or overwrite a script from local text, then reload. A new one starts switched off, as
     * every script does, so it's read and turned on by choice; one changed keeps how it was.
     * Returns its status row.
     */
    fun install(name: String, source: String): ScriptInfo {
        val real = ensureExt(name)
        val isNew = store.read(real) == null
        store.write(name, source)
        if (isNew) prefs.edit().putStringSet(KEY_DISABLED, disabledSet().apply { add(real) }).apply()
        reloadAll()
        val disabled = disabledSet()
        return ScriptInfo(real, engine.scriptExtension, real !in disabled, errors[real])
    }

    fun remove(name: String) {
        store.delete(name)
        store.deleteDraft(name)
        val real = ensureExt(name)
        prefs.edit()
            .putStringSet(KEY_DISABLED, disabledSet().apply { remove(name); remove(real) })
            .remove(KEY_CATALOGUE_PREFIX + real)
            .apply()
        // What it saved goes with it.
        assetCtx.getSharedPreferences("script_vars", Context.MODE_PRIVATE).edit().remove(name).remove(real).apply()
        reloadAll()
    }

    /** Source for an editor/preview. */
    fun read(name: String): String? = store.read(name)

    /** [name]'s unsaved text from the editor, kept while Android may end Heidrun; null when there's none. */
    fun readDraft(name: String): String? = store.readDraft(name)

    fun writeDraft(name: String, text: String) = store.writeDraft(name, text)

    fun deleteDraft(name: String) = store.deleteDraft(name)

    /** [name] as it's saved, with its extension and cleaned as the store cleans it. */
    private fun ensureExt(name: String): String = store.fileName(name)

    companion object {
        const val PREFS = "heidrun_scripts"
        private const val KEY_DISABLED = "disabled"
        // Per-script "catalogue:<name>" -> "<version> <sha256> <repository>" of what the catalogue
        // installed; one saved before the repository was kept has only the first two.
        private const val KEY_CATALOGUE_PREFIX = "catalogue:"
        // The repositories someone added: a JSON array of {url, name}.
        private const val KEY_REPOS = "repos"
    }
}

/**
 * An option a script offers on the Scripts screen and in /set: `%`[name], with its [label]. A
 * switch is read as `true` or `false` ([on]); a number or text option as its [value].
 */
data class ScriptOption(val name: String, val label: String, val on: Boolean, val kind: Kind = Kind.SWITCH, val value: String = "") {
    enum class Kind { SWITCH, NUMBER, TEXT }

    /** What the script reads before anyone changes it. */
    val defaultValue: String get() = if (kind == Kind.SWITCH) on.toString() else value
}

/**
 * The options a script's header offers, one a line, before its first line of code:
 * `; @option %greet on Say hello when someone joins`, a switch starting on or off;
 * `; @option %count number=5 How many`, a number; `; @option %greeting text="Hello" Greeting`, text.
 */
internal fun scriptOptions(source: String): List<ScriptOption> {
    val out = ArrayList<ScriptOption>()
    for (line in source.lineSequence().take(60)) {
        val t = line.trim()
        if (t.isEmpty()) continue
        if (!t.startsWith(";")) break
        OPTION_LINE.find(t)?.let { m ->
            val name = m.groupValues[1]
            val type = m.groupValues[2].lowercase()
            val label = m.groupValues[5].trim()
            if (out.none { it.name == name }) out += when {
                type.startsWith("number") -> ScriptOption(name, label, false, ScriptOption.Kind.NUMBER, m.groupValues[3])
                type.startsWith("text") -> ScriptOption(name, label, false, ScriptOption.Kind.TEXT, m.groupValues[4])
                else -> ScriptOption(name, label, type == "on")
            }
        }
    }
    return out
}

private val OPTION_LINE = Regex(
    "^;+\\s*@option\\s+%?([A-Za-z_][A-Za-z0-9_]*)\\s+(on|off|number=(-?\\d+)|text(?:=\"([^\"]*)\")?)\\s+(\\S.*)$",
    RegexOption.IGNORE_CASE,
)

/**
 * What [source] says it is: the words of its `; @category` lines among the comments it starts
 * with, before any code, in lower case. One in `games` is listed as a game.
 */
internal fun scriptCategories(source: String): List<String> {
    val out = mutableListOf<String>()
    for (line in source.lineSequence()) {
        val t = line.trim()
        if (t.isEmpty()) continue
        if (!t.startsWith(";")) break
        CATEGORY_LINE.find(t)?.let { m -> out += m.groupValues[1].split(Regex("\\s+")).filter { it.isNotBlank() }.map { it.lowercase() } }
    }
    return out.distinct()
}

private val CATEGORY_LINE = Regex("^;+\\s*@category\\s+(.+)$", RegexOption.IGNORE_CASE)
