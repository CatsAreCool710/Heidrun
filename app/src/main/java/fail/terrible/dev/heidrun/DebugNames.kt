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
    /** The username sent at login, which can be your own name. */
    fun user(name: String) { if (name.length > 1) standIn(name, "user") { "user$it" } }

    /** [report] with every name known, and those found in raw lines, replaced. */
    fun hide(report: String): String {
        // Names found in the lines themselves: senders' nicks, and channels.
        PREFIX_NICK.findAll(report).forEach { nick(it.groupValues[1]) }
        CHANNEL.findAll(report).map { it.groupValues[1] }.filterNot { STAND_IN.matches(it) }.forEach { channel(it) }
        // And what each raw line names by its command; real names are replaced on their own line.
        var out = RAW_LINE.replace(report) { m -> m.groupValues[1] + learn(m.groupValues[2]) }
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

    /** A name from a raw line, if it can be one: not "*", a mask, a number or a channel. */
    private fun named(name: String?, kind: (String) -> Unit) {
        val n = name?.substringBefore('!') ?: return
        if (n.length > 1 && NAME.matches(n)) kind(n)
    }

    /** Learns the names in one raw [line], and gives it back with any real name replaced. */
    private fun learn(line: String): String {
        var rest = line
        if (rest.startsWith("@")) {
            val tags = rest.substringBefore(' ')
            ACCOUNT_TAG.find(tags)?.let { named(it.groupValues[1], ::nick) }
            rest = rest.substringAfter(' ', "")
        }
        if (rest.startsWith(":")) rest = rest.substringAfter(' ', "")
        val trailingAt = rest.indexOf(" :").takeIf { it >= 0 }
        val words = (if (trailingAt != null) rest.substring(0, trailingAt) else rest).split(' ').filter { it.isNotEmpty() }
        val trailing = trailingAt?.let { rest.substring(it + 2) }
        val params = words.drop(1) + listOfNotNull(trailing)
        fun p(i: Int) = params.getOrNull(i)
        var realName = false
        when (words.firstOrNull()?.uppercase()) {
            "NICK", "INVITE", "WHOIS", "WHOWAS", "ACCOUNT" -> named(p(0), ::nick)
            "PRIVMSG", "NOTICE", "TAGMSG" -> p(0)?.split(',')?.forEach { named(it, ::nick) }
            "KICK" -> p(1)?.split(',')?.forEach { named(it, ::nick) }
            "MODE" -> params.drop(2).forEach { named(it, ::nick) }
            "JOIN" -> if (params.size >= 3) { named(p(1), ::nick); realName = true }
            "CHGHOST" -> p(1)?.let { server(it) }
            "SETNAME" -> realName = true
            "USER" -> { p(0)?.let { user(it) }; realName = true }
            // The server's own name, and the network's as the server gives it.
            "004" -> p(1)?.let { server(it) }
            "005" -> params.forEach { if (it.startsWith("NETWORK=")) network(it.substringAfter('=')) }
            "353" -> trailing?.split(' ')?.forEach { named(it.trimStart('~', '&', '@', '%', '+'), ::nick) }
            "303", "730", "731" -> trailing?.split(' ', ',')?.forEach { named(it, ::nick) }
            "311", "314" -> { named(p(1), ::nick); p(3)?.let { server(it) }; realName = true }
            "352" -> { named(p(5), ::nick); p(3)?.let { server(it) }; realName = true }
            "330" -> { named(p(1), ::nick); named(p(2), ::nick) }
            "900" -> named(p(2), ::nick)
            "301", "307", "312", "313", "317", "318", "319", "320", "338", "378", "379", "671", "276",
            "341", "401", "406", "432", "433", "436", "437", "441", "443", "369" -> named(p(1), ::nick)
        }
        if (!realName || trailingAt == null) return line
        // A WHO reply's trailing part starts with the hop count, which stays.
        val hops = if (words.firstOrNull() == "352") trailing!!.substringBefore(' ', "") + " " else ""
        return line.substring(0, line.length - trailing!!.length) + hops + "Real Name"
    }

    private companion object {
        /** A raw line in the report: its time and direction, then the line. */
        val RAW_LINE = Regex("(?m)^(\\s*\\S+ (?:<<|>>) )(.*)$")
        val ACCOUNT_TAG = Regex("[@;]account=([^;\\s]+)")
        /** What a nick or account name can be. */
        val NAME = Regex("[A-Za-z\\[\\]\\\\`_^{|}][^\\s!@,:*?]*")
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
