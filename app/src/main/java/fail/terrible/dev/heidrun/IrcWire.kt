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

import java.net.InetAddress
import java.net.UnknownHostException
import java.util.Locale

/**
 * Case-fold [s] under the ISUPPORT CASEMAPPING [caseMapping], shared by IrcClient.casefold() and
 * the ViewModel. rfc1459 and rfc1459-strict fold A-Z and the []\\{}| pairs (plain rfc1459 also ^
 * and ~); ascii folds A-Z only; anything else, such as PRECIS's rfc7613 and rfc8265, uses full
 * Unicode lowercasing alone.
 */
internal fun ircCasefold(s: String, caseMapping: String): String {
    val cm = caseMapping.lowercase(Locale.ROOT)
    val sb = StringBuilder(s.length)
    for (ch0 in s) {
        var ch = ch0
        if (ch in 'A'..'Z') ch = (ch.code + 32).toChar()
        when (cm) {
            // rfc1459-strict as the spec and Ergo spell it; strict-rfc1459 as older servers do.
            "rfc1459", "rfc1459-strict", "strict-rfc1459" -> {
                ch = when (ch) {
                    '[', '{' -> '{'
                    ']', '}' -> '}'
                    '\\', '|' -> '|'
                    else -> ch
                }
                if (cm == "rfc1459" && (ch == '^' || ch == '~')) ch = '~'
            }
            "ascii" -> { /* ASCII A-Z already handled above */ }
            // Unicode mappings, such as PRECIS's rfc7613 and rfc8265, fold letters only: a[b and
            // a{b are two people there.
            else -> ch = ch.lowercaseChar()
        }
        sb.append(ch)
    }
    return sb.toString()
}

/** Parsed `draft/multiline=max-bytes=4096,max-lines=24` cap value. */
internal data class MultilineLimits(val maxBytes: Int, val maxLines: Int)

/**
 * Parse the multiline cap value. A missing, zero or absurd value means "the server
 * imposes no limit", in which case we still apply a sane one of our own so a hostile
 * or buggy advertisement can't make us build a single batch out of a 50 MB paste.
 */
internal fun parseMultilineLimits(raw: String?): MultilineLimits {
    var bytes = 0
    var lines = 0
    for (tok in (raw ?: "").split(',')) {
        val k = tok.substringBefore('=').trim().lowercase(Locale.ROOT)
        val v = tok.substringAfter('=', "").trim().toIntOrNull() ?: continue
        when (k) {
            "max-bytes" -> bytes = v
            "max-lines" -> lines = v
        }
    }
    return MultilineLimits(
        maxBytes = if (bytes in 1..1_048_576) bytes else 4096,
        maxLines = if (lines in 1..1000) lines else 24,
    )
}

/** Nicknames that reach a network service, lowercased. */
private val SERVICE_NICKS = setOf(
    "nickserv", "chanserv", "authserv", "hostserv", "operserv", "botserv", "memoserv",
    "ns", "cs", "hs", "os", "bs", "ms", "x", "q", "l", "w", "x3", "o3",
)

/**
 * Services' nicks as their software names them, lowercased: Atheme and Anope's, srvx's AuthServ
 * and OpServ, X3's X3 and O3 (its ChanServ and OperServ), Ergo's HistServ, soju's BouncerServ,
 * QuakeNet's Q and Undernet's X. IRC has no
 * standard way to mark a service, so their documented names are what's left to go by.
 */
private val SERVICE_SENDERS = setOf(
    "nickserv", "chanserv", "memoserv", "operserv", "hostserv", "botserv", "global",
    "saslserv", "alis", "infoserv", "groupserv", "helpserv", "statserv", "gameserv",
    "authserv", "opserv", "histserv", "bouncerserv", "q", "x", "x3", "o3",
)

/**
 * Whether [nick] is a network service or a bouncer's own user rather than a person: a documented
 * service name, or a ZNC module's "*status" and the like, which start with "*" by design.
 */
internal fun isServiceNick(nick: String): Boolean {
    val n = nick.lowercase(Locale.ROOT)
    return n in SERVICE_SENDERS || n.startsWith("*")
}

