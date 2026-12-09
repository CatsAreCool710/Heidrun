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

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fail.terrible.dev.heidrun.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.ui.kit.KitField

/** The highlights category of the settings screen. */
internal fun LazyListScope.highlightSettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
) {
item(key = "hdr_HIGHLIGHTS") { SettingsSubheading(stringResource(R.string.section_highlights)) }

item(key = "set_42") { SettingToggle(stringResource(R.string.setting_highlight_on_nick), s.highlightOnNick) { onUpdate { copy(highlightOnNick = !highlightOnNick) } } }

item(key = "set_43") {
    fun wordsOf(text: String) = text.lines().map { it.trim() }.filter { it.isNotBlank() }.distinct()
    var wordsText by remember { mutableStateOf(s.extraHighlightWords.joinToString("\n")) }
    // Kept as typed, spaces and blank lines too; replaced only when the words change elsewhere,
    // as by /hilight.
    LaunchedEffect(s.extraHighlightWords) {
        if (wordsOf(wordsText) != s.extraHighlightWords) wordsText = s.extraHighlightWords.joinToString("\n")
    }
    KitField(
        value = wordsText,
        onValueChange = { v ->
            wordsText = v
            val words = wordsOf(v)
            onUpdate { copy(extraHighlightWords = words) }
        },
        label = stringResource(R.string.setting_extra_highlights),
        singleLine = false,
        minLines = 3,
    )
}

}
