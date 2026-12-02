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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import fail.terrible.dev.heydrun.BuildConfig
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.ui.kit.Heading
import fail.terrible.dev.heydrun.ui.kit.SymbolIcon
import fail.terrible.dev.heydrun.ui.kit.focusHighlight
import fail.terrible.dev.heydrun.ui.kit.pageKeyScroll
import fail.terrible.dev.heydrun.ui.kit.tvInitialFocus

/** Theme colour */
private val SITE_BG = Color(0xFF0F1216)
private val CARD_BG = Color(0xFF171B21)

/** Keeps the column readable on tablets and in landscape instead of running edge to edge. */
private val CONTENT_MAX_WIDTH = 420.dp

/*
 * Fixed links: the support channel and Heydrun's website
 *
 */
private const val WEBSITE_LABEL = "dev.terrible.fail/heydrun"
private const val AUTHOR_NAME = "Terrible Fail"
private const val AUTHOR_URL = "https://dev.terrible.fail"
private const val HEXDROID_URL = "https://hexdroid.org"

/*
 *  CONTRIBUTORS
 */
private data class Credit(val name: String, val detail: String? = null, val url: String? = null)
private data class CreditGroup(@androidx.annotation.StringRes val title: Int, val members: List<Credit>)

// Heydrun's own people. HexDroid's, whose work this builds on, are credited by the
// "Based on HexDroid by boxlabs" line at the foot of the screen.
private val CREDITS: List<CreditGroup> = listOf(
    CreditGroup(
        R.string.about_credits_development,
        listOf(
            Credit(AUTHOR_NAME, null, AUTHOR_URL),
        ),
    ),
    CreditGroup(
        R.string.about_credits_thanks,
        listOf(
            Credit("irssi-sound", "Sounds, by Jeremiah Ticket and Storm Dragon", "https://git.stormux.org/storm/irssi-sound"),
        ),
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    /** Builds the debug report, with the parts chosen. */
    onBuildDebugInfo: ((fail.terrible.dev.heydrun.DebugParts) -> String)? = null,
    /** Shows the terms of use, in the app. */
    onShowTerms: () -> Unit = {},
) {
    val ctx = LocalContext.current
    var showDebugInfo by remember { mutableStateOf(false) }
    val website = HEYDRUN_WEBSITE
    val sourceUrl = "https://github.com/CatsAreCool710/Heydrun"
    val scroll = rememberScrollState()
    // The Cait Cait's easter egg: each tap of her name starts the bloom again.
    var bloom by remember { mutableIntStateOf(0) }
    var showLicenses by rememberSaveable { mutableStateOf(false) }
    if (showLicenses) {
        LicensesScreen(onBack = { showLicenses = false })
        return
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Heading(stringResource(R.string.about_title), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = null) },
                navigationIcon = { IconButton(onClick = onBack, modifier = Modifier.tvInitialFocus().focusHighlight()) { SymbolIcon("←", stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SITE_BG,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(SITE_BG)
                .padding(padding)
                .pageKeyScroll(scroll)
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AboutContent(ctx, website, sourceUrl, onDebugInfo = onBuildDebugInfo?.let { { showDebugInfo = true } }, onBloom = { bloom++ }, onLicenses = { showLicenses = true }, onShowTerms = onShowTerms)
        }
    }
    if (bloom > 0) {
        key(bloom) { BloomEasterEgg(trigger = bloom, onDone = { bloom = 0 }) }
    }
    }
    if (showDebugInfo && onBuildDebugInfo != null) {
        DebugInfoDialog(build = onBuildDebugInfo, onDismiss = { showDebugInfo = false })
    }
}

@Composable
private fun AboutHeader(accent: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = CONTENT_MAX_WIDTH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Image(
            painter = painterResource(R.drawable.heydrun_logo),
            contentDescription = stringResource(R.string.about_logo_desc),
            modifier = Modifier.size(64.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Text(
                stringResource(R.string.about_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f),
            )
            Text(
                "v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = accent.copy(alpha = 0.9f),
            )
            // Which code this is: its commit, and when that was made.
            Text(
                stringResource(R.string.about_build, fail.terrible.dev.heydrun.BuildStamp.text),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
            )
        }
    }
}

/** Who makes Heydrun, and the app it's based on, each a link. */
@Composable
private fun MadeBy(ctx: Context, accent: Color, onBloom: () -> Unit = {}) {
    // Five quick taps on The Cait Cait's name, each within a second and a half of the last.
    var taps by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            stringResource(R.string.about_made_by, AUTHOR_NAME),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = accent,
            modifier = Modifier.minimumInteractiveComponentSize().focusHighlight().clickable(role = Role.Button) { openUrl(ctx, AUTHOR_URL) }
        )
        // For The Cait Cait, in her purple. Tapping her name five times makes a red rose bloom; a
        // screen reader offers the rose as an action, rather than five quick double-taps on an
        // item that says nothing of it.
        val giveRose = stringResource(R.string.about_give_rose)
        Text(
            stringResource(R.string.about_tested_by, "The Cait Cait"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = Color(0xFFC4B5FD),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .focusHighlight()
                .semantics { customActions = listOf(CustomAccessibilityAction(giveRose) { onBloom(); true }) }
                .clickable {
                    val now = System.currentTimeMillis()
                    taps = if (now - lastTapMs < 1_500) taps + 1 else 1
                    lastTapMs = now
                    if (taps >= 5) { taps = 0; onBloom() }
                }
        )
        Text(
            stringResource(R.string.about_based_on, "HexDroid", "boxlabs"),
            style = MaterialTheme.typography.labelMedium,
            color = accent.copy(alpha = 0.85f),
            modifier = Modifier.minimumInteractiveComponentSize().focusHighlight().clickable(role = Role.Button) { openUrl(ctx, HEXDROID_URL) }
        )
    }
}

