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

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.ColorScheme
import fail.terrible.dev.heidrun.FontChoice
import fail.terrible.dev.heidrun.ThemeColor
import fail.terrible.dev.heidrun.data.ThemeMode

private val DarkColorScheme = darkColorScheme(
    // Single blue accent
    primary = HexBlueDark,
    onPrimary = Color(0xFF0D1117),
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color(0xFFBFDBFE),

    // Neutral slate:  secondary roles only, no competing hue
    secondary = HexSlateDark,
    onSecondary = Color(0xFF0D1117),
    secondaryContainer = Color(0xFF1E2533),
    onSecondaryContainer = Color(0xFFCDD5E0),

    // Muted steel: informational surfaces (unread pill, find highlight)
    tertiary = HexSteelDark,
    onTertiary = Color(0xFF0D1117),
    tertiaryContainer = Color(0xFF1A2030),
    onTertiaryContainer = Color(0xFFB8C5D6),

    background = DarkBackground,
    onBackground = Color(0xFFE6EDF3),
    surface = DarkSurface,
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFACB8C8),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
)

private val LightColorScheme = lightColorScheme(
    primary = HexBlueLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A5F),

    secondary = HexSlateLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF1E293B),

    tertiary = HexSteelLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE8EEF4),
    onTertiaryContainer = Color(0xFF334155),

    background = LightBackground,
    onBackground = Color(0xFF0F172A),
    surface = LightSurface,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF475569),
    outline = LightOutline,
    outlineVariant = Color(0xFFE2E8F0),
)

private val MatrixColorScheme = darkColorScheme(
    primary             = MatrixGreen,
    onPrimary           = MatrixBackground,
    primaryContainer    = Color(0xFF002A08),
    onPrimaryContainer  = MatrixGreen,
    secondary           = MatrixGreenDim,
    onSecondary         = MatrixBackground,
    secondaryContainer  = Color(0xFF001A06),
    onSecondaryContainer = MatrixGreenDim,
    tertiary            = Color(0xFF39FF6A),
    onTertiary          = MatrixBackground,
    tertiaryContainer   = Color(0xFF003810),
    onTertiaryContainer = Color(0xFF39FF6A),
    background          = MatrixBackground,
    onBackground        = MatrixGreen,
    surface             = MatrixSurface,
    onSurface           = MatrixGreen,
    surfaceVariant      = MatrixSurfaceVariant,
    onSurfaceVariant    = MatrixGreenDim,
    surfaceContainerLowest  = MatrixBackground,
    surfaceContainerLow     = MatrixSurface,
    surfaceContainer        = MatrixSurfaceVariant,
    surfaceContainerHigh    = Color(0xFF0F240F),
    surfaceContainerHighest = Color(0xFF143014),
    outline             = MatrixOutline,
    outlineVariant      = MatrixGreenMuted,
    error               = Color(0xFFFF4040),
    onError             = Color.Black,
    errorContainer      = Color(0xFF3D0000),
    onErrorContainer    = Color(0xFFFF4040),
    scrim               = Color(0xCC000000),
)

private val TerminalColorScheme = darkColorScheme(
    primary             = TerminalAmber,
    onPrimary           = TerminalBackground,
    primaryContainer    = Color(0xFF2A1A00),
    onPrimaryContainer  = TerminalAmber,
    secondary           = TerminalAmberDim,
    onSecondary         = TerminalBackground,
    secondaryContainer  = Color(0xFF1A0F00),
    onSecondaryContainer = TerminalAmberDim,
    tertiary            = Color(0xFFFFD966),
    onTertiary          = TerminalBackground,
    tertiaryContainer   = Color(0xFF332500),
    onTertiaryContainer = Color(0xFFFFD966),
    background          = TerminalBackground,
    onBackground        = TerminalAmber,
    surface             = TerminalSurface,
    onSurface           = TerminalAmber,
    surfaceVariant      = TerminalSurfaceVariant,
    onSurfaceVariant    = TerminalAmberDim,
    surfaceContainerLowest  = TerminalBackground,
    surfaceContainerLow     = TerminalSurface,
    surfaceContainer        = TerminalSurfaceVariant,
    surfaceContainerHigh    = Color(0xFF241800),
    surfaceContainerHighest = Color(0xFF2E1F00),
    outline             = TerminalOutline,
    outlineVariant      = TerminalAmberMuted,
    error               = Color(0xFFFF4040),
    onError             = Color.Black,
    errorContainer      = Color(0xFF3D0000),
    onErrorContainer    = Color(0xFFFF4040),
    scrim               = Color(0xCC000000),
)

/**
 * High contrast, for low vision: pure black or white behind full-strength text (no grey
 * secondary text), one strong accent, and outlines that show every control's edge. Each
 * pairing is at least 7:1, WCAG's enhanced level.
 */
