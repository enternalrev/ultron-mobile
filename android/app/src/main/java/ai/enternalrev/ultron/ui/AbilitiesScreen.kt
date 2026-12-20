package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.UltronViewModel
import ai.enternalrev.ultron.ai.ToolSpec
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
fun AbilitiesScreen(
    vm: UltronViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hud = LocalHud.current
    val grouped = remember(vm) { vm.toolSpecs.groupBy { it.category } }

    Column(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = hud.text,
                )
            }
            Column {
                Text("CAPABILITIES", style = MaterialTheme.typography.titleLarge, color = hud.text)
                Text(
                    "${vm.toolSpecs.size} ON-DEVICE INSTRUMENTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = hud.muted,
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            grouped.forEach { (category, list) ->
                item(key = "head-$category") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                    ) {
                        Text(
                            category.uppercase(Locale.ROOT),
                            style = MaterialTheme.typography.labelLarge,
                            color = hud.text,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${list.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = hud.dim,
                        )
                    }
                }
                items(list, key = { it.name }) { tool ->
                    Box(Modifier.animateItem()) {
                        ToolSpecCard(tool)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolSpecCard(tool: ToolSpec) {
    val hud = LocalHud.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = hud.panel,
        border = BorderStroke(1.dp, hud.line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(hud.panelHi, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    toolIcon(tool.name),
                    contentDescription = null,
                    tint = hud.text,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        tool.name.uppercase(Locale.ROOT).replace('_', ' '),
                        style = MaterialTheme.typography.titleMedium,
                        color = hud.text,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        modeLabel(tool.mode),
                        style = MaterialTheme.typography.labelSmall,
                        color = hud.dim,
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(tool.description, style = MaterialTheme.typography.bodySmall, color = hud.muted)
            }
        }
    }
}
