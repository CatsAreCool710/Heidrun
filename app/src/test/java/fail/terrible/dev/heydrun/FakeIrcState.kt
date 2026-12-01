/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun

import java.util.Locale

/**
 * The network a [FakeIrcServer] pretends to be: its people and channels, and what it answers the
 * client, in the forms of the Modern IRC client protocol (modern.ircdocs.horse) as Ergo and
 * Solanum send them. Its world follows what the server says, the test's lines too: a JOIN it
 * sends puts that person in the channel, a NICK renames them, a QUIT takes them away.
 */
internal class FakeIrcState(
    /** The client's nick, until it changes it. */
    @Volatile var nick: String,
) {
    class User(var nick: String, var user: String = "u", var host: String = "h", var realname: String = "", var account: String? = null, var away: String? = null)
    class Channel(val name: String) {
        /** By casefold, the member's status prefixes, "@" or "" and so on. */
        val members = LinkedHashMap<String, String>()
        var topic: String? = null
        var topicBy = "srv"
        var topicAt = 1_700_000_000L
        var modes = "+nt"
        val bans = mutableListOf<String>()
        val quiets = mutableListOf<String>()
        val created = 1_600_000_000L
    }

    private val users = LinkedHashMap<String, User>()
    private val channels = LinkedHashMap<String, Channel>()
    private fun fold(s: String) = s.lowercase(Locale.ROOT)

    /** Someone else on the network; a nick the client asks for that they have is in use. */
    @Synchronized fun user(nick: String, account: String? = null, away: String? = null, realname: String = nick): User =
        users.getOrPut(fold(nick)) { User(nick) }.also { it.account = account; it.away = away; it.realname = realname }

    /** A channel on the network, with [members] in it before the client comes. */
    @Synchronized fun channel(name: String, vararg members: String, topic: String? = null): Channel =
        channels.getOrPut(fold(name)) { Channel(name) }.also { c ->
            for (m in members) {
                val bare = m.trimStart('@', '+', '%', '~', '&')
                users.getOrPut(fold(bare)) { User(bare, realname = bare) }
                c.members[fold(bare)] = m.substring(0, m.length - bare.length)
            }
            if (topic != null) c.topic = topic
        }

    @Synchronized fun channelOf(name: String): Channel? = channels[fold(name)]

    private fun isMe(n: String) = fold(n) == fold(nick)
    private fun mask(n: String): String = if (isMe(n)) "$nick!u@h" else users[fold(n)]?.let { "${it.nick}!${it.user}@${it.host}" } ?: "$n!u@h"

    /** Follows what the server said, the test's lines included. */
    @Synchronized fun observe(line: String) {
        val m = Line.parse(line) ?: return
        val from = m.prefix?.substringBefore('!') ?: return
        if (m.prefix.contains('!') && !isMe(from)) {
            users.getOrPut(fold(from)) { User(from) }.also {
                it.user = m.prefix.substringAfter('!').substringBefore('@'); it.host = m.prefix.substringAfter('@')
            }
        }
        when (m.command) {
            "JOIN" -> m.params.getOrNull(0)?.split(',')?.forEach { ch ->
                val c = channels.getOrPut(fold(ch)) { Channel(ch) }
                // The first in is its operator.
                c.members.putIfAbsent(fold(from), if (c.members.isEmpty()) "@" else "")
            }
            "PART" -> m.params.getOrNull(0)?.split(',')?.forEach { ch -> leave(ch, from) }
            "KICK" -> m.params.getOrNull(1)?.let { who -> m.params.getOrNull(0)?.let { leave(it, who) } }
            "QUIT" -> { for (c in channels.values) c.members.remove(fold(from)); if (!isMe(from)) users.remove(fold(from)) }
            "NICK" -> m.params.getOrNull(0)?.let { to ->
                for (c in channels.values) c.members.remove(fold(from))?.let { p -> c.members[fold(to)] = p }
                if (isMe(from)) nick = to else users.remove(fold(from))?.let { it.nick = to; users[fold(to)] = it }
            }
            "353" -> m.params.getOrNull(2)?.let { ch ->
                val c = channels.getOrPut(fold(ch)) { Channel(ch) }
                for (entry in m.params.last().split(' ').filter { it.isNotBlank() }) {
                    val n = entry.substringBefore('!').trimStart('@', '+', '%', '~', '&')
                    c.members[fold(n)] = entry.substring(0, entry.indexOf(n))
                    if (!isMe(n)) users.getOrPut(fold(n)) { User(n) }
                }
            }
            "TOPIC" -> m.params.getOrNull(0)?.let { ch -> channels[fold(ch)]?.let { it.topic = m.params.getOrNull(1); it.topicBy = from } }
            "AWAY" -> users[fold(from)]?.away = m.params.getOrNull(0)
        }
    }

    private fun leave(ch: String, who: String) {
        val c = channels[fold(ch)] ?: return
        c.members.remove(fold(who))
        if (c.members.isEmpty()) channels.remove(fold(ch))
    }

    /**
     * What the server answers [line] from the client with, or null for a command it leaves to the
     * test. [acked] is what the client has; [quit] is called to close the connection.
     */
    @Synchronized fun answer(line: String, acked: Set<String>, quit: () -> Unit): List<String>? {
        val m = Line.parse(line) ?: return null
        val p = m.params
        val me = nick
        return when (m.command) {
            "NICK" -> {
                val to = p.getOrNull(0) ?: return listOf(":srv 431 $me :No nickname given")
                when {
                    !to.matches(Regex("[A-Za-z\\[\\]\\\\`_^{|}][A-Za-z0-9\\[\\]\\\\`_^{|}-]*")) -> listOf(":srv 432 $me $to :Erroneus nickname")
                    users.containsKey(fold(to)) -> listOf(":srv 433 $me $to :Nickname is already in use")
                    else -> listOf(":${mask(me)} NICK :$to")
                }
            }
            "JOIN" -> p.getOrNull(0)?.split(',')?.flatMap { join(it, acked) }
            "PART" -> p.getOrNull(0)?.split(',')?.map { ch ->
                if (channels[fold(ch)]?.members?.containsKey(fold(me)) != true) ":srv 442 $me $ch :You're not on that channel"
                else ":${mask(me)} PART $ch" + (p.getOrNull(1)?.let { " :$it" } ?: "")
            }
            "NAMES" -> p.getOrNull(0)?.let { names(it, acked) }
            "TOPIC" -> {
                val ch = p.getOrNull(0) ?: return null
                val c = channels[fold(ch)] ?: return listOf(":srv 403 $me $ch :No such channel")
                val to = p.getOrNull(1)
                when {
                    to == null -> topic(c)
                    c.members[fold(me)]?.contains('@') != true && 't' in c.modes -> listOf(":srv 482 $me $ch :You're not channel operator")
                    else -> listOf(":${mask(me)} TOPIC $ch :$to")
                }
            }
            "MODE" -> mode(p)
            "KICK" -> {
                val (ch, who) = (p.getOrNull(0) ?: return null) to (p.getOrNull(1) ?: return null)
                val c = channels[fold(ch)] ?: return listOf(":srv 403 $me $ch :No such channel")
                when {
                    c.members[fold(me)]?.contains('@') != true -> listOf(":srv 482 $me $ch :You're not channel operator")
                    !c.members.containsKey(fold(who)) -> listOf(":srv 441 $me $who $ch :They aren't on that channel")
                    else -> listOf(":${mask(me)} KICK $ch $who :${p.getOrNull(2) ?: me}")
                }
            }
            "WHOIS" -> whois(p.lastOrNull() ?: return null)
            "WHO" -> who(p.getOrNull(0) ?: return null)
            "AWAY" -> if (p.getOrNull(0).isNullOrEmpty()) listOf(":srv 305 $me :You are no longer marked as being away")
                else listOf(":srv 306 $me :You have been marked as being away")
            "LIST" -> listOf(":srv 321 $me Channel :Users  Name") +
                channels.values.filter { 's' !in it.modes }.map { ":srv 322 $me ${it.name} ${it.members.size} :${it.topic.orEmpty()}" } +
                ":srv 323 $me :End of /LIST"
            "ISON" -> listOf(":srv 303 $me :" + p.flatMap { it.split(' ') }.filter { it.isNotBlank() }
                .mapNotNull { users[fold(it)]?.nick }.joinToString(" "))
            "MONITOR" -> monitor(p)
            "QUIT" -> {
                quit()
                null
            }
            else -> null
        }
    }

    private fun join(ch: String, acked: Set<String>): List<String> {
        val me = nick
        val c = channels[fold(ch)]
        if (c?.members?.containsKey(fold(me)) == true) return emptyList()
        // In order: the JOIN, its topic, and its names (modern.ircdocs.horse, JOIN).
        val joinLine = if ("extended-join" in acked) ":${mask(me)} JOIN $ch * :r" else ":${mask(me)} JOIN $ch"
        observe(joinLine)
        val chan = channels[fold(ch)]!!
        return listOf(joinLine) + (if (chan.topic != null) topic(chan) else emptyList()) + names(ch, acked)
    }

    private fun topic(c: Channel): List<String> = if (c.topic == null) listOf(":srv 331 $nick ${c.name} :No topic is set")
        else listOf(":srv 332 $nick ${c.name} :${c.topic}", ":srv 333 $nick ${c.name} ${c.topicBy} ${c.topicAt}")

    private fun names(ch: String, acked: Set<String>): List<String> {
        val c = channels[fold(ch)] ?: return listOf(":srv 366 $nick $ch :End of /NAMES list")
        val each = c.members.map { (f, prefix) ->
            val shown = if ("multi-prefix" in acked) prefix else prefix.take(1)
            val n = if (fold(nick) == f) nick else users[f]?.nick ?: f
            shown + if ("userhost-in-names" in acked) mask(n) else n
        }
        val symbol = if ('s' in c.modes) "@" else "="
        return listOf(":srv 353 $nick $symbol ${c.name} :${each.joinToString(" ")}", ":srv 366 $nick ${c.name} :End of /NAMES list")
    }

    private fun mode(p: List<String>): List<String>? {
        val me = nick
        val target = p.getOrNull(0) ?: return null
        if (!target.startsWith("#")) {
            return if (p.size < 2) listOf(":srv 221 $me +i") else listOf(":$me MODE $me :${p[1]}")
        }
        val c = channels[fold(target)] ?: return listOf(":srv 403 $me $target :No such channel")
        val change = p.getOrNull(1) ?: return listOf(":srv 324 $me ${c.name} ${c.modes}", ":srv 329 $me ${c.name} ${c.created}")
        // A list asked for: "+b" with no mask (Solanum's 728 puts the q before each mask).
        if (p.size == 2 && change.trimStart('+') in setOf("b", "q")) {
            return if (change.trimStart('+') == "b") {
                c.bans.map { ":srv 367 $me ${c.name} $it op!o@h 1700000000" } + ":srv 368 $me ${c.name} :End of Channel Ban List"
            } else {
                c.quiets.map { ":srv 728 $me ${c.name} q $it op!o@h 1700000000" } + ":srv 729 $me ${c.name} q :End of Channel Quiet List"
            }
        }
        if (c.members[fold(me)]?.contains('@') != true) return listOf(":srv 482 $me ${c.name} :You're not channel operator")
        return listOf(":${mask(me)} MODE ${c.name} " + p.drop(1).joinToString(" "))
    }

    private fun whois(target: String): List<String> {
        val me = nick
        val u = if (isMe(target)) User(nick, realname = "r") else users[fold(target)]
            ?: return listOf(":srv 401 $me $target :No such nick/channel", ":srv 318 $me $target :End of /WHOIS list")
        val chans = channels.values.mapNotNull { c -> c.members[fold(u.nick)]?.let { it.take(1) + c.name } }
        return buildList {
            add(":srv 311 $me ${u.nick} ${u.user} ${u.host} * :${u.realname}")
            if (chans.isNotEmpty()) add(":srv 319 $me ${u.nick} :${chans.joinToString(" ")}")
            add(":srv 312 $me ${u.nick} srv :A test server")
            u.away?.let { add(":srv 301 $me ${u.nick} :$it") }
            add(":srv 671 $me ${u.nick} :is using a secure connection")
            u.account?.let { add(":srv 330 $me ${u.nick} $it :is logged in as") }
            add(":srv 317 $me ${u.nick} 0 1700000000 :seconds idle, signon time")
            add(":srv 318 $me ${u.nick} :End of /WHOIS list")
        }
    }

    private fun who(mask: String): List<String> {
        val me = nick
        val c = channels[fold(mask)]
        val rows = if (c != null) c.members.map { (f, prefix) -> (if (fold(me) == f) User(me, realname = "r") else users[f] ?: User(f)) to prefix }
            else listOfNotNull((if (isMe(mask)) User(me, realname = "r") else users[fold(mask)])?.let { it to "" })
        return rows.map { (u, prefix) ->
            ":srv 352 $me ${c?.name ?: "*"} ${u.user} ${u.host} srv ${u.nick} ${if (u.away != null) "G" else "H"}${prefix.take(1)} :0 ${u.realname}"
        } + ":srv 315 $me $mask :End of WHO list"
    }

    private fun monitor(p: List<String>): List<String>? {
        val me = nick
        val names = p.getOrNull(1)?.split(',')?.filter { it.isNotBlank() }.orEmpty()
        return when (p.getOrNull(0)) {
            "+", "S" -> {
                val (on, off) = names.partition { users.containsKey(fold(it)) }
                listOfNotNull(
                    on.takeIf { it.isNotEmpty() }?.let { ":srv 730 $me :" + it.joinToString(",") { n -> mask(n) } },
                    off.takeIf { it.isNotEmpty() }?.let { ":srv 731 $me :" + it.joinToString(",") },
                )
            }
            else -> emptyList()
        }
    }

    /** A line as the client sends it: tags, an optional prefix, the command and its parameters. */
    class Line(val prefix: String?, val command: String, val params: List<String>) {
        companion object {
            fun parse(raw: String): Line? {
                var s = raw
                if (s.startsWith("@")) s = s.substringAfter(' ', "")
                var prefix: String? = null
                if (s.startsWith(":")) { prefix = s.substring(1).substringBefore(' '); s = s.substringAfter(' ', "") }
                val trailing = s.indexOf(" :").takeIf { it >= 0 }
                val head = if (trailing != null) s.substring(0, trailing) else s
                val words = head.split(' ').filter { it.isNotEmpty() }
                val command = words.firstOrNull()?.uppercase(Locale.ROOT) ?: return null
                val params = words.drop(1) + listOfNotNull(trailing?.let { s.substring(it + 2) })
                return Line(prefix, command, params)
            }
        }
    }
}
