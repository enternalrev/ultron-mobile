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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun MemoryScreen(
    state: UltronState,
    vm: UltronViewModel,
    modifier: Modifier = Modifier,
) {
    val hud = LocalHud.current
    LaunchedEffect(Unit) { vm.refreshMemories() }

    Column(modifier.fillMaxSize()) {
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
        ) {
            Text("MEMORY", style = MaterialTheme.typography.titleLarge, color = hud.text)
            Spacer(Modifier.height(2.dp))
            Text(
                "LOCAL VAULT  ·  ${state.memories.size} ENTRIES",
                style = MaterialTheme.typography.labelSmall,
                color = hud.muted,
            )
        }

        OutlinedTextField(
            value = state.memoryQuery,
            onValueChange = { vm.setMemoryQuery(it) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            placeholder = { Text("Search memories", color = hud.dim, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = hud.muted) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = hud.text),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = hud.accent.copy(alpha = 0.7f),
                unfocusedBorderColor = hud.line,
                focusedContainerColor = hud.panel,
                unfocusedContainerColor = hud.panel,
                cursorColor = hud.accent,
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
                EmptyState(
                    icon = Icons.Rounded.Psychology,
                    title = if (state.memoryQuery.isBlank()) "No memories" else "No matches",
                    subtitle = "Ask Ultron to remember a fact or preference. It will be stored here and recalled in future sessions.",
                )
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
                    Box(Modifier.animateItem()) {
                        MemoryCard(item = item, onDelete = { vm.deleteMemory(item.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryCard(item: MemoryItem, onDelete: () -> Unit) {
    val hud = LocalHud.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = hud.panel,
        border = BorderStroke(1.dp, hud.line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = hud.panel,
                        border = BorderStroke(1.dp, hud.line),
                    ) {
                        Text(
                            item.category.uppercase(Locale.ROOT),
                            style = MaterialTheme.typography.labelSmall,
                            color = hud.muted,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "#${item.id}",
                        style = MaterialTheme.typography.labelSmall,
                        color = hud.dim,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(item.key, style = MaterialTheme.typography.titleMedium, color = hud.text)
                Spacer(Modifier.height(4.dp))
                Text(item.value, style = MaterialTheme.typography.bodySmall, color = hud.muted)
                Spacer(Modifier.height(8.dp))
                Text(
                    formatStamp(item.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = hud.dim,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "Delete memory ${item.id}",
                    tint = hud.dim,
                )
            }
        }
    }
}
