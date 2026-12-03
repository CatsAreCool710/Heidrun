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

package fail.terrible.dev.heidrun.ui.kit

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import kotlinx.coroutines.delay
import fail.terrible.dev.heidrun.R

/**
 * A secret field's [text]: dots while hidden, as typed once [shown]. With the system's "Show
 * passwords" setting on, each character typed shows for a moment before it turns to a dot, as in
 * the system's own password fields.
 */
@Composable
fun secretTransformation(shown: Boolean, text: String): VisualTransformation {
    val context = LocalContext.current
    var previous by remember { mutableStateOf(text) }
    var revealed by remember { mutableIntStateOf(-1) }
    LaunchedEffect(text) {
        val before = previous
        previous = text
        // Read each time, so a change to the setting applies without reopening the screen.
        val systemShows = Settings.System.getInt(context.contentResolver, Settings.System.TEXT_SHOW_PASSWORD, 1) == 1
        val at = text.indices.firstOrNull { it >= before.length || text[it] != before[it] } ?: -1
        revealed = if (systemShows && text.length == before.length + 1 && text.removeRange(at, at + 1) == before) at else -1
        if (revealed >= 0) {
            delay(1500)
            revealed = -1
        }
    }
    return when {
        shown -> VisualTransformation.None
        revealed in text.indices -> RevealOne(revealed)
        // Dots of its own rather than Compose's: a field shown with Compose's dots stays marked as
        // a password after Show, so a screen reader still wouldn't read it; [secretField] marks it.
        else -> RevealOne(-1)
    }
}

/** Dots, but for the character at [index]; -1 for none. */
private class RevealOne(private val index: Int) : VisualTransformation {
    override fun filter(text: AnnotatedString) = TransformedText(
        AnnotatedString(String(CharArray(text.length) { if (it == index) text[it] else '\u2022' })),
        OffsetMapping.Identity,
    )
}

/**
 * Marks a secret field as a password while hidden. Compose does that itself only for its own
 * dots, not while [secretTransformation] shows a character just typed.
 */
fun Modifier.secretField(shown: Boolean): Modifier = if (shown) this else semantics { password() }

/** The checkbox at the end of a secret field that shows what's typed in it. */
@Composable
fun SecretToggle(shown: Boolean, onShownChange: (Boolean) -> Unit) {
    IconToggleButton(checked = shown, onCheckedChange = onShownChange, modifier = Modifier.focusHighlight(CircleShape)) {
        Icon(
            if (shown) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
            contentDescription = stringResource(R.string.show_secret),
        )
    }
}
