package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.UltronState
import ai.enternalrev.ultron.UltronViewModel
import ai.enternalrev.ultron.data.AgentBus
import ai.enternalrev.ultron.data.CompanionSpec
import ai.enternalrev.ultron.data.companionById
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Floating companion overlay that sits above every screen. The sprite can be
 * dragged anywhere, tapped for a reaction and changes its mood with the HUD:
 * listening, thinking, speaking, excited after a reply, or drooping on error.
 */
@Composable
fun CompanionOverlay(
    state: UltronState,
    vm: UltronViewModel,
    modifier: Modifier = Modifier,
) {
    val s = state.settings
    if (!s.companionEnabled) return
    val spec = companionById(s.companionId)
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val spriteSize = (76f * s.companionSize).dp
    val spritePx = with(density) { spriteSize.toPx() }

    var posX by remember(s.companionX) { mutableFloatStateOf(s.companionX.coerceIn(0f, 1f)) }
    var posY by remember(s.companionY) { mutableFloatStateOf(s.companionY.coerceIn(0f, 1f)) }

    var hopTrigger by remember { mutableIntStateOf(0) }
    var waveTrigger by remember { mutableIntStateOf(0) }
    var excited by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var movedDuringDrag by remember { mutableStateOf(false) }

    var bubble by remember { mutableStateOf<String?>(null) }
    var bubbleSerial by remember { mutableIntStateOf(0) }

    fun say(text: String, holdMs: Long = 2400L) {
        bubble = text
        bubbleSerial++
        val serial = bubbleSerial
        scope.launch {
            delay(holdMs)
            if (bubbleSerial == serial) bubble = null
        }
    }

    // React to live on-device actions (taps, swipes, YouTube playback).
    LaunchedEffect(Unit) {
        AgentBus.actions.collect { act ->
            hopTrigger++
            excited = true
            say(act.label, 1800L)
            scope.launch {
                delay(900)
                excited = false
            }
        }
    }
    // React to new replies.
    LaunchedEffect(state.lastReply?.id) {
        if (state.lastReply != null && !state.isBusy) {
            excited = true
            hopTrigger++
            waveTrigger++
            vm.addCompanionBond(1)
            if (s.companionChatter) say(spec.lines.random(), 2600L)
            delay(1700)
            excited = false
        }
    }
    // React to errors.
    LaunchedEffect(state.error) {
        if (state.error != null) {
            hopTrigger++
            say("${spec.lines.last()} …check the uplink, Boss.", 3200L)
        }
    }
    // React to tool use while working.
    val toolCount = state.liveTools.size
    LaunchedEffect(toolCount) {
        if (toolCount > 0 && state.isBusy) {
            hopTrigger++
            if (s.companionChatter) say(spec.lines.random(), 1500L)
        }
    }
    // Greet when listening starts.
    LaunchedEffect(state.isListening) {
        if (state.isListening) {
            hopTrigger++
            if (s.companionChatter) say(spec.lines.first(), 1600L)
        }
    }

    val mood = when {
        state.error != null -> CompanionMood.ERROR
        state.isBusy -> CompanionMood.THINKING
        state.isListening -> CompanionMood.LISTENING
        state.speaking -> CompanionMood.SPEAKING
        excited -> CompanionMood.EXCITED
        else -> CompanionMood.IDLE
    }

    // Keep animated scale/drag values as State objects and read them inside
    // graphicsLayer / placement lambdas, so animating or dragging never triggers
    // a recomposition of the overlay — only a cheap draw/placement pass.
    val moodScale = animateFloatAsState(
        targetValue = when (mood) {
            CompanionMood.EXCITED -> 1.08f
            CompanionMood.SPEAKING -> 1.04f
            CompanionMood.ERROR -> 0.94f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 300f),
        label = "companion-scale",
    )
    val dragLift = animateFloatAsState(if (dragging) 1.08f else 1f, tween(160), label = "companion-drag")

    BoxWithConstraints(modifier.fillMaxSize()) {
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()
        val rangeX = (maxW - spritePx).coerceAtLeast(1f)
        // Leave headroom for the speech bubble above the sprite.
        val headroom = with(density) { 54.dp.toPx() }
        val rangeY = (maxH - spritePx - headroom).coerceAtLeast(1f)
        val rangeXState = rememberUpdatedState(rangeX)
        val rangeYState = rememberUpdatedState(rangeY)

        Box(
            modifier = Modifier
                // Reads posX/posY in the placement phase only (no recomposition per drag event).
                .offset {
                    IntOffset(
                        (posX * rangeXState.value).roundToInt(),
                        (headroom * 0.5f + posY * rangeYState.value).roundToInt(),
                    )
                }
                .size(spriteSize)
                .graphicsLayer {
                    val sc = moodScale.value * dragLift.value
                    scaleX = sc
                    scaleY = sc
                    alpha = if (dragging) 0.9f else 1f
                }
                .semantics {
                    role = Role.Button
                    contentDescription = "${s.companionName.ifBlank { spec.name }} companion. Double tap to interact, drag to move."
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {
                            dragging = true
                            movedDuringDrag = false
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            movedDuringDrag = true
                            val rx = rangeXState.value
                            val ry = rangeYState.value
                            posX = (posX + dragAmount.x / rx).coerceIn(0f, 1f)
                            posY = (posY + dragAmount.y / ry).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            dragging = false
                            if (movedDuringDrag) {
                                vm.setCompanionPosition(posX, posY)
                                movedDuringDrag = false
                            }
                        },
                        onDragCancel = {
                            dragging = false
                            if (movedDuringDrag) {
                                vm.setCompanionPosition(posX, posY)
                                movedDuringDrag = false
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            hopTrigger++
                            waveTrigger++
                            excited = true
                            vm.addCompanionBond(1)
                            say(spec.lines.random(), 2200L)
                            scope.launch {
                                delay(900)
                                excited = false
                            }
                        },
                        onDoubleTap = {
                            hopTrigger += 2
                            waveTrigger += 2
                            say("${spec.name.uppercase()}  ·  BOND ${s.companionBond + 1}", 1800L)
                            vm.addCompanionBond(2)
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            // Aura / reaction effects behind the sprite.
            CompanionAura(
                mood = mood,
                reducedMotion = s.reducedMotion,
                tint = when (mood) {
                    CompanionMood.ERROR -> LocalHud.current.signal
                    CompanionMood.LISTENING, CompanionMood.SPEAKING -> LocalHud.current.signal
                    else -> LocalHud.current.text
                },
                modifier = Modifier.fillMaxSize(),
            )

            CompanionArt(
                spec = spec,
                mood = mood,
                reducedMotion = s.reducedMotion,
                hopTrigger = hopTrigger,
                waveTrigger = waveTrigger,
                modifier = Modifier.fillMaxSize(),
            )

            // Speech bubble floating above the sprite.
            AnimatedVisibility(
                visible = bubble != null,
                enter = fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.8f),
                exit = fadeOut(tween(140)) + scaleOut(tween(160), targetScale = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-44).dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LocalHud.current.panel,
                    border = BorderStroke(1.dp, LocalHud.current.line),
                    shadowElevation = 6.dp,
                ) {
                    Text(
                        text = bubble.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalHud.current.text,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .widthIn(max = 168.dp)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

/** Small animated cues drawn around the sprite for each mood. */
@Composable
private fun CompanionAura(
    mood: String,
    reducedMotion: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    if (reducedMotion) {
        if (mood != CompanionMood.LISTENING && mood != CompanionMood.ERROR) return
    }
    val transition = rememberInfiniteTransition(label = "companion-aura")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Restart),
        label = "aura-pulse",
    )
    val dotPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Restart),
        label = "aura-dots",
    )

    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2f
        when (mood) {
            CompanionMood.LISTENING -> {
                drawCircle(
                    color = tint.copy(alpha = (1f - pulse) * 0.55f),
                    radius = r * (0.85f + pulse * 0.4f),
                    center = c,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            CompanionMood.SPEAKING -> {
                // Sound arcs to the right of the sprite.
                val baseX = c.x + r * 0.62f
                for (i in 0..2) {
                    val a = (0.8f - ((pulse + i * 0.28f) % 1f) * 0.7f).coerceIn(0f, 1f)
                    val rad = r * (0.35f + i * 0.18f)
                    drawArc(
                        color = tint.copy(alpha = a * 0.75f),
                        startAngle = -34f,
                        sweepAngle = 68f,
                        useCenter = false,
                        topLeft = Offset(baseX - rad, c.y - rad),
                        size = androidx.compose.ui.geometry.Size(rad * 2f, rad * 2f),
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
            CompanionMood.THINKING -> {
                // Three bouncing dots in a bubble above the head.
                for (i in 0..2) {
                    val bounce = kotlin.math.abs(kotlin.math.sin((dotPhase + i * 0.22f) * Math.PI.toFloat())) * r * 0.12f
                    drawCircle(
                        color = tint.copy(alpha = 0.85f),
                        radius = r * 0.075f,
                        center = Offset(c.x + (i - 1) * r * 0.24f, c.y - r * 0.88f - bounce),
                    )
                }
            }
            CompanionMood.ERROR -> {
                val a = 0.55f + 0.45f * pulse
                drawCircle(
                    color = tint.copy(alpha = a * 0.2f),
                    radius = r * 0.95f,
                    center = c,
                )
                // Exclamation mark badge at top-right.
                val bx = c.x + r * 0.62f
                val by = c.y - r * 0.62f
                drawCircle(color = tint, radius = r * 0.2f, center = Offset(bx, by))
                drawLine(
                    color = Color.White,
                    start = Offset(bx, by - r * 0.09f),
                    end = Offset(bx, by + r * 0.01f),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(color = Color.White, radius = 1.2.dp.toPx(), center = Offset(bx, by + r * 0.09f))
            }
            else -> {}
        }
    }
}

/** A small static preview used in the companion picker and settings. */
@Composable
fun CompanionPreview(
    spec: CompanionSpec,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hud = LocalHud.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) hud.panelHi else hud.panel,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) hud.accent else hud.line),
        modifier = modifier.pressClickable(onClickLabel = "Choose ${spec.name}", onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompanionArt(
                spec = spec,
                mood = if (selected) CompanionMood.EXCITED else CompanionMood.IDLE,
                reducedMotion = true,
                modifier = Modifier.size(68.dp),
            )
        }
    }
}
