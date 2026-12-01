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

/**
 * QuakeNet's Q logs you in by CHALLENGEAUTH, which proves the password without sending it: ask Q
 * for a CHALLENGE, then answer with an HMAC of it. Used in place of a Service auth command that
 * sends Q your password with AUTH.
 */

/** Q, by the full address QuakeNet asks logins to be sent to. */
internal const val QUAKENET_Q = "Q@CServe.quakenet.org"

/** The algorithm asked for: the strongest Q offers. */
internal const val QUAKENET_ALGORITHM = "HMAC-SHA-256"

private val Q_AUTH = Regex(
    "^(?:/msg\\s+|PRIVMSG\\s+)(?:Q|Q@CServe\\.quakenet\\.org)\\s+:?AUTH\\s+(\\S+)\\s+(\\S+)\\s*$",
    RegexOption.IGNORE_CASE,
)

/** The username and password in [command] when it's Q's AUTH, as `/msg Q@CServe.quakenet.org AUTH user pass`. */
internal fun quakeNetAuth(command: String): Pair<String, String>? =
    Q_AUTH.find(command.trim())?.let { it.groupValues[1] to it.groupValues[2] }

/** [s] lowercased as IRC's rfc1459 casemapping does, which Q's usernames go by. */
private fun rfc1459Lower(s: String): String = buildString(s.length) {
    for (c in s) append(when (c) {
        in 'A'..'Z' -> c + 32
        '[' -> '{'; ']' -> '}'; '\\' -> '|'; '~' -> '^'
        else -> c
    })
}

private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

/**
 * The CHALLENGEAUTH response to [challenge] for [user] and [password] with [algorithm], as
 * QuakeNet describes it: key = H(lowered username + ":" + H(password's first 10 characters)),
 * response = HMAC-H(key, challenge), every hash in lowercase hex. Null for an algorithm not
 * known here.
 */
internal fun challengeAuthResponse(user: String, password: String, challenge: String, algorithm: String): String? {
    val (digest, mac) = when (algorithm.uppercase(java.util.Locale.ROOT)) {
        "HMAC-SHA-256" -> "SHA-256" to "HmacSHA256"
        "HMAC-SHA-1" -> "SHA-1" to "HmacSHA1"
        else -> return null
    }
    fun h(s: String) = hex(java.security.MessageDigest.getInstance(digest).digest(s.toByteArray(Charsets.UTF_8)))
    val key = h(rfc1459Lower(user) + ":" + h(password.take(10)))
    val m = javax.crypto.Mac.getInstance(mac)
    m.init(javax.crypto.spec.SecretKeySpec(key.toByteArray(Charsets.US_ASCII), mac))
    return hex(m.doFinal(challenge.toByteArray(Charsets.US_ASCII)))
}
