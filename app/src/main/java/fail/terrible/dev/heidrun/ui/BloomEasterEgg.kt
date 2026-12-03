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

import android.media.MediaPlayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import fail.terrible.dev.heidrun.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import fail.terrible.dev.heidrun.ui.kit.LocalFeedback

/*
 * For The Cait Cait, who tested Heidrun: tap her name five times on the About screen for a little
 * show, about seven seconds long, with a flowery chime.
 *
 *  1. A stem grows from the bottom of the screen and its leaves unfurl; a rosy glow gathers.
 *  2. A red rose opens layer by layer, each a little past open and back, around a spiral heart,
 *     and purple and pink flowers pop open around it one after another. Everything sways.
 *  3. A blue morpho flutters in, circles the rose, lands on it and slowly opens and closes its
 *     wings, then flies off.
 *  4. Sparkles twinkle and red, pink and purple petals drift down, swaying; then it all fades.
 *
 * It plays in full even with Remove animations on: it's only ever started on purpose, five taps,
 * to be watched. It runs on the frame clock for that reason, as the animation clock stands still
 * when animations are off.
 */

private const val SHOW_MS = 7_000

// A red rose: deep red outside, brighter towards the heart, edged darker.
private val RoseReds = listOf(Color(0xFF9F1239), Color(0xFFBE123C), Color(0xFFDC2626), Color(0xFFEF4444))
private val RoseEdge = Color(0xFF5B0A1A)
private val Leaf = Color(0xFF16A34A)
private val LeafVein = Color(0xFF14532D)
private val Glow = Color(0xFFFB7185)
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
    val said = stringResource(R.string.about_bloom_said)
    val feedback = LocalFeedback.current
    var t by remember(trigger) { mutableFloatStateOf(0f) }
    LaunchedEffect(trigger) {
        // Said, for those who can't see it.
        feedback(said)
        runCatching {
            MediaPlayer.create(ctx, R.raw.snd_bloom)?.apply {
                setOnCompletionListener { it.release() }
                start()
            }
        }
        val start = withFrameNanos { it }
        while (t < 1f) {
            val now = withFrameNanos { it }
            t = ((now - start) / 1_000_000f / SHOW_MS).coerceAtMost(1f)
        }
        onDone()
    }
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        val scene = Scene(t, t * SHOW_MS / 1000f, still = false)
        // A dark backdrop, so the flowers stand out from the screen behind.
        drawRect(Color.Black.copy(alpha = 0.75f * scene.fade))
        drawGlow(scene)
        drawPetalsFalling(scene)
        drawFlowers(scene)
        drawRose(scene)
        drawSparkles(scene)
        drawMorpho(scene)
    }
}

/** Where the show is: [t] from 0 to 1, [secs] in seconds for the gentle continuous motions. */
private class Scene(val t: Float, val secs: Float, val still: Boolean) {
    /** Fades in, holds, fades out. */
    val fade: Float = when {
        still -> 1f
        t < 0.04f -> t / 0.04f
        t > 0.9f -> (1f - t) / 0.1f
        else -> 1f
    }.coerceIn(0f, 1f)

    /** How far [from]..[to] has got, 0 to 1. */
    fun stage(from: Float, to: Float): Float = if (still) 1f else ((t - from) / (to - from)).coerceIn(0f, 1f)

    /** A slow sway of [degrees] either way, out of step by [phase]. */
    fun sway(degrees: Float, phase: Float = 0f): Float = if (still) 0f else sin(secs * 2f * PI.toFloat() * 0.45f + phase) * degrees
}

private fun easeOut(x: Float): Float { val c = 1f - x.coerceIn(0f, 1f); return 1f - c * c * c }

/** Opens a little past full and settles back, like a petal unfurling. */
private fun overshoot(x: Float): Float {
    val c = x.coerceIn(0f, 1f) - 1f
    return 1f + 2.70158f * c * c * c + 1.70158f * c * c
}

private fun DrawScope.roseCenter() = Offset(size.width / 2f, size.height * 0.42f)
private fun DrawScope.roseRadius() = min(size.width, size.height) * 0.17f

