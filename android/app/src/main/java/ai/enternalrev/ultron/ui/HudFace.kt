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
 * ULTRON's procedural face. Drawn entirely on a Compose Canvas; the animation
 * clock is read inside the draw lambda so only the draw phase is invalidated
 * each frame. Reduced motion freezes the clock on a calm frame.
 */
@Composable
fun UltronFace(
    mode: String,
    reducedMotion: Boolean,
    listening: Boolean,
    speaking: Boolean,
    modifier: Modifier = Modifier,
) {
    val hud = LocalHud.current
    val accent = modeColor(mode)
    val lineColor = if (hud.isMono) hud.text else accent
    val energy by animateFloatAsState(
        targetValue = when {
            listening -> 1f
            speaking -> 0.85f
            mode == "THINKING" -> 0.65f
            mode == "IDLE" -> 0.3f
            else -> 0.6f
        },
        animationSpec = tween(durationMillis = 450),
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
        val signal = hud.signal

        // Ambient halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = if (hud.isMono) 0.07f + 0.05f * energy else 0.20f + 0.14f * energy),
                    Color.Transparent,
                ),
                center = c,
                radius = r,
            ),
            radius = r,
            center = c,
        )

        // Outer hairline ring
        drawCircle(
            color = lineColor.copy(alpha = 0.16f),
            radius = r * 0.93f,
            center = c,
            style = Stroke(width = 1f * px),
        )

        // Tick ring — rotates slowly
        val tickCount = 72
        for (i in 0 until tickCount) {
            val ang = (i * (360f / tickCount) + t * 4f) * (PI / 180.0)
            val major = i % 6 == 0
            val r1 = r * 0.97f
            val r2 = r * (if (major) 0.905f else 0.935f)
            drawLine(
                color = lineColor.copy(alpha = if (major) 0.55f else 0.18f),
                start = Offset(c.x + (cos(ang) * r1).toFloat(), c.y + (sin(ang) * r1).toFloat()),
                end = Offset(c.x + (cos(ang) * r2).toFloat(), c.y + (sin(ang) * r2).toFloat()),
                strokeWidth = (if (major) 1.8f else 1f) * px,
                cap = StrokeCap.Round,
            )
        }

        // Counter-rotating reticle arcs + orbit dots
        rotate(degrees = t * 13f, pivot = c) {
            val d = r * 1.68f
            val tl = Offset(c.x - d / 2f, c.y - d / 2f)
            drawArc(
                color = lineColor.copy(alpha = 0.85f),
                startAngle = 0f, sweepAngle = 58f, useCenter = false,
                topLeft = tl, size = Size(d, d),
                style = Stroke(width = 2f * px, cap = StrokeCap.Round),
            )
            drawArc(
                color = lineColor.copy(alpha = 0.85f),
                startAngle = 180f, sweepAngle = 58f, useCenter = false,
                topLeft = tl, size = Size(d, d),
                style = Stroke(width = 2f * px, cap = StrokeCap.Round),
            )
            val dotAng = Math.toRadians(29.0)
            drawCircle(
                color = signal,
                radius = r * 0.024f,
                center = Offset(c.x + (cos(dotAng) * r * 0.84f).toFloat(), c.y + (sin(dotAng) * r * 0.84f).toFloat()),
            )
        }
        rotate(degrees = -t * 22f, pivot = c) {
            val d = r * 1.46f
            val tl = Offset(c.x - d / 2f, c.y - d / 2f)
            val detail = if (hud.isMono) hud.muted else hud.signal
            drawArc(
                color = detail.copy(alpha = 0.55f),
                startAngle = 90f, sweepAngle = 34f, useCenter = false,
                topLeft = tl, size = Size(d, d),
                style = Stroke(width = 1.4f * px, cap = StrokeCap.Round),
            )
            drawArc(
                color = detail.copy(alpha = 0.55f),
                startAngle = 270f, sweepAngle = 34f, useCenter = false,
                topLeft = tl, size = Size(d, d),
                style = Stroke(width = 1.4f * px, cap = StrokeCap.Round),
            )
        }

        // Inner face ring
        drawCircle(
            color = lineColor.copy(alpha = 0.22f),
            radius = r * 0.66f,
            center = c,
            style = Stroke(width = 1.2f * px),
        )

        // Occasional micro-glitch on the eye layer (skipped when motion is reduced)
        val glitchWindow = (t % 7f)
        val glitch = if (!reducedMotion && glitchWindow > 6.86f) {
            sin(t * 140f) * r * 0.018f
        } else {
            0f
        }

        // Forehead diamond + seams
        val diamond = Path().apply {
            moveTo(c.x, c.y - r * 0.50f)
            lineTo(c.x + r * 0.034f, c.y - r * 0.447f)
            lineTo(c.x, c.y - r * 0.394f)
            lineTo(c.x - r * 0.034f, c.y - r * 0.447f)
            close()
        }
        drawPath(diamond, color = if (hud.isMono) hud.text else hud.signal)
        drawLine(
            color = lineColor.copy(alpha = 0.6f),
            start = Offset(c.x, c.y - r * 0.37f),
            end = Offset(c.x, c.y - r * 0.30f),
            strokeWidth = 1.8f * px,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = lineColor.copy(alpha = 0.45f),
            start = Offset(c.x, c.y + r * 0.03f),
            end = Offset(c.x, c.y + r * 0.12f),
            strokeWidth = 1.6f * px,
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
                val x = c.x + glitch + (if (mirror) -dx else dx) * r
                val y = c.y + dy * r * blink
                if (idx == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            return p
        }
        val leftEye = eyePath(false)
        val rightEye = eyePath(true)
        val halo = lineColor.copy(alpha = 0.16f + 0.12f * energy)
        drawPath(leftEye, color = halo, style = Stroke(width = 9f * px, cap = StrokeCap.Round))
        drawPath(rightEye, color = halo, style = Stroke(width = 9f * px, cap = StrokeCap.Round))
        val eyeColor = lerp(lineColor, Color.White, 0.15f + 0.35f * energy)
        drawPath(leftEye, color = eyeColor)
        drawPath(rightEye, color = eyeColor)

        // Signal pupils — the single point of red in the monochrome HUD
        val pupilAlpha = 0.45f + 0.55f * energy
        val pupilR = r * (0.028f + 0.016f * energy)
        drawCircle(
            color = signal.copy(alpha = pupilAlpha),
            radius = pupilR,
            center = Offset(c.x + glitch - r * 0.31f, c.y - r * 0.075f * blink),
        )
        drawCircle(
            color = signal.copy(alpha = pupilAlpha),
            radius = pupilR,
            center = Offset(c.x + glitch + r * 0.31f, c.y - r * 0.075f * blink),
        )

        // Cheek plates
        val plate = lineColor.copy(alpha = 0.32f)
        drawLine(
            color = plate,
            start = Offset(c.x - r * 0.45f, c.y + r * 0.17f),
            end = Offset(c.x - r * 0.29f, c.y + r * 0.45f),
            strokeWidth = 1.4f * px,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = plate,
            start = Offset(c.x + r * 0.45f, c.y + r * 0.17f),
            end = Offset(c.x + r * 0.29f, c.y + r * 0.45f),
            strokeWidth = 1.4f * px,
            cap = StrokeCap.Round,
        )

        // Mouth grille — waveform bars driven by energy and speech
        val bars = 9
        val barW = r * 0.028f
        val gap = r * 0.026f
        val totalW = bars * barW + (bars - 1) * gap
        val startX = c.x - totalW / 2f
        val baseY = c.y + r * 0.34f
        val speed = if (speaking) 10.5f else if (listening) 3.4f else 2.2f
        for (i in 0 until bars) {
            val centered = 1f - abs(i - (bars - 1) / 2f) / ((bars + 1) / 2f)
            val wave = 0.5f + 0.5f * sin(t * speed + i * 1.15f)
            val h = r * (0.026f + (if (speaking) 0.21f else 0.12f) * energy * centered * wave)
            val x = startX + i * (barW + gap)
            drawRoundRect(
                color = lineColor.copy(alpha = 0.5f + 0.5f * energy),
                topLeft = Offset(x, baseY - h / 2f),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }

        // Scan sweep
        val sweep = (t * 0.3f) % 1f
        val sy = c.y - r * 0.82f + sweep * r * 1.64f
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    (if (hud.isMono) hud.text else hud.signal).copy(alpha = 0.35f),
                    Color.Transparent,
                ),
                startX = c.x - r * 0.82f,
                endX = c.x + r * 0.82f,
            ),
            start = Offset(c.x - r * 0.82f, sy),
            end = Offset(c.x + r * 0.82f, sy),
            strokeWidth = 1.2f * px,
        )
    }
}

