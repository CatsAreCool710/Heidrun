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
 * The named variables Heidrun fills in: in your own CTCP replies, your quit, part and away
 * messages, aliases, and Post-connect commands. irssi's single letters work too: $J the version
 * ($j as well), $N the nick, $Y the real name and $Z the time. Each is read only when a message
 * uses it, and none needs a permission Heidrun doesn't already have.
 */
internal val CLIENT_VAR_NAMES = listOf(
    "sysname", "sysrelease", "sysarch",
    "manufacturer", "model", "device", "sdk", "soc", "cpu", "gpu", "memory", "storage",
    "resolution", "refresh", "locale", "kernel", "patch", "battery", "uptime", "network", "screenreader",
    "usermode",
    // As /sysinfo's parts give them.
    "app", "graphics", "batteryhealth", "power", "chip", "cpufreq", "gles", "display", "screen", "screens", "fold", "hardware", "features", "cameras", "haptics", "audio", "keyboards", "keyboard", "developer",
    "sensors", "software", "sleep", "netdetail", "accessibility", "heidrun", "automation", "services", "build", "baseband",
    "timezone", "carrier", "privateaddresses", "publicaddresses", "devicename",
    "charging", "codecs", "drm", "inputs", "state", "region", "security", "dns", "traffic", "restarts", "wifi",
    "heidrunuse", "volumes", "ircserver",
    // What's playing, as /np has it.
    "track", "title", "artist", "album", "player", "albumartist", "genre", "year", "tracknumber", "disc",
    "composer", "show", "length", "position", "remaining", "progress", "playstate", "speed", "output", "volume", "link",
)

// Named ones only as whole words, so "$devices" stays as written.
private val CLIENT_VAR = Regex("""\$(\$|(?:""" + CLIENT_VAR_NAMES.joinToString("|") + """)(?![A-Za-z0-9_])|[JjNYZ])""")

// A Post-connect line with a password in it, by its command as a word: logging in (IDENTIFY, ID,
// LOGIN, AUTH, PASS), becoming an operator (OPER), taking a nick back (GHOST, REGAIN, RECOVER,
// RELEASE) or UnrealIRCd's VHOST.
private val LOGIN_LINE = Regex(
    """\b(?:IDENTIFY|ID|LOGIN|AUTH|PASS|OPER|GHOST|REGAIN|RECOVER|RELEASE|VHOST)\b""",
    RegexOption.IGNORE_CASE,
)

/**
 * A Post-connect command with its variables filled in, as in a quit message; a line with a
 * password in it is sent as written, so a password with $ in it isn't changed.
 */
internal fun performLineVars(line: String, lookup: (String) -> String?): String =
    if (LOGIN_LINE.containsMatchIn(line)) line else expandClientVars(line, lookup)

/**
 * [template] with its variables filled in from [lookup], which is asked only for those it has:
 * $$ is a dollar sign, and a variable [lookup] has no value for stays as written.
 */
internal fun expandClientVars(template: String, lookup: (String) -> String?): String {
    if ('$' !in template) return template
    return CLIENT_VAR.replace(template) { m ->
        when (val name = m.groupValues[1]) {
            "$" -> "$"
            "j" -> lookup("J") ?: m.value
            else -> lookup(name) ?: m.value
        }
    }
}