/** A soft rosy glow gathering behind the rose, gently breathing. */
private fun DrawScope.drawGlow(s: Scene) {
    val g = easeOut(s.stage(0.08f, 0.35f))
    if (g <= 0f) return
    val r = roseRadius() * (2.4f + if (s.still) 0f else sin(s.secs * 3f) * 0.15f)
    drawCircle(
        Brush.radialGradient(listOf(Glow.copy(alpha = 0.45f * g * s.fade), Color.Transparent), center = roseCenter(), radius = r),
        radius = r, center = roseCenter(),
    )
}

/** The red rose: its stem grows, leaves unfurl, then the petals open from the outside in. */
private fun DrawScope.drawRose(s: Scene) {
    val center = roseCenter()
    val r = roseRadius()
    val base = Offset(center.x, size.height * 0.98f)
    val grow = easeOut(s.stage(0f, 0.16f))
    if (grow <= 0f) return
    withTransform({ rotate(s.sway(2.5f), base) }) {
        // The stem, growing upward.
        val top = Offset(center.x, base.y + (center.y - base.y) * grow)
        drawLine(Leaf.copy(alpha = s.fade), base, top, strokeWidth = r * 0.1f, cap = StrokeCap.Round)
        // Two leaves unfurling from it.
        val leafOpen = easeOut(s.stage(0.1f, 0.24f))
        for ((i, side) in listOf(-1f, 1f).withIndex()) {
            if (leafOpen <= 0f) break
            val at = Offset(center.x, center.y + r * (1.9f + i * 0.9f))
            withTransform({ rotate(side * (20f + 35f * leafOpen) + s.sway(4f, i.toFloat()), at) }) {
                val leaf = Size(r * 0.48f, r * 1.0f) * leafOpen
                val tl = Offset(at.x - leaf.width / 2f, at.y - leaf.height)
                drawOval(Leaf.copy(alpha = s.fade), topLeft = tl, size = leaf)
                drawLine(LeafVein.copy(alpha = s.fade), at, Offset(at.x, at.y - leaf.height), strokeWidth = r * 0.03f)
            }
        }
        // The petals, outer layer first; each opens a little past full and settles.
        val layers = listOf(7, 6, 5)
        for ((k, n) in layers.withIndex()) {
            val open = overshoot(s.stage(0.18f + k * 0.07f, 0.36f + k * 0.07f))
            val lr = r * (1f - k * 0.24f) * open
            if (lr <= 0f) continue
            for (i in 0 until n) {
                val angle = i * 360f / n + k * 26f + s.sway(3f, k.toFloat())
                rotate(angle, center) {
                    val tl = Offset(center.x - lr * 0.42f, center.y - lr)
                    val petal = Size(lr * 0.84f, lr * 1.02f)
                    drawOval(RoseReds[k].copy(alpha = s.fade), topLeft = tl, size = petal)
                    drawOval(RoseEdge.copy(alpha = s.fade * 0.8f), topLeft = tl, size = petal, style = Stroke(width = lr * 0.035f))
                }
            }
        }
        // The bud before it opens, then the spiral heart.
        val bud = easeOut(s.stage(0.12f, 0.2f)) * (1f - s.stage(0.2f, 0.3f))
        if (bud > 0f) drawCircle(RoseReds[1].copy(alpha = s.fade), radius = r * 0.35f * bud, center = center)
        val heart = r * 0.32f * overshoot(s.stage(0.38f, 0.5f))
        if (heart > 0f) {
            drawCircle(RoseReds[3].copy(alpha = s.fade), radius = heart, center = center)
            for (i in 0 until 3) {
                val rr = heart * (1f - i * 0.28f)
                drawArc(
                    RoseEdge.copy(alpha = s.fade), startAngle = 200f + i * 110f + s.sway(10f), sweepAngle = 230f, useCenter = false,
                    topLeft = Offset(center.x - rr, center.y - rr), size = Size(rr * 2f, rr * 2f),
                    style = Stroke(width = r * 0.04f, cap = StrokeCap.Round),
                )
            }
        }
    }
}

