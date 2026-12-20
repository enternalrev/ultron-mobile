package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.data.CompanionSpec
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/** Moods that drive the companion's body language and face. */
object CompanionMood {
    const val IDLE = "IDLE"
    const val LISTENING = "LISTENING"
    const val THINKING = "THINKING"
    const val SPEAKING = "SPEAKING"
    const val EXCITED = "EXCITED"
    const val ERROR = "ERROR"
}

private val INK = Color(0xFF15171D)
private val FLAME_OUTER = Color(0xFFE3350D)
private val FLAME_INNER = Color(0xFFFFD34D)
private val TONGUE = Color(0xFFE26A7A)

/**
 * Draws a companion entirely on a Compose Canvas in a 100x100 unit space.
 * The animation clock is read inside the draw lambda so only the draw phase
 * is invalidated each frame; reduced motion freezes the clock.
 */
@Composable
fun CompanionArt(
    spec: CompanionSpec,
    mood: String,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    hopTrigger: Int = 0,
    waveTrigger: Int = 0,
) {
    val phase = remember { mutableFloatStateOf(0f) }
    val hop = remember { Animatable(0f) }
    val wave = remember { Animatable(0f) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            phase.floatValue = 0.7f
            return@LaunchedEffect
        }
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) phase.floatValue += (now - last) / 1_000_000_000f
                last = now
            }
        }
    }

    LaunchedEffect(hopTrigger) {
        if (hopTrigger > 0) {
            hop.snapTo(1f)
            hop.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow),
            )
        }
    }

    LaunchedEffect(waveTrigger) {
        if (waveTrigger > 0) {
            wave.snapTo(1f)
            wave.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 900),
            )
        }
    }

    Canvas(modifier = modifier) {
        val t = phase.floatValue
        val s = size.minDimension / 100f
        val ox = (size.width - 100f * s) / 2f
        val oy = (size.height - 100f * s) / 2f

        val m = mood.uppercase()
        val animated = !reducedMotion
        // Vertical bob / hop in unit space (negative = up).
        val bob: Float = when (m) {
            CompanionMood.LISTENING -> if (animated) -1.2f + sin(t * 5f) * 0.8f else 0f
            CompanionMood.THINKING -> if (animated) -1.8f + sin(t * 4f) * 1.4f else 0f
            CompanionMood.SPEAKING -> if (animated) -abs(sin(t * 8.5f)) * 3.2f else -1f
            CompanionMood.EXCITED -> if (animated) -abs(sin(t * 10f)) * 5f else -2f
            CompanionMood.ERROR -> 2.4f
            else -> if (animated) sin(t * 2.3f) * 1.4f else 0f
        } - hop.value * 9f

        // Body lean in degrees.
        val tilt: Float = when (m) {
            CompanionMood.LISTENING -> if (animated) sin(t * 2.6f) * 4f else 3f
            CompanionMood.THINKING -> if (animated) sin(t * 1.9f) * 3f else -2f
            CompanionMood.SPEAKING -> if (animated) sin(t * 6f) * 2.2f else 0f
            CompanionMood.EXCITED -> if (animated) sin(t * 8f) * 5f else 0f
            CompanionMood.ERROR -> -4f
            else -> 0f
        }

        // Blink roughly every 3.6 seconds.
        val blinkPhase = if (reducedMotion) 0f else (t % 3.6f)
        val blink = when {
            m == CompanionMood.ERROR -> 0.8f
            blinkPhase > 3.42f -> sin(((blinkPhase - 3.42f) / 0.18f).coerceIn(0f, 1f) * PI).toFloat()
            else -> 0f
        }

        // Eye direction and mouth openness.
        val lookX = when (m) {
            CompanionMood.THINKING -> 0.6f
            CompanionMood.LISTENING -> if (animated) sin(t * 1.7f) * 0.8f else 0f
            CompanionMood.ERROR -> -0.3f
            else -> if (animated) sin(t * 0.8f) * 0.35f else 0f
        }
        val lookY = when (m) {
            CompanionMood.THINKING -> -0.7f
            CompanionMood.ERROR -> 0.6f
            else -> 0f
        }
        val mouthOpen = when (m) {
            CompanionMood.SPEAKING -> 0.45f + 0.45f * abs(sin(t * 11f))
            CompanionMood.EXCITED -> 0.8f
            CompanionMood.THINKING -> if (animated) 0.12f + 0.08f * sin(t * 3f) else 0.1f
            else -> 0f
        }

        val waveAmt = if (reducedMotion) 0f else wave.value

        translate(left = ox, top = oy) {
            scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
                rotate(degrees = tilt, pivot = Offset(50f, 62f)) {
                    translate(left = 0f, top = bob) {
                        when (spec.id) {
                            "charmander" -> drawCharmander(t, m, blink, lookX, lookY, mouthOpen, animated, waveAmt)
                            "bulbasaur" -> drawBulbasaur(t, blink, lookX, lookY, mouthOpen, animated)
                            "squirtle" -> drawSquirtle(t, blink, lookX, lookY, mouthOpen, animated)
                            "eevee" -> drawEevee(t, blink, lookX, lookY, mouthOpen, animated)
                            "jigglypuff" -> drawJigglypuff(t, blink, lookX, lookY, mouthOpen, animated)
                            "snorlax" -> drawSnorlax(t, m, blink, lookX, lookY, mouthOpen, animated)
                            "gengar" -> drawGengar(t, blink, lookX, lookY, mouthOpen, animated)
                            "psyduck" -> drawPsyduck(t, m, blink, lookX, lookY, mouthOpen, animated)
                            "charizard" -> drawCharizard(t, m, blink, lookX, lookY, mouthOpen, animated, waveAmt)
                            else -> drawPikachu(t, m, blink, lookX, lookY, mouthOpen, animated, waveAmt)
                        }
                    }
                }
            }
        }
    }
}

