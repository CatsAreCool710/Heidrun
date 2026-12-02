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

package fail.terrible.dev.heydrun.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.ReportTarget
import fail.terrible.dev.heydrun.TermsPrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The terms of use and the report, as a screen reader is given them on a phone: titles, the
 * terms' headings, buttons and their names, the reason's label and the ignore tick. No
 * UiAutomation, so TalkBack keeps running while they're tested.
 */
@RunWith(AndroidJUnit4::class)
class TermsAndReportA11yTest {
    @get:Rule
    val rule = createComposeRule()

    private val res = InstrumentationRegistry.getInstrumentation().targetContext.resources
    private fun str(id: Int, vararg a: Any) = res.getString(id, *a)
    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private val isToggle = SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)

    @Test
    fun theTermsHaveHeadingsAndAgreeOrNotNow() {
        var answer: Boolean? = null
        rule.setContent { TermsDialog(TermsPrompt(), accepted = false) { answer = it } }
        rule.onNodeWithText(str(R.string.terms_before_sending)).assertExists()
        for (h in listOf(R.string.terms_agree_heading, R.string.terms_objectionable_heading, R.string.terms_reporting_heading)) {
            rule.onNodeWithText(str(h)).assert(isHeading)
        }
        rule.onNodeWithText(str(R.string.terms_not_now)).assertHasClickAction()
        rule.onNodeWithText(str(R.string.terms_agree_send)).assertHasClickAction().performClick()
        rule.waitForIdle()
        assertEquals(true, answer)
    }

    @Test
    fun readFromAboutTheyOnlyClose() {
        var answer: Boolean? = null
        rule.setContent { TermsDialog(TermsPrompt(readOnly = true), accepted = true) { answer = it } }
        rule.onNodeWithText(str(R.string.terms_agreed_already)).assertExists()
        rule.onNodeWithText(str(R.string.terms_agree_send)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.close)).performClick()
        rule.waitForIdle()
        assertEquals(false, answer)
    }

    @Test
    fun aReportGoesToTheOperatorsAndCanIgnoreThem() {
        var sent: String? = null
        var ignored = false
        var closed = false
        rule.setContent {
            ReportDialog(
                target = ReportTarget("net", "#c", "bob", "bad words", 0L),
                netName = "Libera", alreadyIgnored = false, toOps = true,
                reportText = { "report: $it" },
                onSendToOps = { sent = it; true },
                onIgnore = { ignored = true },
                onClose = { closed = true },
            )
        }
        rule.onNodeWithText(str(R.string.report_intro, "Libera")).assertExists()
        rule.onNodeWithText(str(R.string.report_quoted, "bob", "bad words")).assertExists()
        rule.onNodeWithText(str(R.string.report_why_label), substring = true, useUnmergedTree = true).assertExists()
        rule.onNodeWithText(str(R.string.report_copy)).assertHasClickAction()
        rule.onNodeWithText(str(R.string.report_ignore_too, "bob")).assert(isToggle).performClick()
        rule.onNodeWithText(str(R.string.report_send_ops, "#c")).assertHasClickAction().performClick()
        rule.waitForIdle()
        assertEquals("", sent)
        assertTrue(ignored)
        assertTrue(closed)
    }

    @Test
    fun withoutOperatorsItsCopiedAndNoIgnoreForSomeoneIgnored() {
        rule.setContent {
            ReportDialog(
                target = ReportTarget("net", "bob", "bob"),
                netName = "Libera", alreadyIgnored = true, toOps = false,
                reportText = { "report" }, onSendToOps = { false }, onIgnore = {}, onClose = {},
            )
        }
        rule.onNodeWithText(str(R.string.report_copy)).assertHasClickAction()
        rule.onNodeWithText(str(R.string.report_copy_desc)).assertExists()
        rule.onNodeWithText(str(R.string.report_send_ops, "bob")).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.report_ignore_too, "bob")).assertDoesNotExist()
    }
}
