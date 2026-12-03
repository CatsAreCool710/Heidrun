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

package fail.terrible.dev.heidrun.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import fail.terrible.dev.heidrun.FontChoice
import fail.terrible.dev.heidrun.R
import java.io.File
import java.util.concurrent.ConcurrentHashMap

private fun TextStyle.withFamily(f: FontFamily): TextStyle = copy(fontFamily = f)

/**
 * Bundled fonts in res/font: Open Sans, Inter and JetBrains Mono, each in regular, italic, bold and
 * bold italic.
 */
private val AppDefault = FontFamily(
    Font(R.font.opensans_regular, weight = FontWeight.Normal, style = FontStyle.Normal),
    Font(R.font.opensans_italic, weight = FontWeight.Normal, style = FontStyle.Italic),
    Font(R.font.opensans_bold, weight = FontWeight.Bold, style = FontStyle.Normal),
    Font(R.font.opensans_bold_italic, weight = FontWeight.Bold, style = FontStyle.Italic),
)

private val AppAltSans = FontFamily(
    Font(R.font.inter_regular, weight = FontWeight.Normal, style = FontStyle.Normal),
    Font(R.font.inter_italic, weight = FontWeight.Normal, style = FontStyle.Italic),
    Font(R.font.inter_bold, weight = FontWeight.Bold, style = FontStyle.Normal),
    Font(R.font.inter_bold_italic, weight = FontWeight.Bold, style = FontStyle.Italic),
)

/**
 * Atkinson Hyperlegible, from the Braille Institute: letters drawn to be told apart at a
 * glance (I, l and 1; O and 0; b, d, p and q), for low vision.
 */
private val AppHyperlegible = FontFamily(
    Font(R.font.atkinson_hyperlegible_regular, weight = FontWeight.Normal, style = FontStyle.Normal),
    Font(R.font.atkinson_hyperlegible_italic, weight = FontWeight.Normal, style = FontStyle.Italic),
    Font(R.font.atkinson_hyperlegible_bold, weight = FontWeight.Bold, style = FontStyle.Normal),
    Font(R.font.atkinson_hyperlegible_bold_italic, weight = FontWeight.Bold, style = FontStyle.Italic),
)

private val AppMono = FontFamily(
    Font(R.font.jetbrains_mono_regular, weight = FontWeight.Normal, style = FontStyle.Normal),
    Font(R.font.jetbrains_mono_italic, weight = FontWeight.Normal, style = FontStyle.Italic),
    Font(R.font.jetbrains_mono_bold, weight = FontWeight.Bold, style = FontStyle.Normal),
    Font(R.font.jetbrains_mono_bold_italic, weight = FontWeight.Bold, style = FontStyle.Italic),
)

/**
 * One Typography per family
 *
 * Entries for custom fonts.  [MAX_CACHED_FONTS]
 */
private val typographies = ConcurrentHashMap<FontFamily, Typography>()

/**
 * How many custom font families to keep loaded. A user has one font selected at a time;
 * the rest of the room is for the ones they tried before settling.
 */
private const val MAX_CACHED_FONTS = 8

/**
 * Custom font families, one instance per font file, in least-recently-used order.
 *
 * Synchronised because a Compose recomposition can resolve a font off the main thread.
 */
private val customFontFamilies: MutableMap<String, FontFamily> =
    java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, FontFamily>(MAX_CACHED_FONTS, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<String, FontFamily>): Boolean {
                if (size <= MAX_CACHED_FONTS) return false
                typographies.remove(eldest.value)
                return true
            }
        }
    )

/**
 * Load a custom font from a file path.
 * Returns null if the file doesn't exist or can't be loaded.
 */
fun loadCustomFontFamily(path: String?): FontFamily? {
    if (path.isNullOrBlank()) return null
    val file = File(path)
    if (!file.exists()) return null

    val key = "$path|${file.lastModified()}|${file.length()}"
    customFontFamilies[key]?.let { return it }

    return try {
        val family = FontFamily(
            Font(file, weight = FontWeight.Normal, style = FontStyle.Normal),
            // Use the same file for all weights/styles - the font will be synthesized
            Font(file, weight = FontWeight.Bold, style = FontStyle.Normal),
            Font(file, weight = FontWeight.Normal, style = FontStyle.Italic),
            Font(file, weight = FontWeight.Bold, style = FontStyle.Italic),
        )
        customFontFamilies[key] = family
        family
    } catch (e: Exception) {
        null
    }
}

fun fontFamilyForChoice(choice: FontChoice, customFontPath: String? = null): FontFamily = when (choice) {
    FontChoice.OPEN_SANS -> AppDefault
    FontChoice.INTER -> AppAltSans
    FontChoice.MONOSPACE -> AppMono
    FontChoice.ATKINSON_HYPERLEGIBLE -> AppHyperlegible
    FontChoice.CUSTOM -> loadCustomFontFamily(customFontPath) ?: AppDefault
}

fun typographyForFont(choice: FontChoice, customFontPath: String? = null): Typography {
    val fam = fontFamilyForChoice(choice, customFontPath)
    typographies[fam]?.let { return it }

    val base = Typography()
    val typography = base.copy(
        displayLarge = base.displayLarge.withFamily(fam),
        displayMedium = base.displayMedium.withFamily(fam),
        displaySmall = base.displaySmall.withFamily(fam),
        headlineLarge = base.headlineLarge.withFamily(fam),
        headlineMedium = base.headlineMedium.withFamily(fam),
        headlineSmall = base.headlineSmall.withFamily(fam),
        titleLarge = base.titleLarge.withFamily(fam),
        titleMedium = base.titleMedium.withFamily(fam),
        titleSmall = base.titleSmall.withFamily(fam),
        bodyLarge = base.bodyLarge.withFamily(fam).copy(fontSize = 16.sp),
        bodyMedium = base.bodyMedium.withFamily(fam),
        bodySmall = base.bodySmall.withFamily(fam),
        labelLarge = base.labelLarge.withFamily(fam),
        labelMedium = base.labelMedium.withFamily(fam),
        labelSmall = base.labelSmall.withFamily(fam)
    )
    typographies[fam] = typography
    return typography
}
