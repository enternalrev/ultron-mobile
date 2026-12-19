package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.UltronState
import ai.enternalrev.ultron.UltronViewModel
import ai.enternalrev.ultron.data.MemoryItem
import ai.enternalrev.ultron.util.formatStamp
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun MemoryScreen(
    state: UltronState,
    vm: UltronViewModel,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) { vm.refreshMemories() }

    Column(modifier.fillMaxSize()) {
        Column(
            Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 6.dp),
        ) {
            Text("CEREBRO", style = MaterialTheme.typography.titleLarge, color = Crimson)
            Text(
                "NEURAL MEMORY VAULT · ${state.memories.size} ENTRIES",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
        }

        OutlinedTextField(
            value = state.memoryQuery,
            onValueChange = { vm.setMemoryQuery(it) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            placeholder = { Text("Search memories…", color = TextMuted, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Cyan,
                unfocusedBorderColor = OutlineDark,
                focusedContainerColor = Panel,
                unfocusedContainerColor = Panel,
                cursorColor = Cyan,
            ),
        )
        Spacer(Modifier.height(8.dp))

        if (state.memories.isEmpty()) {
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
                        Icons.Rounded.Psychology,
                        contentDescription = null,
                        tint = Crimson.copy(alpha = 0.75f),
                        modifier = Modifier.size(44.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (state.memoryQuery.isBlank()) "THE VAULT IS EMPTY" else "NO MATCHING MEMORIES",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Tell Ultron “Remember that …” and it will be stored here, then recalled in every future conversation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                items(state.memories, key = { it.id }) { item ->
                    MemoryCard(item = item, onDelete = { vm.deleteMemory(item.id) })
                }
            }
        }
    }
}

@Composable
private fun MemoryCard(item: MemoryItem, onDelete: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Panel,
        border = BorderStroke(1.dp, OutlineDark),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 2.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Crimson.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Crimson.copy(alpha = 0.5f)),
                    ) {
                        Text(
                            item.category.uppercase(Locale.ROOT),
                            style = MaterialTheme.typography.labelSmall,
                            color = Crimson,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "#${item.id}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(item.key, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(item.value, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    formatStamp(item.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "Delete memory ${item.id}",
                    tint = TextMuted,
                )
            }
        }
    }
}
