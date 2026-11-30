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

import fail.terrible.dev.heydrun.script.Hex.Companion.run
import org.junit.Assert.assertEquals
import org.junit.Test

/** Conditions, branches and loops. */
class HexControlTest {
    private fun cond(c: String): Boolean = run("if ($c) { echo -a yes } else { echo -a no }").single() == "yes"

    @Test
    fun ifElseifElse() {
        val body = """
            if (%n == 1) { echo -a one }
            elseif (%n == 2) { echo -a two }
            else { echo -a many }
        """
        assertEquals(listOf("one"), run("set %n 1\n$body"))
        assertEquals(listOf("two"), run("set %n 2\n$body"))
        assertEquals(listOf("many"), run("set %n 3\n$body"))
    }

    @Test
    fun comparisonsAreNumericWhenBothSidesAreNumbers() {
        assertEquals(true, cond("10 > 9"))
        assertEquals(true, cond("2 <= 2"))
        assertEquals(true, cond("abc < abd"))
        assertEquals(true, cond("a != b"))
        assertEquals(false, cond("a == b"))
    }

    @Test
    fun wordOperators() {
        assertEquals(true, cond("ell isin hello"))
        assertEquals(false, cond("z isin hello"))
        assertEquals(true, cond("hello iswm h*o"))
        assertEquals(false, cond("hello iswm x*"))
    }

    @Test
    fun aBareValueIsTrueUnlessEmptyFalseOrZero() {
        assertEquals(true, cond("yes"))
        assertEquals(false, cond("0"))
        assertEquals(false, cond("false"))
        assertEquals(false, cond("%unset"))
        assertEquals(true, cond("!%unset"))
    }

    @Test
    fun andOrAndGroups() {
        assertEquals(true, cond("1 == 1 && 2 == 2"))
        assertEquals(false, cond("1 == 1 && 2 == 3"))
        assertEquals(true, cond("1 == 2 || 2 == 2"))
        assertEquals(true, cond("(1 == 2 || 2 == 2) && 3 == 3"))
        assertEquals(false, cond("!(1 == 1 && 2 == 2)"))
    }

    @Test
    fun anOperatorInsideAFunctionsArgumentsIsntTheComparison() {
        // The comparison is the == outside the brackets, not the one in $replace's arguments.
        assertEquals(true, cond("§replace(a==b,==,-) == a-b"))
        assertEquals(true, cond("§len(a<b) == 3"))
        assertEquals(true, cond("§contains(x isin y, isin) == true"))
    }

    @Test
    fun foreachOverListsAndText() {
        assertEquals(listOf("a", "b", "c"), run("foreach %x §split(a b c) { echo -a %x }"))
        assertEquals(listOf("a", "b"), run("set %s a b\nforeach %x %s { echo -a %x }"))
    }

    @Test
    fun foreachOverTextSkipsRunsOfSpaces() {
        assertEquals(listOf("a", "b"), run("set %s §replace(a_b,_,\"  \")\nforeach %x %s { echo -a %x }"))
    }

    @Test
    fun whileBreakAndContinue() {
        assertEquals(listOf("1", "3"), run("""
            set %i 0
            while (%i < 10) {
              inc %i
              if (%i == 2) { continue }
              if (%i == 4) { break }
              echo -a %i
            }
        """))
    }

    @Test
    fun returnLeavesOnlyTheAlias() {
        val h = Hex("t" to """
            alias inner { echo -a in | return | echo -a never }
            alias t { inner | echo -a after }
        """)
        h.cmd("t")
        assertEquals(listOf("in", "after"), h.out)
    }

    @Test
    fun statementsSeparatedByBars() {
        assertEquals(listOf("a", "b"), run("echo -a a | echo -a b"))
    }

    @Test
    fun commentsAreIgnored() {
        assertEquals(listOf("a"), run("; a comment\necho -a a ; and another"))
    }

    @Test
    fun aSemicolonRightAfterTextIsText() {
        // Only one at the start of a line, or after a space, starts a comment.
        assertEquals(listOf("one; two", "a; b"), run("echo -a one; two\necho -a §join(§list(a, b), \"; \")   ; a note"))
    }

    @Test
    fun doubleEqualsIgnoresCaseAndTripleIsExact() {
        assertEquals(true, cond("NickServ == nickserv"))
        assertEquals(false, cond("NickServ != nickserv"))
        assertEquals(false, cond("NickServ === nickserv"))
        assertEquals(true, cond("NickServ !== nickserv"))
        assertEquals(true, cond("abc === abc"))
        // Numbers as numbers.
        assertEquals(true, cond("1 == 1.0"))
    }

    @Test
    fun iifChoosesAndWorksOutOnlyTheChosenSide() {
        assertEquals(listOf("big", "small"), run("""
            set %n 5
            echo -a §iif(%n > 3, big, small)
            echo -a §iif(%n > 9, big, small)
        """))
        // The side not chosen isn't run: its alias would have echoed.
        val h = Hex("t" to """
            alias noisy { echo -a ran | return x }
            alias t { echo -a §iif(1 == 1, kept, §noisy) }
        """)
        h.cmd("t")
        assertEquals(listOf("kept"), h.out)
    }
}
