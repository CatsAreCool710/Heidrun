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

import fail.terrible.dev.heidrun.script.Budget
import fail.terrible.dev.heidrun.script.EngineCallbacks
import fail.terrible.dev.heidrun.script.HexScriptBackend
import fail.terrible.dev.heidrun.script.HttpResult
import fail.terrible.dev.heidrun.script.MediaRef
import fail.terrible.dev.heidrun.script.ScriptView
import org.junit.Assert.assertEquals
import org.junit.Test

/** $networks, $chans, $nicks, $usercount, $topic and $isop and its kin, as a script sees them. */
class ScriptIrcIdentifiersTest {
    private val echoed = mutableListOf<String>()
    private val commands = mutableMapOf<String, Any>()
    private val asked = mutableListOf<String>()

    private val callbacks = object : EngineCallbacks {
        override fun registerEvent(eventName: String, handler: Any) {}
        override fun registerCommand(name: String, handler: Any) { commands[name] = handler }
        override fun echo(buffer: String?, from: String?, text: String) { echoed += text }
        override fun sendMessage(target: String, text: String) {}
        override fun sendRaw(line: String) {}
        override fun setting(key: String): String? = null
        override fun nick(): String = "me"
        override fun log(message: String) {}
        override fun httpGet(url: String, headers: Map<String, String>, onResult: (HttpResult) -> Unit) {}
        override fun httpPost(url: String, body: String, contentType: String?, headers: Map<String, String>, onResult: (HttpResult) -> Unit) {}
        override fun mediaPick(mimeFilter: String, owner: String, userInitiated: Boolean, onResult: (MediaRef?) -> Unit) {}
        override fun mediaUpload(url: String, token: String, field: String?, headers: Map<String, String>, formFields: Map<String, String>, owner: String, onResult: (HttpResult) -> Unit) {}
        override fun raiseEvent(eventName: String, fields: Map<String, String>, args: List<String>) {}
        override fun appCommand(line: String) {}
        override fun uiIntent(kind: String, args: List<String>) {}
        override fun scheduleSignal(delayMs: Long, signal: String, args: List<String>) {}
        override fun mountView(view: ScriptView) {}
        override fun capability(name: String, args: List<String>): String = ""
        override fun ircList(name: String, args: List<String>): List<String> {
            asked += "$name(${args.joinToString(",")})"
            return when (name) {
                "networks" -> listOf("Libera", "Stormux")
                "chans" -> if (args.firstOrNull() == "Stormux") listOf("#a11y") else listOf("#a", "#b")
                "nicks" -> listOf("me", "alice")
                else -> emptyList()
            }
        }
        override fun ircValue(name: String, args: List<String>): String {
            asked += "$name(${args.joinToString(",")})"
            return when (name) {
                "usercount" -> if (args[0] == "#a") "12" else "3"
                "isop" -> (args[1] == "#a").toString()
                "topic" -> "Welcome"
                "server" -> "irc.example.org"
                "away" -> "true"
                "sysinfo" -> if (args.isEmpty()) "Heidrun v1" else "part ${args[0]}"
                else -> ""
            }
        }
    }

    private fun run(script: String, command: String) {
        val b = HexScriptBackend()
        b.start(callbacks, Budget(100_000, 5_000))
        b.loadScript("t", script)
        b.runCommand(commands.getValue(command), "", "net1", "#a")
    }

    @Test
    fun listsAndValuesComeFromTheHost() {
        run(
            """
            alias brag {
              set %ops 0
              set %users 0
              foreach %c ${'$'}chans {
                set %op ${'$'}isop(me, %c)
                if (%op == true) { set %ops ${'$'}calc(%ops + 1) }
                set %users ${'$'}calc(%users + ${'$'}usercount(%c))
              }
              echo ${'$'}chan ${'$'}len(${'$'}networks) networks, ${'$'}len(${'$'}chans) channels, op in %ops, %users people
              echo ${'$'}chan ${'$'}join(${'$'}chans(Stormux), " ")
              echo ${'$'}chan ${'$'}join(${'$'}nicks(#a), " ") ${'$'}topic(#a)
            }
            """.trimIndent(),
            "brag",
        )
        assertEquals(listOf("2 networks, 2 channels, op in 1, 15 people", "#a11y", "me alice Welcome"), echoed)
    }

    @Test
    fun someNeedNoBrackets() {
        run(
            """
            alias where {
              echo ${'$'}chan on ${'$'}server, away ${'$'}away
              echo ${'$'}chan ${'$'}sysinfo / ${'$'}sysinfo(cpu)
            }
            """.trimIndent(),
            "where",
        )
        assertEquals(listOf("on irc.example.org, away true", "Heidrun v1 / part cpu"), echoed)
    }
}
