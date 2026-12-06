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

package fail.terrible.dev.heidrun.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ReportTarget
import fail.terrible.dev.heidrun.TermsPrompt
import fail.terrible.dev.heidrun.stripIrcFormatting
import fail.terrible.dev.heidrun.ui.kit.CheckRow
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitDialog
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.LocalFeedback
import fail.terrible.dev.heidrun.ui.kit.copyText

/**
 * The terms of use, as headings and paragraphs a screen reader can move through: what Heidrun is,
 * what you agree to, what's objectionable, and how to report and block. docs/terms.md has them too.
 */
@Composable
internal fun TermsText() {
    Column {
        Text(stringResource(R.string.terms_intro), modifier = Modifier.padding(bottom = 8.dp))
        Heading(stringResource(R.string.terms_agree_heading), modifier = Modifier.padding(top = 4.dp))
        Text(stringResource(R.string.terms_agree_text), modifier = Modifier.padding(bottom = 8.dp))
        Heading(stringResource(R.string.terms_objectionable_heading), modifier = Modifier.padding(top = 4.dp))
        Text(stringResource(R.string.terms_objectionable_text), modifier = Modifier.padding(bottom = 8.dp))
        Heading(stringResource(R.string.terms_reporting_heading), modifier = Modifier.padding(top = 4.dp))
        Text(stringResource(R.string.terms_reporting_text), modifier = Modifier.padding(bottom = 8.dp))
        Text(
            stringResource(R.string.terms_warranty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The terms of use: to agree to before what you typed is sent, or, [TermsPrompt.readOnly], only
 * to read, as from About. [onAnswer] is given whether they were agreed to.
 */
@Composable
internal fun TermsDialog(prompt: TermsPrompt, accepted: Boolean, onAnswer: (Boolean) -> Unit) {
    if (prompt.readOnly) {
        KitDialog(
            title = stringResource(R.string.terms_title),
            onDismiss = { onAnswer(false) },
            confirm = null,
            dismissLabel = stringResource(R.string.close),
        ) {
            if (accepted) Text(stringResource(R.string.terms_agreed_already), modifier = Modifier.padding(bottom = 8.dp))
            TermsText()
        }
        return
    }
    KitDialog(
        title = stringResource(R.string.terms_title),
        onDismiss = { onAnswer(false) },
        confirm = DialogAction(stringResource(R.string.terms_agree_send)) { onAnswer(true) },
        dismissLabel = stringResource(R.string.terms_not_now),
    ) {
        Text(stringResource(R.string.terms_before_sending), modifier = Modifier.padding(bottom = 8.dp))
        TermsText()
    }
}

/**
 * Reporting [target], on the network [netName], to those who can act on it, as Heidrun runs no
 * network: when [toOps], its channel's operators, by a notice only they see, which [onSendToOps]
 * sends; else, or as well, the report from [reportText] copied for the network's staff. Ignoring
 * them too is a tick away, unless [alreadyIgnored]. Each takes the reason given. The operators'
 * notice quotes what was said only with [opsQuote].
 */
@Composable
internal fun ReportDialog(
    target: ReportTarget,
    netName: String,
    alreadyIgnored: Boolean,
    toOps: Boolean,
    opsQuote: Boolean = true,
    reportText: (why: String) -> String,
    onSendToOps: (why: String) -> Boolean,
    onIgnore: () -> Unit,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val feedback = LocalFeedback.current
    var why by remember(target) { mutableStateOf("") }
    var ignoreToo by remember(target) { mutableStateOf(false) }
    val channel = target.buffer.orEmpty()
    val sentMsg = stringResource(R.string.report_sent, channel)
    val copiedMsg = stringResource(R.string.report_copied)
    fun finish() {
        if (ignoreToo) onIgnore()
        onClose()
    }
    val copy = DialogAction(stringResource(R.string.report_copy)) {
        if (copyText(ctx, reportText(why), confirmation = null)) feedback(copiedMsg)
        finish()
    }
    KitDialog(
        title = stringResource(R.string.report_title, target.nick),
        onDismiss = onClose,
        confirm = if (toOps) DialogAction(stringResource(R.string.report_send_ops, channel)) {
            if (onSendToOps(why)) feedback(sentMsg)
            finish()
        } else copy,
        secondary = if (toOps) copy else null,
    ) {
        Text(stringResource(R.string.report_intro, netName), modifier = Modifier.padding(bottom = 8.dp))
        target.text?.let { text ->
            // What's reported, as it was said.
            Text(
                stringResource(R.string.report_quoted, target.nick, stripIrcFormatting(text)),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        KitField(
            value = why,
            onValueChange = { why = it },
            label = stringResource(R.string.report_why_label),
            singleLine = false,
            maxLines = 4,
        )
        Text(
            stringResource(when {
                !toOps -> R.string.report_copy_desc
                opsQuote -> R.string.report_ops_desc
                else -> R.string.report_ops_desc_encrypted
            }),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        if (!alreadyIgnored) CheckRow(stringResource(R.string.report_ignore_too, target.nick), ignoreToo, { ignoreToo = it })
    }
}
