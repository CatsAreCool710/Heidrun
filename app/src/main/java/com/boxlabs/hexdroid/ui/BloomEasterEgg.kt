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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
 * For The Cait Cait, who tested Heydrun: tap her name five times on the About screen and a red
 * rose blooms among purple and pink flowers while a blue morpho butterfly flutters across, petals
 * drift down, and a flowery chime plays. With Remove animations on, they simply appear, still.
 */

// A red rose: deep red outside, brighter towards the heart, edged darker.
private val RoseReds = listOf(Color(0xFF9F1239), Color(0xFFBE123C), Color(0xFFDC2626), Color(0xFFEF4444))
private val RoseEdge = Color(0xFF5B0A1A)
private val Leaf = Color(0xFF16A34A)
private val LeafVein = Color(0xFF14532D)
// The purple and pink flowers: petal, lighter middle, and a golden centre.
private val Purple = Color(0xFFA855F7)
private val PurpleLight = Color(0xFFE9D5FF)
private val Pink = Color(0xFFF472B6)
private val PinkLight = Color(0xFFFBCFE8)
private val Gold = Color(0xFFFACC15)
// A blue morpho: metallic blue from the body out, darkening to a black border with white spots.
private val MorphoBright = Color(0xFF7DD3FC)
private val MorphoBlue = Color(0xFF2563EB)
private val MorphoDeep = Color(0xFF1E3A8A)
private val MorphoBlack = Color(0xFF070B18)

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
            progress.snapTo(0.6f)
            delay(3_000)
        } else {
            progress.animateTo(1f, tween(5_000, easing = LinearEasing))
        }
        onDone()
    }
    val t = progress.value
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        // Fades in, holds, fades out.
        val fade = when {
            reduceMotion -> 1f
            t < 0.06f -> t / 0.06f
            t > 0.86f -> (1f - t) / 0.14f
            else -> 1f
        }.coerceIn(0f, 1f)
        val open = if (reduceMotion) 1f else t
        drawPetalsFalling(t, fade)
        drawFlowers(open, fade)
        drawRose(min(1f, open / 0.4f), t, fade)
        drawMorpho(if (reduceMotion) 0.62f else t, if (reduceMotion) 0f else t, fade)
    }
}

private fun ease(x: Float): Float { val c = x.coerceIn(0f, 1f); return 1f - (1f - c) * (1f - c) }

/** A red rose on a stem with two leaves: outer petals open first, then the spiral heart. */
private fun DrawScope.drawRose(open: Float, t: Float, fade: Float) {
    val e = ease(open)
    val center = Offset(size.width / 2f, size.height * 0.40f)
    val r = min(size.width, size.height) * 0.17f
    // Stem and leaves.
    drawLine(Leaf.copy(alpha = fade), center, Offset(center.x, center.y + r * 3f), strokeWidth = r * 0.1f, cap = StrokeCap.Round)
    for (side in listOf(-1f, 1f)) {
        val base = Offset(center.x, center.y + r * (1.7f + (side + 1f) * 0.35f))
        withTransform({ rotate(side * 50f, base) }) {
            val leaf = Size(r * 0.45f, r * 0.95f) * e
            val tl = Offset(base.x - leaf.width / 2f, base.y - leaf.height)
            drawOval(Leaf.copy(alpha = fade), topLeft = tl, size = leaf)
            drawLine(LeafVein.copy(alpha = fade), Offset(base.x, base.y), Offset(base.x, base.y - leaf.height), strokeWidth = r * 0.03f)
        }
    }
    // Petals, outer layer first; each layer smaller, brighter red, turned a little.
    val layers = listOf(7, 6, 5)
    for ((k, n) in layers.withIndex()) {
        val lr = r * (1f - k * 0.24f) * ease(open * 1.3f - k * 0.15f)
        if (lr <= 0f) continue
        for (i in 0 until n) {
            val angle = i * 360f / n + k * 26f + t * 12f
            rotate(angle, center) {
                val tl = Offset(center.x - lr * 0.42f, center.y - lr)
                val petal = Size(lr * 0.84f, lr * 1.02f)
                drawOval(RoseReds[k].copy(alpha = fade), topLeft = tl, size = petal)
                drawOval(RoseEdge.copy(alpha = fade * 0.8f), topLeft = tl, size = petal, style = Stroke(width = lr * 0.035f))
            }
        }
    }
    // The heart: a tight spiral of curled petals.
    val heart = r * 0.32f * ease(open * 1.5f - 0.4f)
    if (heart > 0f) {
        drawCircle(RoseReds[3].copy(alpha = fade), radius = heart, center = center)
        for (i in 0 until 3) {
            val rr = heart * (1f - i * 0.28f)
            drawArc(
                RoseEdge.copy(alpha = fade), startAngle = 200f + i * 110f + t * 40f, sweepAngle = 230f, useCenter = false,
                topLeft = Offset(center.x - rr, center.y - rr), size = Size(rr * 2f, rr * 2f), style = Stroke(width = r * 0.04f, cap = StrokeCap.Round),
            )
        }
    }
}