/**
 * Minimal dot-grid backdrop with a slow scan bar. Sits behind the HUD content
 * and freezes when reduced motion is on.
 */
@Composable
fun HudBackdrop(
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val hud = LocalHud.current
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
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
        val gap = 26.dp.toPx()
        val dot = 1.1.dp.toPx()
        val cols = (size.width / gap).toInt() + 2
        val rows = (size.height / gap).toInt() + 2
        val drift = if (reducedMotion) 0f else (t * 3f) % gap
        for (x in 0 until cols) {
            for (y in 0 until rows) {
                drawCircle(
                    color = hud.text.copy(alpha = 0.055f),
                    radius = dot,
                    center = Offset(x * gap + drift, y * gap + drift),
                )
            }
        }
        // Slow vertical scan bar
        if (!reducedMotion) {
            val y = ((t * 46f) % (size.height + 160.dp.toPx())) - 80.dp.toPx()
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        hud.text.copy(alpha = 0.05f),
                        hud.text.copy(alpha = 0.12f),
                        hud.text.copy(alpha = 0.05f),
                        Color.Transparent,
                    ),
                    startY = y - 90.dp.toPx(),
                    endY = y + 90.dp.toPx(),
                ),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.5.dp.toPx(),
            )
        }
        // Vignette
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, hud.background.copy(alpha = 0.75f)),
                center = center,
                radius = size.maxDimension * 0.72f,
            ),
        )
    }
}
