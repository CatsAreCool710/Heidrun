/*
 * Heidrun, an accessible IRC client for Android, based on HexDroid
 * Copyright (C) 2026 boxlabs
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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ui.kit.readsAs
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.SymbolIcon
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.tvInitialFocus

/** One work Heidrun includes: who made it, its licence, and the licence's text in assets/licenses. */
private data class LicensedWork(val name: String, val by: String, val licence: String, val file: String)

private const val APACHE = "Apache License 2.0"
private const val OFL = "SIL Open Font License 1.1"

private val HEIDRUN = listOf(
    LicensedWork("Heidrun", "Terrible Fail, based on HexDroid by boxlabs and contributors", "GNU General Public License 3.0", "GPL-3.0.txt"),
)
private val LIBRARIES = listOf(
    LicensedWork("AndroidX: Core, Activity, Lifecycle and DataStore", "The Android Open Source Project", APACHE, "Apache-2.0.txt"),
    LicensedWork("Jetpack Compose and Material 3", "The Android Open Source Project", APACHE, "Apache-2.0.txt"),
    LicensedWork("Media3 ExoPlayer", "The Android Open Source Project", APACHE, "Apache-2.0.txt"),
    LicensedWork("Material Components for Android", "Google", APACHE, "Apache-2.0.txt"),
    LicensedWork("Kotlin, kotlinx.coroutines and kotlinx.collections.immutable", "JetBrains", APACHE, "Apache-2.0.txt"),
    LicensedWork("OkHttp", "Square", APACHE, "Apache-2.0.txt"),
    LicensedWork("UnifiedPush connector", "UnifiedPush", APACHE, "Apache-2.0.txt"),
    LicensedWork("otr4j", "Jitsi and the otr4j contributors", APACHE, "Apache-2.0.txt"),
    LicensedWork("zip4j", "Srikanth Reddy Lingala", APACHE, "Apache-2.0.txt"),
    // The robot that marks a bot's messages.
    LicensedWork("Material Symbols", "Google", APACHE, "Apache-2.0.txt"),
    LicensedWork("Bouncy Castle", "The Legion of the Bouncy Castle", "MIT License", "MIT-bouncycastle.txt"),
    LicensedWork("android-youtube-player", "Pierfrancesco Soffritti", "MIT License", "MIT-android-youtube-player.txt"),
    // Scripts' regexes.
    LicensedWork("RE2/J", "Google and The Go Authors", "BSD 3-Clause License", "BSD-re2j.txt"),
    // The emoji picker's emoji, and their names and keywords for search.
    LicensedWork("Unicode emoji and CLDR emoji names", "Unicode, Inc.", "Unicode License v3", "Unicode-3.0.txt"),
)
private val FONTS = listOf(
    LicensedWork("Atkinson Hyperlegible", "Braille Institute of America", OFL, "OFL-atkinson-hyperlegible.txt"),
    LicensedWork("Inter", "The Inter Project Authors", OFL, "OFL-inter.txt"),
    LicensedWork("Open Sans", "The Open Sans Project Authors", OFL, "OFL-open-sans.txt"),
    LicensedWork("JetBrains Mono", "The JetBrains Mono Project Authors", OFL, "OFL-jetbrains-mono.txt"),
)
private val SOUNDS = listOf(
    LicensedWork("irssi-sound", "Jeremiah Ticket and Storm Dragon", "WTFPL", "WTFPL-irssi-sound.txt"),
)

/**
 * Heidrun's licence and those of everything it includes, under headings, each opening its full
 * text. The text is split into paragraphs so a screen reader moves through it a paragraph at a time.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val work = (HEIDRUN + LIBRARIES + FONTS + SOUNDS).firstOrNull { it.name == open }
    BackHandler { if (work != null) open = null else onBack() }
    val title = work?.name ?: stringResource(R.string.licenses_title)

    Scaffold(
        modifier = Modifier.semantics { paneTitle = title },
        topBar = {
            TopAppBar(
                title = { Heading(title, style = androidx.compose.material3.LocalTextStyle.current, fontWeight = null) },
                navigationIcon = {
                    IconButton(
                        onClick = { if (work != null) open = null else onBack() },
                        modifier = Modifier.tvInitialFocus().focusHighlight(),
                    ) { SymbolIcon("←", stringResource(R.string.back)) }
                },
            )
        }
    ) { padding ->
        if (work != null) {
            LicenceText(work, PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item {
                    Text(
                        stringResource(R.string.licenses_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                listOf(
                    R.string.licenses_group_app to HEIDRUN,
                    R.string.licenses_group_libraries to LIBRARIES,
                    R.string.licenses_group_fonts to FONTS,
                    R.string.licenses_group_sounds to SOUNDS,
                ).forEach { (headingRes, works) ->
                    item {
                        Heading(stringResource(headingRes), modifier = Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = null)
                    }
                    items(works, key = { it.name }) { w ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .focusHighlight(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) { open = w.name }
                                .readsAs("${w.name}, ${w.by}. ${w.licence}")
                                .padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(w.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "${w.by}. ${w.licence}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun LicenceText(work: LicensedWork, padding: PaddingValues) {
    val ctx = LocalContext.current
    val paragraphs = remember(work.file) {
        runCatching {
            ctx.assets.open("licenses/${work.file}").bufferedReader().use { it.readText() }
        }.getOrDefault("")
            .replace("\r\n", "\n")
            .split(Regex("\n\\s*\n"))
            .map { it.trimEnd() }
            .filter { it.isNotBlank() }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                "${work.by}. ${work.licence}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(paragraphs) { p ->
            SelectionContainer {
                Text(p, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
            }
        }
    }
}
