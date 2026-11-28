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

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/**
 * True when the phone's Remove animations is on (animator duration scale 0), so movement and
 * fades can be left out.
 */
@Composable
internal fun rememberReduceMotion(): Boolean {
    val ctx = LocalContext.current
    return remember {
        runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
            .getOrDefault(false)
    }
}

/** Remove animations, as [rememberReduceMotion] found it, for anything that moves. */
internal val LocalReduceMotion = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Scrolls to [index]: animated, or straight there when [reduce] (Remove animations) is on. */
internal suspend fun androidx.compose.foundation.lazy.LazyListState.scrollToItemMotion(reduce: Boolean, index: Int) {
    if (reduce) scrollToItem(index) else animateScrollToItem(index)
}

/** Scrolls by [px]: animated, or straight there when [reduce] (Remove animations) is on. */
internal suspend fun androidx.compose.foundation.lazy.LazyListState.scrollByMotion(reduce: Boolean, px: Float) {
    if (reduce) scrollBy(px) else animateScrollBy(px)
}

/**
 * The height of a small tappable row (a reply quote, folded joins): Android's 48dp touch target,
 * or more with Larger touch targets.
 */
@Composable
internal fun smallRowHeight(): androidx.compose.ui.unit.Dp =
    androidx.compose.material3.LocalMinimumInteractiveComponentSize.current.coerceAtLeast(48.dp)

/**
 * Draws a thick frame of [color] round everything, for a moment, each time [events] fires: a
 * mention or private message seen without hearing it. With Remove animations on it shows and
 * goes without fading. Drawn over the content, so it never takes a touch.
 */
@Composable
internal fun Modifier.mentionFlash(events: Flow<Unit>, color: Color): Modifier {
    val alpha = remember { Animatable(0f) }
    val reduceMotion = LocalReduceMotion.current
    LaunchedEffect(events, reduceMotion) {
        events.collect {
            alpha.snapTo(1f)
            if (reduceMotion) {
                delay(900)
                alpha.snapTo(0f)
            } else {
                delay(300)
                alpha.animateTo(0f, tween(700))
            }
        }
    }
    return drawWithContent {
        drawContent()
        val a = alpha.value
        if (a > 0f) {
            val w = 10.dp.toPx()
            drawRect(
                color = color.copy(alpha = a),
                topLeft = Offset(w / 2, w / 2),
                size = Size(size.width - w, size.height - w),
                style = Stroke(width = w),
            )
        }
    }
}
