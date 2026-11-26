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

import android.media.MediaPlayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.boxlabs.hexdroid.R
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * For The Cait Cait, who tested Heydrun: tap her name on the About screen and a blue rose blooms
 * while a purple butterfly flutters across, petals drift down, and a flowery chime plays. With
 * Remove animations on, the rose and butterfly simply appear, still.
 */

private val RoseBlues = listOf(Color(0xFF93C5FD), Color(0xFF60A5FA), Color(0xFF3B82F6), Color(0xFF1D4ED8))
private val PetalEdge = Color(0xFFC4B5FD)
private val WingPurple = Color(0xFF8B5CF6)
private val WingLilac = Color(0xFFC084FC)
private val WingBlue = Color(0xFF60A5FA)
private val Leaf = Color(0xFF34D399)

@Composable
internal fun BloomEasterEgg(trigger: Int, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val reduceMotion = rememberReduceMotion()
    val said = stringResource(R.string.about_bloom_said)
    val progress = remember(trigger) { Animatable(0f) }
    LaunchedEffect(trigger) {
        // Said, for those who can't see it.
        view.announceForAccessibility(said)
        runCatching {
            MediaPlayer.create(ctx, R.raw.snd_bloom)?.apply {
                setOnCompletionListener { it.release() }
                start()
            }
        }
        if (reduceMotion) {
            progress.snapTo(0.55f)
            delay(3_000)
        } else {
            progress.animateTo(1f, tween(4_500, easing = LinearEasing))
        }
        onDone()
    }
    val t = progress.value
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        // Fades in, holds, fades out.
        val fade = when {
            reduceMotion -> 1f
            t < 0.08f -> t / 0.08f
            t > 0.85f -> (1f - t) / 0.15f
            else -> 1f
        }.coerceIn(0f, 1f)
        drawPetalsFalling(t, fade)
        drawRose(if (reduceMotion) 1f else min(1f, t / 0.45f), t, fade)
        drawButterfly(if (reduceMotion) 0.62f else t, if (reduceMotion) 0f else t, fade)
    }
}

/** A blue rose: a stem and leaves, then layers of petals opening from the outside in. */
private fun DrawScope.drawRose(open: Float, t: Float, fade: Float) {
    val eased = 1f - (1f - open) * (1f - open)
    val center = Offset(size.width / 2f, size.height * 0.42f)
    val r = min(size.width, size.height) * 0.20f
    // Stem and two leaves.
    drawLine(Leaf.copy(alpha = fade), center, Offset(center.x, center.y + r * 2.6f), strokeWidth = r * 0.09f, cap = StrokeCap.Round)
    for (side in listOf(-1f, 1f)) {
        withTransform({ rotate(side * 40f, Offset(center.x, center.y + r * 1.7f)) }) {
            drawOval(Leaf.copy(alpha = fade * 0.9f), topLeft = Offset(center.x - r * 0.16f + side * r * 0.35f, center.y + r * 1.3f), size = Size(r * 0.32f, r * 0.75f) * eased)
        }
    }
    // Petals, outer layer first; each layer smaller, deeper blue, turned a little.
    val layers = listOf(6, 5, 5, 4)
    for ((k, n) in layers.withIndex()) {
        val lr = r * (1f - k * 0.21f) * eased
        val color = RoseBlues[k].copy(alpha = fade)
        for (i in 0 until n) {
            val angle = i * 360f / n + k * 23f + t * 25f
            rotate(angle, center) {
                val topLeft = Offset(center.x - lr * 0.38f, center.y - lr)
                drawOval(color, topLeft = topLeft, size = Size(lr * 0.76f, lr))
                drawOval(PetalEdge.copy(alpha = fade * 0.7f), topLeft = topLeft, size = Size(lr * 0.76f, lr), style = Stroke(width = lr * 0.035f))
            }
        }
    }
    // The heart of the rose.
    drawCircle(RoseBlues[3].copy(alpha = fade), radius = r * 0.16f * eased, center = center)
    drawCircle(PetalEdge.copy(alpha = fade), radius = r * 0.16f * eased, center = center, style = Stroke(width = r * 0.03f))
}

/** A purple and blue butterfly, flapping as it loops across the screen. */
private fun DrawScope.drawButterfly(p: Float, flapT: Float, fade: Float) {
    val x = size.width * (-0.1f + 1.2f * p)
    val y = size.height * (0.78f - 0.55f * p) + sin(p * 4f * PI.toFloat()) * size.height * 0.06f
    val s = min(size.width, size.height) * 0.07f
    val flap = 0.25f + 0.75f * abs(cos(flapT * 26f * PI.toFloat()))
    withTransform({
        translate(x, y)
        rotate(-25f + sin(p * 6f) * 10f, Offset.Zero)
        scale(flap, 1f, Offset.Zero)
    }) {
        for (side in listOf(-1f, 1f)) {
            // Upper wings purple, edged lilac; lower wings blue.
            val upper = Offset(if (side < 0) -s * 1.15f else s * 0.05f, -s * 0.95f)
            drawOval(WingPurple.copy(alpha = fade), topLeft = upper, size = Size(s * 1.1f, s))
            drawOval(WingLilac.copy(alpha = fade), topLeft = upper, size = Size(s * 1.1f, s), style = Stroke(width = s * 0.08f))
            drawCircle(WingLilac.copy(alpha = fade), radius = s * 0.14f, center = Offset(side * s * 0.55f, -s * 0.5f))
            val lower = Offset(if (side < 0) -s * 0.85f else s * 0.05f, s * 0.05f)
            drawOval(WingBlue.copy(alpha = fade), topLeft = lower, size = Size(s * 0.8f, s * 0.75f))
        }
        drawLine(Color(0xFF312E81).copy(alpha = fade), Offset(0f, -s * 0.8f), Offset(0f, s * 0.75f), strokeWidth = s * 0.14f, cap = StrokeCap.Round)
        // Antennae.
        drawLine(Color(0xFF312E81).copy(alpha = fade), Offset(0f, -s * 0.8f), Offset(-s * 0.3f, -s * 1.25f), strokeWidth = s * 0.05f)
        drawLine(Color(0xFF312E81).copy(alpha = fade), Offset(0f, -s * 0.8f), Offset(s * 0.3f, -s * 1.25f), strokeWidth = s * 0.05f)
    }
}

/** Petals and sparkles drifting down, blue and purple. */
private fun DrawScope.drawPetalsFalling(t: Float, fade: Float) {
    val colors = listOf(RoseBlues[1], WingPurple, RoseBlues[0], WingLilac)
    for (i in 0 until 16) {
        val seedA = ((i * 73) % 100) / 100f
        val seedB = ((i * 37 + 11) % 100) / 100f
        val y = ((seedA + t * 0.9f) % 1f) * size.height
        val x = seedB * size.width + sin(t * 7f + i) * size.width * 0.04f
        val petal = min(size.width, size.height) * (0.018f + seedA * 0.014f)
        rotate(t * 360f * (if (i % 2 == 0) 1f else -1f) + i * 30f, Offset(x, y)) {
            drawOval(colors[i % colors.size].copy(alpha = fade * 0.85f), topLeft = Offset(x - petal / 2f, y - petal), size = Size(petal, petal * 2f))
        }
    }
}
