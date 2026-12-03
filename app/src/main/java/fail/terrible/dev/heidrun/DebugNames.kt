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

/**
 * Replaces names in a debug report with stand-ins, for sharing it in public: each nick becomes
 * nick1, nick2…, each channel #chan1…, each network network1…, each server server1.example,
 * user@host and addresses too. The same name always gets the same stand-in, so the report still
 * reads: "nick2 joined #chan1" stays clear about who did what. Best effort: the report is still
 * shown before it's copied, to check.
 */
internal class DebugNames {
    private val given = LinkedHashMap<String, String>()
    private val counts = HashMap<String, Int>()

    private fun standIn(name: String, kind: String, make: (Int) -> String): String =
        given.getOrPut(name.lowercase()) { make(counts.merge(kind, 1, Int::plus)!!) }

    fun network(name: String) { if (name.isNotBlank()) standIn(name, "network") { "network$it" } }
    fun server(host: String) { if (host.isNotBlank()) standIn(host, "server") { "server$it.example" } }
    fun nick(nick: String) { if (nick.isNotBlank()) standIn(nick, "nick") { "nick$it" } }
    fun channel(name: String) { if (name.length > 1) standIn(name, "channel") { "#chan$it" } }

    /** [report] with every name known, and those found in raw lines, replaced. */
    fun hide(report: String): String {
        // Names found in the lines themselves: senders' nicks, and channels.
        PREFIX_NICK.findAll(report).forEach { nick(it.groupValues[1]) }
        CHANNEL.findAll(report).map { it.groupValues[1] }.filterNot { STAND_IN.matches(it) }.forEach { channel(it) }
        var out = report
        // Longest first, so "alice_" isn't left as "nick1_".
        for ((name, stand) in given.entries.sortedByDescending { it.key.length }) {
            out = Regex("(?<![\\w\\[\\]\\\\`^{}|.#&-])" + Regex.escape(name) + "(?![\\w\\[\\]\\\\`^{}|-])", RegexOption.IGNORE_CASE)
                .replace(out, Regex.escapeReplacement(stand))
        }
        out = USER_HOST.replace(out, "!user@host")
        out = SERVER_PREFIX.replace(out) { m -> m.value.replace(m.groupValues[1], "server.example") }
        out = IPV4.replace(out, "192.0.2.1")
        out = IPV6.replace(out, "2001:db8::1")
        return out
    }

    private companion object {
        /** ":nick!" at the start of a raw line's source. */
        val PREFIX_NICK = Regex("(?<=[\\s>]):([^\\s!@:]+)!")
        /** A channel name after a space, a colon or a comma. */
        val CHANNEL = Regex("(?<=[\\s:,(])([#&][^\\s,:\\x07]+)")
        val STAND_IN = Regex("#chan\\d+")
        val USER_HOST = Regex("![^\\s@]+@[^\\s:,)]+")
        /** ":irc.example.org " as a raw line's source: a server, with a dot and no "!". */
        val SERVER_PREFIX = Regex("(?<=[\\s>]):([^\\s!@:]*\\.[^\\s!@:]+)(?=\\s)")
        val IPV4 = Regex("(?<![\\d.])\\d{1,3}(?:\\.\\d{1,3}){3}(?![\\d.])")
        /** Four groups or more, so a time such as 21:37:01 isn't taken for one. */
        val IPV6 = Regex("(?<![\\w:])(?:[0-9a-fA-F]{1,4}:){3,7}[0-9a-fA-F]{1,4}(?![\\w:])")
    }
}
