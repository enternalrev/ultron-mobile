package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.UltronState
import ai.enternalrev.ultron.UltronViewModel
import ai.enternalrev.ultron.data.ChatMessage
import ai.enternalrev.ultron.data.ToolEvent
import ai.enternalrev.ultron.util.formatClock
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun ChatScreen(
    state: UltronState,
    vm: UltronViewModel,
    onMic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = modeColor(state.hudMode)
    var confirmClear by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("TRANSMISSION LOG", style = MaterialTheme.typography.titleLarge, color = Crimson)
                Text(
                    "${state.messages.size} entries · ${state.settings.model}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.isBusy || state.isListening || state.speaking) {
                TextButton(
                    onClick = { vm.stopEverything() },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("STOP", style = MaterialTheme.typography.labelMedium, color = Amber)
                }
            }
            IconButton(
                onClick = { if (state.messages.isNotEmpty()) confirmClear = true },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Rounded.DeleteSweep,
                    contentDescription = "Clear transmission log",
                    tint = if (state.messages.isEmpty()) OutlineDark else TextMuted,
                )
            }
        }

        state.error?.let { err ->
            InfoBanner(text = err, color = Amber, actionLabel = "DISMISS", onAction = { vm.clearError() })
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
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp),
                ) {
                    Icon(
                        Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = Crimson.copy(alpha = 0.75f),
                        modifier = Modifier.size(42.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("NO TRANSMISSIONS YET", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Tap the mic or type a directive. Ultron commands ${vm.toolSpecs.size} instruments on this phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                items(items.size) { index ->
                    when (val item = items[index]) {
                        is ChatMessage -> MessageBubble(item)
                        else -> LiveBubble(state.streamingText, state.liveTools, state.hudMode)
                    }
                }
            }
        }

        CommandBar(
            value = state.draft,
            onValueChange = { vm.onDraftChange(it) },
            placeholder = "Type a directive…",
            isListening = state.isListening,
            partialText = state.partialText,
            isBusy = state.isBusy,
            onSend = { if (state.isBusy) vm.stopEverything() else vm.send() },
            onMic = onMic,
            accent = accent,
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = Panel,
            title = { Text("ERASE LOG?", style = MaterialTheme.typography.titleMedium, color = TextPrimary) },
            text = {
                Text(
                    "Every transmission on this phone will be forgotten. Cerebro memories stay untouched.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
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
                    Text("ERASE", color = Crimson, style = MaterialTheme.typography.labelMedium)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmClear = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("CANCEL", color = TextMuted, style = MaterialTheme.typography.labelMedium)
                }
            },
        )
    }
}

@Composable
private fun MessageBubble(msg: ChatMessage) {
    val isUser = msg.role == "user"
    val isError = msg.role == "error"
    val accent = when {
        isError -> Amber
        else -> Crimson
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        if (!isUser) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isError) Amber else Crimson),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (isError) "SYSTEM FAULT" else "ULTRON",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                )
                Spacer(Modifier.width(8.dp))
                Text(formatClock(msg.time), style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
        }
        Surface(
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (isUser) 14.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 14.dp,
            ),
            color = if (isUser) PanelHi else Panel,
            border = BorderStroke(1.dp, if (isUser) OutlineDark else accent.copy(alpha = 0.35f)),
            modifier = Modifier.widthIn(max = 328.dp),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                msg.tools.forEach { ev ->
                    ToolEventCard(ev)
                    Spacer(Modifier.height(6.dp))
                }
                if (msg.text.isNotBlank()) {
                    SelectionContainer {
                        Text(
                            msg.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isError) Amber else TextPrimary,
                        )
                    }
                }
            }
        }
        if (isUser) {
            Text(
                formatClock(msg.time),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(top = 3.dp, end = 4.dp),
            )
        }
    }
}

@Composable
private fun LiveBubble(streamingText: String, tools: List<ToolEvent>, mode: String) {
    val accent = modeColor(mode)
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(12.dp),
                color = accent,
                strokeWidth = 1.5.dp,
            )
            Spacer(Modifier.width(8.dp))
            Text("ULTRON // $mode", style = MaterialTheme.typography.labelSmall, color = accent)
        }
        Surface(
            shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 4.dp, bottomEnd = 14.dp),
            color = Panel,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
            modifier = Modifier.widthIn(max = 328.dp),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                tools.forEach { ev ->
                    ToolEventCard(ev)
                    Spacer(Modifier.height(6.dp))
                }
                if (streamingText.isNotBlank()) {
                    Text(
                        streamingText + "▍",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                    )
                } else if (tools.isEmpty()) {
                    Text("Decrypting directive…", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                }
            }
        }
    }
}
