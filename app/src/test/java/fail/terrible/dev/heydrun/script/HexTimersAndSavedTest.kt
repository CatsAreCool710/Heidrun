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

package fail.terrible.dev.heydrun.script

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Named and repeating timers, and variables saved for next time. */
class HexTimersAndSavedTest {
    private val ticker = """
        alias go { timer -n beat -r §1 1000 TICK }
        alias stop { timer -off beat }
        alias which { echo -a [§timers] }
        on SIGNAL:TICK { echo -a tick §timer }
    """

    @Test
    fun aRepeatingTimerRunsItsTimesThenStops() {
        val h = Hex("t" to ticker)
        h.cmd("go 3")
        repeat(5) { h.host.runTimers() }
        assertEquals(listOf("tick beat", "tick beat", "tick beat"), h.out)
        h.cmd("which")
        assertEquals("[]", h.out.last())
    }

    @Test
    fun zeroRepeatsUntilStopped() {
        val h = Hex("t" to ticker)
        h.cmd("go 0")
        repeat(4) { h.host.runTimers() }
        h.cmd("which")
        h.cmd("stop")
        repeat(3) { h.host.runTimers() }
        assertEquals(List(4) { "tick beat" } + "[beat]", h.out)
    }

    @Test
    fun startingOneOfTheSameNameReplacesIt() {
        val h = Hex("t" to ticker)
        h.cmd("go 0")
        h.cmd("go 1")
        repeat(3) { h.host.runTimers() }
        assertEquals(listOf("tick beat"), h.out)
    }

    @Test
    fun anUnnamedOneOffStillWorks() {
        val h = Hex("t" to """
            alias later { timer 500 LATER now }
            on SIGNAL:LATER { echo -a later §1 }
        """)
        h.cmd("later")
        h.host.runTimers()
        assertEquals(listOf("later now"), h.out)
    }

    @Test
    fun savedVariablesComeBackAfterARestart() {
        val counter = """
            alias count { inc %plain | set -p %kept §calc(%kept + 1) | set -p %seen §list(a, b) | echo -a %kept }
            alias show { echo -a [%kept] [%plain] [§join(%seen, +)] }
            alias forget { unset %kept }
        """
        val first = Hex("counter" to counter)
        first.cmd("count"); first.cmd("count")
        assertEquals(listOf("1", "2"), first.out)

        // Heydrun again: the saved ones, as they were, lists too; the rest gone.
        val again = Hex("counter" to counter, host = FakeHost().also { it.saved.putAll(first.host.saved) })
        again.cmd("show")
        assertEquals("[2] [] [a+b]", again.out.single())

        again.cmd("forget")
        assertTrue(again.host.saved["counter"]?.containsKey("kept") != true)
    }

    @Test
    fun hexevalWorksOutAnExpression() {
        val h = Hex("t" to "alias double { return §calc(§1 * 2) }")
        assertEquals("42", h.engine.evaluate("§calc(6 * 7)".replace('§', '$'), "net", "#chan"))
        assertEquals("""["a","b"]""", h.engine.evaluate("§list(a, b)".replace('§', '$'), "net", "#chan"))
        // Aliases are functions too, and the context is the buffer it was typed in.
        assertEquals("10", h.engine.evaluate("§double(5)".replace('§', '$'), "net", "#chan"))
        assertEquals("#chan", h.engine.evaluate("§chan".replace('§', '$'), "net", "#chan"))
    }

    @Test
    fun eachScriptKeepsItsOwn() {
        val h = Hex("one" to "alias a { set -p %x 1 }", "two" to "alias b { set -p %y 2 }")
        h.cmd("a"); h.cmd("b")
        assertEquals(setOf("x"), h.host.saved["one"]?.keys)
        assertEquals(setOf("y"), h.host.saved["two"]?.keys)
    }
}