/** Purple and pink five-petal flowers around the rose, popping open one after another. */
private fun DrawScope.drawFlowers(s: Scene) {
    val spots = listOf(
        Triple(0.16f, 0.30f, true), Triple(0.84f, 0.27f, false), Triple(0.12f, 0.62f, false),
        Triple(0.88f, 0.60f, true), Triple(0.30f, 0.84f, true), Triple(0.70f, 0.86f, false),
        Triple(0.50f, 0.11f, false),
    )
    val unit = min(size.width, size.height)
    for ((i, spot) in spots.withIndex()) {
        val (fx, fy, purple) = spot
        val pop = overshoot(s.stage(0.28f + i * 0.045f, 0.42f + i * 0.045f))
        if (pop <= 0f) continue
        val c = Offset(size.width * fx, size.height * fy)
        val pr = unit * (0.055f + (i % 3) * 0.01f) * pop
        val petalColor = if (purple) Purple else Pink
        val light = if (purple) PurpleLight else PinkLight
        val turn = i * 15f + s.sway(8f, i * 0.9f)
        for (p in 0 until 5) {
            rotate(p * 72f + turn, c) {
                drawOval(petalColor.copy(alpha = s.fade), topLeft = Offset(c.x - pr * 0.45f, c.y - pr * 1.05f), size = Size(pr * 0.9f, pr * 1.05f))
                drawOval(light.copy(alpha = s.fade * 0.8f), topLeft = Offset(c.x - pr * 0.18f, c.y - pr * 0.8f), size = Size(pr * 0.36f, pr * 0.6f))
            }
        }
        drawCircle(Gold.copy(alpha = s.fade), radius = pr * 0.28f, center = c)
    }
}

/** Four-pointed sparkles around the scene, each twinkling in its own time. */
private fun DrawScope.drawSparkles(s: Scene) {
    val show = s.stage(0.3f, 0.4f)
    if (show <= 0f) return
    val unit = min(size.width, size.height)
    for (i in 0 until 14) {
        val x = (((i * 61 + 7) % 100) / 100f) * size.width
        val y = (((i * 43 + 19) % 100) / 100f) * size.height * 0.9f
        val twinkle = if (s.still) 0.8f else (sin(s.secs * 5f + i * 1.7f) + 1f) / 2f
        val r = unit * 0.022f * (0.5f + twinkle * 0.5f)
        val star = Path().apply {
            moveTo(x, y - r); lineTo(x + r * 0.25f, y - r * 0.25f); lineTo(x + r, y); lineTo(x + r * 0.25f, y + r * 0.25f)
            lineTo(x, y + r); lineTo(x - r * 0.25f, y + r * 0.25f); lineTo(x - r, y); lineTo(x - r * 0.25f, y - r * 0.25f); close()
        }
        drawPath(star, (if (i % 3 == 0) PurpleLight else if (i % 3 == 1) PinkLight else Color.White).copy(alpha = show * twinkle * s.fade))
    }
}

