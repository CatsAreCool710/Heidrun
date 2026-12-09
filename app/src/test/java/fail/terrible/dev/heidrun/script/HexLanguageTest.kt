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

import fail.terrible.dev.heidrun.script.Hex.Companion.eval
import fail.terrible.dev.heidrun.script.Hex.Companion.run
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The .hex language as scripting.md describes it: values, variables, expansion and functions. */
class HexLanguageTest {

    // ---- variables ----

    @Test
    fun globalsSetIncDecAndUnset() {
        assertEquals(listOf("5", "6", "4", ""), run("""
            set %n 5
            echo -a %n
            inc %n
            echo -a %n
            dec %n
            dec %n
            echo -a %n
            unset %n
            echo -a %n
        """))
    }

    @Test
    fun globalsLastBetweenCallsAndLocalsDont() {
        val h = Hex("t" to """
            alias put { set %g kept | set -l %l gone }
            alias show { echo -a [%g] [%l] }
        """)
        h.cmd("put"); h.cmd("show")
        assertEquals(listOf("[kept] []"), h.out)
    }

    @Test
    fun aLocalShadowsAGlobalOnlyForItsCall() {
        val h = Hex("t" to """
            alias inner { set -l %x local | echo -a %x }
            alias outer { set %x global | inner | echo -a %x }
        """)
        h.cmd("outer")
        assertEquals(listOf("local", "global"), h.out)
    }

    @Test
    fun setWithNoValueClears() {
        assertEquals(listOf("[]"), run("set %v 1\nset %v\necho -a [%v]"))
    }

    // ---- arguments ----

    @Test
    fun positionalArguments() {
        val h = Hex("t" to "alias t { echo -a §0 | echo -a §1 | echo -a §2- | echo -a §2-3 | echo -a [§9] }")
        h.cmd("t a b c d")
        assertEquals(listOf("4", "a", "b c d", "b c", "[]"), h.out)
    }

    @Test
    fun anAliasCalledAsACommandGetsItsArguments() {
        val h = Hex("t" to """
            alias greet { echo -a hi §1 and §2 }
            alias t { greet bob carol }
        """)
        h.cmd("t")
        assertEquals(listOf("hi bob and carol"), h.out)
    }

    @Test
    fun anAliasCalledAsAFunctionReturnsAValue() {
        val h = Hex("t" to """
            alias double { return §calc(§1 * 2) }
            alias t { echo -a §double(21) }
        """)
        h.cmd("t")
        assertEquals(listOf("42"), h.out)
    }

    @Test
    fun anAliasGivesBackAListWithOrWithoutBrackets() {
        val h = Hex("t" to """
            alias pair { return §list(a, b) }
            alias t { set -l %l §pair | set -l %m §pair() | echo -a §len(%l) §get(%l, 1) §len(%m) }
        """)
        h.cmd("t")
        assertEquals(listOf("2 b 2"), h.out)
    }

    @Test
    fun anAliasNamedLikeABuiltInLeavesTheBuiltInAlone() {
        // A /calc or /len command of one script mustn't take §calc() or §len from every script.
        val h = Hex("t" to """
            alias calc { echo -a my calc }
            alias len { return 99 }
            alias chan { return mine }
            alias t { echo -a §calc(2 + 3) §len(abc) §chan | calc }
        """)
        h.cmd("t", buffer = "#heidrun")
        assertEquals(listOf("5 3 #heidrun", "my calc"), h.out)
    }

    // ---- fields ----

    @Test
    fun fieldsOfACommand() {
        val h = Hex("t" to "alias t { echo -a §chan §network §me }")
        h.cmd("t", network = "libera", buffer = "#heidrun")
        assertEquals(listOf("#heidrun libera me"), h.out)
    }

    // ---- escaping ----

    @Test
    fun sigilsOnTheirOwnOrDoubledAreLiteral() {
        assertEquals("cost \$5, 50% and \$x %y", eval("cost §§5, 50% and §§x %%y"))
        // A dollar before a digit is an argument: the fifth, here, which a command without one leaves empty.
        assertEquals("cost ", eval("cost §5"))
    }

    @Test
    fun aTrailingFullStopIsntPartOfAName() {
        assertEquals("it's 3.", run("set %n 3\necho -a it's %n.").single())
    }

    // ---- strings ----

