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

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import fail.terrible.dev.heidrun.ui.theme.LocalHighContrast

/*
 * Status dot colours with at least 3:1 contrast on the theme's background (WCAG 1.4.11):
 * deeper shades on a light background, the brighter ones on a dark one.
 */

private val isLightBackground: Boolean
    @Composable get() = MaterialTheme.colorScheme.background.luminance() > 0.5f

/** A network that is connecting. */
@Composable
internal fun connectingDotColour(): Color = if (isLightBackground) Color(0xFFB45309) else Color(0xFFE0A030)

/** A network that is connected, or a person who is here. */
@Composable
internal fun onlineDotColour(): Color = if (isLightBackground) Color(0xFF2E7D32) else Color(0xFF5AB77B)

/** The contrast text needs in this theme: 4.5:1, or 7:1 in a high contrast theme. */
@Composable
internal fun textContrast(): Float =
    if (LocalHighContrast.current) NickColors.HIGH_CONTRAST else NickColors.TEXT_CONTRAST

/** The "Bot" label and icon: text, so 4.5:1 or more on the background, 7:1 in high contrast. */
@Composable
internal fun botLabelColour(): Color = botLabelColour(isLightBackground, LocalHighContrast.current)

internal fun botLabelColour(light: Boolean, highContrast: Boolean): Color = when {
    // 8.5:1 on white; the lighter blue is 6.4:1.
    light && highContrast -> Color(0xFF2F4A8C)
    light -> Color(0xFF3B5BA9)
    // 7.6:1 on black.
    else -> Color(0xFF7E9CD8)
}

/** The oper star and the encryption lock beside a message: 3:1 or more on the background. */
@Composable
internal fun markerColour(): Color = if (isLightBackground) Color(0xFFB45309) else Color(0xFFE0A030)
