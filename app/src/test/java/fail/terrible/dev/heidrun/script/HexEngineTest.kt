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

package fail.terrible.dev.heidrun.script

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The engine around the language: events, safety, signals and timers, and the scripts Heidrun ships. */
class HexEngineTest {

    // ---- events ----

    @Test
    fun aTextHandlerMatchesItsFilter() {
        val h = Hex("t" to "on TEXT:*hello* { echo -a heard §nick: §text }")
        h.text("well hello there")
        h.text("goodbye")
        assertEquals(listOf("heard alice: well hello there"), h.out)
    }

    @Test
    fun mircHeadersWithRegexAndTargets() {
        val h = Hex("t" to """
            on §*:TEXT:/^!roll (\d+)/i:#:{ echo -a roll §text }
            on *:TEXT:*:?:{ echo -a private §text }
            on *:TEXT:*:#help,#a11y:{ echo -a help §text }
        """)
        h.text("!ROLL 5")
        h.text("hi", private = true, buffer = "alice")
        h.text("question", buffer = "#a11y")
        h.text("!roll x")
        assertEquals(listOf("roll !ROLL 5", "private hi", "help question"), h.out)
    }

    @Test
    fun aHeaderRegexItCantMatchSafelyIsRefusedWhenLoaded() {
        val h = Hex(
            "look" to "on §*:TEXT:/^(?!spam)/:#:{ echo -a ok }",
            "spaced" to "on §*:TEXT:/a b/x:#:{ echo -a ok }",
            "fine" to "on §*:TEXT:/^(.*a){12}b/:#:{ echo -a matched }",
        )
        assertTrue(h.errors["look"]!!.contains("bad regex in event header"))
        assertTrue(h.errors["spaced"]!!.contains("x flag"))
        assertEquals(null, h.errors["fine"])
        // A near miss that a backtracking matcher would take minutes over.
        h.text("a".repeat(40) + "!", buffer = "#a11y")
        assertEquals(emptyList<String>(), h.out)
    }

    @Test
    fun rewriteChangesTheLineAndHaltHidesIt() {
        val h = Hex("t" to """
            on TEXT:*colour* { rewrite §replace(§text,colour,color) }
            on TEXT:*spam* { halt }
        """)
        assertEquals("my favourite color", h.text("my favourite colour").text)
        val spam = h.text("buy spam")
        assertTrue(spam.halted)
        assertEquals("buy spam", spam.text)
    }

    @Test
    fun anEchoGoesBackWhereTheEventCameFrom() {
        val h = Hex("t" to "on TEXT { echo §chan got it }")
        h.text("hi", buffer = "#heidrun")
        assertEquals(FakeHost.Line("net", "#heidrun", "got it"), h.host.echoes.single())
    }

    @Test
    fun signalsCarryTheirArguments() {
        val h = Hex("t" to """
            alias t { signal ping one two }
            on SIGNAL:ping { echo -a §1 and §2 }
        """)
        h.cmd("t")
        assertEquals(listOf("one and two"), h.out)
    }

    @Test
    fun aTimerFiresItsSignalLater() {
        val h = Hex("t" to """
            alias t { timer 250 tick soon }
            on SIGNAL:tick { echo -a §1 }
        """)
        h.cmd("t")
        assertEquals(250L, h.host.timers.single().first)
        assertTrue(h.out.isEmpty())
        h.host.runTimers()
        assertEquals(listOf("soon"), h.out)
    }

    @Test
    fun aTimerFromBeforeAReloadIsDropped() {
        val h = Hex("t" to """
            alias t { timer 250 tick soon }
            on SIGNAL:tick { echo -a §1 }
        """)
        h.cmd("t")
        h.engine.resetHandlers()
        h.host.runTimers()
        assertTrue(h.out.isEmpty())
    }

    @Test
    fun loadHandlersRun() {
        val h = Hex("t" to "on LOAD { set %ready yes }\nalias t { echo -a %ready }")
        h.cmd("t")
        assertEquals(listOf("yes"), h.out)
    }

    // ---- what scripts may and may not do ----

    @Test
    fun ircCommandsGoToTheApp() {
        val h = Hex("t" to "alias t { kick bob go away | me waves | raw PING x }")
        h.cmd("t")
        assertEquals(listOf("kick bob go away", "me waves"), h.host.commands.map { it.text })
        assertEquals(listOf("PING x"), h.host.raw)
    }

    @Test
    fun commandsThatDropTheConnectionArentPassedOn() {
        val h = Hex("t" to "alias t { quit bye | server evil.example }")
        h.cmd("t")
        assertTrue(h.host.commands.isEmpty())
        assertEquals(2, h.out.count { it.startsWith("*** hex: unknown command") })
    }

    @Test
    fun msgSendsToItsTarget() {
        val h = Hex("t" to "alias t { msg §chan hello there }")
        h.cmd("t")
        assertEquals(FakeHost.Line("net", "#chan", "hello there"), h.host.sent.single())
    }