@Composable
private fun AboutContent(ctx: Context, website: String, sourceUrl: String, onDebugInfo: (() -> Unit)? = null, onBloom: () -> Unit = {}, onLicenses: () -> Unit = {}, onShowTerms: () -> Unit = {}) {
    // Heydrun's amber, used only for links and the version line
    val accent = Color(0xFFFFC93C)

    AboutHeader(accent)

    // What to expect: an app in development, written with AI help the maintainer reviews.
    AboutCard(accent, stringResource(R.string.about_dev_title)) {
        Text(
            stringResource(R.string.about_dev_body),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.7f)
        )
        Text(
            stringResource(R.string.about_ai_body),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.7f)
        )
    }

    // Documentation
    AboutCard(accent, stringResource(R.string.about_support_title)) {
        Text(
            stringResource(R.string.about_support_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.7f)
        )
        PrimaryButton(
            label = stringResource(R.string.about_open_website),
            accent = accent,
        ) { openUrl(ctx, website) }

        val docs = listOf(
            Triple(R.string.about_doc_getting_started, R.string.about_doc_getting_started_desc, "$website/getting-started"),
            Triple(R.string.about_doc_screen_readers, R.string.about_doc_screen_readers_desc, "$website/screen-readers"),
            Triple(R.string.about_doc_features, R.string.about_doc_features_desc, "$website/features"),
            Triple(R.string.about_doc_reference, R.string.about_doc_reference_desc, "$website/reference"),
            Triple(R.string.about_doc_commands, R.string.about_doc_commands_desc, "$website/commands"),
            Triple(R.string.about_doc_scripting, R.string.about_doc_scripting_desc, "$website/scripting"),
            Triple(R.string.about_doc_encryption, R.string.about_doc_encryption_desc, "$website/encryption"),
            Triple(R.string.about_doc_troubleshooting, R.string.about_doc_troubleshooting_desc, "$website/troubleshooting"),
            Triple(R.string.about_doc_changelog, R.string.about_doc_changelog_desc, "$sourceUrl/blob/main/CHANGELOG.md"),
        )
        docs.forEach { (titleRes, descRes, url) ->
            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
            LinkRow(
                title = stringResource(titleRes),
                subtitle = stringResource(descRes),
                accent = accent,
            ) { openUrl(ctx, url) }
        }
    }

    // Support
    AboutCard(accent, stringResource(R.string.about_help_title)) {
        PrimaryButton(
            label = stringResource(R.string.about_join_support_channel),
            accent = accent,
        ) { openUrl(ctx, SUPPORT_IRC_URL) }
        Text(
            SUPPORT_CHANNEL_LABEL,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.7f),
        )
        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
        LinkRow(
            title = stringResource(R.string.about_report_issue),
            subtitle = stringResource(R.string.about_report_issue_desc),
            accent = accent,
        ) { openUrl(ctx, "$sourceUrl/issues") }
        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
        LinkRow(
            title = stringResource(R.string.help_email),
            subtitle = SUPPORT_EMAIL,
            accent = accent,
        ) { ctx.openSupportEmail() }
        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
        LinkRow(
            title = stringResource(R.string.help_mastodon),
            subtitle = SUPPORT_MASTODON,
            accent = accent,
        ) { openUrl(ctx, SUPPORT_MASTODON_URL) }
        if (onDebugInfo != null) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
            LinkRow(
                title = stringResource(R.string.debug_info_title),
                subtitle = stringResource(R.string.debug_info_desc),
                accent = accent,
            ) { onDebugInfo() }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
        LinkRow(
            title = stringResource(R.string.about_privacy_policy),
            subtitle = stringResource(R.string.about_privacy_policy_desc),
            accent = accent,
        ) { openUrl(ctx, "$website/privacy") }
        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
        LinkRow(
            title = stringResource(R.string.terms_title),
            subtitle = stringResource(R.string.about_terms_desc),
            accent = accent,
        ) { onShowTerms() }
        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
        LinkRow(
            title = stringResource(R.string.licenses_title),
            subtitle = stringResource(R.string.about_licenses_desc),
            accent = accent,
        ) { onLicenses() }
    }

    CreditsCard(ctx, accent, sourceUrl)

    Spacer(Modifier.height(2.dp))

    // Footer
    Text(
        stringResource(R.string.about_footer_stack),
        style = MaterialTheme.typography.bodySmall,
        color = Color.White.copy(alpha = 0.7f),
        textAlign = TextAlign.Center,
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "GPLv3",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.7f),
        )
        Text("·", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.3f), modifier = Modifier.clearAndSetSemantics {})
        Text(
            "GitHub",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = accent.copy(alpha = 0.85f),
            modifier = Modifier.minimumInteractiveComponentSize().focusHighlight().clickable(role = Role.Button) { openUrl(ctx, sourceUrl) }
        )
        Text("·", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.3f), modifier = Modifier.clearAndSetSemantics {})
        Text(
            WEBSITE_LABEL,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = accent.copy(alpha = 0.85f),
            modifier = Modifier.minimumInteractiveComponentSize().focusHighlight().clickable(role = Role.Button) { openUrl(ctx, website) }
        )
    }
    Spacer(Modifier.height(4.dp))

    MadeBy(ctx, accent, onBloom)
}