/** Service subcommands whose arguments carry a password. */
private val SERVICE_SECRET_CMDS = setOf(
    "IDENTIFY", "ID", "REGISTER", "SETPASS", "GHOST", "RECOVER", "RELEASE",
    "LOGIN", "AUTH", "PASS", "SASLPASS", "CONFIRM", "RESETPASS",
)

/**
 * [args] with everything after its mode string hidden, when the mode string at [modeIndex]
 * includes a key ('k') and parameters follow it; null otherwise.
 */
private fun hideChannelKey(args: String, modeIndex: Int, hide: (String) -> String): String? {
    val parts = args.split(' ')
    val modes = parts.getOrNull(modeIndex) ?: return null
    if ('k' !in modes || parts.size <= modeIndex + 1) return null
    return hide(parts.take(modeIndex + 1).joinToString(" "))
}

/**
 * [text], as sent to [target], with a services password hidden ("IDENTIFY <hidden>"), for the
 * line that shows a /msg or /notice: it's shown, logged and may be read aloud.
 */
internal fun redactServiceText(target: String, text: String): String {
    val raw = "PRIVMSG $target :$text"
    val red = redactRawLine(raw)
    return if (red == raw) text else red.substringAfter(" :", text)
}

/**
 * [line] as the server buffer's log keeps it, or null to leave it out. It's the log of what the
 * server says: passwords are hidden as in the raw view, and what people say isn't written, as
 * that belongs to their conversations' logs, which have their own switches. A service's notice
 * is kept, as the server buffer shows those.
 */
internal fun serverLogLine(line: String): String? {
    val rest = if (line.startsWith("@")) line.substringAfter(' ', "") else line
    val prefix = if (rest.startsWith(":")) rest.substring(1).substringBefore(' ') else ""
    val body = if (rest.startsWith(":")) rest.substringAfter(' ', "") else rest
    when (body.substringBefore(' ').uppercase(Locale.ROOT)) {
        "PRIVMSG", "TAGMSG" -> return null
        "NOTICE" -> if ('!' in prefix && prefix.substringBefore('!').lowercase(Locale.ROOT) !in SERVICE_NICKS) return null
    }
    return redactRawLine(line)
}

/**
 * Strip credentials from a raw protocol line before it is shown or copied.
 */
