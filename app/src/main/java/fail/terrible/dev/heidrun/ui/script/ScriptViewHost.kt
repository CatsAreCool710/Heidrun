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

package fail.terrible.dev.heidrun.ui.script

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.script.ScriptView
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.tvInitialFocus

/** The text of the first heading in [v], depth first. */
private fun firstHeading(v: ScriptView): String? = when (v) {
    is ScriptView.Text -> v.text.takeIf { v.props.heading }
    is ScriptView.Column -> v.children.firstNotNullOfOrNull { firstHeading(it) }
    is ScriptView.Row -> v.children.firstNotNullOfOrNull { firstHeading(it) }
    is ScriptView.Stack -> v.children.firstNotNullOfOrNull { firstHeading(it) }
    is ScriptView.Ring -> v.children.firstNotNullOfOrNull { firstHeading(it) }
    is ScriptView.Surface -> v.child?.let { firstHeading(it) }
    else -> null
}

/**
 * Full-screen surface for a script's [ScriptView]: its own edge-to-edge window with an opaque
 * background and hidden system bars. Back or the corner ✕ closes it; taps go to [onAction];
 * [onScreenChanged] fires on rotation.
 */
@Composable
fun ScriptViewHost(
    view: ScriptView,
    onAction: (actionId: String, args: List<String>) -> Unit,
    onClose: () -> Unit,
    onScreenChanged: () -> Unit = {},
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow) {
            // Edge-to-edge + immersive: draw behind the bars and hide them for the life of the
            // screen. Everything is scoped to the dialog's own window, so the activity window's
            // inset handling is untouched and nothing needs restoring on close.
            dialogWindow?.let { w ->
                WindowCompat.setDecorFitsSystemWindows(w, false)
                val c = WindowInsetsControllerCompat(w, w.decorView)
                c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                c.hide(WindowInsetsCompat.Type.systemBars())
            }
            onDispose { }
        }

        // Rotation while mounted: tell the engine so layout-aware scripts re-render.
        val orientation = LocalConfiguration.current.orientation
        LaunchedEffect(orientation) {
            if (orientation == Configuration.ORIENTATION_LANDSCAPE ||
                orientation == Configuration.ORIENTATION_PORTRAIT
            ) onScreenChanged()
        }

        // The screen's name for the screen reader: the script's first heading, if it has one.
        val fallbackTitle = stringResource(R.string.script_screen_title)
        val title = remember(view) { firstHeading(view) } ?: fallbackTitle
        // The background is always dark, so the colours are too: on the light theme, script text
        // left at its default colour would otherwise be dark on dark.
        MaterialTheme(colorScheme = darkColorScheme(), typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        Surface(Modifier.fillMaxSize().semantics { paneTitle = title }, color = Color(0xFF0B0B14)) {
            // Close first for the screen reader, though it's drawn over the content.
            BoxWithConstraints(Modifier.fillMaxSize().semantics { isTraversalGroup = true }) {
                val viewportH = maxHeight
                Box(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    // Cap the table width and centre it: phones fill the screen, while tablets,
                    // TV, and landscape get a comfortable centred table instead of an
                    // edge-to-edge stretch. Min-height = viewport so fill/weight layouts can
                    // claim the whole screen; the scroll only engages when content is taller.
                    ScriptSurface(
                        view = view,
                        onAction = onAction,
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .heightIn(min = viewportH),
                    )
                }
                // Close floats over the content in the top-end corner. Kept inside the safe-draw
                // insets so a display cutout cannot swallow it. It is the one control every
                // script view must be able to hand back to the user, so it keeps a real
                // thumb-sized 48dp target, and on TV it takes initial focus so a D-pad user is
                // never stranded inside an unfocused screen.
                Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopEnd) {
                    Surface(
                        onClick = onClose,
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0x33FFFFFF),
                        modifier = Modifier
                            .semantics { traversalIndex = -1f }
                            .padding(6.dp)
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .tvInitialFocus()
                            .focusHighlight(RoundedCornerShape(14.dp)),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            val closeLabel = stringResource(R.string.close)
                            Text(
                                "✕",
                                color = Color.White,
                                fontWeight = FontWeight.Medium,
                                fontSize = 16.sp,
                                // Named, not read as a multiplication sign.
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    .clearAndSetSemantics { contentDescription = closeLabel },
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