/** One wing pair of a blue morpho, drawn on the right; the left is its mirror image. */
private fun morphoWings(size: Float): Pair<Path, Path> {
    val s = size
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

/** Where the butterfly is, which way it leans, and how fast it flaps, through the show. */
private fun DrawScope.morphoPose(s: Scene): Triple<Offset, Float, Float>? {
    val c = roseCenter()
    val r = roseRadius()
    val perch = Offset(c.x, c.y - r * 0.95f)
    val orbit = r * 2.2f
    if (s.still) return Triple(perch, 0f, 1.2f)
    val t = s.t
    fun lerp(a: Offset, b: Offset, f: Float) = Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
    return when {
        t < 0.3f -> null
        // Flutters in from the bottom left to the start of its circle.
        t < 0.5f -> {
            val f = easeOut((t - 0.3f) / 0.2f)
            val from = Offset(-size.width * 0.1f, size.height * 0.95f)
            val to = Offset(c.x - orbit, c.y)
            val p = lerp(from, to, f)
            Triple(Offset(p.x, p.y + sin(f * 3f * PI.toFloat()) * r * 0.4f), 25f, 6f)
        }
        // Circles the rose once.
        t < 0.64f -> {
            val f = (t - 0.5f) / 0.14f
            val a = PI.toFloat() + f * 2f * PI.toFloat()
            Triple(Offset(c.x + cos(a) * orbit, c.y + sin(a) * orbit * 0.6f), -15f + cos(a) * 20f, 6f)
        }
        // Settles onto the top of the rose.
        t < 0.7f -> {
            val f = easeOut((t - 0.64f) / 0.06f)
            Triple(lerp(Offset(c.x - orbit, c.y), perch, f), 10f * (1f - f), 4f)
        }
        // Rests, slowly opening and closing its wings.
        t < 0.8f -> Triple(perch, 0f, 1.2f)
        // Flies off to the top right.
        else -> {
            val f = easeOut((t - 0.8f) / 0.14f)
            val to = Offset(size.width * 1.15f, -size.height * 0.1f)
            Triple(lerp(perch, to, f), -30f * f, 6f)
        }
    }
}

/** The blue morpho, flapping as it goes. */
private fun DrawScope.drawMorpho(s: Scene) {
    val (at, lean, flapsPerSec) = morphoPose(s) ?: return
    val size = min(this.size.width, this.size.height) * 0.08f
    val flap = if (s.still) 1f else 0.2f + 0.8f * abs(cos(s.secs * PI.toFloat() * flapsPerSec))
    val (fore, hind) = morphoWings(size)
    // Iridescent blue from the body out, to a black border.
    val sheen = Brush.radialGradient(
        colors = listOf(MorphoBright, MorphoBlue, MorphoDeep, MorphoBlack),
        center = Offset(0.25f * size, -0.15f * size),
        radius = 1.35f * size,
    )
    withTransform({
        translate(at.x, at.y)
        rotate(lean, Offset.Zero)
    }) {
        for (side in listOf(1f, -1f)) {
            withTransform({ scale(side * flap, 1f, Offset.Zero) }) {
                drawPath(hind, sheen, alpha = s.fade)
                drawPath(hind, MorphoBlack.copy(alpha = s.fade), style = Stroke(width = size * 0.09f))
                drawPath(fore, sheen, alpha = s.fade)
                drawPath(fore, MorphoBlack.copy(alpha = s.fade), style = Stroke(width = size * 0.11f))
                // White spots along the black edge near the wing tip.
                for ((sx, sy) in listOf(1.02f to -0.82f, 1.15f to -0.68f, 1.2f to -0.5f)) {
                    drawCircle(Color.White.copy(alpha = s.fade), radius = size * 0.045f, center = Offset(sx * size, sy * size))
                }
            }
        }
        val body = MorphoBlack.copy(alpha = s.fade)
        drawLine(body, Offset(0f, -0.55f * size), Offset(0f, 0.75f * size), strokeWidth = size * 0.16f, cap = StrokeCap.Round)
        drawLine(body, Offset(0f, -0.55f * size), Offset(-0.3f * size, -1.05f * size), strokeWidth = size * 0.05f)
        drawLine(body, Offset(0f, -0.55f * size), Offset(0.3f * size, -1.05f * size), strokeWidth = size * 0.05f)
    }
}

/** Petals drifting down, swaying side to side: red, pink and purple. */
private fun DrawScope.drawPetalsFalling(s: Scene) {
    val fall = s.stage(0.4f, 1f)
    if (fall <= 0f) return
    val colors = listOf(RoseReds[2], Pink, Purple, RoseReds[0], PinkLight)
    for (i in 0 until 18) {
        val seedA = ((i * 73) % 100) / 100f
        val seedB = ((i * 37 + 11) % 100) / 100f
        val y = ((seedA - 0.3f + fall * 1.1f) % 1.1f) * size.height
        if (y < 0f) continue
        val x = seedB * size.width + sin(s.secs * 2f + i) * size.width * 0.05f
        val petal = min(size.width, size.height) * (0.016f + seedA * 0.014f)
        rotate(sin(s.secs * 1.5f + i) * 60f + i * 30f, Offset(x, y)) {
            drawOval(colors[i % colors.size].copy(alpha = s.fade * 0.85f), topLeft = Offset(x - petal / 2f, y - petal), size = Size(petal, petal * 2f))
        }
    }
}