internal fun redactRawLine(line: String): String {
    // Tags are never secret and can contain spaces in values, so split them off first.
    val tagPrefix: String
    val rest: String
    if (line.startsWith("@")) {
        val sp = line.indexOf(' ')
        if (sp < 0) return line
        tagPrefix = line.substring(0, sp + 1)
        rest = line.substring(sp + 1)
    } else {
        tagPrefix = ""
        rest = line
    }
    val body = if (rest.startsWith(":")) rest.substringAfter(' ', "") else rest
    val leader = if (rest.startsWith(":")) rest.substring(0, rest.length - body.length) else ""
    val rawVerb = body.substringBefore(' ').uppercase(Locale.ROOT)
    val rawArgs = body.substringAfter(' ', "")

    // MSG, SQUERY and the NICKSERV-as-verb aliases are rewritten to the PRIVMSG form.
    val aliasService = rawVerb.lowercase(Locale.ROOT).takeIf { it in SERVICE_NICKS }
    val verb = when {
        aliasService != null -> "PRIVMSG"
        rawVerb == "MSG" || rawVerb == "SQUERY" -> "PRIVMSG"
        else -> rawVerb
    }
    val args = when {
        aliasService != null -> "$rawVerb $rawArgs"
        else -> rawArgs
    }

    fun hide(keep: String) = tagPrefix + leader + rawVerb + (if (keep.isEmpty()) "" else " $keep") + " <hidden>"

    return when {
        // PASS <password>, and the bouncer form PASS <user>/<network>:<password>.
        verb == "PASS" -> hide("")
        // AUTHENTICATE <base64>. "+" and "*" are protocol markers and the first line is
        // the mechanism name, all of which are worth seeing; only the payload is secret.
        verb == "AUTHENTICATE" && args.isNotBlank() && args != "+" && args != "*" &&
            !(args.length <= 20 && args.all { it.isDigit() || it in 'A'..'Z' || it == '-' }) -> hide("")
        // OPER <name> <password>.
        verb == "OPER" -> hide(args.substringBefore(' '))
        // Services logins sent as a normal message: PRIVMSG NickServ :IDENTIFY <pw>.
        verb == "PRIVMSG" || verb == "NOTICE" -> {
            val target = args.substringBefore(' ')
            val text = args.substringAfter(' ', "").removePrefix(":")
            val svc = target.substringBefore('@').lowercase(Locale.ROOT)
            val cmd = text.substringBefore(' ').uppercase(Locale.ROOT)
            val sub = text.substringAfter(' ', "").substringBefore(' ').uppercase(Locale.ROOT)
            val secretCmd = cmd in SERVICE_SECRET_CMDS || (cmd == "SET" && sub in setOf("PASSWORD", "PASS"))
            // Bouncer commands (BouncerServ, *push, *controlpanel, *status) and the replies that
            // repeat their passwords, from the sender in the prefix.
            val sender = leader.removePrefix(":").substringBefore('!').substringBefore(' ').trim()
            val bouncerMasked = maskBouncerReply(sender, maskBouncerSecrets(target, text))
            when {
                bouncerMasked != text -> "$tagPrefix$leader$rawVerb $target :$bouncerMasked"
                svc !in SERVICE_NICKS || !secretCmd -> line
                aliasService != null -> "$tagPrefix$leader$rawVerb $cmd <hidden>"
                else -> "$tagPrefix$leader$rawVerb $target :$cmd <hidden>"
            }
        }
        // ZNC's own command to a module, ZNC *push set message_uri <secret>, as the bouncer
        // commands above are masked (see zncCommandLine).
        verb == "ZNC" -> {
            val target = args.substringBefore(' ')
            val text = args.substringAfter(' ', "")
            val masked = maskBouncerSecrets(target, text)
            if (masked != text) "$tagPrefix$leader$rawVerb $target $masked" else line
        }
        // draft/account-registration.
        verb == "REGISTER" || verb == "VERIFY" -> hide(args.substringBefore(' '))
        // JOIN <channels> <keys>, as sent. A received JOIN's second parameter is an account.
        verb == "JOIN" && leader.isEmpty() -> {
            val parts = args.split(' ')
            if (parts.size >= 2 && parts[1].isNotEmpty()) hide(parts[0]) else line
        }
        // A channel key set or shown in a mode change, or in the reply to a mode query.
        verb == "MODE" -> hideChannelKey(args, 1, ::hide) ?: line
        verb == "324" -> hideChannelKey(args, 2, ::hide) ?: line
        // soju.im/webpush. The endpoint is a bearer capability: anyone holding it can
        // push to this device, and the p256dh/auth keys let them encrypt a payload it
        // will decrypt and show as a notification. Keep only the subcommand.
        verb == "WEBPUSH" -> hide(args.substringBefore(' '))
        // The server echoes the endpoint back as context on FAIL/WARN/NOTE for WEBPUSH,
        // so the same secret arrives inbound. Keep the shape that identifies the problem
        // (WEBPUSH <code> <subcommand>) and drop everything after it.
        (verb == "FAIL" || verb == "WARN" || verb == "NOTE") &&
            args.substringBefore(' ').equals("WEBPUSH", true) ->
            hide(args.split(' ').take(3).joinToString(" "))
        else -> line
    }
}

/** Vendor client-only tag for read receipts in private messages. Value: the msgid read up to. */
internal const val READ_RECEIPT_TAG = "hexdroid.org/read"

/**
 * The words of a CTCP ACTION, as /me sends, or null when [text] isn't one. The closing \u0001
 * may be missing: a long /me cut off by the server, or a sloppy client. The name counts in any
 * case, as other CTCPs' names do, and an action may have no words after it.
 */
internal fun ctcpActionBody(text: String): String? {
    if (!text.startsWith("\u0001")) return null
    val body = text.drop(1).removeSuffix("\u0001")
    if (!body.startsWith("ACTION", ignoreCase = true)) return null
    return when {
        body.length == 6 -> ""
        body[6] == ' ' -> body.substring(7)
        else -> null
    }
}

/**
 * Milliseconds on a clock that only goes forward, for measuring how long ago something was. The
 * phone's own clock can be set, forward or back, by hand or by the network; this one can't. It
 * stops while the phone sleeps, as a coroutine's delay does. Not a time of day.
 */
