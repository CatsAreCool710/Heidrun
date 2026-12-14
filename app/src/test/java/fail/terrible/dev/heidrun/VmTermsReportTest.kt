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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The terms of use, agreed to before anything typed is sent, and reporting someone to those who
 * can act on it: a channel's operators, by a notice only they see, or a copy for the network.
 */
class VmTermsReportTest : VmTest() {
    private val withStatusMsg = statusMsgOn("solanum-1.0-dev")

    /** A server that takes a notice to "@#channel", giving [version] as its version. */
    private fun statusMsgOn(version: String) = listOf(
        ":srv 001 me :Welcome",
        ":srv 004 me srv $version iow beIklmnstv",
        ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ STATUSMSG=@+ :are supported",
        ":srv 376 me :End of MOTD",
    )

    /** In #c with bob, voiced as [voiced] says. */
    private fun VmHarness.inC(voiced: Boolean = true) {
        join("#c", "bob")
        hear(":srv 366 me #c :End of /NAMES list.")
        if (voiced) hear(":srv MODE #c +v me")
        waitFor { vm.state.value.connections[netId]?.connected == true }
        if (voiced) waitFor { vm.nickModes(netId, "#c", "me").isNotEmpty() }
    }

    private fun VmHarness.typed() = server.pending().filter { it.startsWith("PRIVMSG #c ") }

    @Test
    fun typedTextWaitsForTheTermsAndGoesOnceAgreed() {
        val h = app(settings = { copy(termsAccepted = false) })
        h.join("#c", "bob")
        val key = h.vm.bufKey(h.netId, "#c")
        h.vm.sendUserInput("hello", key)
        h.waitFor { h.vm.state.value.termsPrompt != null }
        assertFalse(h.vm.state.value.termsPrompt!!.readOnly)
        Thread.sleep(300)
        assertTrue(h.typed().isEmpty())

        h.vm.answerTerms(true)
        assertNull(h.vm.state.value.termsPrompt)
        assertTrue(h.vm.state.value.settings.termsAccepted)
        h.server.expect { it == "PRIVMSG #c :hello" }
        // Asked once: the next goes straight away.
        h.vm.sendUserInput("again", key)
        h.server.expect { it == "PRIVMSG #c :again" }
        assertNull(h.vm.state.value.termsPrompt)
    }

    @Test
    fun notNowKeepsWhatWasTypedInItsMessageBox() {
        val h = app(settings = { copy(termsAccepted = false) })
        h.join("#c", "bob")
        val key = h.vm.bufKey(h.netId, "#c")
        h.vm.sendUserInput("hello", key)
        h.waitFor { h.vm.state.value.termsPrompt != null }
        h.vm.answerTerms(false)
        assertNull(h.vm.state.value.termsPrompt)
        assertFalse(h.vm.state.value.settings.termsAccepted)
        assertEquals("hello", h.vm.draftStore.get(key).text)
        Thread.sleep(300)
        assertTrue(h.typed().isEmpty())
    }

    @Test
    fun readingTheTermsChangesNothing() {
        val h = app(settings = { copy(termsAccepted = false) })
        h.vm.showTerms()
        assertTrue(h.vm.state.value.termsPrompt!!.readOnly)
        h.vm.answerTerms(true)
        assertNull(h.vm.state.value.termsPrompt)
        assertFalse(h.vm.state.value.settings.termsAccepted)
    }

    @Test
    fun aReportSaysWhoWhereWhatAndWhyOnOneLine() {
        val h = app()
        h.join("#c", "bob")
        val t = ReportTarget(h.netId, "#c", "bob", "\u0002bad\u0002 words\r\nPRIVMSG #c :injected", 1_767_225_600_000L)
        val text = h.vm.reportText(t, "spam\nand more")
        assertFalse(text, text.contains('\r') || text.contains('\n') || text.contains('\u0002'))
        assertTrue(text, text.startsWith("Report about bob in #c, Test."))
        assertTrue(text, text.contains("At 2026-01-01 00:00 UTC, they said: \"bad words PRIVMSG #c :injected\""))
        assertTrue(text, text.endsWith("Why: spam and more"))
        // A long message is cut short; no reason, no "Why".
        val long = h.vm.reportText(t.copy(text = "x".repeat(1000), timeMs = null), "  ")
        assertTrue(long, long.length < 400 && long.contains("…\"") && !long.contains("Why"))
    }

