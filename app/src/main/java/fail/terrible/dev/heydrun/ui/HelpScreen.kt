/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.ui.kit.ActionRow
import fail.terrible.dev.heydrun.ui.kit.ButtonStyle
import fail.terrible.dev.heydrun.ui.kit.KitButton
import fail.terrible.dev.heydrun.ui.kit.tvInitialFocus

/*
 * Where to get help, shared by this screen and About.
 */
internal const val SUPPORT_IRC_URL = "ircs://irc.stormux.org:6697/heydrun"
internal const val SUPPORT_CHANNEL_LABEL = "#heydrun on irc.stormux.org"
internal const val HEYDRUN_WEBSITE = "https://dev.terrible.fail/heydrun"
internal const val HEYDRUN_ISSUES_URL = "https://github.com/CatsAreCool710/Heydrun/issues"
internal const val SUPPORT_EMAIL = "jticket@terrible.fail"
internal const val SUPPORT_MASTODON = "@jticket@kuupiaq.social"
internal const val SUPPORT_MASTODON_URL = "https://kuupiaq.social/@jticket"

internal fun Context.openLink(url: String) =
    startActivityOrToast(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

internal fun Context.openSupportEmail() =
    startActivityOrToast(Intent(Intent.ACTION_SENDTO, "mailto:$SUPPORT_EMAIL".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

/**
 * Last setup step, after permissions: where to ask for help. [onJoinChannel] ends the step and
 * opens the support channel, so the user lands in it rather than back here.
 */
@Composable
fun HelpScreen(onContinue: () -> Unit, onJoinChannel: () -> Unit) {
    val ctx = LocalContext.current
    val title = stringResource(R.string.help_title)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .semantics { paneTitle = title }
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(48.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.help_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    ActionRow(
                        label = stringResource(R.string.about_join_support_channel),
                        description = stringResource(R.string.help_channel_desc, SUPPORT_CHANNEL_LABEL),
                        onClick = onJoinChannel,
                        modifier = Modifier.tvInitialFocus(),
                    )
                    ActionRow(
                        label = stringResource(R.string.help_guide),
                        description = stringResource(R.string.help_guide_desc),
                        onClick = { ctx.openLink(HEYDRUN_WEBSITE) },
                    )
                    ActionRow(
                        label = stringResource(R.string.about_report_issue),
                        description = stringResource(R.string.about_report_issue_desc),
                        onClick = { ctx.openLink(HEYDRUN_ISSUES_URL) },
                    )
                    ActionRow(
                        label = stringResource(R.string.help_email),
                        description = SUPPORT_EMAIL,
                        onClick = { ctx.openSupportEmail() },
                    )
                    ActionRow(
                        label = stringResource(R.string.help_mastodon),
                        description = SUPPORT_MASTODON,
                        onClick = { ctx.openLink(SUPPORT_MASTODON_URL) },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.help_later, stringResource(R.string.about_title), stringResource(R.string.about_help_title)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
        }

        // Outside the scroll, like the other setup steps', so it is always on screen.
        KitButton(
            label = stringResource(R.string.welcome_continue),
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            style = ButtonStyle.FILLED,
            large = true,
        )
    }
}
