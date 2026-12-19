package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.BuildConfig
import ai.enternalrev.ultron.UltronState
import ai.enternalrev.ultron.UltronViewModel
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

@Composable
fun HomeScreen(
    state: UltronState,
    vm: UltronViewModel,
    onMic: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenMemory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = modeColor(state.hudMode)
    Column(modifier.fillMaxSize()) {
        // ── Header ──────────────────────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("ULTRON", style = MaterialTheme.typography.headlineMedium, color = Crimson)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "MOBILE",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Text(
                    "NO STRINGS · v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
            }
            ModePill(state.hudMode, accent)
        }

        Text(
            state.deviceLine,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
        )

        // ── Holographic face ────────────────────────────────────────────────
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
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(state.hudMode, style = MaterialTheme.typography.titleLarge, color = accent)
                Spacer(Modifier.height(2.dp))
                Text(state.statusLine, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
        }

        // ── Banners ─────────────────────────────────────────────────────────
        state.error?.let { err ->
            InfoBanner(
                text = err,
                color = Amber,
                actionLabel = "DISMISS",
                onAction = { vm.clearError() },
            )
        }
        state.update?.let { up ->
            InfoBanner(
                text = if (state.updateProgress != null) {
                    "DOWNLOADING v${up.version} · ${((state.updateProgress ?: 0f) * 100).toInt()}%"
                } else {
                    "UPDATE v${up.version} READY TO INSTALL"
                },
                color = Cyan,
                actionLabel = if (state.updateProgress != null) "…" else "UPDATE",
                onAction = { if (state.updateProgress == null) vm.downloadAndInstallUpdate() },
            )
        }

        // ── Last transmission preview ───────────────────────────────────────
        val last = state.lastReply
        val previewText = when {
            state.isBusy && state.streamingText.isNotBlank() -> state.streamingText
            state.isBusy -> "Processing your directive…"
            last != null -> last.text
            else -> null
        }
        if (previewText != null) {
            Surface(
                onClick = onOpenChat,
                shape = RoundedCornerShape(14.dp),
                color = Panel,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (state.isBusy) "ULTRON // PROCESSING" else "ULTRON // LAST TRANSMISSION",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "OPEN LOG ›",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        previewText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // ── Quick directives ────────────────────────────────────────────────
        val chips = listOf<Pair<String, String?>>(
            "STATUS BRIEFING" to "Give me a full system status briefing.",
            "CYBER SCAN" to "Run a quick security and network audit of this phone.",
            "WEATHER" to "What is the weather like right now?",
            "FOCUS MODE" to "Turn on focus mode.",
            "5 MIN TIMER" to "Set a timer for 5 minutes labelled Focus.",
            "CEREBRO" to null,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
        ) {
            items(chips) { (label, prompt) ->
                QuickChip(
                    label = label,
                    accent = accent,
                    onClick = {
                        if (prompt == null) onOpenMemory() else vm.send(prompt)
                    },
                )
            }
        }

        // ── Command bar ─────────────────────────────────────────────────────
        CommandBar(
            value = state.draft,
            onValueChange = { vm.onDraftChange(it) },
            placeholder = "Speak or type a directive…",
            isListening = state.isListening,
            partialText = state.partialText,
            isBusy = state.isBusy,
            onSend = {
                if (state.isBusy) vm.stopEverything() else vm.send()
            },
            onMic = onMic,
            accent = accent,
        )
    }
}
