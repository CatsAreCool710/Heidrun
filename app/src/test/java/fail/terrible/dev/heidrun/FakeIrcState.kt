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
    /** The nick the welcome addresses, the client's until a 433 made it pick another. */
    private val welcomeNick = nick

    /** Registered: the welcome is sent, and NICK changes the nick rather than choosing it. */
    @Volatile var registered = false

    /**
     * Services, as each package words and does it: Atheme (Libera, from upstream), Anope 2.x
     * and Ergo's own. Null for a network without them, as EFnet.
     */
    enum class Services { ATHEME, ANOPE, ERGO }
    @Volatile var services: Services? = null

    /** Registered accounts, by casefold, and their passwords; an account owns the nick of its name. */
    private val accounts = HashMap<String, String>()
    /** The account the client is logged in to, by SASL or NickServ; null before. */
    @Volatile var loggedInAs: String? = null

    @Synchronized fun account(name: String, password: String) { accounts[fold(name)] = password }

    /**
     * draft/account-registration: a REGISTER needs a VERIFY with [verifyCode] first, as when
     * the network emails a code. False registers at once.
     */
    @Volatile var registerNeedsVerify = false
    val verifyCode = "39gvcdg4myvnmdcfhvd6exsv4n"
    /** The account and password waiting for VERIFY. */
    private var pendingRegistration: Pair<String, String>? = null

    /** REGISTER {account|*} {email|*} password, answered as the IRCv3 spec words it. */
    private fun register(p: List<String>): List<String> {
        val acct = p.getOrNull(0)?.takeIf { it != "*" } ?: nick
        val pw = p.getOrNull(2) ?: return listOf(":srv FAIL REGISTER UNACCEPTABLE_PASSWORD $acct :No password given")
        return when {
            loggedInAs != null -> listOf(":srv FAIL REGISTER ALREADY_AUTHENTICATED $acct :You're already logged in")
            accounts.containsKey(fold(acct)) -> listOf(":srv FAIL REGISTER ACCOUNT_EXISTS $acct :Account already exists")
            pw.length < 4 -> listOf(":srv FAIL REGISTER WEAK_PASSWORD $acct :Password is too weak")
            registerNeedsVerify -> {
                pendingRegistration = acct to pw
                listOf(":srv REGISTER VERIFICATION_REQUIRED $acct :Account created, pending verification; verification code has been sent to you@example.org")
            }
            else -> {
                accounts[fold(acct)] = pw
                loggedInAs = acct
                listOf(":srv REGISTER SUCCESS $acct :Account successfully registered", ":srv 900 $nick $nick!u@h $acct :You are now logged in as $acct")
            }
        }
    }

    /** VERIFY {account|*} code. */
    private fun verify(p: List<String>): List<String> {
        val acct = p.getOrNull(0)?.takeIf { it != "*" } ?: nick
        val pending = pendingRegistration
        if (pending == null || fold(pending.first) != fold(acct) || p.getOrNull(1) != verifyCode) {
            return listOf(":srv FAIL VERIFY INVALID_CODE $acct :Invalid verification code")
        }
        pendingRegistration = null
        accounts[fold(acct)] = pending.second
        loggedInAs = acct
        return listOf(":srv VERIFY SUCCESS $acct :Account successfully registered", ":srv 900 $nick $nick!u@h $acct :You are now logged in as $acct")
    }

    /** QuakeNet's Q, at Q@CServe.quakenet.org, logging in [accounts] by AUTH or CHALLENGEAUTH. */
    @Volatile var quakeNetQ = false
    /** The challenge Q last gave, which CHALLENGEAUTH answers. */
    private var qChallenge: String? = null
    private fun q(text: String) = ":Q!TheQBot@CServe.quakenet.org NOTICE $nick :$text"

    /** Q answering [text], in newserv's words (chanserv/authcmds). */
    private fun qAnswer(text: String): List<String> {
        val w = text.trim().split(Regex(" +"))
        fun loggedIn(acct: String): List<String> { loggedInAs = acct; return listOf(q("You are now logged in as $acct.")) }
        val bad = listOf(q("Username or password incorrect."))
        return when (w[0].uppercase()) {
            "CHALLENGE" -> {
                val c = (1..16).joinToString("") { "%02x".format((it * 37) and 0xff) }
                qChallenge = c
                listOf(q("CHALLENGE $c HMAC-MD5 HMAC-SHA-1 HMAC-SHA-256 LEGACY-MD5"))
            }
            "AUTH" -> {
                val user = w.getOrNull(1) ?: return bad
                if (accounts[fold(user)] == w.getOrNull(2)) loggedIn(user) else bad
            }
            "CHALLENGEAUTH" -> {
                val user = w.getOrNull(1) ?: return bad
                val c = qChallenge.also { qChallenge = null } ?: return bad
                val pw = accounts[fold(user)] ?: return bad
                if (w.getOrNull(3) != "HMAC-SHA-256") return bad
                // From QuakeNet's own description: key = H(user lowered + ":" + H(password up to 10)),
                // response = HMAC-H(key, challenge), every hash as lowercase hex.
                fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
                fun h(s: String) = hex(java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray()))
                val key = h(fold(user) + ":" + h(pw.take(10)))
                val mac = javax.crypto.Mac.getInstance("HmacSHA256").apply { init(javax.crypto.spec.SecretKeySpec(key.toByteArray(), "HmacSHA256")) }
                if (w.getOrNull(2) == hex(mac.doFinal(c.toByteArray()))) loggedIn(user) else bad
            }
            else -> listOf(q("Unknown command ${w[0].uppercase()}.  Type SHOWCOMMANDS for a list of available commands."))
        }
    }

    /** A new connection: not yet registered or logged in, its old session gone from the channels. */
    @Synchronized fun newConnection() {
        for (c in channels.values) c.members.remove(fold(nick))
        registered = false
        loggedInAs = null
        saslMech = null
        scramServerFirst = ""
        scramAuthMessage = ""
        nick = welcomeNick
    }

    /** [line] from the welcome, addressed to the client's nick now. */
    fun toClient(line: String): String {
        val words = line.split(' ').toMutableList()
        if (words.size > 2 && words[2] == welcomeNick) words[2] = nick
        return words.joinToString(" ")
    }

    private val nickServ get() = "NickServ!NickServ@services.test"
    private fun ns(text: String) = ":$nickServ NOTICE $nick :$text"

    /** What services say once the client is welcomed: asking it to identify, if its nick is registered. */
    @Synchronized fun afterWelcome(): List<String> {
        val s = services ?: return emptyList()
        if (!accounts.containsKey(fold(nick)) || loggedInAs?.let { fold(it) } == fold(nick)) return emptyList()
        return when (s) {
            // modules/nickserv/main.c
            Services.ATHEME -> listOf(ns("This nickname is registered. Please choose a different nickname, or identify via \u0002/msg NickServ IDENTIFY $nick <password>\u0002"))
            // Anope 2.1, modules/nickserv
            Services.ANOPE -> listOf(
                ns("This nickname is registered and has protection enabled. If it belongs to you, type \u0002/msg NickServ IDENTIFY $nick \u001Fpassword\u001F\u0002 to identify to your account."),
                ns("Your nickname will be changed in 1 minute if you do not identify."),
            )
            // Ergo holds a reserved nick at registration instead, so says nothing here.
            Services.ERGO -> emptyList()
        }
    }

    /** The mechanism the client chose, and where a SCRAM exchange has got to. */
    private var saslMech: String? = null
    private var scramUser = ""
    private var scramClientFirstBare = ""
    private var scramServerFirst = ""
    private var scramSalted: ByteArray? = null
    private var scramAuthMessage = ""

    private fun ok(user: String): List<String> {
        loggedInAs = user
        saslMech = null
        return listOf(":srv 900 $nick $nick!u@h $user :You are now logged in as $user", ":srv 903 $nick :SASL authentication successful")
    }
    private fun failed(): List<String> { saslMech = null; return listOf(":srv 904 $nick :SASL authentication failed") }

    /** SASL logs in only as the nick, as BitlBee has it: another username gets 902 and nothing more. */
    @Volatile var saslNickOnly = false
    private fun notTheNick(user: String): List<String>? =
        if (saslNickOnly && user != nick) { saslMech = null; listOf(":srv 902 $nick :Your SASL username does not match your nickname") } else null

    /**
     * SASL, as the server's side of it: PLAIN, "authzid\0authcid\0password" as base64, and
     * SCRAM-SHA-256 as RFC 5802 and 7677 have it, where the password itself is never sent.
     */
    private fun sasl(param: String, acked: Set<String>): List<String> {
        if ("sasl" !in acked) return listOf(":srv 421 $nick AUTHENTICATE :Unknown command")
        if (param == "*") { saslMech = null; return listOf(":srv 906 $nick :SASL authentication aborted") }
        if (saslMech == null) {
            return when (param.uppercase()) {
                "PLAIN", "SCRAM-SHA-256" -> { saslMech = param.uppercase(); listOf("AUTHENTICATE +") }
                else -> listOf(":srv 908 $nick PLAIN,SCRAM-SHA-256 :are available SASL mechanisms", ":srv 904 $nick :SASL authentication failed")
            }
        }
        val b64 = java.util.Base64.getDecoder()
        val text = if (param == "+") "" else runCatching { String(b64.decode(param), Charsets.UTF_8) }.getOrNull() ?: return failed()
        return if (saslMech == "PLAIN") {
            val parts = text.split('\u0000')
            if (parts.size == 3) notTheNick(parts[1])?.let { return it }
            if (parts.size == 3 && accounts[fold(parts[1])] == parts[2]) ok(parts[1]) else failed()
        } else scram(text)
    }

    private fun hmac(key: ByteArray, data: String): ByteArray =
        javax.crypto.Mac.getInstance("HmacSHA256").run { init(javax.crypto.spec.SecretKeySpec(key, "HmacSHA256")); doFinal(data.toByteArray()) }

    private fun scram(text: String): List<String> {
        val b64 = java.util.Base64.getEncoder()
        return when {
            // client-first: "n,,n=user,r=nonce"
            scramServerFirst.isEmpty() -> {
                scramClientFirstBare = text.substringAfter(",,")
                val attrs = scramClientFirstBare.split(',').associate { it.substringBefore('=') to it.substringAfter('=') }
                scramUser = attrs["n"].orEmpty()
                notTheNick(scramUser)?.let { scramClientFirstBare = ""; return it }
                val password = accounts[fold(scramUser)]
                val salt = "heidrun-test-salt".toByteArray()
                // An unknown user is answered all the same, and fails at the proof.
                scramSalted = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(javax.crypto.spec.PBEKeySpec((password ?: "\u0000none").toCharArray(), salt, 4096, 256)).encoded
                scramServerFirst = "r=${attrs["r"]}servernonce,s=${b64.encodeToString(salt)},i=4096"
                listOf("AUTHENTICATE " + b64.encodeToString(scramServerFirst.toByteArray()))
            }
            // client-final: "c=biws,r=nonce,p=proof"; answered with the server's signature.
            scramAuthMessage.isEmpty() -> {
                val withoutProof = text.substringBeforeLast(",p=")
                val proof = java.util.Base64.getDecoder().decode(text.substringAfterLast(",p="))
                scramAuthMessage = "$scramClientFirstBare,$scramServerFirst,$withoutProof"
                val salted = scramSalted!!
                val clientKey = hmac(salted, "Client Key")
                val storedKey = java.security.MessageDigest.getInstance("SHA-256").digest(clientKey)
                val signature = hmac(storedKey, scramAuthMessage)
                val expected = ByteArray(clientKey.size) { (clientKey[it].toInt() xor signature[it].toInt()).toByte() }
                if (accounts[fold(scramUser)] == null || !proof.contentEquals(expected)) {
                    scramServerFirst = ""; scramAuthMessage = ""
                    return failed()
                }
                val serverSignature = hmac(hmac(salted, "Server Key"), scramAuthMessage)
                listOf("AUTHENTICATE " + b64.encodeToString("v=${b64.encodeToString(serverSignature)}".toByteArray()))
            }
            // The client's "+" once it has checked the server: logged in.
            else -> { scramServerFirst = ""; scramAuthMessage = ""; ok(scramUser) }
        }
    }

    /** NickServ slow to answer: its answers wait in [heldNickServ] until [takeHeldNickServ]. */
    @Volatile var holdNickServ = false
    private val heldNickServ = mutableListOf<String>()

    @Synchronized fun takeHeldNickServ(): List<String> = heldNickServ.toList().also { heldNickServ.clear() }

    private fun nickServ(text: String): List<String> {
        val answer = nickServAnswer(text)
        if (!holdNickServ) return answer
        heldNickServ += answer
        return emptyList()
    }

    /** NickServ answering [text], in the words of the services package. */
    private fun nickServAnswer(text: String): List<String> {
        val s = services ?: return listOf(":srv 401 $nick NickServ :No such nick/channel")
        val words = text.trim().split(Regex("\\s+"))
        val me = nick
        return when (words.firstOrNull()?.uppercase()) {
            "IDENTIFY" -> {
                val (acct, pass) = if (words.size >= 3) words[1] to words[2] else me to words.getOrNull(1)
                if (accounts[fold(acct)] != null && accounts[fold(acct)] == pass) {
                    loggedInAs = acct
                    when (s) {
                        Services.ATHEME -> listOf(ns("You are now identified for \u0002$acct\u0002."))
                        Services.ANOPE -> listOf(ns("Password accepted - you are now recognized."))
                        Services.ERGO -> listOf(ns("You're now logged in as $acct"), ":srv 900 $me $me!u@h $acct :You are now logged in as $acct")
                    }
                } else when (s) {
                    Services.ATHEME -> listOf(ns("Invalid password for \u0002$acct\u0002."))
                    Services.ANOPE -> listOf(ns("Password incorrect."))
                    Services.ERGO -> listOf(ns("Authentication failed: Invalid account credentials"))
                }
            }
            // Atheme's ghost.c and Ergo's GHOST: whoever holds a nick of your account is disconnected.
            "GHOST" -> {
                val target = words.getOrNull(1) ?: return emptyList()
                // Anope 2 has RECOVER instead. Its unknown-command wording isn't confirmed from its
                // source; what matters is that it says it doesn't know the command.
                if (s == Services.ANOPE) return listOf(ns("Unknown command \u0002GHOST\u0002.  \"/msg NickServ HELP\" for help."))
                val holder = users[fold(target)]
                when {
                    loggedInAs?.let { fold(it) } != fold(target) -> listOf(ns(if (s == Services.ERGO) "You don't own that nick" else "You may not ghost \u0002$target\u0002."))
                    holder == null -> listOf(ns(if (s == Services.ERGO) "No such nick" else "\u0002$target\u0002 is not online."))
                    s == Services.ERGO -> listOf(":${mask(target)} QUIT :GHOSTed by $me")
                    else -> listOf(":${mask(target)} QUIT :Killed (NickServ (GHOST command used by $me))", ns("\u0002$target\u0002 has been ghosted."))
                }
            }
            // Anope 2's ns_recover.cpp: the holder, logged in to the same account, is killed.
            "RECOVER" -> {
                val target = words.getOrNull(1) ?: return emptyList()
                // Ergo's from irc/services.go; Atheme's isn't confirmed from its source.
                if (s != Services.ANOPE) return listOf(ns(if (s == Services.ERGO) "Unknown command. To see available commands, run: /NS HELP" else "Invalid command. Use \u0002/msg NickServ help\u0002 for a command listing."))
                val holder = users[fold(target)]
                when {
                    loggedInAs?.let { fold(it) } != fold(target) -> listOf(ns("Access denied."))
                    holder == null -> listOf(ns("No one is using your nick, and services are not holding it."))
                    else -> listOf(":${mask(target)} QUIT :Killed (NickServ (RECOVER command used by $me))", ns("Ghost with your nick has been killed."))
                }
            }
            else -> emptyList()
        }
    }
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
                // Before the welcome there's no nick to address: "*".
                val to = p.getOrNull(0) ?: return listOf(":srv 431 ${if (registered) me else "*"} :No nickname given")
                when {
                    !to.matches(Regex("[A-Za-z\\[\\]\\\\`_^{|}][A-Za-z0-9\\[\\]\\\\`_^{|}-]*")) -> listOf(":srv 432 ${if (registered) me else "*"} $to :Erroneus nickname")
                    users.containsKey(fold(to)) -> listOf(":srv 433 ${if (registered) me else "*"} $to :Nickname is already in use")
                    // During registration a free nick is just taken, with nothing said.
                    !registered -> { nick = to; emptyList() }
                    else -> listOf(":${mask(me)} NICK :$to")
                }
            }
            "AUTHENTICATE" -> sasl(p.getOrNull(0) ?: return null, acked)
            "REGISTER" -> if ("draft/account-registration" in acked) register(p) else listOf(":srv 421 $me REGISTER :Unknown command")
            "VERIFY" -> if ("draft/account-registration" in acked) verify(p) else listOf(":srv 421 $me VERIFY :Unknown command")
            "NICKSERV", "NS" -> nickServ(p.joinToString(" "))
            "PRIVMSG" -> when {
                p.getOrNull(0)?.let { fold(it.substringBefore('@')) } == "nickserv" -> nickServ(p.getOrNull(1).orEmpty())
                quakeNetQ && p.getOrNull(0)?.let { fold(it) } == "q@cserve.quakenet.org" -> qAnswer(p.getOrNull(1).orEmpty())
                else -> null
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
