/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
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

import androidx.lifecycle.viewModelScope
import fail.terrible.dev.heidrun.script.ScriptInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Script repositories, as F-Droid has app repositories: Heidrun's own, reviewed, and any others
 * someone adds by the address of its index.json (see heidrun-scripts' docs/catalogue-format.md).
 */

/** A repository: its index.json [url], and whether it's Heidrun's own. */
data class ScriptRepo(val url: String, val name: String, val official: Boolean = false)

/** One script a repository offers. */
data class CatalogueScript(
    val repo: ScriptRepo,
    val name: String,
    val version: String,
    /** A short phrase, shown after its name in the list; its description when it has none. */
    val summary: String,
    val description: String,
    val authors: List<String>,
    val license: String,
    val commands: List<String>,
    val uses: List<String>,
    /** What it is, as its @category says: fun, games, text, tools, channel, media, or a repository's own. */
    val categories: List<String>,
    /** What each of its commands does, by command, from its @help. */
    val help: Map<String, String>,
    /** Where the script is, already made absolute against the index's address. */
    val url: String,
    val sha256: String,
    val size: Int,
)

/** A script a repository took out, with why; [critical] when it's harmful. */
data class CatalogueRemoved(val repo: ScriptRepo, val name: String, val reason: String, val critical: Boolean)

/** What Browse scripts shows: the scripts, by repository, and a repository's trouble in words. */
data class ScriptCatalogueState(
    val repos: List<ScriptRepo> = emptyList(),
    val scripts: List<CatalogueScript> = emptyList(),
    val removed: List<CatalogueRemoved> = emptyList(),
    val loading: Boolean = false,
    /** By repository URL: why it couldn't be read. */
    val errors: Map<String, String> = emptyMap(),
    /** The script being installed, by name, while it downloads. */
    val installing: String? = null,
    /** A line to say once, such as that a script was installed, or why it wasn't. */
    val message: String? = null,
)

/** Heidrun's own repository: the scripts in heidrun-scripts, reviewed, from Heidrun's site. */
internal val OFFICIAL_SCRIPT_REPO = ScriptRepo("https://dev.terrible.fail/heidrun/scripts/index.json", "Heidrun scripts", official = true)

private const val MAX_INDEX_BYTES = 1024 * 1024
internal const val MAX_SCRIPT_BYTES = 64 * 1024
private val SCRIPT_NAME = Regex("^[a-z0-9_]{1,32}$")
private val SHA256 = Regex("^[0-9a-f]{64}$")

/**
 * The scripts and removals in an index.json read from [repo]. A script missing what Heidrun needs
 * to install it safely, a name, a version, a checksum, an address, is left out. Null for a
 * catalogue in a format Heidrun doesn't know.
 */
internal fun parseCatalogue(json: String, repo: ScriptRepo): Pair<List<CatalogueScript>, List<CatalogueRemoved>>? {
    val o = JSONObject(json)
    if (o.optInt("format", 0) != 1) return null
    fun strings(a: JSONArray?): List<String> = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
    val base = URL(repo.url)
    val scripts = (0 until (o.optJSONArray("scripts")?.length() ?: 0)).mapNotNull { i ->
        val s = o.getJSONArray("scripts").optJSONObject(i) ?: return@mapNotNull null
        val name = s.optString("name")
        val sha = s.optString("sha256").lowercase()
        val path = s.optString("path")
        val url = runCatching { URL(base, path).toString() }.getOrNull()
        if (!SCRIPT_NAME.matches(name) || !SHA256.matches(sha) || path.isBlank() || url == null || !url.startsWith("https://")) return@mapNotNull null
        CatalogueScript(
            repo = repo, name = name, version = s.optString("version"),
            summary = s.optString("summary").ifBlank { s.optString("description") }, description = s.optString("description"),
            authors = strings(s.optJSONArray("authors")), license = s.optString("license"),
            commands = strings(s.optJSONArray("commands")), uses = strings(s.optJSONArray("uses")),
            categories = strings(s.optJSONArray("categories")).map { it.lowercase() },
            help = s.optJSONObject("help")?.let { h -> h.keys().asSequence().associateWith { h.optString(it) }.filterValues { it.isNotBlank() } }.orEmpty(),
            url = url, sha256 = sha, size = s.optInt("size"),
        )
    }
    val removed = (0 until (o.optJSONArray("removed")?.length() ?: 0)).mapNotNull { i ->
        val r = o.getJSONArray("removed").optJSONObject(i) ?: return@mapNotNull null
        val name = r.optString("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        CatalogueRemoved(repo, name, r.optString("reason"), r.optBoolean("critical"))
    }
    return scripts to removed
}

/** Whether version [a] is higher than [b], each major.minor.patch; anything else counts as 0. */
internal fun versionHigher(a: String?, b: String?): Boolean {
    fun parts(v: String?) = (v ?: "").split('.').map { it.toIntOrNull() ?: 0 }.let { it + List(maxOf(0, 3 - it.size)) { 0 } }
    val x = parts(a); val y = parts(b)
    for (i in 0 until 3) if (x[i] != y[i]) return x[i] > y[i]
    return false
}

/**
 * The repository, by its index.json address, that the installed [mine] is updated from: the one it
 * came from. For one installed before Heidrun kept that, Heidrun's own when it lists the script,
 * else the only repository in [listed] that does. Null when none can be told, so another
 * repository listing a script of the same name never replaces it.
 */
internal fun updateSourceOf(mine: ScriptInfo, listed: List<CatalogueScript>): String? {
    mine.catalogueRepo?.let { return it }
    val name = mine.name.removeSuffix(".hex")
    val offering = listed.filter { it.name == name }.map { it.repo }.distinctBy { it.url }
    return (offering.firstOrNull { it.official } ?: offering.singleOrNull())?.url
}

private fun sha256Hex(bytes: ByteArray): String =
    java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

/**
 * [url] read over HTTPS, at most [max] bytes, as script requests are: not while a network goes
 * through a proxy, never to the phone or the local network, and following at most three
 * redirects, each to HTTPS. Throws with the reason in words.
 */
internal fun IrcViewModel.fetchLimited(url: String, max: Int): ByteArray {
    var u = url
    repeat(4) {
        if (!u.startsWith("https://")) throw java.io.IOException(appContext.getString(R.string.catalogue_err_https))
        if (!scriptNetworkAllowedResolved(u)) throw java.io.IOException(appContext.getString(R.string.catalogue_err_blocked))
        val conn = (URL(u).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "Heidrun/${BuildConfig.VERSION_NAME}")
        }
        try {
            val code = conn.responseCode
            if (code in 300..399) {
                u = URL(URL(u), conn.getHeaderField("Location") ?: throw java.io.IOException("HTTP $code")).toString()
                return@repeat
            }
            if (code != 200) throw java.io.IOException("HTTP $code")
            conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > max) throw java.io.IOException(appContext.getString(R.string.catalogue_err_too_big))
                }
                return out.toByteArray()
            }
        } finally {
            conn.disconnect()
        }
    }
    throw java.io.IOException(appContext.getString(R.string.catalogue_err_redirects))
}

