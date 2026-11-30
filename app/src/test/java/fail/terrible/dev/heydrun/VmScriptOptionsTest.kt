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

import fail.terrible.dev.heydrun.script.ScriptOption
import fail.terrible.dev.heydrun.script.scriptOptions
import org.junit.Assert.assertEquals
import org.junit.Test

/** A script's own switches on the Scripts screen, from its header, and what the script reads. */
class VmScriptOptionsTest : VmTest() {
    private val greeter = """
        ; A greeter.
        ; @option %greet on Say hello when someone joins
        ; @option quiet off Keep it short
        alias t { echo -a hi }
    """.trimIndent()

    @Test
    fun theHeaderSaysWhatSwitchesThereAre() {
        assertEquals(
            listOf(ScriptOption("greet", "Say hello when someone joins", true), ScriptOption("quiet", "Keep it short", false)),
            scriptOptions(greeter),
        )
        // Only in the header, before the code.
        assertEquals(emptyList<ScriptOption>(), scriptOptions("alias t { }\n; @option %late on Too late"))
    }

    private val counter = """
        ; @option %greet on Say hello
        ; @option %count number=5 How many
        ; @option %greeting text="Hello there" Greeting
        ; @help hello Says hello, as often as you set
        alias hello { echo -a %greeting }
    """.trimIndent()

    @Test
    fun numberAndTextOptionsAreRead() {
        val (_, count, greeting) = scriptOptions(counter)
        assertEquals(ScriptOption("count", "How many", false, ScriptOption.Kind.NUMBER, "5"), count)
        assertEquals(ScriptOption("greeting", "Greeting", false, ScriptOption.Kind.TEXT, "Hello there"), greeting)
    }

    @Test
    fun setChangesShowsAndResetsAScriptsOptions() {
        val h = app()
        h.vm.scriptManager.install("counter.hex", counter)
        h.vm.scriptManager.setEnabled("counter.hex", true)
        fun read(v: String) = h.vm.scriptEngine.evaluate("%$v", h.netId, "*server*")
        fun type(line: String) = h.vm.sendInput(line, h.vm.bufKey(h.netId, "*server*"))
        fun said(text: String) = h.lines("*server*").any { text in it }

        assertEquals("5", read("count"))
        assertEquals("Hello there", read("greeting"))
        type("/set counter.count 7")
        h.waitFor { said("counter.count = 7") }
        assertEquals("7", read("count"))
        type("/set counter.greeting Hi, all")
        h.waitFor { said("counter.greeting = Hi, all") }
        assertEquals("Hi, all", read("greeting"))
        type("/set counter.greet off")
        h.waitFor { said("counter.greet = off") }
        assertEquals("false", read("greet"))
        type("/set counter.count lots")
        h.waitFor { h.lines("*server*").any { "lots" in it && "counter.count" in it && "=" !in it } }
        type("/set -default counter.count")
        h.waitFor { said("counter.count = 5") }
        assertEquals("5", read("count"))

        // /help reads the script's own words for its command.
        type("/help hello")
        h.waitFor { said("/hello: Says hello, as often as you set") }
    }

    @Test
    fun aSwitchIsReadAsTrueOrFalseAndKept() {
        val h = app()
        h.vm.scriptManager.install("greeter.hex", greeter)
        h.vm.scriptManager.setEnabled("greeter.hex", true)
        fun read(v: String) = h.vm.scriptEngine.evaluate("%$v", h.netId, "*server*")
        fun shown() = h.vm.scriptManager.list().first { it.name == "greeter.hex" }.options.map { it.name to it.on }

        assertEquals("true", read("greet"))
        assertEquals("false", read("quiet"))
        assertEquals(listOf("greet" to true, "quiet" to false), shown())

        h.vm.setScriptOption("greeter.hex", "greet", false)
        assertEquals("false", read("greet"))
        assertEquals(listOf("greet" to false, "quiet" to false), shown())

        // As it was set, after the scripts reload.
        h.vm.reloadScripts()
        assertEquals("false", read("greet"))
    }
}