    @Test
    fun stringFunctions() {
        assertEquals("5", eval("§len(hello)"))
        assertEquals("hello HELLO", eval("§lower(HeLLo) §upper(hello)"))
        assertEquals("he lo", eval("§left(hello,2) §right(hello,2)"))
        assertEquals("hel llo", eval("§left(hello,-2) §right(hello,-2)"))
        assertEquals("ell", eval("§substr(hello,1,3)"))
        assertEquals("hexxo", eval("§replace(hello,l,x)"))
        assertEquals("[a b]", eval("[§trim(  a b  )]"))
        assertEquals("true false", eval("§contains(hello,ell) §contains(hello,z)"))
        assertEquals("2 -1", eval("§indexof(hello,l) §indexof(hello,z)"))
        assertEquals("ababab", eval("§repeat(ab,3)"))
        assertEquals("[ab...] [...ab]", eval("[§pad(ab,5,.)] [§padleft(ab,5,.)]"))
        assertEquals("Hello world Hello World", eval("§capitalize(hello world) §title(hello world)"))
    }

    @Test
    fun quotedArgumentsKeepTheirSpacesAndCommas() {
        assertEquals("a, b, c", run("set %l §split(a b c)\necho -a §join(%l, \", \")").single())
        assertEquals("3", run("set %l §split(\"x,y,z\", \",\")\necho -a §len(%l)").single())
    }

    @Test
    fun regularExpressions() {
        assertEquals("true", eval("§re_match(abc123,\\d+)"))
        assertEquals("123", eval("§re_find(abc123,\\d+)"))
        assertEquals("c1", eval("§re_group(abc123,(c)(\\d),0)"))
        assertEquals("abcN", eval("§re_replace(abc123,\\d+,N)"))
        // A bad pattern matches nothing and replaces nothing, rather than stopping the script.
        assertEquals("false abc", eval("§re_match(abc,[) §re_replace(abc,[,x)"))
        // Lookaround and backreferences aren't supported, so make a bad pattern too.
        assertEquals("false false", eval("§re_match(abc,a(?=b)) §re_match(abab,(ab)\\1)"))
        // A group the pattern hasn't got, or one that took no part, is empty.
        assertEquals("[] []", eval("[§re_group(abc,(b),2)] [§re_group(abc,(x)?b,1)]"))
    }

    @Test(timeout = 10_000)
    fun noPatternTakesLongToMatch() {
        // Against a near miss, a backtracking matcher tries every way to share the a's out among
        // the twelve, and would hang the app for minutes. (Android's matcher also takes that long
        // over nested repeats such as (a+)+b, which the JVM's remembers its way through.)
        val near = "a".repeat(40) + "!"
        assertEquals("false", eval("§re_match($near,(.*a){12}b)"))
        assertEquals("", eval("§re_find($near,(.*a){12}b)"))
    }

    // ---- numbers ----

    @Test
    fun arithmetic() {
        assertEquals("7", eval("§calc(1 + 2 * 3)"))
        assertEquals("9", eval("§calc((1 + 2) * 3)"))
        assertEquals("2.5 2 1", eval("§calc(5 / 2) §idiv(5,2) §calc(5 % 2)"))
        assertEquals("3 4 3.14 8 5", eval("§int(3.7) §ceil(3.2) §round(3.14159,2) §pow(2,3) §abs(-5)"))
        assertEquals("10 2 9", eval("§clamp(12,0,10) §min(3,9,2) §max(3,9,2)"))
    }

    @Test
    fun randomStaysInItsRange() {
        val seen = run("set %i 0\nwhile (%i < 50) { echo -a §rand(1,3) | inc %i }").toSet()
        assertTrue(seen.all { it in setOf("1", "2", "3") })
        assertTrue(run("echo -a §rand(4)").single() in setOf("0", "1", "2", "3"))
    }

    // ---- collections ----

    @Test
    fun lists() {
        assertEquals(listOf("3", "b", "a,b,c", "c b a", "true", "1", "b c"), run("""
            set %l §list()
            push %l a
            push %l b
            push %l c
            echo -a §len(%l)
            echo -a §get(%l,1)
            echo -a §join(%l,",")
            echo -a §join(§reverse(%l), " ")
            echo -a §has(%l,b)
            echo -a §find(%l,b)
            echo -a §join(§slice(%l,1,3), " ")
        """))
    }

    @Test
    fun sortingCountingAndSumming() {
        assertEquals(listOf("1 2 3", "2", "6"), run("""
            set %l §split(3 1 2)
            echo -a §join(§sort(%l), " ")
            echo -a §count(§split(a b a),a)
            echo -a §sum(§split(1 2 3))
        """))
    }