// ── Primitive helpers (all in 100x100 unit space) ───────────────────────────

private fun DrawScope.dot(x: Float, y: Float, r: Float, c: Color) = drawCircle(c, r, Offset(x, y))

private fun DrawScope.oval(x: Float, y: Float, rx: Float, ry: Float, c: Color, alpha: Float = 1f) =
    drawOval(c, Offset(x - rx, y - ry), Size(rx * 2f, ry * 2f), alpha = alpha)

private fun DrawScope.ovalStroke(x: Float, y: Float, rx: Float, ry: Float, c: Color, w: Float = 1.6f) =
    drawOval(c, Offset(x - rx, y - ry), Size(rx * 2f, ry * 2f), style = Stroke(w))

private fun DrawScope.rrect(x: Float, y: Float, w: Float, h: Float, rad: Float, c: Color) =
    drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(rad, rad))

private fun DrawScope.ln(x1: Float, y1: Float, x2: Float, y2: Float, c: Color, w: Float = 1.6f) =
    drawLine(c, Offset(x1, y1), Offset(x2, y2), w, StrokeCap.Round)

private fun DrawScope.poly(vararg pts: Float, fill: Color, stroke: Color = INK, sw: Float = 1.6f) {
    val p = Path()
    var i = 0
    while (i + 1 < pts.size) {
        if (i == 0) p.moveTo(pts[i], pts[i + 1]) else p.lineTo(pts[i], pts[i + 1])
        i += 2
    }
    p.close()
    drawPath(p, fill)
    drawPath(p, stroke, style = Stroke(sw, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
}

private fun DrawScope.blob(
    moveX: Float,
    moveY: Float,
    cx1: Float,
    cy1: Float,
    x: Float,
    y: Float,
    fill: Color?,
    stroke: Color,
    sw: Float = 1.6f,
) {
    val p = Path().apply {
        moveTo(moveX, moveY)
        quadraticBezierTo(cx1, cy1, x, y)
    }
    if (fill != null) drawPath(p, fill)
    drawPath(p, stroke, style = Stroke(sw, cap = StrokeCap.Round))
}

private fun DrawScope.eye(
    x: Float,
    y: Float,
    r: Float,
    blink: Float,
    lookX: Float,
    lookY: Float,
    color: Color = INK,
) {
    if (blink > 0.65f) {
        ln(x - r, y, x + r, y, color, r * 0.62f)
    } else {
        val open = (1f - blink).coerceIn(0.25f, 1f)
        drawOval(color, Offset(x - r, y - r * open), Size(r * 2f, r * 2f * open))
        dot(x + lookX * r * 0.35f - r * 0.2f, y - r * open * 0.45f + lookY * r * 0.25f, r * 0.34f, Color.White)
    }
}

private fun DrawScope.mouth(x: Float, y: Float, w: Float, open: Float, ink: Color = INK, smile: Boolean = true) {
    if (open > 0.15f) {
        val h = w * (0.45f + open * 0.55f)
        drawOval(ink, Offset(x - w * 0.5f, y - w * 0.28f), Size(w, h))
        drawOval(TONGUE, Offset(x - w * 0.24f, y + h * 0.02f), Size(w * 0.48f, h * 0.42f))
    } else if (smile) {
        blob(x - w * 0.5f, y, x, y + w * 0.42f, x + w * 0.5f, y, null, ink, 1.6f)
    } else {
        ln(x - w * 0.35f, y, x + w * 0.35f, y, ink, 1.6f)
    }
}

private fun DrawScope.flame(x: Float, y: Float, t: Float, animated: Boolean, scaleF: Float = 1f) {
    val flick = if (animated) 1f + 0.14f * sin(t * 14f) else 1f
    oval(x, y - 3f * scaleF * flick, 5.5f * scaleF * flick, 8.5f * scaleF * flick, FLAME_OUTER)
    oval(x, y - 2f * scaleF * flick, 3.4f * scaleF * flick, 5.6f * scaleF * flick, FLAME_INNER)
}

/** Jagged lightning bolt between two points with deterministic jitter. */
private fun DrawScope.bolt(x1: Float, y1: Float, x2: Float, y2: Float, seed: Float, color: Color, w: Float = 1.6f) {
    val dx = x2 - x1
    val dy = y2 - y1
    val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
    val ux = -dy / len
    val uy = dx / len
    var px = x1
    var py = y1
    val segs = 4
    for (i in 1..segs) {
        val f = i / segs.toFloat()
        val amp = if (i == segs) 0f else (if (i % 2 == 0) 1f else -1f) * (4.2f + 2.2f * sin(seed + i * 1.7f))
        val qx = x1 + dx * f + ux * amp
        val qy = y1 + dy * f + uy * amp
        ln(px, py, qx, qy, color, w)
        px = qx
        py = qy
    }
}

/** A little animated arm ending in a paw/hand. */
private fun DrawScope.limb(x1: Float, y1: Float, x2: Float, y2: Float, color: Color, w: Float = 5.2f) {
    ln(x1, y1, x2, y2, INK, w + 2.2f)
    ln(x1, y1, x2, y2, color, w)
    dot(x2, y2, w * 0.74f, INK)
    dot(x2, y2, w * 0.56f, color)
}

private fun DrawScope.claw(hand: Offset, dir: Float) {
    for (k in -1..1) {
        ln(hand.x + dir * 2f, hand.y + k * 1.8f, hand.x + dir * 6.5f, hand.y + k * 2.8f, Color(0xFFFFF3E0), 1.2f)
    }
}

// ── Pikachu ──────────────────────────────────────────────────────────────────

private fun DrawScope.drawPikachu(
    t: Float, mood: String, blink: Float, lx: Float, ly: Float, open: Float, animated: Boolean, wave: Float,
) {
    val p = Color(0xFFF7D02C)
    val light = Color(0xFFFFEE8A)
    val red = Color(0xFFE3350D)
    val spark = Color(0xFFFFF176)
    val wag = if (animated) sin(t * 5f) * 2f else 0f
    val excited = mood == CompanionMood.EXCITED || mood == CompanionMood.SPEAKING
    val charged = excited || mood == CompanionMood.LISTENING || mood == CompanionMood.THINKING || wave > 0.05f

    // Thunder arcs crackling around the body while charged.
    if (charged && animated) {
        val flick = 0.55f + 0.45f * abs(sin(t * 17f))
        val a = (flick * (if (excited) 1f else 0.72f)).coerceIn(0f, 1f)
        bolt(28f, 54f, 6f, 40f + sin(t * 23f) * 3f, t * 9f, spark.copy(alpha = a), 1.9f)
        bolt(28f, 56f, 8f, 68f + sin(t * 19f) * 3f, t * 11f + 2f, spark.copy(alpha = a), 1.6f)
        bolt(72f, 54f, 94f, 40f + sin(t * 21f) * 3f, t * 13f + 1f, spark.copy(alpha = a), 1.9f)
        bolt(72f, 56f, 92f, 68f + sin(t * 17f) * 3f, t * 15f + 3f, spark.copy(alpha = a), 1.6f)
        bolt(50f, 27f, 45f + sin(t * 25f) * 4f, 5f, t * 19f, spark.copy(alpha = a * 0.9f), 1.5f)
        for (i in 0..3) {
            val ang = t * 8f + i * 1.57f
            dot(29f + kotlin.math.cos(ang) * (8f + 3f * sin(t * 14f + i)), 54f + sin(ang) * 7f, 1.25f, spark.copy(alpha = a))
            dot(71f + kotlin.math.cos(ang + 2f) * (8f + 3f * sin(t * 12f + i)), 54f + sin(ang + 2f) * 7f, 1.25f, spark.copy(alpha = a))
        }
    }

    // Lightning tail
    poly(
        68f, 62f, 80f, 50f + wag, 76f, 47f, 92f, 32f + wag, 80f, 35f,
        86f, 22f + wag, 66f, 44f, 73f, 46f, 64f, 56f,
        fill = p,
    )
    // Feet
    oval(37f, 87f, 9f, 5.5f, p)
    oval(63f, 87f, 9f, 5.5f, p)
    // Body
    oval(50f, 68f, 20f, 20f, p)
    oval(50f, 72f, 11f, 11f, light, alpha = 0.7f)
    // Arms: raised when excited/speaking/listening, right paw waves on tap.
    val swing = if (animated) sin(t * 7f) * 1.5f else 0f
    val raise = when {
        wave > 0.05f -> 1f
        mood == CompanionMood.EXCITED -> 0.92f
        mood == CompanionMood.SPEAKING -> 0.72f
        mood == CompanionMood.LISTENING -> 0.55f
        mood == CompanionMood.THINKING -> 0.28f
        else -> 0f
    }
    val waveSwing = if (animated) sin(t * 14f) * 4.5f * wave else 0f
    limb(36f, 64f, 35f - 8f * raise, 66f - 14f * raise + swing * (1f - raise), p, 5.2f)
    limb(64f, 64f, 65f + 8f * raise + waveSwing, 66f - 14f * raise - 4f * wave - swing * (1f - raise), p, 5.2f)
    // Ears
    val perk = if (mood == CompanionMood.LISTENING) 5f else 0f
    poly(33f, 33f, 20f - perk, 4f, 42f, 25f, fill = p)
    poly(23f - perk * 0.4f, 9f, 20f - perk, 4f, 28f - perk * 0.6f, 11f, fill = INK, stroke = INK, sw = 1f)
    poly(67f, 33f, 80f + perk, 4f, 58f, 25f, fill = p)
    poly(77f + perk * 0.4f, 9f, 80f + perk, 4f, 72f + perk * 0.6f, 11f, fill = INK, stroke = INK, sw = 1f)
    // Head
    oval(50f, 46f, 24f, 21f, p)
    // Cheeks
    dot(29f, 54f, 5.2f, red)
    dot(71f, 54f, 5.2f, red)
    // Eyes
    eye(40f, 45f, 4.2f, blink, lx, ly)
    eye(60f, 45f, 4.2f, blink, lx, ly)
    // Nose + mouth
    dot(50f, 50f, 1.3f, INK)
    mouth(50f, 54f, 8f, open)
}

// ── Charmander ───────────────────────────────────────────────────────────────

private fun DrawScope.drawCharmander(
    t: Float, mood: String, blink: Float, lx: Float, ly: Float, open: Float, animated: Boolean, wave: Float,
) {
    val p = Color(0xFFF08030)
    val light = Color(0xFFFFD2A6)
    val dark = Color(0xFFD9531E)
    val excited = mood == CompanionMood.EXCITED || mood == CompanionMood.SPEAKING

    // Tail + flame
    blob(64f, 76f, 88f, 78f, 80f, 56f, null, p, 7.5f)
    flame(80f, 49f, t, animated, scaleF = if (excited) 1.32f else 1f)
    // Feet
    oval(37f, 87f, 9f, 5.5f, p)
    oval(63f, 87f, 9f, 5.5f, p)
    // Body
    oval(50f, 68f, 17f, 19f, p)
    oval(50f, 72f, 10f, 13f, light)
    // Animated arms: swing at idle, lift when excited, right paw waves on tap.
    val swing = if (animated) sin(t * 6f) * 1.5f else 0f
    val raise = when {
        wave > 0.05f -> 1f
        excited -> 0.75f
        mood == CompanionMood.THINKING -> 0.3f
        else -> 0f
    }
    val waveSwing = if (animated) sin(t * 13f) * 3.5f * wave else 0f
    limb(33f, 62f, 30f - 5f * raise, 64f - 10f * raise + swing * (1f - raise), p, 5f)
    limb(67f, 62f, 70f + 5f * raise + waveSwing, 64f - 10f * raise - 2f * wave - swing * (1f - raise), p, 5f)
    // Head
    oval(50f, 42f, 22f, 19f, p)
    ovalStroke(50f, 42f, 22f, 19f, INK)
    // Eyes
    eye(40f, 40f, 4f, blink, lx, ly)
    eye(60f, 40f, 4f, blink, lx, ly)
    // Nostrils
    dot(47f, 46f, 1f, INK)
    dot(53f, 46f, 1f, INK)
    // Mouth
    mouth(50f, 51f, 11f, open, smile = false)
    if (open <= 0.15f) ln(45f, 51f, 55f, 51f, dark, 1.2f)
}

// ── Bulbasaur ────────────────────────────────────────────────────────────────

private fun DrawScope.drawBulbasaur(
    t: Float, blink: Float, lx: Float, ly: Float, open: Float, animated: Boolean,
) {
    val p = Color(0xFF78C850)
    val light = Color(0xFFC9F0B0)
    val dark = Color(0xFF3E7A2E)
    val bulb = Color(0xFF4E9A3C)
    val sway = if (animated) sin(t * 2.2f) * 1.2f else 0f

    // Bulb on back
    oval(54f + sway, 42f, 25f, 21f, bulb)
    ovalStroke(54f + sway, 42f, 25f, 21f, dark, 1.8f)
    oval(42f + sway, 36f, 6f, 4f, light, alpha = 0.55f)
    oval(64f + sway, 34f, 5f, 3.5f, light, alpha = 0.55f)
    oval(60f + sway, 50f, 6f, 4f, light, alpha = 0.45f)
    // Legs
    oval(31f, 82f, 9f, 7f, p)
    oval(44f, 86f, 8f, 5.5f, p)
    oval(58f, 86f, 8f, 5.5f, p)
    oval(70f, 82f, 9f, 7f, p)
    // Body
    oval(50f, 70f, 23f, 17f, p)
    // Ears
    poly(34f, 46f, 27f, 30f, 43f, 41f, fill = p)
    poly(66f, 46f, 73f, 30f, 57f, 41f, fill = p)
    // Head
    oval(50f, 56f, 21f, 16f, p)
    ovalStroke(50f, 56f, 21f, 16f, INK)
    // Spots
    oval(37f, 47f, 3.2f, 2f, dark, alpha = 0.5f)
    oval(64f, 48f, 3.2f, 2f, dark, alpha = 0.5f)
    // Eyes
    eye(40f, 55f, 4.4f, blink, lx, ly, color = Color(0xFF9E2A2B))
    eye(60f, 55f, 4.4f, blink, lx, ly, color = Color(0xFF9E2A2B))
    // Mouth
    mouth(50f, 64f, 10f, open)
}

// ── Squirtle ─────────────────────────────────────────────────────────────────

private fun DrawScope.drawSquirtle(
    t: Float, blink: Float, lx: Float, ly: Float, open: Float, animated: Boolean,
) {
    val p = Color(0xFF6890F0)
    val light = Color(0xFFC4DCFF)
    val cream = Color(0xFFF5E6C8)
    val shell = Color(0xFFB8862D)
    val shellDark = Color(0xFF8C6420)
    val wag = if (animated) sin(t * 4f) * 1.5f else 0f

    // Curled tail
    val tail = Path().apply {
        moveTo(70f, 74f)
        quadraticBezierTo(88f, 78f + wag, 83f, 62f)
        quadraticBezierTo(80f, 55f, 74f, 61f)
    }
    drawPath(tail, p, style = Stroke(5.5f, cap = StrokeCap.Round))
    // Feet
    oval(35f, 88f, 10f, 5.5f, p)
    oval(65f, 88f, 10f, 5.5f, p)
    // Shell
    oval(50f, 67f, 24f, 22f, shell)
    ovalStroke(50f, 67f, 24f, 22f, shellDark, 2.4f)
    ln(31f, 60f, 69f, 60f, shellDark, 1.6f)
    ln(28f, 72f, 72f, 72f, shellDark, 1.6f)
    // Belly / plastron
    oval(50f, 71f, 15f, 16f, cream)
    ovalStroke(50f, 71f, 15f, 16f, INK, 1.4f)
    ln(37f, 67f, 63f, 67f, INK.copy(alpha = 0.35f), 1.2f)
    ln(36f, 75f, 64f, 75f, INK.copy(alpha = 0.35f), 1.2f)
    // Arms
    oval(28f, 67f, 5.5f, 8f, p)
    oval(72f, 67f, 5.5f, 8f, p)
    // Head
    oval(50f, 42f, 21f, 19f, p)
    ovalStroke(50f, 42f, 21f, 19f, INK)
    // Eyes
    eye(41f, 40f, 5f, blink, lx, ly)
    eye(59f, 40f, 5f, blink, lx, ly)
    // Mouth
    mouth(50f, 51f, 10f, open)
    // Cheek highlight
    oval(34f, 34f, 5f, 2.5f, light, alpha = 0.6f)
}

// ── Eevee ────────────────────────────────────────────────────────────────────

private fun DrawScope.drawEevee(
    t: Float, blink: Float, lx: Float, ly: Float, open: Float, animated: Boolean,
) {
    val p = Color(0xFFC8A060)
    val light = Color(0xFFF5E6C8)
    val dark = Color(0xFF7A5630)
    val wag = if (animated) sin(t * 5f) * 3f else 0f

    // Bushy tail
    val tail = Path().apply {
        moveTo(66f, 76f)
        quadraticBezierTo(94f, 74f + wag, 88f, 46f + wag)
        quadraticBezierTo(84f, 30f + wag, 71f, 44f)
        quadraticBezierTo(64f, 58f, 66f, 76f)
        close()
    }
    drawPath(tail, p)
    drawPath(tail, INK, style = Stroke(1.6f, cap = StrokeCap.Round))
    oval(82f, 41f + wag, 8f, 8f, light)
    // Feet
    oval(37f, 87f, 9f, 5.5f, p)
    oval(63f, 87f, 9f, 5.5f, p)
    // Body
    oval(50f, 69f, 17f, 19f, p)
    // Fluffy collar
    val collar = listOf(33f to 57f, 40f to 62f, 50f to 64f, 60f to 62f, 67f to 57f)
    collar.forEach { (x, y) -> dot(x, y, 7f, light) }
    // Ears
    poly(35f, 31f, 23f, 4f, 44f, 26f, fill = p)
    poly(30f, 19f, 26f, 10f, 35f, 17f, fill = dark, stroke = dark, sw = 1f)
    poly(65f, 31f, 77f, 4f, 56f, 26f, fill = p)
    poly(70f, 19f, 74f, 10f, 65f, 17f, fill = dark, stroke = dark, sw = 1f)
    // Head
    oval(50f, 40f, 20f, 17f, p)
    ovalStroke(50f, 40f, 20f, 17f, INK)
    // Eyes
    eye(41f, 40f, 4.4f, blink, lx, ly, color = dark)
    eye(59f, 40f, 4.4f, blink, lx, ly, color = dark)
    // Nose + mouth
    oval(50f, 45f, 1.8f, 1.2f, INK)
    mouth(50f, 50f, 7f, open)
}

// ── Jigglypuff ───────────────────────────────────────────────────────────────

private fun DrawScope.drawJigglypuff(
    t: Float, blink: Float, lx: Float, ly: Float, open: Float, animated: Boolean,
) {
    val p = Color(0xFFFFA8C8)
    val light = Color(0xFFFFE0EC)
    val blue = Color(0xFF3A7BD5)

    // Ears
    poly(29f, 36f, 21f, 16f, 41f, 27f, fill = p)
    poly(71f, 36f, 79f, 16f, 59f, 27f, fill = p)
    // Feet
    oval(37f, 88f, 10f, 5.5f, p)
    oval(63f, 88f, 10f, 5.5f, p)
    // Body
    dot(50f, 58f, 30f, p)
    drawCircle(INK, 30f, Offset(50f, 58f), style = Stroke(1.8f))
    oval(50f, 68f, 18f, 15f, light, alpha = 0.75f)
    // Arms
    oval(23f, 66f, 5.5f, 7.5f, p)
    oval(77f, 66f, 5.5f, 7.5f, p)
    // Curl tuft
    val tuft = Path().apply {
        moveTo(43f, 31f)
        quadraticBezierTo(50f, 14f, 62f, 22f)
        quadraticBezierTo(68f, 28f, 60f, 32f)
    }
    drawPath(tuft, p, style = Stroke(5f, cap = StrokeCap.Round))
    // Cheeks
    dot(31f, 64f, 3.6f, Color(0xFFF07CA8))
    dot(69f, 64f, 3.6f, Color(0xFFF07CA8))
    // Eyes
    eye(40f, 54f, 6f, blink, lx, ly, color = blue)
    eye(60f, 54f, 6f, blink, lx, ly, color = blue)
    // Mouth
    mouth(50f, 65f, 8f, open)
}

// ── Snorlax ──────────────────────────────────────────────────────────────────

private fun DrawScope.drawSnorlax(
    t: Float, mood: String, blink: Float, lx: Float, ly: Float, open: Float, animated: Boolean,
) {
    val p = Color(0xFF2E4A62)
    val light = Color(0xFFF2E2B8)
    val accent = Color(0xFF7FA7A0)
    val breathe = if (animated) sin(t * 1.6f) * 0.8f else 0f
    val sleepy = mood == CompanionMood.IDLE || mood == CompanionMood.ERROR

    // Ears
    poly(25f, 39f, 19f, 25f, 36f, 32f, fill = p)
    poly(75f, 39f, 81f, 25f, 64f, 32f, fill = p)
    // Feet
    oval(30f, 88f, 11f, 6.5f, p)
    oval(70f, 88f, 11f, 6.5f, p)
    oval(30f, 89f, 6f, 3f, light, alpha = 0.85f)
    oval(70f, 89f, 6f, 3f, light, alpha = 0.85f)
    // Body
    oval(50f, 62f, 33f + breathe, 30f - breathe, p)
    ovalStroke(50f, 62f, 33f + breathe, 30f - breathe, INK, 1.8f)
    // Belly
    oval(50f, 70f, 22f, 20f, light)
    ovalStroke(50f, 70f, 22f, 20f, INK, 1.4f)
    // Claws on belly
    oval(36f, 66f, 3f, 4f, p)
    oval(64f, 66f, 3f, 4f, p)
    // Face patch
    oval(50f, 49f, 18f, 13f, light, alpha = 0.95f)
    // Eyes
    if (sleepy) {
        blob(37f, 47f, 41f, 50f, 45f, 47f, null, INK, 1.8f)
        blob(55f, 47f, 59f, 50f, 63f, 47f, null, INK, 1.8f)
    } else {
        eye(41f, 47f, 3.4f, blink, lx, ly)
        eye(59f, 47f, 3.4f, blink, lx, ly)
    }
    // Mouth + fangs
    mouth(50f, 56f, 9f, open)
    if (open <= 0.15f) {
        poly(44f, 56f, 46f, 61f, 48f, 56f, fill = Color.White, sw = 1f)
        poly(52f, 56f, 54f, 61f, 56f, 56f, fill = Color.White, sw = 1f)
    }
    // Snore Z when sleepy
    if (sleepy && animated) {
        val zt = (t % 3f) / 3f
        val alpha = (1f - zt).coerceIn(0f, 1f)
        val zy = 24f - zt * 12f
        drawPath(
            Path().apply {
                moveTo(76f, zy)
                lineTo(82f, zy)
                lineTo(76f, zy + 6f)
                lineTo(82f, zy + 6f)
            },
            accent.copy(alpha = alpha),
            style = Stroke(1.8f, cap = StrokeCap.Round),
        )
    }
}

// ── Gengar ───────────────────────────────────────────────────────────────────

private fun DrawScope.drawGengar(
    t: Float, blink: Float, lx: Float, ly: Float, open: Float, animated: Boolean,
) {
    val p = Color(0xFF7B62A3)
    val light = Color(0xFFB79EE0)
    val red = Color(0xFFE63946)
    val wobble = if (animated) sin(t * 4f) * 1.5f else 0f

    // Back spikes
    poly(22f, 46f, 8f, 36f + wobble, 26f, 32f, fill = p)
    poly(78f, 46f, 92f, 36f - wobble, 74f, 32f, fill = p)
    // Ears
    poly(27f, 37f, 15f, 14f, 41f, 26f, fill = p)
    poly(73f, 37f, 85f, 14f, 59f, 26f, fill = p)
    // Feet
    oval(34f, 88f, 10f, 6f, p)
    oval(66f, 88f, 10f, 6f, p)
    // Arms
    oval(19f, 64f, 6f, 10f, p)
    oval(81f, 64f, 6f, 10f, p)
    // Body
    oval(50f, 58f, 30f, 28f, p)
    ovalStroke(50f, 58f, 30f, 28f, INK, 1.8f)
    // Belly highlight
    oval(50f, 70f, 16f, 11f, light, alpha = 0.25f)
    // Eyes
    eye(38f, 48f, 5.5f, blink, lx, ly, color = red)
    eye(62f, 48f, 5.5f, blink, lx, ly, color = red)
    // Brows
    ln(30f, 41f, 44f, 45f, INK, 2.2f)
    ln(70f, 41f, 56f, 45f, INK, 2.2f)
    // Grin
    mouth(50f, 62f, 20f, max(open, 0.22f))
    if (open <= 0.15f) {
        // teeth
        val teeth = listOf(40f, 45f, 50f, 55f, 60f)
        teeth.forEach { x -> rrect(x - 1.4f, 61.5f, 2.8f, 3f, 0.8f, Color.White) }
    }
}

// ── Psyduck ──────────────────────────────────────────────────────────────────

private fun DrawScope.drawPsyduck(
    t: Float, mood: String, blink: Float, lx: Float, ly: Float, open: Float, animated: Boolean,
) {
    val p = Color(0xFFF5D547)
    val bill = Color(0xFFF2D9A0)
    val billDark = Color(0xFFE8A33D)
    val sway = if (animated) sin(t * 3f) * 1.5f else 0f

    // Feet
    oval(34f, 89f, 11f, 5.5f, billDark)
    oval(66f, 89f, 11f, 5.5f, billDark)
    // Body
    oval(50f, 72f, 22f, 18f, p)
    ovalStroke(50f, 72f, 22f, 18f, INK)
    // Hands (to cheeks when thinking/confused, otherwise at sides)
    val handsUp = mood == CompanionMood.THINKING || mood == CompanionMood.LISTENING || mood == CompanionMood.ERROR
    if (handsUp) {
        ln(31f, 70f, 24f, 50f, p, 7f)
        ln(69f, 70f, 76f, 50f, p, 7f)
        dot(23f, 48f, 5.5f, p)
        dot(77f, 48f, 5.5f, p)
    } else {
        ln(31f, 68f, 26f, 76f, p, 7f)
        ln(69f, 68f, 74f, 76f, p, 7f)
        dot(25f, 77f, 5.5f, p)
        dot(75f, 77f, 5.5f, p)
    }
    // Head
    oval(50f, 44f, 21f, 19f, p)
    ovalStroke(50f, 44f, 21f, 19f, INK)
    // Three hairs
    ln(45f, 27f, 41f + sway, 13f, INK, 2.6f)
    ln(50f, 26f, 51f + sway * 0.6f, 11f, INK, 2.6f)
    ln(55f, 27f, 60f + sway, 14f, INK, 2.6f)
    // Bill
    oval(50f, 54f, 13f, 6f, bill)
    ovalStroke(50f, 54f, 13f, 6f, billDark, 1.8f)
    ln(39f, 55f, 61f, 55f, billDark, 1.2f)
    // Eyes
    eye(41f, 40f, 5f, blink, lx, ly)
    eye(59f, 40f, 5f, blink, lx, ly)
    // Mouth (under bill when speaking)
    if (open > 0.15f) mouth(50f, 61f, 9f, open)
}

// ── Charizard ────────────────────────────────────────────────────────────────

private fun DrawScope.drawCharizard(
    t: Float, mood: String, blink: Float, lx: Float, ly: Float, open: Float, animated: Boolean, wave: Float,
) {
    val p = Color(0xFFF0702A)
    val light = Color(0xFFFFC48A)
    val teal = Color(0xFF3A9BA8)
    val flap = if (animated) sin(t * 4.5f) * 4f else 0f
    val excited = mood == CompanionMood.EXCITED || mood == CompanionMood.SPEAKING
    val breath = when {
        wave > 0.05f -> 0.85f * wave
        mood == CompanionMood.EXCITED -> 1f
        mood == CompanionMood.SPEAKING -> 0.72f + 0.25f * abs(sin(t * 9f))
        else -> 0f
    }
    val flameScale = when (mood) {
        CompanionMood.EXCITED -> 1.6f
        CompanionMood.SPEAKING -> 1.42f
        CompanionMood.THINKING -> 1.32f
        CompanionMood.LISTENING -> 1.26f
        else -> 1.25f
    }

    // Wings
    rotate(degrees = flap, pivot = Offset(34f, 48f)) {
        val left = Path().apply {
            moveTo(34f, 52f)
            quadraticBezierTo(14f, 34f, 4f, 8f)
            quadraticBezierTo(22f, 14f, 31f, 25f)
            quadraticBezierTo(38f, 34f, 38f, 48f)
            close()
        }
        drawPath(left, teal)
        drawPath(left, INK, style = Stroke(1.6f, cap = StrokeCap.Round))
        ln(34f, 50f, 12f, 18f, INK.copy(alpha = 0.45f), 1.4f)
    }
    rotate(degrees = -flap, pivot = Offset(66f, 48f)) {
        val right = Path().apply {
            moveTo(66f, 52f)
            quadraticBezierTo(86f, 34f, 96f, 8f)
            quadraticBezierTo(78f, 14f, 69f, 25f)
            quadraticBezierTo(62f, 34f, 62f, 48f)
            close()
        }
        drawPath(right, teal)
        drawPath(right, INK, style = Stroke(1.6f, cap = StrokeCap.Round))
        ln(66f, 50f, 88f, 18f, INK.copy(alpha = 0.45f), 1.4f)
    }
    // Tail + flame (glows brighter while excited or speaking).
    if (excited && animated) {
        drawCircle(FLAME_OUTER.copy(alpha = (0.16f + 0.07f * sin(t * 8f)).coerceIn(0f, 0.3f)), radius = 13f, center = Offset(86f, 46f))
    }
    blob(64f, 78f, 90f, 80f, 86f, 56f, null, p, 7f)
    flame(86f, 49f, t, animated, scaleF = flameScale)
    // Feet
    oval(38f, 89f, 9f, 5.5f, p)
    oval(62f, 89f, 9f, 5.5f, p)
    // Body
    oval(50f, 68f, 20f, 21f, p)
    ovalStroke(50f, 68f, 20f, 21f, INK)
    oval(50f, 72f, 12f, 15f, light)
    // Animated clawed arms: lift when excited, right claw waves on tap.
    val swing = if (animated) sin(t * 6f) * 2f else 0f
    val raise = when {
        wave > 0.05f -> 1f
        excited -> 0.86f
        mood == CompanionMood.THINKING -> 0.35f
        mood == CompanionMood.LISTENING -> 0.2f
        else -> 0f
    }
    val wsw = if (animated) sin(t * 13f) * 4.5f * wave else 0f
    val leftHand = Offset(30f - 6f * raise, 64f - 12f * raise + swing * (1f - raise))
    val rightHand = Offset(70f + 6f * raise + wsw, 64f - 12f * raise - 3f * wave - swing * (1f - raise))
    limb(34f, 62f, leftHand.x, leftHand.y, p, 5.6f)
    claw(leftHand, -1f)
    limb(66f, 62f, rightHand.x, rightHand.y, p, 5.6f)
    claw(rightHand, 1f)
    // Horns
    poly(36f, 29f, 27f, 11f, 43f, 24f, fill = p)
    poly(64f, 29f, 73f, 11f, 57f, 24f, fill = p)
    // Head
    oval(50f, 40f, 19f, 16f, p)
    ovalStroke(50f, 40f, 19f, 16f, INK)
    // Snout
    oval(50f, 47f, 10f, 6.5f, light, alpha = 0.9f)
    // Eyes
    eye(40f, 38f, 3.8f, blink, lx, ly, color = teal)
    eye(60f, 38f, 3.8f, blink, lx, ly, color = teal)
    // Mouth
    mouth(50f, 53f, 11f, open, smile = false)
    // Fire breath streaming from the mouth while excited, speaking or waving.
    if (breath > 0.05f) {
        val fl = if (animated) 1f + 0.16f * sin(t * 16f) else 1f
        val sx = 54f
        val sy = 53f
        val len = 26f * breath
        oval(sx + len * 0.55f, sy + 3f * breath, len * 0.62f, 7.5f * breath * fl, FLAME_OUTER)
        oval(sx + len * 0.36f, sy + 1.5f * breath, len * 0.42f, 5.2f * breath * fl, Color(0xFFFF7A18))
        oval(sx + len * 0.44f, sy + 1.5f * breath, len * 0.3f, 3.2f * breath * fl, FLAME_INNER)
        dot(sx + len + 5f + 3f * sin(t * 12f), sy + 1f + 3f * sin(t * 9f), 1.5f, FLAME_INNER.copy(alpha = 0.9f))
        dot(sx + len + 1f, sy + 7f + 2f * sin(t * 11f), 1.2f, FLAME_OUTER.copy(alpha = 0.85f))
    }
}