internal fun monotonicMs(): Long = System.nanoTime() / 1_000_000L

/**
 * Payload budget in UTF-8 bytes for one PRIVMSG to [target] on a server whose lines are [linelen]
 * long, sent as [nick]: the line less an estimate of the prefix and CRLF. For a FiSH key
 * ([scheme]) the budget is solved for the plaintext, since splitting on the ciphertext would
 * break decryption.
 */
internal fun lineTextBudget(linelen: Int, nick: String, target: String, scheme: fail.terrible.dev.heidrun.crypto.E2eScheme?): Int {
    // What the server adds around the text when it passes it on:
    // ":nick!user@host PRIVMSG <target> :" and CRLF. The host is unknown here, so a cloak's
    // usual 63, and a user's 10; a long nick or channel name leaves less room.
    val overhead = 1 + nick.length + 1 + 10 + 1 + 63 + " PRIVMSG ".length + target.toByteArray(Charsets.UTF_8).size + 2 + 2
    val baseBudget = (linelen - overhead).coerceIn(200, linelen - 10)
    return when (scheme) {
        fail.terrible.dev.heidrun.crypto.E2eScheme.BLOWFISH ->
            ((baseBudget - 5) * 3 / 4) - 15 - 2          // "+OK *" + base64(8 IV + P + <=7 pad)
        // OTR splits its own ciphertext into fragments that fit a line.
        fail.terrible.dev.heidrun.crypto.E2eScheme.OTR, null -> baseBudget
    }.coerceAtLeast(64)
}

/**
 * Split a message into chunks that don't exceed [maxLen] bytes (UTF-8), each sent as a line of
 * its own.
 *
 * A cut falls only between whole characters as people see them, so an emoji made of several
 * code points, such as a flag, a skin tone or a family, or a letter with an accent of its own,
 * is never split in two; and never inside a colour code, whose digits would show as text in the
 * next piece. Bold, a colour and the rest that are on where a piece ends are turned on again at
 * the start of the next, as each line starts plain. Tries to split on a word boundary (space)
 * when one falls in the back half of a chunk.
 */
internal fun splitMessageText(text: String, maxLen: Int): List<String> {
    if (utf8Size(text, 0, text.length) <= maxLen) return listOf(text)

    val cuts = graphemeBounds(text)
    val chunks = mutableListOf<String>()
    var format = LineFormat()
    var start = 0

    while (start < text.length) {
        val reopen = format.codes()
        val budget = (maxLen - utf8Size(reopen, 0, reopen.length)).coerceAtLeast(1)

        // The furthest cut that fits; a character longer than the budget goes whole.
        var end = start
        var used = 0
        var i = start
        while (i < text.length) {
            val cp = text.codePointAt(i)
            used += utf8Size(cp)
            if (used > budget) break
            i += Character.charCount(cp)
            if (cuts[i]) end = i
        }
        if (end == start) {
            end = start + 1
            while (end < text.length && !cuts[end]) end++
        }
        if (end < text.length) end = outsideFormatCode(text, start, end)

        // Decode the candidate slice to find a word-boundary split point.
        val slice = text.substring(start, end)
        val lastSpace = slice.lastIndexOf(' ')
        val cut = if (end < text.length && lastSpace > slice.length / 2) start + lastSpace else end

        val chunk = text.substring(start, cut).trimEnd()
        if (chunk.isNotEmpty()) chunks.add(reopen + chunk)
        format = format.after(text, start, cut)
        start = cut
        // Skip any leading whitespace at the new offset to avoid empty chunks.
        while (start < text.length && text[start] == ' ') start++
    }

    return chunks.filter { it.isNotEmpty() }
}

/** UTF-8 bytes of the code point [cp]. */
private fun utf8Size(cp: Int): Int = when {
    cp < 0x80 -> 1
    cp < 0x800 -> 2
    cp < 0x10000 -> 3
    else -> 4
}

/** UTF-8 bytes of [text] from [from] to [to]. */
private fun utf8Size(text: String, from: Int, to: Int): Int {
    var n = 0
    var i = from
    while (i < to) {
        val cp = text.codePointAt(i)
        n += utf8Size(cp)
        i += Character.charCount(cp)
    }
    return n
}

