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
