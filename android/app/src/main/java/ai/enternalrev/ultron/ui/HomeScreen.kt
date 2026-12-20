package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.BuildConfig
import ai.enternalrev.ultron.UltronState
import ai.enternalrev.ultron.UltronViewModel
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
fun HomeScreen(
    state: UltronState,
    vm: UltronViewModel,
    onMic: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenMemory: () -> Unit,
    onToggleScreenShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hud = LocalHud.current
    val accent = modeColor(state.hudMode)
    Box(modifier.fillMaxSize()) {
        HudBackdrop(
            reducedMotion = state.settings.reducedMotion,
            modifier = Modifier.fillMaxSize(),
        )
        Column(Modifier.fillMaxSize()) {
            // ── Header ──────────────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "ULTRON",
                        style = MaterialTheme.typography.headlineMedium,
                        color = hud.text,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "MOBILE  //  v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = hud.muted,
                    )
                }
                ModePill(state.hudMode)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
            ) {
                Text(
                    state.deviceLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = hud.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (state.alwaysOnRunning) {
                    PulsingDot(hud.signal, active = true, size = 6)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "ALWAYS-ON",
                        style = MaterialTheme.typography.labelSmall,
                        color = hud.signal,
                    )
                }
                if (state.screenSharing) {
                    if (state.alwaysOnRunning) Spacer(Modifier.width(10.dp))
                    PulsingDot(hud.accent, active = true, size = 6)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "SCREEN SHARED",
                        style = MaterialTheme.typography.labelSmall,
                        color = hud.accent,
                    )
                }
            }

            // ── Face ────────────────────────────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                UltronFace(
                    mode = state.hudMode,
                    reducedMotion = state.settings.reducedMotion,
                    listening = state.isListening,
                    speaking = state.speaking,
                    modifier = Modifier.fillMaxSize(),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 24.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AnimatedContent(
                        targetState = modeLabel(state.hudMode),
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                        label = "mode-label",
                    ) { label ->
                        Text(
                            label,
                            style = MaterialTheme.typography.titleLarge,
                            color = accent,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    AnimatedContent(
                        targetState = state.statusLine,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                        label = "status-line",
                    ) { line ->
                        Text(
                            line.uppercase(Locale.ROOT),
                            style = MaterialTheme.typography.labelSmall,
                            color = hud.muted,
                        )
                    }
                }
            }

            // ── Banners ─────────────────────────────────────────────────────
            AnimatedVisibility(
                visible = state.error != null,
                enter = fadeIn(tween(200)) + expandVertically(tween(200)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(180)),
            ) {
                state.error?.let { err ->
                    InfoBanner(
                        text = err,
                        tone = hud.signal,
                        actionLabel = "DISMISS",
                        onAction = { vm.clearError() },
                    )
                }
            }
            AnimatedVisibility(
                visible = state.update != null,
                enter = fadeIn(tween(200)) + expandVertically(tween(200)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(180)),
            ) {
                state.update?.let { up ->
                    InfoBanner(
                        text = if (state.updateProgress != null) {
                            "Downloading v${up.version} · ${((state.updateProgress ?: 0f) * 100).toInt()}%"
                        } else {
                            "Update v${up.version} is available"
                        },
                        tone = hud.accent,
                        actionLabel = if (state.updateProgress != null) "…" else "UPDATE",
                        onAction = { if (state.updateProgress == null) vm.downloadAndInstallUpdate() },
                    )
                }
            }

            // ── Last response preview ───────────────────────────────────────
            val last = state.lastReply
            val previewText = when {
                state.isBusy && state.streamingText.isNotBlank() -> state.streamingText
                state.isBusy -> "Processing request…"
                last != null -> last.text
                else -> null
            }
            AnimatedVisibility(
                visible = previewText != null,
                enter = fadeIn(tween(240)) + expandVertically(tween(240)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(180)),
            ) {
                if (previewText != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = hud.panel,
                        border = BorderStroke(1.dp, hud.line),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .pressClickable(onClickLabel = "Open session log", onClick = onOpenChat),
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val latency = state.lastLatencyMs?.let {
                                    "  ·  ${String.format(Locale.US, "%.2f", it / 1000.0)}s"
                                }.orEmpty()
                                val firstToken = state.lastFirstTokenMs?.let {
                                    "  ·  first word ${String.format(Locale.US, "%.2f", it / 1000.0)}s"
                                }.orEmpty()
                                Text(
                                    if (state.isBusy) "PROCESSING" else "LAST RESPONSE$latency$firstToken",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "OPEN SESSION",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = hud.muted,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                previewText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = hud.text,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // ── Quick actions ───────────────────────────────────────────────
            val chips = listOf(
                Triple("STATUS", "Give me a full system status briefing.", "send"),
                Triple("AUDIT", "Run a quick security and network audit of this phone.", "send"),
                Triple("WEATHER", "What is the weather like right now?", "send"),
                Triple("FOCUS", "Turn on focus mode.", "send"),
                Triple("TIMER 5M", "Set a timer for 5 minutes labelled Focus.", "send"),
                Triple("WHATSAPP", "Write a WhatsApp message to my dad saying I will call him tonight.", "send"),
                Triple("PLAY YOUTUBE", "Play Tadipar on YouTube.", "send"),
                Triple("MISSED?", "What did I miss? Read my notifications.", "send"),
                Triple(if (state.screenSharing) "LOOK AT SCREEN" else "SEE SCREEN", "Look at my screen and tell me what is on it.", "screen"),
                Triple("MEMORY", "", "memory"),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
            ) {
                items(chips) { (label, prompt, action) ->
                    QuickChip(
                        label = label,
                        onClick = {
                            when (action) {
                                "memory" -> onOpenMemory()
                                "screen" -> {
                                    if (state.screenSharing) {
                                        if (!state.isBusy) vm.send(prompt)
                                    } else {
                                        onToggleScreenShare()
                                    }
                                }
                                else -> if (!state.isBusy && prompt.isNotBlank()) vm.send(prompt)
                            }
                        },
                    )
                }
            }

            CommandBar(
                value = state.draft,
                onValueChange = { vm.onDraftChange(it) },
                placeholder = "Enter a command",
                isListening = state.isListening,
                partialText = state.partialText,
                isBusy = state.isBusy,
                onSend = { if (state.isBusy) vm.stopEverything() else vm.send() },
                onMic = onMic,
            )
        }
    }
}