/** Purple and pink five-petal flowers around the rose, opening one after another. */
private fun DrawScope.drawFlowers(open: Float, fade: Float) {
    val spots = listOf(
        Triple(0.16f, 0.30f, true), Triple(0.84f, 0.27f, false), Triple(0.12f, 0.62f, false),
        Triple(0.88f, 0.60f, true), Triple(0.30f, 0.82f, true), Triple(0.72f, 0.84f, false),
        Triple(0.50f, 0.12f, false),
    )
    val unit = min(size.width, size.height)
    for ((i, spot) in spots.withIndex()) {
        val (fx, fy, purple) = spot
        val grow = ease((open - 0.15f - i * 0.06f) / 0.3f)
        if (grow <= 0f) continue
        val c = Offset(size.width * fx, size.height * fy)
        val pr = unit * (0.055f + (i % 3) * 0.01f) * grow
        val petalColor = if (purple) Purple else Pink
        val light = if (purple) PurpleLight else PinkLight
        for (p in 0 until 5) {
            rotate(p * 72f + i * 15f, c) {
                drawOval(petalColor.copy(alpha = fade), topLeft = Offset(c.x - pr * 0.45f, c.y - pr * 1.05f), size = Size(pr * 0.9f, pr * 1.05f))
                drawOval(light.copy(alpha = fade * 0.8f), topLeft = Offset(c.x - pr * 0.18f, c.y - pr * 0.8f), size = Size(pr * 0.36f, pr * 0.6f))
            }
        }
        drawCircle(Gold.copy(alpha = fade), radius = pr * 0.28f, center = c)
    }
}

/** One wing pair of a blue morpho, drawn on the right; the left is its mirror image. */
private fun morphoWings(s: Float): Pair<Path, Path> {
    val fore = Path().apply {
        moveTo(0f, -0.1f * s)
        cubicTo(0.35f * s, -1.15f * s, 1.3f * s, -1.15f * s, 1.28f * s, -0.6f * s)
        cubicTo(1.25f * s, -0.2f * s, 0.65f * s, 0.05f * s, 0f, 0.05f * s)
        close()
    }
    val hind = Path().apply {
        moveTo(0f, 0.05f * s)
        cubicTo(0.95f * s, 0f, 1.15f * s, 0.6f * s, 0.85f * s, 0.95f * s)
        cubicTo(0.6f * s, 1.2f * s, 0.15f * s, 0.95f * s, 0f, 0.6f * s)
        close()
    }
    return fore to hind
}

/** A blue morpho butterfly, flapping as it loops across the screen. */
private fun DrawScope.drawMorpho(p: Float, flapT: Float, fade: Float) {
    val x = size.width * (-0.12f + 1.24f * p)
    val y = size.height * (0.80f - 0.58f * p) + sin(p * 4f * PI.toFloat()) * size.height * 0.06f
    val s = min(size.width, size.height) * 0.085f
    val flap = 0.2f + 0.8f * abs(cos(flapT * 24f * PI.toFloat()))
    val (fore, hind) = morphoWings(s)
    // Iridescent blue from the body out, to a black border.
    val sheen = Brush.radialGradient(
        colors = listOf(MorphoBright, MorphoBlue, MorphoDeep, MorphoBlack),
        center = Offset(0.25f * s, -0.15f * s),
        radius = 1.35f * s,
    )
    withTransform({
        translate(x, y)
        rotate(-20f + sin(p * 6f) * 10f, Offset.Zero)
    }) {
        for (side in listOf(1f, -1f)) {
            withTransform({ scale(side * flap, 1f, Offset.Zero) }) {
                drawPath(hind, sheen, alpha = fade)
                drawPath(hind, MorphoBlack.copy(alpha = fade), style = Stroke(width = s * 0.09f))
                drawPath(fore, sheen, alpha = fade)
                drawPath(fore, MorphoBlack.copy(alpha = fade), style = Stroke(width = s * 0.11f))
                // White spots along the black edge near the wing tip.
                for ((sx, sy) in listOf(1.02f to -0.82f, 1.15f to -0.68f, 1.2f to -0.5f)) {
                    drawCircle(Color.White.copy(alpha = fade), radius = s * 0.045f, center = Offset(sx * s, sy * s))
                }
            }
        }
        val body = MorphoBlack.copy(alpha = fade)
        drawLine(body, Offset(0f, -0.55f * s), Offset(0f, 0.75f * s), strokeWidth = s * 0.16f, cap = StrokeCap.Round)
        drawLine(body, Offset(0f, -0.55f * s), Offset(-0.3f * s, -1.05f * s), strokeWidth = s * 0.05f)
        drawLine(body, Offset(0f, -0.55f * s), Offset(0.3f * s, -1.05f * s), strokeWidth = s * 0.05f)
    }
}

/** Petals drifting down: red, pink and purple. */
private fun DrawScope.drawPetalsFalling(t: Float, fade: Float) {
    val colors = listOf(RoseReds[2], Pink, Purple, RoseReds[0], PinkLight)
    for (i in 0 until 18) {
        val seedA = ((i * 73) % 100) / 100f
        val seedB = ((i * 37 + 11) % 100) / 100f
        val y = ((seedA + t * 0.9f) % 1f) * size.height
        val x = seedB * size.width + sin(t * 7f + i) * size.width * 0.04f
        val petal = min(size.width, size.height) * (0.016f + seedA * 0.014f)
        rotate(t * 360f * (if (i % 2 == 0) 1f else -1f) + i * 30f, Offset(x, y)) {
            drawOval(colors[i % colors.size].copy(alpha = fade * 0.85f), topLeft = Offset(x - petal / 2f, y - petal), size = Size(petal, petal * 2f))
        }
    }
}