/** Read every repository's catalogue, for Browse scripts. Only when asked: nothing is fetched otherwise. */
fun IrcViewModel.loadScriptCatalogue() {
    val repos = listOf(OFFICIAL_SCRIPT_REPO) + scriptManager.repos().map { ScriptRepo(it.first, it.second) }
    _scriptCatalogue.value = _scriptCatalogue.value.copy(repos = repos, loading = true, errors = emptyMap(), message = null)
    viewModelScope.launch {
        val scripts = ArrayList<CatalogueScript>()
        val removed = ArrayList<CatalogueRemoved>()
        val errors = HashMap<String, String>()
        for (repo in repos) {
            val result = withContext(Dispatchers.IO) {
                runCatching { parseCatalogue(String(fetchLimited(repo.url, MAX_INDEX_BYTES), Charsets.UTF_8), repo) }
            }
            result.fold(
                onSuccess = { parsed ->
                    if (parsed == null) errors[repo.url] = appContext.getString(R.string.catalogue_err_format)
                    else { scripts += parsed.first; removed += parsed.second }
                },
                onFailure = { errors[repo.url] = it.message ?: it.javaClass.simpleName },
            )
        }
        _scriptCatalogue.value = _scriptCatalogue.value.copy(scripts = scripts, removed = removed, errors = errors, loading = false)
    }
}

/** Download [script], check it against its checksum, and install it switched off, or update it as it was. */
fun IrcViewModel.installCatalogueScript(script: CatalogueScript) {
    _scriptCatalogue.value = _scriptCatalogue.value.copy(installing = script.name, message = null)
    viewModelScope.launch {
        val message = installFromCatalogue(script)
        _scriptCatalogue.value = _scriptCatalogue.value.copy(installing = null, message = message)
    }
}

/**
 * Update [scripts] one after another, as each would be updated alone, then say how each went.
 * Browse scripts leaves out those someone has edited, whose edits an update would replace.
 */
fun IrcViewModel.updateCatalogueScripts(scripts: List<CatalogueScript>) {
    if (scripts.isEmpty()) return
    _scriptCatalogue.value = _scriptCatalogue.value.copy(installing = scripts.first().name, message = null)
    viewModelScope.launch {
        val said = mutableListOf<String>()
        for (s in scripts) {
            _scriptCatalogue.value = _scriptCatalogue.value.copy(installing = s.name)
            said += installFromCatalogue(s)
        }
        _scriptCatalogue.value = _scriptCatalogue.value.copy(installing = null, message = said.joinToString("\n"))
    }
}