/**
 * For each index of [text], and its end, whether a line may be cut there: between whole
 * characters as people see them (grapheme clusters).
 */
internal fun graphemeBounds(text: String): BooleanArray {
    val cuts = BooleanArray(text.length + 1)
    val it = java.text.BreakIterator.getCharacterInstance(Locale.ROOT)
    it.setText(text)
    var b = it.first()
    while (b != java.text.BreakIterator.DONE) {
        cuts[b] = true
        b = it.next()
    }
    return cuts
}

/** Where the colour code at [at], a \u0003 or \u0004, ends: past its digits. */
private fun formatCodeEnd(text: String, at: Int): Int {
    val hex = text[at] == '\u0004'
    val most = if (hex) 6 else 2
    fun digit(c: Char) = if (hex) c.isAsciiHexDigit() else c.isAsciiDigit()
    var i = at + 1
    var n = 0
    while (i < text.length && n < most && digit(text[i])) { i++; n++ }
    if (n > 0 && i + 1 < text.length && text[i] == ',' && digit(text[i + 1])) {
        i++
        n = 0
        while (i < text.length && n < most && digit(text[i])) { i++; n++ }
    }
    return i
}

/**
 * [end], or the start of a colour code that [end] would cut through, so its digits stay with
 * it. Not before [start]: a code that alone fills a piece goes whole.
 */
private fun outsideFormatCode(text: String, start: Int, end: Int): Int {
    var j = end - 1
    while (j >= start && j >= end - 14) {
        val c = text[j]
        if (c == '\u0003' || c == '\u0004') {
            if (formatCodeEnd(text, j) <= end) return end
            return if (j > start) j else formatCodeEnd(text, j)
        }
        j--
    }
    return end
}

/** The formatting on at a point in a line, to turn on again at the start of the next one. */
private data class LineFormat(
    val toggles: String = "",
    val colour: String? = null,
    val hexColour: String? = null,
) {
    /** The codes that turn this formatting on, in a line that starts plain. */
    fun codes(): String = toggles + (colour?.let { "\u0003$it" } ?: "") + (hexColour?.let { "\u0004$it" } ?: "")

    /** This formatting after the codes in [text] from [from] to [to]. */
    fun after(text: String, from: Int, to: Int): LineFormat {
        var t = toggles
        var col = colour
        var hex = hexColour
        var i = from
        while (i < to) {
            when (val c = text[i]) {
                '\u0002', '\u001D', '\u001F', '\u001E', '\u0011', '\u0016' ->
                    t = if (c in t) t.replace(c.toString(), "") else t + c
                '\u000F' -> { t = ""; col = null; hex = null }
                '\u0003', '\u0004' -> {
                    val e = formatCodeEnd(text, i)
                    val digits = text.substring(i + 1, e)
                    val was = if (c == '\u0003') col else hex
                    // Two digits each, so a digit the next piece starts with isn't read as part of it.
                    fun norm(d: String) = if (c == '\u0003') d.padStart(2, '0') else d
                    // A colour without a background keeps the one it had.
                    val value = if (digits.isEmpty()) null else {
                        val fg = norm(digits.substringBefore(','))
                        val bg = digits.substringAfter(',', "").takeIf { it.isNotEmpty() }?.let { norm(it) }
                            ?: was?.substringAfter(',', "")?.takeIf { it.isNotEmpty() }
                        if (bg == null) fg else "$fg,$bg"
                    }
                    if (c == '\u0003') col = value else hex = value
                    i = e
                    continue
                }
            }
            i++
        }
        return LineFormat(t, col, hex)
    }
}

/**
 * Split [text] into pieces of at most [maxBytes] UTF-8 bytes, cut only between whole characters
 * as people see them: never inside a code point, nor an emoji of several, such as a flag.
 */
