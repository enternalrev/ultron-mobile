package ai.enternalrev.ultron.ui

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * ULTRON's procedural holographic face. Everything is drawn on a Compose
 * Canvas; the animation phase is read inside the draw lambda so frames only
 * invalidate the draw phase (cheap on mobile GPUs). Respects reduced motion.
 */
@Composable
fun UltronFace(
    mode: String,
    reducedMotion: Boolean,
    listening: Boolean,
    speaking: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = modeColor(mode)
    val energy by animateFloatAsState(
        targetValue = when {
            listening -> 0.95f
            speaking -> 0.8f
            mode == "THINKING" -> 0.6f
            mode == "IDLE" -> 0.3f
            else -> 0.6f
        },
        animationSpec = tween(durationMillis = 500),
        label = "hud-energy",
    )

    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            phase.floatValue = 2.35f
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

    Canvas(modifier = modifier) {
        val t = phase.floatValue
        val c = center
        val r = size.minDimension / 2f
        val px = 1.dp.toPx()
        val base = accent

        // Ambient radial glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(base.copy(alpha = 0.20f + 0.14f * energy), Color.Transparent),
                center = c,
                radius = r,
            ),
            radius = r,
            center = c,
        )

        // Outer tick ring
        val tickCount = 72
        for (i in 0 until tickCount) {
            val ang = (i * (360f / tickCount) + t * 6f) * (PI / 180.0)
            val major = i % 6 == 0
            val r1 = r * 0.95f
            val r2 = r * (if (major) 0.885f else 0.915f)
            drawLine(
                color = base.copy(alpha = if (major) 0.7f else 0.26f),
                start = Offset(c.x + (cos(ang) * r1).toFloat(), c.y + (sin(ang) * r1).toFloat()),
                end = Offset(c.x + (cos(ang) * r2).toFloat(), c.y + (sin(ang) * r2).toFloat()),
                strokeWidth = (if (major) 2f else 1.2f) * px,
                cap = StrokeCap.Round,
            )
        }

        // Counter-rotating reticle arcs
        rotate(degrees = t * 14f, pivot = c) {
            val d = r * 1.72f
            val tl = Offset(c.x - d / 2f, c.y - d / 2f)
            drawArc(
                color = base.copy(alpha = 0.85f),
                startAngle = 0f, sweepAngle = 62f, useCenter = false,
                topLeft = tl, size = Size(d, d),
                style = Stroke(width = 2.2f * px, cap = StrokeCap.Round),
            )
            drawArc(
                color = base.copy(alpha = 0.85f),
                startAngle = 180f, sweepAngle = 62f, useCenter = false,
                topLeft = tl, size = Size(d, d),
                style = Stroke(width = 2.2f * px, cap = StrokeCap.Round),
            )
        }
        rotate(degrees = -t * 26f, pivot = c) {
            val d = r * 1.52f
            val tl = Offset(c.x - d / 2f, c.y - d / 2f)
            drawArc(
                color = Cyan.copy(alpha = 0.55f),
                startAngle = 90f, sweepAngle = 32f, useCenter = false,
                topLeft = tl, size = Size(d, d),
                style = Stroke(width = 1.6f * px, cap = StrokeCap.Round),
            )
            drawArc(
                color = Cyan.copy(alpha = 0.55f),
                startAngle = 270f, sweepAngle = 32f, useCenter = false,
                topLeft = tl, size = Size(d, d),
                style = Stroke(width = 1.6f * px, cap = StrokeCap.Round),
            )
        }

        // Inner face ring
        drawCircle(
            color = base.copy(alpha = 0.32f),
            radius = r * 0.66f,
            center = c,
            style = Stroke(width = 1.5f * px),
        )

        // Forehead diamond and seams
        val diamond = Path().apply {
            moveTo(c.x, c.y - r * 0.50f)
            lineTo(c.x + r * 0.036f, c.y - r * 0.445f)
            lineTo(c.x, c.y - r * 0.39f)
            lineTo(c.x - r * 0.036f, c.y - r * 0.445f)
            close()
        }
        drawPath(diamond, color = Cyan.copy(alpha = 0.9f))
        drawLine(
            color = base.copy(alpha = 0.7f),
            start = Offset(c.x, c.y - r * 0.37f),
            end = Offset(c.x, c.y - r * 0.30f),
            strokeWidth = 2f * px,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = base.copy(alpha = 0.5f),
            start = Offset(c.x, c.y + r * 0.03f),
            end = Offset(c.x, c.y + r * 0.12f),
            strokeWidth = 1.8f * px,
            cap = StrokeCap.Round,
        )

        // Angular eyes, with a slow breathing pulse
        val blink = 0.88f + 0.12f * sin(t * 1.7f)
        val eyePts = listOf(
            Pair(-0.50f, -0.10f),
            Pair(-0.14f, -0.255f),
            Pair(-0.14f, -0.025f),
            Pair(-0.42f, 0.055f),
        )
        fun eyePath(mirror: Boolean): Path {
            val p = Path()
            eyePts.forEachIndexed { idx, (dx, dy) ->
                val x = c.x + (if (mirror) -dx else dx) * r
                val y = c.y + dy * r * blink
                if (idx == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            return p
        }
        val leftEye = eyePath(false)
        val rightEye = eyePath(true)
        val halo = base.copy(alpha = 0.18f + 0.10f * energy)
        drawPath(leftEye, color = halo, style = Stroke(width = 9f * px, cap = StrokeCap.Round))
        drawPath(rightEye, color = halo, style = Stroke(width = 9f * px, cap = StrokeCap.Round))
        val eyeColor = lerp(base, Color.White, 0.15f + 0.25f * energy)
        drawPath(leftEye, color = eyeColor)
        drawPath(rightEye, color = eyeColor)
        // Bright core slits
        val core = Color.White.copy(alpha = 0.55f + 0.35f * energy)
        drawLine(
            color = core,
            start = Offset(c.x - r * 0.43f, c.y - r * 0.02f * blink),
            end = Offset(c.x - r * 0.19f, c.y - r * 0.14f * blink),
            strokeWidth = 1.6f * px,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = core,
            start = Offset(c.x + r * 0.43f, c.y - r * 0.02f * blink),
            end = Offset(c.x + r * 0.19f, c.y - r * 0.14f * blink),
            strokeWidth = 1.6f * px,
            cap = StrokeCap.Round,
        )

        // Cheek plates
        val plate = base.copy(alpha = 0.38f)
        drawLine(
            color = plate,
            start = Offset(c.x - r * 0.45f, c.y + r * 0.17f),
            end = Offset(c.x - r * 0.29f, c.y + r * 0.45f),
            strokeWidth = 1.6f * px,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = plate,
            start = Offset(c.x + r * 0.45f, c.y + r * 0.17f),
            end = Offset(c.x + r * 0.29f, c.y + r * 0.45f),
            strokeWidth = 1.6f * px,
            cap = StrokeCap.Round,
        )

        // Mouth grille — audio spectrum bars driven by energy and speech
        val bars = 7
        val barW = r * 0.036f
        val gap = r * 0.03f
        val totalW = bars * barW + (bars - 1) * gap
        val startX = c.x - totalW / 2f
        val baseY = c.y + r * 0.33f
        val speed = if (speaking) 9.5f else 4.2f
        for (i in 0 until bars) {
            val centered = 1f - abs(i - (bars - 1) / 2f) / ((bars + 1) / 2f)
            val wave = 0.5f + 0.5f * sin(t * speed + i * 1.1f)
            val h = r * (0.028f + 0.17f * energy * centered * wave)
            val x = startX + i * (barW + gap)
            drawRoundRect(
                color = base.copy(alpha = 0.55f + 0.45f * energy),
                topLeft = Offset(x, baseY - h / 2f),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }

        // Scan sweep
        val sweep = (t * 0.32f) % 1f
        val sy = c.y - r * 0.8f + sweep * r * 1.6f
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, Cyan.copy(alpha = 0.40f), Color.Transparent),
                startX = c.x - r * 0.8f,
                endX = c.x + r * 0.8f,
            ),
            start = Offset(c.x - r * 0.8f, sy),
            end = Offset(c.x + r * 0.8f, sy),
            strokeWidth = 1.4f * px,
        )
    }
}