private val HighContrastDarkScheme = darkColorScheme(
    primary             = Color(0xFFFFFF00),
    onPrimary           = Color.Black,
    primaryContainer    = Color(0xFFFFFF00),
    onPrimaryContainer  = Color.Black,
    secondary           = Color(0xFF00FFFF),
    onSecondary         = Color.Black,
    secondaryContainer  = Color(0xFF00FFFF),
    onSecondaryContainer = Color.Black,
    tertiary            = Color(0xFF00FFFF),
    onTertiary          = Color.Black,
    tertiaryContainer   = Color(0xFF00FFFF),
    onTertiaryContainer = Color.Black,
    background          = Color.Black,
    onBackground        = Color.White,
    surface             = Color.Black,
    onSurface           = Color.White,
    surfaceVariant      = Color.Black,
    onSurfaceVariant    = Color.White,
    surfaceContainerLowest  = Color.Black,
    surfaceContainerLow     = Color.Black,
    surfaceContainer        = Color.Black,
    surfaceContainerHigh    = Color(0xFF121212),
    surfaceContainerHighest = Color(0xFF1C1C1C),
    outline             = Color.White,
    outlineVariant      = Color.White,
    error               = Color(0xFFFF8080),
    onError             = Color.Black,
    errorContainer      = Color(0xFFFF8080),
    onErrorContainer    = Color.Black,
    scrim               = Color(0xE6000000),
)

private val HighContrastLightScheme = lightColorScheme(
    primary             = Color(0xFF0000A0),
    onPrimary           = Color.White,
    primaryContainer    = Color(0xFF0000A0),
    onPrimaryContainer  = Color.White,
    secondary           = Color(0xFF5B0080),
    onSecondary         = Color.White,
    secondaryContainer  = Color(0xFF5B0080),
    onSecondaryContainer = Color.White,
    tertiary            = Color(0xFF5B0080),
    onTertiary          = Color.White,
    tertiaryContainer   = Color(0xFF5B0080),
    onTertiaryContainer = Color.White,
    background          = Color.White,
    onBackground        = Color.Black,
    surface             = Color.White,
    onSurface           = Color.Black,
    surfaceVariant      = Color.White,
    onSurfaceVariant    = Color.Black,
    surfaceContainerLowest  = Color.White,
    surfaceContainerLow     = Color.White,
    surfaceContainer        = Color.White,
    surfaceContainerHigh    = Color(0xFFF0F0F0),
    surfaceContainerHighest = Color(0xFFE6E6E6),
    outline             = Color.Black,
    outlineVariant      = Color.Black,
    // Darker than the container's red, to be 7:1 on the grey a card is drawn on as well as on white.
    error               = Color(0xFF900000),
    onError             = Color.White,
    errorContainer      = Color(0xFFA00000),
    onErrorContainer    = Color.White,
    scrim               = Color(0xE6000000),
)

/**
 * Colours for the accent buttons in the message input bar.
 * Held here so a theme can carry its own.
 */
@Immutable
data class AccentColors(
    /** Gradient behind the send button. */
    val send: List<Color>,
    /** Gradient behind the channel tools button. */
    val channelTools: List<Color>,
    /** Icon colour drawn on top of either gradient. */
    val onAccent: Color,
)

private val DefaultAccents = AccentColors(
    // Dark enough at both ends for the white icon: 4.7:1, and 3.9:1 to 5.2:1.
    send = listOf(Color(0xFF3F6FD8), Color(0xFF17808C)),
    channelTools = listOf(Color(0xFFC26A00), Color(0xFFC2410C)),
    onAccent = Color.White,
)

private val MatrixAccents = AccentColors(
    send = listOf(MatrixGreen, Color(0xFF39FF6A)),
    channelTools = listOf(MatrixGreenDim, MatrixGreenMuted),
    onAccent = MatrixBackground,
)

private val HighContrastDarkAccents = AccentColors(
    send = listOf(Color(0xFFFFFF00), Color(0xFFFFFF00)),
    channelTools = listOf(Color(0xFF00FFFF), Color(0xFF00FFFF)),
    onAccent = Color.Black,
)

private val HighContrastLightAccents = AccentColors(
    send = listOf(Color(0xFF0000A0), Color(0xFF0000A0)),
    channelTools = listOf(Color(0xFF5B0080), Color(0xFF5B0080)),
    onAccent = Color.White,
)

private val TerminalAccents = AccentColors(
    send = listOf(TerminalAmber, Color(0xFFFFD966)),
    channelTools = listOf(TerminalAmberDim, TerminalAmberMuted),
    onAccent = TerminalBackground,
)

/** Accent colours for the current theme. */
val LocalAccentColors = staticCompositionLocalOf { DefaultAccents }

/** True in the high contrast themes, which hold text, nick colours included, to 7:1. */
val LocalHighContrast = staticCompositionLocalOf { false }