/** The install itself, saying how it went. */
private suspend fun IrcViewModel.installFromCatalogue(script: CatalogueScript): String {
    // A script from a catalogue is updated only from the repository it came from.
    val mine = scriptManager.list().firstOrNull { it.name == "${script.name}.hex" && it.catalogueVersion != null }
    if (mine != null && updateSourceOf(mine, _scriptCatalogue.value.scripts + script) != script.repo.url) {
        return appContext.getString(R.string.catalogue_other_repo, script.name, script.repo.name)
    }
    val result = withContext(Dispatchers.IO) { runCatching { fetchLimited(script.url, MAX_SCRIPT_BYTES) } }
    return result.fold(
        onSuccess = { bytes ->
            if (sha256Hex(bytes) != script.sha256) {
                appContext.getString(R.string.catalogue_err_checksum, script.name)
            } else {
                beforeScriptReload()
                val updating = scriptManager.read("${script.name}.hex") != null
                scriptManager.installFromCatalogue(script.name, String(bytes, Charsets.UTF_8), script.version, script.repo.url)
                refreshScripts()
                appContext.getString(if (updating) R.string.catalogue_updated else R.string.catalogue_installed, script.name)
            }
        },
        onFailure = { appContext.getString(R.string.catalogue_err_download, script.name, it.message ?: "") },
    )
}

/**
 * /script install <name>: the first repository offering [name], Heidrun's own first, installed
 * as Browse scripts installs it; how it went is said in [bufferKey]. Someone's own script of the
 * same name is never replaced.
 */
fun IrcViewModel.installScriptNamed(name: String, bufferKey: String) {
    fun say(text: String) = append(bufferKey, from = null, text = "*** $text", isLocal = true, doNotify = false)
    viewModelScope.launch {
        val repos = listOf(OFFICIAL_SCRIPT_REPO) + scriptManager.repos().map { ScriptRepo(it.first, it.second) }
        var found: CatalogueScript? = null
        for (repo in repos) {
            val parsed = withContext(Dispatchers.IO) {
                runCatching { parseCatalogue(String(fetchLimited(repo.url, MAX_INDEX_BYTES), Charsets.UTF_8), repo) }.getOrNull()
            }
            found = parsed?.first?.firstOrNull { it.name == name }
            if (found != null) break
        }
        val script = found ?: return@launch say(appContext.getString(R.string.script_cmd_not_found, name))
        val mine = scriptManager.list().firstOrNull { it.name == "$name.hex" }
        if (mine != null && mine.catalogueVersion == null) return@launch say(appContext.getString(R.string.catalogue_own_same_name, name))
        say(installFromCatalogue(script))
    }
}

/** Install a script from an HTTPS link someone gives, switched off; there's no checksum to check it by. */
fun IrcViewModel.installScriptFromLink(link: String) {
    _scriptCatalogue.value = _scriptCatalogue.value.copy(installing = link, message = null)
    viewModelScope.launch {
        val result = withContext(Dispatchers.IO) { runCatching { fetchLimited(link.trim(), MAX_SCRIPT_BYTES) } }
        val message = result.fold(
            onSuccess = { bytes ->
                val source = String(bytes, Charsets.UTF_8)
                // Named as its header says, or as the link's file is.
                val named = Regex("(?m)^;+\\s*@name\\s+([a-z0-9_]{1,32})\\s*$").find(source)?.groupValues?.get(1)
                    ?: link.substringAfterLast('/').substringBefore('?').removeSuffix(".hex").lowercase().filter { it.isLetterOrDigit() || it == '_' }.take(32)
                if (named.isBlank()) {
                    appContext.getString(R.string.catalogue_err_no_name)
                } else if (scriptManager.read("$named.hex") != null) {
                    // A script already there by that name is never replaced from a link.
                    appContext.getString(R.string.catalogue_own_same_name, named)
                } else {
                    beforeScriptReload()
                    scriptManager.installOff(named, source)
                    refreshScripts()
                    appContext.getString(R.string.catalogue_installed, named)
                }
            },
            onFailure = { appContext.getString(R.string.catalogue_err_download, link, it.message ?: "") },
        )
        _scriptCatalogue.value = _scriptCatalogue.value.copy(installing = null, message = message)
    }
}

/** Add a repository by the address of its index.json, then read the catalogues again. */
fun IrcViewModel.addScriptRepo(url: String) {
    val u = url.trim()
    if (!u.startsWith("https://")) {
        _scriptCatalogue.value = _scriptCatalogue.value.copy(message = appContext.getString(R.string.catalogue_err_https))
        return
    }
    scriptManager.addRepo(u, runCatching { URL(u).host }.getOrDefault(u))
    loadScriptCatalogue()
}

/** Remove a repository someone added; its scripts stay installed. */
fun IrcViewModel.removeScriptRepo(url: String) {
    scriptManager.removeRepo(url)
    loadScriptCatalogue()
}

/** The message said once; cleared after. */
fun IrcViewModel.clearCatalogueMessage() {
    _scriptCatalogue.value = _scriptCatalogue.value.copy(message = null)
}