internal fun splitByUtf8Bytes(text: String, maxBytes: Int): List<String> {
    if (utf8Size(text, 0, text.length) <= maxBytes) return listOf(text)
    val cuts = graphemeBounds(text)
    val out = mutableListOf<String>()
    var start = 0
    while (start < text.length) {
        var end = start
        var used = 0
        var i = start
        while (i < text.length) {
            val cp = text.codePointAt(i)
            used += utf8Size(cp)
            if (used > maxBytes) break
            i += Character.charCount(cp)
            if (cuts[i]) end = i
        }
        // One character longer than [maxBytes] goes whole rather than cut into nonsense.
        if (end == start) {
            end = start + 1
            while (end < text.length && !cuts[end]) end++
        }
        out += text.substring(start, end)
        start = end
    }
    return out
}

/**
 * The (label, text) of each multiline batch in [wire], as [buildMultilineWireLines] writes them:
 * the label from the BATCH open's tags, and the text joined as the receiving side joins it, with
 * a line feed before each line not tagged as a continuation.
 */
internal fun multilineBatchTexts(wire: List<String>): List<Pair<String?, String>> {
    val out = mutableListOf<Pair<String?, String>>()
    var label: String? = null
    var text: StringBuilder? = null
    var parts = 0
    for (line in wire) {
        val tags = if (line.startsWith("@")) line.substring(1).substringBefore(' ') else ""
        val rest = if (line.startsWith("@")) line.substringAfter(' ', "") else line
        when {
            rest.startsWith("BATCH +") -> {
                label = tags.split(';').firstOrNull { it.startsWith("label=") }?.substringAfter('=')
                text = StringBuilder()
                parts = 0
            }
            rest.startsWith("BATCH -") -> {
                text?.let { out += label to it.toString() }
                label = null
                text = null
            }
            text != null -> {
                val payload = rest.substringAfter(" :", "")
                val concat = tags.split(';').any { it.endsWith("multiline-concat") }
                if (parts > 0 && !concat) text.append('\n')
                text.append(payload)
                parts++
            }
        }
    }
    return out
}

/**
 * Build the lines that send [lines] to [target] as multiline BATCHes. An input line too long for
 * one PRIVMSG is split with `+draft/multiline-concat`. A message larger than one batch's
 * max-lines/max-bytes becomes consecutive batches; [openTagsFor] is asked for each batch's
 * opening tags, as each is a labeled response of its own.
 */
internal fun buildMultilineWireLines(
    target: String,
    lines: List<String>,
    limits: MultilineLimits,
    perLineBytes: Int,
    batchType: String,
    concatTag: String,
    nextBatchId: () -> String,
    openTagsFor: () -> List<String>,
): List<String> {
    if (lines.isEmpty()) return emptyList()

    // Expand input lines into (payload, isContinuationOfPreviousLine) pairs.
    val inner = mutableListOf<Pair<String, Boolean>>()
    for (raw in lines) {
        val line = raw.replace("\r", "").replace("\n", "")
        if (line.isEmpty()) { inner += "" to false; continue }
        var first = true
        for (piece in splitByUtf8Bytes(line, perLineBytes)) {
            inner += piece to !first
            first = false
        }
    }

    // Spec: a message may not consist entirely of blank lines, and no line feed is
    // appended after the last line, so leading/trailing blanks carry nothing.
    while (inner.isNotEmpty() && inner.first().first.isEmpty()) inner.removeAt(0)
    while (inner.isNotEmpty() && inner.last().first.isEmpty()) inner.removeAt(inner.size - 1)
    if (inner.isEmpty()) return emptyList()

    val out = mutableListOf<String>()
    var i = 0
    while (i < inner.size) {
        var bytes = 0
        var end = i
        while (end < inner.size && end - i < limits.maxLines) {
            // A line after the first is joined by a line feed unless it continues the previous one.
            val joiner = if (end > i && !inner[end].second) 1 else 0
            val b = inner[end].first.toByteArray(Charsets.UTF_8).size + joiner
            if (end > i && bytes + b > limits.maxBytes) break
            bytes += b
            end++
        }
        // Never cut inside a split line: the first message of a batch cannot carry the
        // concat tag, so the remainder would arrive as a separate message.
        if (end < inner.size && inner[end].second) {
            var back = end
            while (back > i && inner[back].second) back--
            if (back > i) end = back
        }
        if (end == i) end = i + 1  // never stall on a single over-budget line
        // Never emit a batch that is entirely blank lines.
        while (end < inner.size && (i until end).all { inner[it].first.isEmpty() }) end++

        val batchId = nextBatchId()
        val tags = openTagsFor()
        val tag = if (tags.isEmpty()) "" else tags.joinToString(";", prefix = "@", postfix = " ")
        out += "${tag}BATCH +$batchId $batchType $target"
        for (j in i until end) {
            val (payload, concat) = inner[j]
            // j > i: an unavoidable mid-run cut (a single line longer than max-lines
            // pieces) drops the tag rather than emitting an invalid leading concat.
            val concatPart = if (concat && j > i) ";$concatTag" else ""
            out += "@batch=$batchId$concatPart PRIVMSG $target :$payload"
        }
        out += "BATCH -$batchId"
        i = end
    }
    return out
}

