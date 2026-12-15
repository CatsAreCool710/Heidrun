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

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import kotlinx.coroutines.flow.update
import fail.terrible.dev.heidrun.ui.kit.copyText

/*
 * The Links list: every link posted this session, across all networks, newest first, so a
 * link seen earlier is easy to find again. Optional, and
 * kept only while Heidrun runs.
 */

/** The most links kept; the oldest go first. */
internal const val MAX_LINKS = 200

/** The commands handled here. */
internal val LINK_COMMANDS = setOf("urls", "url")

/**
 * [list] with [entry] added as the newest. A link already there moves to the top instead of
 * being kept twice, and only the newest [max] stay.
 */
internal fun withLink(list: List<LinkEntry>, entry: LinkEntry, max: Int = MAX_LINKS): List<LinkEntry> =
    (list.filterNot { it.url == entry.url } + entry).takeLast(max)

/** Notes the links in a live line from [from], when collecting links is on. */
internal fun IrcViewModel.recordLinks(bufferKey: String, from: String, text: String, timeMs: Long, msgId: String?, toScripts: Boolean = true) {
    val urls = fail.terrible.dev.heidrun.ui.messageUrls(text).toList()
    if (urls.isEmpty()) return
    val netId = splitKey(bufferKey).first
    for (url in urls) {
        _state.update { st -> st.copy(links = withLink(st.links, LinkEntry(netId, bufferKey, from, url, text, timeMs, msgId))) }
        // URL for scripts, with $url; an encrypted line's only when scripts may read those.
        if (toScripts) runCatching {
            scriptEngine.dispatch("URL", fail.terrible.dev.heidrun.script.EventData(
                network = netId, buffer = splitKey(bufferKey).second, from = from, text = text,
                fields = mapOf("url" to url),
            ))
        }
    }
}

/** Shows the Links list, filtered by [filter] (a buffer, nick or part of a link) when given. */
fun IrcViewModel.openLinks(filter: String = "") {
    _state.update { it.copy(screen = AppScreen.LINKS, linksFilter = filter) }
}

fun IrcViewModel.setLinksFilter(filter: String) {
    _state.update { it.copy(linksFilter = filter) }
}

/** Removes one link from the list. */
fun IrcViewModel.dismissLink(entry: LinkEntry) {
    _state.update { st -> st.copy(links = st.links - entry) }
}

/** Empties the Links list. */
fun IrcViewModel.clearLinks() {
    _state.update { it.copy(links = emptyList()) }
}

/** Opens the buffer [entry] was posted in, at its message. */
fun IrcViewModel.openLinkSource(entry: LinkEntry) {
    openMention(MentionEntry(entry.netId, entry.bufferKey, entry.from, entry.text, entry.timeMs, entry.msgId))
}

/** Opens [url] in the browser or the app that handles it. */
internal fun IrcViewModel.openUrl(url: String): Boolean = runCatching {
    appContext.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.isSuccess

/** Opens [url] from the Links screen, or says there that nothing on the phone opens it. */
fun IrcViewModel.openListedLink(url: String) {
    if (!openUrl(url)) feedback(appContext.getString(R.string.links_cant_open, url), Feedback.RESULT)
}

/** Copies [url]. */
internal fun IrcViewModel.copyUrl(url: String) {
    // The links screen says it was copied.
    fail.terrible.dev.heidrun.ui.kit.copyText(appContext, url, confirmation = null)
}

/** The [n]th newest link (1 is the newest), or null. */
internal fun nthNewestLink(list: List<LinkEntry>, n: Int): LinkEntry? = list.getOrNull(list.size - n)

/**
 * /urls [filter] opens the list; /url [n] opens the nth newest link, /url copy [n] copies it and
 * /url clear empties the list. Returns a line to show, or null.
 */
internal fun IrcViewModel.linkCommand(cmd: String, args: String): String? {
    val st = _state.value
    val a = args.trim()
    fun str(id: Int, vararg f: Any) = appContext.getString(id, *f)
    if (cmd == "urls") {
        if (!st.settings.collectLinks) return str(R.string.links_off)
        openLinks(a)
        return null
    }
    val words = a.split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when (words.firstOrNull()?.lowercase(java.util.Locale.ROOT)) {
        "clear" -> { clearLinks(); str(R.string.links_cleared) }
        "copy" -> {
            val e = nthNewestLink(st.links, words.getOrNull(1)?.toIntOrNull() ?: 1) ?: return str(R.string.links_none)
            copyUrl(e.url)
            str(R.string.links_copied, e.url)
        }
        else -> {
            if (!st.settings.collectLinks) return str(R.string.links_off)
            val n = words.firstOrNull()?.toIntOrNull() ?: 1
            val e = nthNewestLink(st.links, n) ?: return str(R.string.links_none)
            if (openUrl(e.url)) str(R.string.links_opening, e.url) else str(R.string.links_cant_open, e.url)
        }
    }
}