/** ACTION_VIEW in a new task, swallowing the "no activity found" case. */
private fun openUrl(ctx: Context, url: String) {
    runCatching {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
/**
 * Section container.
 */
@Composable
private fun AboutCard(
    accent: Color,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = CONTENT_MAX_WIDTH)
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CARD_BG)
    ) {
        Column(
            Modifier
                .padding(18.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Leadinng dot
                Box(
                    Modifier
                        .width(4.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(accent.copy(alpha = 0.8f))
                )
                Text(
                    title.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                    color = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.padding(start = 8.dp).semantics { heading() }
                )
            }
            content()
        }
    }
}

/**
 * Flat accent-tinted action
 */
@Composable
private fun PrimaryButton(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
            .focusHighlight(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = accent,
        )
    }
}

/** Title + description row */
@Composable
private fun LinkRow(
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .focusHighlight(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.92f)
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f)
            )
        }
        Text(
            "›",
            style = MaterialTheme.typography.titleMedium,
            color = accent.copy(alpha = 0.7f),
            // Decoration: a screen reader would read the character's name.
            modifier = Modifier.padding(start = 8.dp).clearAndSetSemantics {}
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreditsCard(ctx: Context, accent: Color, repoUrl: String) {
    val groups = remember { CREDITS.filter { it.members.isNotEmpty() } }

    AboutCard(accent, stringResource(R.string.about_credits_title)) {
        groups.forEach { group ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(group.title),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.72f)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    group.members.forEach { CreditChip(ctx, it, accent) }
                }
            }
        }

        Text(
            stringResource(R.string.about_credits_contribute),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = accent.copy(alpha = 0.85f),
            modifier = Modifier.minimumInteractiveComponentSize().focusHighlight().clickable(role = Role.Button) { openUrl(ctx, repoUrl) }
        )
    }
}

@Composable
private fun CreditChip(ctx: Context, credit: Credit, accent: Color) {
    val hasLink = !credit.url.isNullOrBlank()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (hasLink) accent.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.05f))
            .border(
                1.dp,
                if (hasLink) accent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.10f),
                RoundedCornerShape(50)
            )
            .then(
                if (hasLink) Modifier.focusHighlight(RoundedCornerShape(50)).clickable(role = Role.Button) {
                    runCatching {
                        ctx.startActivity(
                            Intent(Intent.ACTION_VIEW, credit.url.toUri())
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                } else Modifier
            )
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            credit.name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.92f)
        )
        if (!credit.detail.isNullOrBlank()) {
            Text(
                " · ${credit.detail}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.72f)
            )
        }
    }
}