/**
 * Parse the attributes of `BOUNCER NETWORK <id> <attrs>`, given as `key=value` tokens. A lone `*`
 * means the network was removed.
 */
internal fun parseBouncerNetworkAttrs(
    networkId: String,
    attrTokens: List<String>
): IrcEvent.BouncerNetwork {
    if (attrTokens.size == 1 && attrTokens[0] == "*") {
        return IrcEvent.BouncerNetwork(networkId, removed = true)
    }
    val attrs = LinkedHashMap<String, String>()
    val cleared = mutableSetOf<String>()
    for (tok in attrTokens) {
        if (tok.isEmpty()) continue
        val eq = tok.indexOf('=')
        // A bare key is how message tags spell an empty value, so it clears too.
        val key = (if (eq < 0) tok else tok.substring(0, eq)).lowercase(Locale.ROOT)
        if (key.isEmpty() || key in attrs || key in cleared) continue
        val rawValue = if (eq < 0) "" else tok.substring(eq + 1)
        if (rawValue.isEmpty()) cleared += key else attrs[key] = unescapeIrcTagValue(rawValue)
    }
    return IrcEvent.BouncerNetwork(networkId, attrs, clearedKeys = cleared)
}

/**
 * Encode bouncer network attributes for `BOUNCER ADDNETWORK` / `CHANGENETWORK`: message-tag
 * syntax, one `key=value` per entry joined by `;`. An empty value is written as a bare `key=`,
 * which clears it.
 */
internal fun encodeBouncerNetworkAttrs(attrs: Map<String, String>): String =
    attrs.entries.joinToString(";") { (k, v) -> "$k=${escapeIrcTagValue(v)}" }

/**
 * Resolve [host] to all its addresses with a hard time limit, since the platform resolvers have
 * none. On timeout the resolver thread is abandoned and an UnknownHostException follows the normal
 * connect-failure path. IP literals return immediately.
 */
internal fun resolveAllWithTimeout(
    host: String,
    network: android.net.Network?,
    timeoutMs: Int,
): Array<InetAddress> {
    val task = java.util.concurrent.FutureTask<Array<InetAddress>> {
        network?.getAllByName(host) ?: InetAddress.getAllByName(host)
    }
    Thread(task, "irc-dns-resolve").apply { isDaemon = true; start() }
    return try {
        task.get(timeoutMs.toLong(), java.util.concurrent.TimeUnit.MILLISECONDS)
    } catch (te: java.util.concurrent.TimeoutException) {
        task.cancel(true)
        throw java.net.UnknownHostException(
            "DNS resolution timed out after ${timeoutMs / 1000}s (resolver unresponsive) for $host"
        )
    } catch (ee: java.util.concurrent.ExecutionException) {
        throw ee.cause ?: ee
    }
}

/**
 * Decode the \xHH escapes RPL_ISUPPORT values use for space, '=' and backslash. A malformed
 * escape is kept as written.
 */
internal fun unescapeIsupportValue(value: String): String {
    if (!value.contains("\\x")) return value
    val out = StringBuilder(value.length)
    var i = 0
    while (i < value.length) {
        val c = value[i]
        if (c == '\\' && i + 3 < value.length && value[i + 1] == 'x') {
            val hi = Character.digit(value[i + 2], 16)
            val lo = Character.digit(value[i + 3], 16)
            if (hi >= 0 && lo >= 0) {
                out.append((hi * 16 + lo).toChar())
                i += 4
                continue
            }
        }
        out.append(c)
        i++
    }
    return out.toString()
}