    @Test
    fun aLoopThatNeverEndsIsStopped() {
        val h = Hex("t" to "alias t { while (1) { inc %n } }", budget = Budget(maxInstructions = 5_000, maxMillis = 2_000))
        h.cmd("t")
        assertTrue(h.out.single(), h.out.single().contains("budget exceeded"))
    }

    @Test
    fun recursionThatNeverEndsIsStopped() {
        val h = Hex("t" to "alias t { t }")
        h.cmd("t")
        assertTrue(h.out.single(), h.out.single().contains("call depth exceeded") || h.out.single().contains("too deeply nested"))
    }

    @Test
    fun aFailingTextHandlerLeavesTheLineAsItWas() {
        val h = Hex("t" to "on TEXT { rewrite changed | while (1) { inc %n } }", budget = Budget(5_000, 2_000))
        val r = h.text("what alice said")
        assertEquals("what alice said", r.text)
        assertFalse(r.halted)
    }

    @Test
    fun loadErrorsAreReported() {
        val h = Hex("bad" to "alias t { echo -a unclosed", "worse" to "nonsense here")
        assertTrue(h.errors["bad"]!!.startsWith("parse error"))
        assertTrue(h.errors["worse"]!!.contains("expected 'on' or 'alias'"))
    }

    @Test
    fun aHandlerForAnEventThatNeverComesIsWarnedAbout() {
        val h = Hex("t" to "on TEXTT { echo -a typo }")
        assertTrue(h.host.logs.any { it.contains("'on TEXTT' is not an event") })
    }

    // ---- the script catalogue ----

    /**
     * Every script in heidrun-scripts loads, with no warnings, when that repository is beside
     * Heidrun's (as `../heidrun-scripts`, or where HEIDRUN_SCRIPTS says); skipped otherwise.
     */
    @Test
    fun theCataloguesScriptsLoadCleanly() {
        val dir = File(System.getenv("HEIDRUN_SCRIPTS") ?: "../../heidrun-scripts", "scripts")
        org.junit.Assume.assumeTrue("no heidrun-scripts at ${dir.absolutePath}", dir.isDirectory)
        val files = dir.listFiles { f -> f.extension == "hex" }.orEmpty().sortedBy { it.name }
        assertTrue("no scripts in ${dir.absolutePath}", files.isNotEmpty())
        val h = Hex(*files.map { it.nameWithoutExtension to it.readText() }.toTypedArray())
        assertEquals(emptyMap<String, String>(), h.errors)
        assertEquals(emptyList<String>(), h.host.logs.filter { "warning" in it })

        // The text effects, as other scripts call them, and a few commands as typed.
        fun fx(f: String, text: String) = h.engine.evaluate("\$${f}_text(\"$text\")", "net", "#chan")
        assertEquals("olleh", fx("reverse", "hello"))
        assertEquals("Uryyb, jbeyq!", fx("rot13", "Hello, world!"))
        assertEquals("ｈｉ　５", fx("wide", "hi 5"))
        assertEquals("¡ɥo", fx("upsidedown", "oh!"))
        assertEquals("hElLo", fx("mock", "hello"))
        h.cmd("shrug well")
        h.cmd("roll 2d6")
        h.cmd("roll 99d6")
        assertEquals("well ¯\\_(ツ)_/¯", h.host.sent.first().text)
        assertTrue(h.host.commands.any { Regex("""me rolls 2d6: \d+ \+ \d+ = \d+""").matches(it.text) })
        assertTrue(h.out.any { it.startsWith("Usage: /roll") })
        h.cmd("slap bob")
        h.cmd("slap")
        assertTrue(h.host.commands.toString(), h.host.commands.any { Regex("me slaps bob around a bit with an? .+").matches(it.text) })
        assertTrue(h.out.any { it.startsWith("Usage: /slap") })
    }

    // ---- views ----

    @Test
    fun aViewIsBuiltAndMounted() {
        val h = Hex("t" to """
            alias t {
              set %seats §split(alice bob)
              view {
                column {
                  text "Table" bold
                  foreach %s %seats { button "Sit %s" sit %s }
                }
              }
            }
        """)
        h.cmd("t")
        val col = h.host.views.single() as ScriptView.Column
        assertEquals("Table", (col.children[0] as ScriptView.Text).text)
        val buttons = col.children.drop(1).map { it as ScriptView.Button }
        assertEquals(listOf("Sit alice", "Sit bob"), buttons.map { it.label })
        assertEquals(listOf("sit", "sit"), buttons.map { it.actionId })
        assertEquals(listOf(listOf("alice"), listOf("bob")), buttons.map { it.args })
    }

    @Test
    fun ringPlacesSeatsAroundACircle() {
        val offsets = ringOffsets(4, 100.0, 100.0, stadium = false)
        assertEquals(4, offsets.size)
        // Every seat is on the circle, 100 from the centre.
        for ((x, y) in offsets) assertEquals(100.0, Math.hypot(x, y), 0.5)
    }
}
