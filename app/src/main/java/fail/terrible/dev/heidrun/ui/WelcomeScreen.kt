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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ui.kit.SwitchRow
import java.util.Locale
import fail.terrible.dev.heidrun.ui.kit.AnnotatedChoicePicker
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitDialog
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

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
 * Welcome / setup screen displayed on first launch.
 *
 * Lets the user pick a display language and set their IRC nickname, which is then applied
 * to all default server profiles.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WelcomeScreen(
    onContinue: (languageCode: String?, nick: String, keepHistory: Boolean, keepLogs: Boolean, keepEncrypted: Boolean) -> Unit,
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
    var keepHistory by remember { mutableStateOf(false) }
    var keepLogs by remember { mutableStateOf(false) }
    var keepEncrypted by remember { mutableStateOf(false) }
    var showContent by remember { mutableStateOf(false) }
    var showTerms by remember { mutableStateOf(false) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    LaunchedEffect(Unit) { showContent = true }

    val selectedName = remember(selectedLang) {
        SUPPORTED_LANGUAGES.firstOrNull { it.code == selectedLang }?.nativeName ?: "English"
    }
    val selectedSpoken = remember(selectedLang) {
        SUPPORTED_LANGUAGES.firstOrNull { it.code == selectedLang }?.spokenName
            ?: androidx.compose.ui.text.AnnotatedString("English")
    }
    val welcomeTitle = stringResource(R.string.welcome_title)
    // Continue, from its button or the keyboard's Done: check the nick, then go on.
    val submit = {
        val trimmed = nick.trim()
        when {
            trimmed.isEmpty() -> nickError = res.getString(R.string.welcome_nick_error_empty)
            trimmed.length > 16 -> nickError = res.getString(R.string.welcome_nick_error_long)
            !NICK_REGEX.matches(trimmed) -> nickError = res.getString(R.string.welcome_nick_error_invalid)
            else -> {
                // The phone's own language isn't set, so Heidrun follows the phone, region and all.
                val chosen = selectedLang.takeUnless { isPhoneLanguage(it) }
                applyLocale(context, chosen.orEmpty())
                onContinue(chosen, trimmed, keepHistory, keepLogs, keepEncrypted)
            }
        }
    }

    if (showTerms) {
        KitDialog(
            title = stringResource(R.string.terms_title),
            onDismiss = { showTerms = false },
            confirm = null,
            dismissLabel = stringResource(R.string.close),
        ) { TermsText() }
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

                    // A menu rather than an inline list; each language's name is read in that language.
                    AnnotatedChoicePicker(
                        label = stringResource(R.string.welcome_language_label),
                        choices = SUPPORTED_LANGUAGES.map { it.code to it.spokenName },
                        current = selectedLang,
                        shown = selectedName,
                        spoken = selectedSpoken,
                        tvFirstFocus = true,
                    ) { selectedLang = it }

                    Spacer(Modifier.height(24.dp))

                    KitField(
                        value = nick,
                        onValueChange = { v ->
                            nick = v.trim()
                            nickError = null
                        },
                        label = stringResource(R.string.welcome_nick_label),
                        modifier = Modifier.focusHighlight(RoundedCornerShape(4.dp)),
                        kind = FieldKind.IDENTIFIER,
                        placeholder = stringResource(R.string.welcome_nick_hint),
                        hint = stringResource(R.string.welcome_nick_helper),
                        error = nickError,
                        announceError = true,
                        imeAction = ImeAction.Done,
                        // Only closes the keyboard: the page goes on to what's kept and the terms
                        // of use, and Agree and continue is pressed on purpose, not by Done.
                        onImeAction = { focusManager.clearFocus() },
                    )

                    // Whether conversations are kept, asked once here: all off unless chosen.
                    Spacer(Modifier.height(24.dp))
                    Text(
                        stringResource(R.string.welcome_keeping_heading),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.fillMaxWidth().semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.welcome_keeping_intro),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    )
                    SwitchRow(stringResource(R.string.setting_keep_history), keepHistory, { keepHistory = it },
                        description = stringResource(R.string.setting_keep_history_desc))
                    SwitchRow(stringResource(R.string.welcome_keep_logs), keepLogs, { keepLogs = it },
                        description = stringResource(R.string.welcome_keep_logs_desc))
                    SwitchRow(stringResource(R.string.setting_log_encrypted), keepEncrypted && (keepHistory || keepLogs), { keepEncrypted = it },
                        description = stringResource(R.string.setting_log_encrypted_desc),
                        enabled = keepHistory || keepLogs,
                        disabledReason = stringResource(R.string.kit_turn_on_either, stringResource(R.string.setting_keep_history), stringResource(R.string.welcome_keep_logs)))
                    // Agreed to by continuing, as the button says; to read in full first.
                    Spacer(Modifier.height(24.dp))
                    Text(
                        stringResource(R.string.terms_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.fillMaxWidth().semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.welcome_terms_text),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    )
                    KitButton(
                        label = stringResource(R.string.welcome_terms_read),
                        onClick = { showTerms = true },
                        style = ButtonStyle.TEXT,
                    )

                    Spacer(Modifier.height(24.dp))
                }

                // Outside the scroll, so it is on screen from the moment the page opens
                // whatever the window height.
                KitButton(
                    label = stringResource(R.string.welcome_agree_continue),
                    onClick = { submit() },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                    style = ButtonStyle.FILLED,
                    large = true,
                )
            }
        }
    }
}

/** The phone's own first language, whatever Heidrun's is set to. */
fun phoneLocale(): Locale = android.content.res.Resources.getSystem().configuration.locales[0]

/**
 * Whether Heidrun's language [code] is what it shows anyway when following the phone, set to
 * [phone]: the same language, region if [code] has one, and script, so "zh", simplified, isn't
 * a phone set to traditional Chinese.
 */
fun isPhoneLanguage(code: String, phone: Locale = phoneLocale()): Boolean {
    val ours = Locale.forLanguageTag(code)
    if (ours.language.isEmpty() || ours.language != phone.language) return false
    if (ours.country.isNotEmpty() && ours.country != phone.country) return false
    fun script(l: Locale) = android.icu.util.ULocale.addLikelySubtags(android.icu.util.ULocale.forLocale(l)).script
    return script(ours) == script(phone)
}

/**
 * Apply the selected locale using the per-app language API (Android 13+) or the
 * AppCompat fallback for older versions. An empty [langCode] follows the phone again.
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

/** Heidrun's own language setting, as [applyLocale] takes it: empty while it follows the phone. */
fun appLocaleTags(context: Context): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.getSystemService(LocaleManager::class.java)?.applicationLocales?.toLanguageTags().orEmpty()
    } else {
        AppCompatDelegate.getApplicationLocales().toLanguageTags()
    }
