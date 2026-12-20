package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.UltronState
import ai.enternalrev.ultron.UltronViewModel
import ai.enternalrev.ultron.data.ChatMessage
import ai.enternalrev.ultron.data.ToolEvent
import ai.enternalrev.ultron.util.formatClock
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun ChatScreen(
    state: UltronState,
    vm: UltronViewModel,
    onMic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hud = LocalHud.current
    val accent = modeColor(state.hudMode)
    val context = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("SESSION", style = MaterialTheme.typography.titleLarge, color = hud.text)
                Text(
                    "${state.messages.size} messages  ·  ${state.activeProviderName}  ·  ${state.activeModel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = hud.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.isBusy || state.isListening || state.speaking) {
                TextButton(
                    onClick = { vm.stopEverything() },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("STOP", style = MaterialTheme.typography.labelMedium, color = hud.signal)
                }
            }
            IconButton(
                onClick = {
                    val text = vm.sessionExportText()
                    if (text.isNotBlank()) {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "ULTRON session log")
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(Intent.createChooser(send, "Export session"))
                    }
                },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Rounded.Share,
                    contentDescription = "Export session",
                    tint = if (state.messages.isEmpty()) hud.dim.copy(alpha = 0.5f) else hud.muted,
                )
            }
            IconButton(
                onClick = { if (state.messages.isNotEmpty()) confirmClear = true },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Rounded.DeleteSweep,
                    contentDescription = "Clear session",
                    tint = if (state.messages.isEmpty()) hud.dim.copy(alpha = 0.5f) else hud.muted,
                )
            }
        }

        AnimatedVisibility(
            visible = state.error != null,
            enter = fadeIn(tween(200)) + expandVertically(tween(200)),
            exit = fadeOut(tween(150)) + shrinkVertically(tween(180)),
        ) {
            state.error?.let { err ->
                InfoBanner(text = err, tone = hud.signal, actionLabel = "DISMISS", onAction = { vm.clearError() })
            }
        }

        val items: List<Any> = buildList {
            if (state.isBusy) add("live")
            state.messages.asReversed().forEach { add(it) }
        }
        val listState = rememberLazyListState()
        LaunchedEffect(items.size, state.streamingText.length, state.liveTools.size) {
            if (items.isNotEmpty()) listState.scrollToItem(0)
        }

        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = Icons.Rounded.Forum,
                    title = "No messages",
                    subtitle = "Tap the microphone or type a command. ${vm.toolSpecs.size} on-device instruments are available.",
                )
            }
        } else {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                items(items.size) { index ->
                    Box(Modifier.animateItem()) {
                        when (val item = items[index]) {
                            is ChatMessage -> MessageBubble(item)
                            else -> LiveBubble(state.streamingText, state.liveTools, state.hudMode)
                        }
                    }
                }
            }
        }

        CommandBar(
            value = state.draft,
            onValueChange = { vm.onDraftChange(it) },
            placeholder = "Type a command",
            isListening = state.isListening,
            partialText = state.partialText,
            isBusy = state.isBusy,
            onSend = { if (state.isBusy) vm.stopEverything() else vm.send() },
            onMic = onMic,
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = hud.panel,
            title = { Text("CLEAR SESSION?", style = MaterialTheme.typography.titleMedium, color = hud.text) },
            text = {
                Text(
                    "All messages on this device will be removed. Stored memories are not affected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = hud.muted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.clearChat()
                        confirmClear = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("CLEAR", color = hud.signal, style = MaterialTheme.typography.labelMedium)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmClear = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("CANCEL", color = hud.muted, style = MaterialTheme.typography.labelMedium)
                }
            },
        )
    }
}

@Composable
private fun MessageBubble(msg: ChatMessage) {
    val hud = LocalHud.current
    val isUser = msg.role == "user"
    val isError = msg.role == "error"
    val accent = if (isError) hud.signal else if (isUser) hud.muted else hud.text
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        if (!isUser) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    if (isError) "SYSTEM" else "ULTRON",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                )
                Spacer(Modifier.width(8.dp))
                Text(formatClock(msg.time), style = MaterialTheme.typography.labelSmall, color = hud.dim)
            }
        }
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp,
            ),
            color = if (isUser) hud.panelHi else hud.panel,
            border = BorderStroke(1.dp, if (isUser) hud.line else hud.line.copy(alpha = 0.8f)),
            modifier = Modifier.widthIn(max = 330.dp),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                msg.tools.forEach { ev ->
                    ToolEventCard(ev)
                    Spacer(Modifier.height(6.dp))
                }
                if (msg.text.isNotBlank()) {
                    SelectionContainer {
                        Text(
                            msg.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isError) hud.signal else hud.text,
                        )
                    }
                }
            }
        }
        if (isUser) {
            Text(
                formatClock(msg.time),
                style = MaterialTheme.typography.labelSmall,
                color = hud.dim,
                modifier = Modifier.padding(top = 4.dp, end = 4.dp),
            )
        }
    }
}

@Composable
private fun LiveBubble(streamingText: String, tools: List<ToolEvent>, mode: String) {
    val hud = LocalHud.current
    val accent = modeColor(mode)
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        ) {
            PulsingDot(accent, active = true, size = 6)
            Spacer(Modifier.width(7.dp))
            Text("ULTRON  //  ${modeLabel(mode)}", style = MaterialTheme.typography.labelSmall, color = accent)
        }
        Surface(
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp),
            color = hud.panel,
            border = BorderStroke(1.dp, hud.line),
            modifier = Modifier.widthIn(max = 330.dp),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                tools.forEach { ev ->
                    ToolEventCard(ev)
                    Spacer(Modifier.height(6.dp))
                }
                if (streamingText.isNotBlank()) {
                    Text(
                        streamingText + "▍",
                        style = MaterialTheme.typography.bodyMedium,
                        color = hud.text,
                    )
                } else if (tools.isEmpty()) {
                    TypingDots()
                }
            }
        }
    }
}

@Composable
private fun TypingDots() {
    val hud = LocalHud.current
    val transition = rememberInfiniteTransition(label = "typing")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(20.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        for (i in 0 until 3) {
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 520, delayMillis = i * 140),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "typing-dot-$i",
            )
            Box(
                Modifier
                    .size(5.dp)
                    .graphicsLayer { this.alpha = alpha }
                    .clip(CircleShape)
                    .background(hud.muted),
            )
        }
    }
}
