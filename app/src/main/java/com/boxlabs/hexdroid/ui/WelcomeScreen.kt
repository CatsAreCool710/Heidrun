/*
* HexDroidIRC - An IRC Client for Android
* Copyright (C) 2026 boxlabs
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

package com.boxlabs.hexdroid.ui

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.boxlabs.hexdroid.R
import java.util.Locale

/**
 * Data class for supported languages.
 * [code] is the BCP-47 tag (e.g. "en", "es").
 * [nativeName] is shown to users in their own language so they can always find it.
 */
data class SupportedLanguage(
    val code: String,
    val nativeName: String,
)

/** All languages that have a values-xx/strings.xml translation. */
val SUPPORTED_LANGUAGES = listOf(
    SupportedLanguage("en", "English"),
    SupportedLanguage("de", "Deutsch"),
    SupportedLanguage("es", "Español"),
    SupportedLanguage("fr", "Français"),
    SupportedLanguage("hu", "Magyar"),
    SupportedLanguage("it", "Italiano"),
    SupportedLanguage("nl", "Nederlands"),
    SupportedLanguage("pl", "Polski"),
    SupportedLanguage("pt", "Português"),
    SupportedLanguage("ru", "Русский"),
    SupportedLanguage("tr", "Türkçe"),
    SupportedLanguage("uk", "Українська"),
    SupportedLanguage("ar", "العربية"),
    SupportedLanguage("ja", "日本語"),
    SupportedLanguage("ko", "한국어"),
    SupportedLanguage("zh", "中文"),
)

/**
 * [SupportedLanguage.nativeName] marked as being in that language, so a screen reader reads
 * "日本語" or "العربية" with a voice that can say it rather than the current language's.
 */
val SupportedLanguage.spokenName: androidx.compose.ui.text.AnnotatedString
    get() = androidx.compose.ui.text.buildAnnotatedString {
        pushStyle(androidx.compose.ui.text.SpanStyle(localeList = androidx.compose.ui.text.intl.LocaleList(code)))
        append(nativeName)
        pop()
    }

/** Regex that matches valid IRC nicknames (RFC 2812 plus common extensions). */
private val NICK_REGEX = Regex("^[A-Za-z_\\\\\\[\\]{}^`|][A-Za-z0-9_\\\\\\[\\]{}^`|\\-]{0,15}$")

/**
 * Welcome / setup screen displayed before the intro tour on first launch.
 *
 * Lets the user pick a display language and set their IRC nickname, which is then applied
 * to all default server profiles.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WelcomeScreen(
    onContinue: (languageCode: String, nick: String) -> Unit,
) {
    val context = LocalContext.current
    val res = LocalResources.current

    // Detect the device's current locale to pre-select.
    val deviceLang = remember {
        val tag = Locale.getDefault().language
        SUPPORTED_LANGUAGES.firstOrNull { it.code == tag }?.code ?: "en"
    }

    var selectedLang by remember { mutableStateOf(deviceLang) }
    var nick by remember { mutableStateOf("") }
    var nickError by remember { mutableStateOf<String?>(null) }
    var showContent by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { showContent = true }

    val selectedName = remember(selectedLang) {
        SUPPORTED_LANGUAGES.firstOrNull { it.code == selectedLang }?.nativeName ?: "English"
    }
    val selectedSpoken = remember(selectedLang) {
        SUPPORTED_LANGUAGES.firstOrNull { it.code == selectedLang }?.spokenName
            ?: androidx.compose.ui.text.AnnotatedString("English")
    }
    var langMenu by remember { mutableStateOf(false) }
    val welcomeTitle = stringResource(R.string.welcome_title)
    // Continue, from its button or the keyboard's Done: check the nick, then go on.
    val submit = {
        val trimmed = nick.trim()
        when {
            trimmed.isEmpty() -> nickError = res.getString(R.string.welcome_nick_error_empty)
            trimmed.length > 16 -> nickError = res.getString(R.string.welcome_nick_error_long)
            !NICK_REGEX.matches(trimmed) -> nickError = res.getString(R.string.welcome_nick_error_invalid)
            else -> {
                applyLocale(context, selectedLang)
                onContinue(selectedLang, trimmed)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
            // Named as a pane, as the other screens are, so the screen reader says where it is.
            .semantics { paneTitle = welcomeTitle }
    ) {
        AnimatedVisibility(
            visible = showContent,
            enter = fadeIn() + slideInVertically { it / 4 }
        ) {
            Column(modifier = Modifier.fillMaxSize()) {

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
                        text = stringResource(R.string.welcome_title),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.welcome_subtitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(32.dp))

                    Text(
                        text = stringResource(R.string.welcome_language_label),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))

                    // A menu rather than an inline list
                    ExposedDropdownMenuBox(
                        expanded = langMenu,
                        onExpandedChange = { langMenu = !langMenu },
                    ) {
                        Box(Modifier.dropdownSemantics(stringResource(R.string.welcome_language_label), selectedSpoken, langMenu) { langMenu = !langMenu }) {
                            OutlinedTextField(
                                value = selectedName,
                                onValueChange = {},
                                readOnly = true,
                                singleLine = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = langMenu) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tvInitialFocus()
                                    .focusHighlight(RoundedCornerShape(4.dp))
                                    .dpadActivate { langMenu = !langMenu }
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            )
                        }
                        ExposedDropdownMenu(
                            expanded = langMenu,
                            onDismissRequest = { langMenu = false },
                        ) {
                            SUPPORTED_LANGUAGES.forEach { lang ->
                                ChoiceMenuItem(
                                    text = { Text(lang.spokenName) },
                                    selected = lang.code == selectedLang,
                                    onClick = {
                                        selectedLang = lang.code
                                        langMenu = false
                                    },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(24.dp))

                    OutlinedTextField(
                        label = { Text(stringResource(R.string.welcome_nick_label)) },
                        value = nick,
                        onValueChange = { v ->
                            nick = v.trim()
                            nickError = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusHighlight(RoundedCornerShape(4.dp))
                            .fieldError(nickError),
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.welcome_nick_hint)) },
                        supportingText = {
                            if (nickError != null) {
                                Text(nickError!!, color = MaterialTheme.colorScheme.error,
                                    // A live region is only read reliably with its text as contentDescription too (issue 225780131).
                                    modifier = Modifier.semantics {
                                        contentDescription = nickError!!
                                        liveRegion = LiveRegionMode.Polite
                                    })
                            } else {
                                Text(stringResource(R.string.welcome_nick_helper))
                            }
                        },
                        isError = nickError != null,
                        // A nick isn't a word: no corrections or capitals, and Done continues.
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Ascii,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { submit() }),
                    )

                    Spacer(Modifier.height(24.dp))
                }

                // Outside the scroll, so it is on screen from the moment the page opens
                // whatever the window height.
                Button(
                    onClick = { submit() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        // A minimum, so large text grows the button instead of being cut off.
                        .heightIn(min = 52.dp)
                        .focusHighlight(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        stringResource(R.string.welcome_continue),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}

/**
 * Apply the selected locale using the per-app language API (Android 13+) or the
 * AppCompat fallback for older versions.
 */
fun applyLocale(context: Context, langCode: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val localeManager = context.getSystemService(LocaleManager::class.java)
        localeManager?.applicationLocales = LocaleList.forLanguageTags(langCode)
    } else {
        val appLocale = LocaleListCompat.forLanguageTags(langCode)
        AppCompatDelegate.setApplicationLocales(appLocale)
    }
}