    @Test
    fun maps() {
        assertEquals(listOf("1000", "alice bob", "true false", "{\"alice\":1000,\"bob\":5}"), run("""
            set %m §map()
            setat %m alice 1000
            setat %m bob 5
            echo -a §get(%m, alice)
            echo -a §join(§keys(%m), " ")
            echo -a §has(%m,bob) §has(%m,carol)
            echo -a §tojson(%m)
        """))
    }

    @Test
    fun unsetatTakesAnEntryOut() {
        assertEquals(listOf("bob", "false", "a c", "a c"), run("""
            set %m §map(alice, 1, bob, 2)
            unsetat %m alice
            echo -a §join(§keys(%m), " ")
            echo -a §has(%m, alice)
            set %l §list(a, b, c)
            unsetat %l 1
            echo -a §join(%l, " ")
            unsetat %l 9
            echo -a §join(%l, " ")
        """))
    }

    @Test
    fun json() {
        val body = "{\"a\":{\"b\":[10,{\"c\":\"x\"}]}}"
        assertEquals(listOf("10", "x"), run("""
            set %j $body
            echo -a §json(%j,a.b.0)
            echo -a §json(%j,a.b.1.c)
        """))
    }

    @Test
    fun foreachOverAMapGivesItsKeys() {
        assertEquals(listOf("alice=1", "bob=2"), run("""
            set %m §map(alice,1,bob,2)
            foreach %p %m { echo -a %p=§get(%m,%p) }
        """))
    }

    // ---- the clock ----

    @Test
    fun theClock() {
        val (ctime, time) = run("echo -a §ctime\necho -a §time")
        assertTrue(ctime.toLong() > 1_700_000_000)
        assertTrue(Regex("""\d\d:\d\d:\d\d""").matches(time))
    }

    @Test
    fun datesAndTimes() {
        assertTrue(Regex("""\d{4}-\d\d-\d\d""").matches(eval("§date")))
        assertEquals(eval("§date"), eval("§date(yyyy-MM-dd)"))
        assertTrue(Regex("""\w{3} \w{3} \d\d \d\d:\d\d:\d\d \d{4}""").matches(eval("§asctime")))
        // A fixed moment, formatted in the phone's own time zone.
        val at = java.time.Instant.ofEpochSecond(1_000_000_000).atZone(java.time.ZoneId.systemDefault())
        assertEquals(at.year.toString(), eval("§asctime(1000000000, yyyy)"))
        assertEquals("", eval("§asctime(1000000000, bbb)"))
    }

    @Test
    fun durationsInWordsOrShort() {
        assertEquals("1 day 1 hour 1 second", eval("§duration(90001)"))
        assertEquals("2 minutes 5 seconds", eval("§duration(125)"))
        assertEquals("1w 2d", eval("§duration(777600, short)"))
        assertEquals("0 seconds", eval("§duration(0)"))
    }

    @Test
    fun charactersAndFormatting() {
        assertEquals("A", eval("§chr(65)"))
        assertEquals("65", eval("§asc(A)"))
        assertEquals("ツ", eval("§chr(12484)"))
        assertEquals("", eval("§chr(-1)"))
        assertEquals("bold red", eval("§strip(\u0002bold\u0002 \u000304red\u0003)"))
    }

    @Test
    fun plurals() {
        assertEquals("1 channel", eval("§plural(1, channel)"))
        assertEquals("3 channels", eval("§plural(3, channel)"))
        assertEquals("2 people", eval("§plural(2, person, people)"))
        assertEquals("0 networks", eval("§plural(0, network)"))
    }

    @Test
    fun banMasksByMircsTypes() {
        val a = "bob!~bob@host.example.com"
        assertEquals("*!~bob@host.example.com", eval("§mask($a, 0)"))
        assertEquals("*!*bob@host.example.com", eval("§mask($a, 1)"))
        assertEquals("*!*@host.example.com", eval("§mask($a, 2)"))
        assertEquals("*!*bob@*.example.com", eval("§mask($a, 3)"))
        assertEquals("*!*@*.example.com", eval("§mask($a, 4)"))
        assertEquals("bob!*@host.example.com", eval("§mask($a, 7)"))
        assertEquals("*!*@192.0.2.*", eval("§mask(x!y@192.0.2.7, 4)"))
        assertEquals("not an address", eval("§mask(not an address, 2)"))
    }
}
