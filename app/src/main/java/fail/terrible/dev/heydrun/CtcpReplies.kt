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

/** What a CTCP reply's variables stand for. */
internal data class CtcpReplyValues(
    val version: String,
    val sysname: String,
    val sysrelease: String,
    val sysarch: String,
    val nick: String,
    val realname: String,
    val time: String,
)

private val CTCP_REPLY_VAR = Regex("""\$(\$|sysname|sysrelease|sysarch|[JjNYZ])""")

/**
 * Fills in irssi's variables in a CTCP reply of the user's own, as irssi's ctcp_version_reply
 * ("irssi v$J - running on $sysname $sysarch") and ctcp_userinfo_reply ("$Y") have them: $J the
 * version ($j too), $sysname, $sysrelease and $sysarch the system, $N the nick, $Y the real name,
 * $Z the time and $$ a dollar sign. Anything else is left as written.
 */
internal fun expandCtcpReply(template: String, v: () -> CtcpReplyValues): String =
    if ('$' !in template) template else expandCtcpReply(template, v())

internal fun expandCtcpReply(template: String, v: CtcpReplyValues): String =
    CTCP_REPLY_VAR.replace(template) { m ->
        when (m.groupValues[1]) {
            "$" -> "$"
            "J", "j" -> v.version
            "sysname" -> v.sysname
            "sysrelease" -> v.sysrelease
            "sysarch" -> v.sysarch
            "N" -> v.nick
            "Y" -> v.realname
            "Z" -> v.time
            else -> m.value
        }
    }
