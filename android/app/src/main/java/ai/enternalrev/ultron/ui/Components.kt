package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.data.ToolEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

fun toolIcon(name: String): ImageVector = when (name) {
    "get_device_status" -> Icons.Rounded.PhoneAndroid
    "set_torch" -> Icons.Rounded.FlashlightOn
    "set_volume" -> Icons.Rounded.VolumeUp
    "media_control" -> Icons.Rounded.MusicNote
    "set_ringer_mode" -> Icons.Rounded.NotificationsActive
    "set_brightness" -> Icons.Rounded.Brightness6
    "open_app", "list_apps" -> Icons.Rounded.Apps
    "open_url", "fetch_webpage" -> Icons.Rounded.Public
    "web_search" -> Icons.Rounded.Search
    "get_weather" -> Icons.Rounded.Cloud
    "save_memory", "recall_memory" -> Icons.Rounded.Psychology
    "delete_memory" -> Icons.Rounded.Delete
    "set_timer" -> Icons.Rounded.Timer
    "send_sms" -> Icons.Rounded.Sms
    "open_dialer" -> Icons.Rounded.Call
    "open_system_screen" -> Icons.Rounded.Settings
    "clipboard" -> Icons.Rounded.ContentCopy
    "focus_mode" -> Icons.Rounded.DoNotDisturbOn
    "purge_cache" -> Icons.Rounded.CleaningServices
    else -> Icons.Rounded.Bolt
}

@Composable
fun ModePill(mode: String, accent: Color = modeColor(mode), modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                mode.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelMedium,
                color = accent,
            )
        }
    }
}

@Composable
fun QuickChip(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) accent else Panel,
        border = BorderStroke(1.dp, if (selected) accent else OutlineDark),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) OnCrimson else TextPrimary,
            )
        }
    }
}

@Composable
fun InfoBanner(
    text: String,
    color: Color,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onAction,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium, color = color)
            }
        }
    }
}

@Composable
fun ToolEventCard(event: ToolEvent, modifier: Modifier = Modifier) {
    val tint = if (event.ok) Cyan else Amber
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = tint.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                toolIcon(event.name),
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    event.name.uppercase(Locale.ROOT).replace('_', ' '),
                    style = MaterialTheme.typography.labelSmall,
                    color = tint,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    event.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                if (event.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = if (event.ok) "Executed" else "Failed",
                tint = tint,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
fun MicButton(
    isListening: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (isListening) accent else PanelHi
    val fg = if (isListening) OnCrimson else accent
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.5.dp, accent.copy(alpha = if (isListening) 1f else 0.6f), CircleShape)
            .clickable(
                role = Role.Button,
                onClickLabel = if (isListening) "Stop listening" else "Speak to Ultron",
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
            contentDescription = if (isListening) "Stop listening" else "Speak to Ultron",
            tint = fg,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
fun CommandBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    isListening: Boolean,
    partialText: String,
    isBusy: Boolean,
    onSend: () -> Unit,
    onMic: () -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = if (isListening && partialText.isNotBlank()) partialText else value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            placeholder = {
                Text(
                    if (isListening) "Listening…" else placeholder,
                    color = TextMuted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
            enabled = !isListening,
            maxLines = 4,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accent,
                unfocusedBorderColor = OutlineDark,
                focusedContainerColor = Panel,
                unfocusedContainerColor = Panel,
                disabledContainerColor = Panel,
                disabledBorderColor = accent.copy(alpha = 0.6f),
                disabledTextColor = TextPrimary,
                cursorColor = accent,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (value.isNotBlank() && !isBusy) onSend() }),
        )
        MicButton(
            isListening = isListening,
            accent = accent,
            onClick = onMic,
            modifier = Modifier.size(52.dp),
        )
        val canSend = value.isNotBlank() && !isBusy && !isListening
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(if (canSend) accent else PanelHi)
                .border(1.5.dp, if (canSend) accent else OutlineDark, CircleShape)
                .clickable(
                    enabled = canSend,
                    role = Role.Button,
                    onClickLabel = "Send directive",
                    onClick = onSend,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Bolt,
                contentDescription = "Send directive",
                tint = if (canSend) OnCrimson else TextMuted,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