/** [base] with its accent roles taken from [seed]. Surfaces and error colours are kept. */
private fun seededScheme(base: ColorScheme, seed: Int, dark: Boolean): Pair<ColorScheme, AccentColors> {
    val r = SeedPalette.roles(seed, dark, base.background.toArgbInt())
    val scheme = base.copy(
        primary = Color(r.primary),
        onPrimary = Color(r.onPrimary),
        primaryContainer = Color(r.primaryContainer),
        onPrimaryContainer = Color(r.onPrimaryContainer),
        secondary = Color(r.secondary),
        onSecondary = Color(r.onSecondary),
        secondaryContainer = Color(r.secondaryContainer),
        onSecondaryContainer = Color(r.onSecondaryContainer),
        tertiary = Color(r.tertiary),
        onTertiary = Color(r.onTertiary),
        tertiaryContainer = Color(r.tertiaryContainer),
        onTertiaryContainer = Color(r.onTertiaryContainer),
        surfaceTint = Color(r.primary),
    )
    val accents = DefaultAccents.copy(
        send = listOf(Color(r.sendStart), Color(r.sendEnd)),
        onAccent = Color(r.onSend),
    )
    return scheme to accents
}

/** Send-button accents that follow a wallpaper scheme. */
private fun dynamicAccents(scheme: ColorScheme): AccentColors =
    DefaultAccents.copy(
        send = listOf(scheme.primary, scheme.tertiary),
        onAccent = scheme.onPrimary,
    )

private fun Color.toArgbInt(): Int {
    fun ch(v: Float) = (v * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (ch(alpha) shl 24) or (ch(red) shl 16) or (ch(green) shl 8) or ch(blue)
}

@Composable
fun HeidrunTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    // Unused; themeColor decides dynamic colour. Kept for call-site compatibility.
    @Suppress("UNUSED_PARAMETER") dynamicColor: Boolean = false,
    /** Accent colour for the Light, Dark and System themes. */
    themeColor: ThemeColor = ThemeColor.DEFAULT,
    /** ARGB seed for [ThemeColor.CUSTOM]. */
    themeColorCustomInt: Int? = null,
    fontChoice: FontChoice = FontChoice.OPEN_SANS,
    customFontPath: String? = null,
    /** Secondary text at full strength: the dimmed text roles use the main text colour. */
    fullStrengthText: Boolean = false,
    // Deprecated parameter kept for source-compatibility with call sites that pass darkTheme directly.
    // New callers should use themeMode instead.
    darkTheme: Boolean? = null,
    content: @Composable () -> Unit
) {
    val isMatrix = themeMode == ThemeMode.MATRIX
    val isTerminal = themeMode == ThemeMode.TERMINAL
    val resolvedDark = darkTheme ?: when (themeMode) {
        ThemeMode.DARK, ThemeMode.MATRIX, ThemeMode.TERMINAL, ThemeMode.HIGH_CONTRAST_DARK -> true
        ThemeMode.LIGHT, ThemeMode.HIGH_CONTRAST_LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val context = LocalContext.current
    val baseScheme = if (resolvedDark) DarkColorScheme else LightColorScheme
    val seed: Int? = when (themeColor) {
        ThemeColor.CUSTOM -> themeColorCustomInt
        else -> themeColor.seed?.toInt()
    }
    // Matrix and Terminal keep their own palettes. Dynamic colour needs Android 12; below it
    // the default palette is used.
    val (colorScheme, seededAccents) = remember(themeMode, resolvedDark, themeColor, seed) {
        when {
            themeMode == ThemeMode.HIGH_CONTRAST_DARK -> HighContrastDarkScheme to HighContrastDarkAccents
            themeMode == ThemeMode.HIGH_CONTRAST_LIGHT -> HighContrastLightScheme to HighContrastLightAccents
            isMatrix -> MatrixColorScheme to MatrixAccents
            isTerminal -> TerminalColorScheme to TerminalAccents
            themeColor == ThemeColor.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val dyn = if (resolvedDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                dyn to dynamicAccents(dyn)
            }
            seed != null -> seededScheme(baseScheme, seed, resolvedDark)
            else -> baseScheme to DefaultAccents
        }
    }

    // Matrix and Terminal themes use monospace font to reinforce the terminal aesthetic.
    val effectiveFont = if ((isMatrix || isTerminal) && fontChoice == FontChoice.OPEN_SANS) FontChoice.MONOSPACE else fontChoice

    val typography = remember(effectiveFont, customFontPath) {
        typographyForFont(effectiveFont, customFontPath)
    }

    val highContrast = themeMode == ThemeMode.HIGH_CONTRAST_DARK || themeMode == ThemeMode.HIGH_CONTRAST_LIGHT
    CompositionLocalProvider(LocalAccentColors provides seededAccents, LocalHighContrast provides highContrast) {
        MaterialTheme(
            colorScheme = if (fullStrengthText) colorScheme.copy(
                onSurfaceVariant = colorScheme.onSurface,
                outline = colorScheme.onSurface,
            ) else colorScheme,
            typography = typography,
            shapes = HexShapes,
            content = content
        )
    }
}
