package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.data.ToolEvent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.ScreenShare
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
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
    "send_whatsapp" -> Icons.Rounded.Chat
    "see_screen" -> Icons.Rounded.ScreenShare
    "play_youtube" -> Icons.Rounded.PlayCircle
    "device_action" -> Icons.Rounded.TouchApp
    "read_screen" -> Icons.Rounded.Article
    "read_notifications" -> Icons.Rounded.Notifications
    "open_dialer" -> Icons.Rounded.Call
    "open_system_screen" -> Icons.Rounded.Settings
    "clipboard" -> Icons.Rounded.ContentCopy
    "focus_mode" -> Icons.Rounded.DoNotDisturbOn
    "purge_cache" -> Icons.Rounded.CleaningServices
    else -> Icons.Rounded.Bolt
}

/** Subtle press-scale + optional haptic feedback for tappable controls. */
@Composable
fun Modifier.pressClickable(
    enabled: Boolean = true,
    role: Role = Role.Button,
    onClickLabel: String? = null,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.955f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "press-scale",
    )
    val haptics = LocalHaptics.current
    val haptic = LocalHapticFeedback.current
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            role = role,
            onClickLabel = onClickLabel,
        ) {
            if (haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

/** A small dot that breathes while [active]. */
@Composable
fun PulsingDot(color: Color, active: Boolean, size: Int = 7, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "dot")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (active) 0.25f else 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 650 else 1600),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dot-alpha",
    )
    Box(
        modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = if (active) alpha else 0.85f)),
    )
}

@Composable
fun ModePill(mode: String, modifier: Modifier = Modifier) {
    val hud = LocalHud.current
    val accent = modeColor(mode)
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.Transparent,
        border = BorderStroke(1.dp, hud.line),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            PulsingDot(accent, active = mode.uppercase(Locale.ROOT) in setOf("LISTENING", "THINKING", "SPEAKING"))
            Spacer(Modifier.width(8.dp))
            Text(
                modeLabel(mode),
                style = MaterialTheme.typography.labelMedium,
                color = accent,
            )
        }
    }
}

@Composable
fun QuickChip(
    label: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val hud = LocalHud.current
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) hud.accent else hud.panel,
        border = BorderStroke(1.dp, if (selected) hud.accent else hud.line),
        modifier = modifier.pressClickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) hud.onAccent else hud.text,
            )
        }
    }
}

@Composable
fun InfoBanner(
    text: String,
    tone: Color,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hud = LocalHud.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = hud.panel,
        border = BorderStroke(1.dp, tone.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(tone),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = hud.text,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onAction,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium, color = tone)
            }
        }
    }
}

@Composable
fun ToolEventCard(event: ToolEvent, modifier: Modifier = Modifier) {
    val hud = LocalHud.current
    val tint = if (event.ok) hud.text else hud.signal
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, hud.line),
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
                    .size(15.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    event.name.uppercase(Locale.ROOT).replace('_', ' '),
                    style = MaterialTheme.typography.labelSmall,
                    color = hud.muted,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    event.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = hud.text,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                if (event.ok) Icons.Rounded.Check else Icons.Rounded.ErrorOutline,
                contentDescription = if (event.ok) "Executed" else "Failed",
                tint = tint,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
fun MicButton(
    isListening: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hud = LocalHud.current
    val transition = rememberInfiniteTransition(label = "mic-pulse")
    val ringScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.45f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ring-scale",
    )
    val ringAlpha by transition.animateFloat(
        initialValue = if (isListening) 0.5f else 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ring-alpha",
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        if (isListening) {
            Box(
                Modifier
                    .size(52.dp)
                    .graphicsLayer {
                        scaleX = ringScale
                        scaleY = ringScale
                        alpha = ringAlpha
                    }
                    .border(1.5.dp, hud.signal, CircleShape),
            )
        }
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(if (isListening) hud.signal else hud.panelHi)
                .border(1.dp, if (isListening) hud.signal else hud.line, CircleShape)
                .pressClickable(
                    onClickLabel = if (isListening) "Stop listening" else "Start listening",
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                contentDescription = if (isListening) "Stop listening" else "Start listening",
                tint = if (isListening) Color.White else hud.text,
                modifier = Modifier.size(22.dp),
            )
        }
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
    modifier: Modifier = Modifier,
) {
    val hud = LocalHud.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = if (isListening && partialText.isNotBlank()) partialText else value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            placeholder = {
                Text(
                    if (isListening) "Listening…" else placeholder,
                    color = hud.dim,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = hud.text),
            enabled = !isListening,
            maxLines = 4,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = hud.accent.copy(alpha = 0.7f),
                unfocusedBorderColor = hud.line,
                focusedContainerColor = hud.panel,
                unfocusedContainerColor = hud.panel,
                disabledContainerColor = hud.panel,
                disabledBorderColor = hud.signal.copy(alpha = 0.6f),
                disabledTextColor = hud.text,
                cursorColor = hud.accent,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (value.isNotBlank() && !isBusy) onSend() }),
        )
        MicButton(isListening = isListening, onClick = onMic)
        val canSend = isBusy || (value.isNotBlank() && !isListening)
        val sendBg = if (isBusy) hud.signal else if (value.isNotBlank() && !isListening) hud.accent else hud.panelHi
        val sendFg = if (isBusy) Color.White else if (value.isNotBlank() && !isListening) hud.onAccent else hud.dim
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(sendBg)
                .border(1.dp, if (canSend) sendBg else hud.line, CircleShape)
                .pressClickable(
                    enabled = canSend,
                    onClickLabel = if (isBusy) "Stop" else "Send message",
                    onClick = onSend,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (isBusy) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward,
                contentDescription = if (isBusy) "Stop" else "Send message",
                tint = sendFg,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
fun SettingSection(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit,
) {
    val hud = LocalHud.current
    Spacer(Modifier.height(22.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = hud.muted, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(title.uppercase(Locale.ROOT), style = MaterialTheme.typography.labelLarge, color = hud.muted)
    }
    Spacer(Modifier.height(10.dp))
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = hud.panel,
        border = BorderStroke(1.dp, hud.line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val hud = LocalHud.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable(
                role = Role.Switch,
                onClickLabel = title,
                onClick = { onChange(!checked) },
            )
            .padding(vertical = 6.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(title.uppercase(Locale.ROOT), style = MaterialTheme.typography.titleMedium, color = hud.text)
            Spacer(Modifier.height(3.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = hud.muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = hud.onAccent,
                checkedTrackColor = hud.accent,
                checkedBorderColor = hud.accent,
                uncheckedThumbColor = hud.muted,
                uncheckedTrackColor = hud.panelHi,
                uncheckedBorderColor = hud.line,
            ),
        )
    }
}

@Composable
fun SegmentedChips(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            QuickChip(
                label = label,
                selected = value == selected,
                onClick = { onSelect(value) },
            )
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val hud = LocalHud.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(32.dp),
    ) {
        Icon(icon, contentDescription = null, tint = hud.dim, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(14.dp))
        Text(title.uppercase(Locale.ROOT), style = MaterialTheme.typography.titleMedium, color = hud.text)
        Spacer(Modifier.height(8.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = hud.muted,
            textAlign = TextAlign.Center,
        )
    }
}