    @Test
    fun aReportGoesToTheChannelsOperatorsOnlyWhereTheServerAllows() {
        val h = app(welcome = withStatusMsg)
        h.inC()
        val t = ReportTarget(h.netId, "#c", "bob", "bad words", null)
        assertTrue(h.vm.canReportToOps(t))
        assertTrue(h.vm.sendReportToOps(t, "spam"))
        val line = h.server.expect { it.startsWith("NOTICE @#c :") }
        assertEquals("NOTICE @#c :Report about bob in #c, Test. They said: \"bad words\" Why: spam", line)
        // Not from a private conversation, which has no operators.
        assertFalse(h.vm.canReportToOps(t.copy(buffer = "bob")))
        assertFalse(h.vm.sendReportToOps(t.copy(buffer = null), ""))
    }

    @Test
    fun anEncryptedMessageIsntQuotedToTheOperators() {
        val h = app(welcome = withStatusMsg)
        h.inC()
        // The notice isn't encrypted, so the server would read what was said.
        val t = ReportTarget(h.netId, "#c", "bob", "secret words", null, encrypted = true)
        assertTrue(h.vm.sendReportToOps(t, "spam"))
        assertEquals("NOTICE @#c :Report about bob in #c, Test. Why: spam", h.server.expect { it.startsWith("NOTICE @#c :") })
        // Nor from a channel with a key.
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "a long enough passphrase")
        assertTrue(h.vm.sendReportToOps(t.copy(encrypted = false), "spam"))
        assertFalse(h.server.expect { it.startsWith("NOTICE @#c :") }.contains("secret words"))
        // Copied, you choose where it goes, so it's quoted.
        assertTrue("secret words" in h.vm.reportText(t, "spam"))
    }

    @Test
    fun withoutVoiceItGoesOnlyWhereTheServerPassesItOn() {
        // Solanum, as on Libera, refuses a notice to @#c from someone without voice; InspIRCd
        // passes it on. Where it wouldn't arrive, the report is copied instead.
        val t = { h: VmHarness -> ReportTarget(h.netId, "#c", "bob") }
        val libera = app(welcome = statusMsgOn("solanum-1.0-dev"))
        libera.inC(voiced = false)
        assertFalse(libera.vm.canReportToOps(t(libera)))
        val insp = app(welcome = statusMsgOn("InspIRCd-4"))
        insp.inC(voiced = false)
        assertTrue(insp.vm.canReportToOps(t(insp)))
    }

    @Test
    fun withoutStatusMsgItsCopiedInstead() {
        val h = app()
        h.join("#c", "bob")
        assertFalse(h.vm.canReportToOps(ReportTarget(h.netId, "#c", "bob")))
        assertFalse(h.vm.sendReportToOps(ReportTarget(h.netId, "#c", "bob"), ""))
        Thread.sleep(300)
        assertTrue(h.server.pending().none { it.startsWith("NOTICE") })
    }

    @Test
    fun openingAndClosingAReport() {
        val h = app()
        h.vm.openReport(h.netId, "#c", "bob", "hi", 5L)
        assertEquals(ReportTarget(h.netId, "#c", "bob", "hi", 5L), h.vm.state.value.reportTarget)
        h.vm.closeReport()
        assertNull(h.vm.state.value.reportTarget)
        assertNotNull(h.vm.state.value.settings)
    }

    @Test
    fun aLongReportToOperatorsGoesInAsManyNoticesAsItNeeds() {
        val h = app(welcome = withStatusMsg)
        h.inC()
        val t = ReportTarget(h.netId, "#c", "bob", "bad words", null)
        val why = (1..120).joinToString(" ") { "word$it" }
        assertTrue(h.vm.sendReportToOps(t, why))
        h.waitFor { h.server.pending().any { it.startsWith("NOTICE @#c :") && it.endsWith("word120") } }
        val sent = h.server.pending().filter { it.startsWith("NOTICE @#c :") }
        // Each within the server's line length, and all of it there.
        assertTrue(sent.toString(), sent.size > 1 && sent.all { it.toByteArray().size <= 510 })
        assertTrue(sent.joinToString("") { it.removePrefix("NOTICE @#c :") }.contains("word1 word2"))
    }
}
