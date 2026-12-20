package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.BuildConfig
import ai.enternalrev.ultron.UltronState
import ai.enternalrev.ultron.UltronViewModel
import ai.enternalrev.ultron.data.GEMINI_MODELS
import ai.enternalrev.ultron.data.REPLY_STYLES
import ai.enternalrev.ultron.data.SPEECH_LANGS
import ai.enternalrev.ultron.data.THEMES
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    state: UltronState,
    vm: UltronViewModel,
    onOpenAbilities: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hud = LocalHud.current
    val s = state.settings
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    val scroll = rememberScrollState()

    var keyInput by remember { mutableStateOf("") }
    var keyVisible by remember { mutableStateOf(false) }
    var replacingKey by remember { mutableStateOf(false) }
    var callsign by remember(s.userName) { mutableStateOf(s.userName) }
    var wakeInput by remember(s.wakeWord) { mutableStateOf(s.wakeWord) }
    var modelMenu by remember { mutableStateOf(false) }
    var confirmClearChat by remember { mutableStateOf(false) }
    var confirmWipeMemories by remember { mutableStateOf(false) }

    fun submitKey() {
        if (keyInput.isBlank()) return
        vm.saveAndTestApiKey(keyInput)
        keyInput = ""
        keyVisible = false
        replacingKey = false
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Text("CONFIGURATION", style = MaterialTheme.typography.titleLarge, color = hud.text)
        Spacer(Modifier.height(2.dp))
        Text(
            "ULTRON MOBILE  ·  v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelSmall,
            color = hud.muted,
        )

        // ── UPLINK ──────────────────────────────────────────────────────────
        SettingSection(title = "Uplink", icon = Icons.Rounded.Key) {
            val statusColor = when {
                state.uplinkOk == true -> hud.text
                state.uplinkOk == false -> hud.signal
                state.hasApiKey -> hud.muted
                else -> hud.signal
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(7.dp)
                        .background(statusColor, CircleShape),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    state.uplinkStatus ?: if (state.hasApiKey) "KEY STORED · NOT TESTED" else "NOT CONFIGURED",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(12.dp))

            if (state.hasApiKey && !replacingKey) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(hud.panelHi, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = hud.muted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        state.keyHint.ifBlank { "••••••••" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = hud.text,
                        modifier = Modifier.weight(1f),
                    )
                    Text("SEALED", style = MaterialTheme.typography.labelSmall, color = hud.muted)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(
                        text = "TEST UPLINK",
                        onClick = { vm.testUplink() },
                        filled = true,
                    )
                    ActionButton(
                        text = "REPLACE",
                        onClick = { replacingKey = true },
                    )
                    ActionButton(
                        text = "REMOVE",
                        onClick = {
                            vm.clearApiKey()
                            replacingKey = false
                        },
                        danger = true,
                    )
                }
            } else {
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text("Paste Gemini API key (AIza…)", color = hud.dim, fontSize = 13.sp)
                    },
                    singleLine = true,
                    visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitKey() }),
                    trailingIcon = {
                        IconButton(onClick = { keyVisible = !keyVisible }) {
                            Icon(
                                if (keyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (keyVisible) "Hide key" else "Show key",
                                tint = hud.muted,
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = hud.text),
                    colors = fieldColors(),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(
                        text = "SAVE & TEST",
                        onClick = { submitKey() },
                        enabled = keyInput.isNotBlank(),
                        filled = true,
                    )
                    if (state.hasApiKey) {
                        ActionButton(text = "CANCEL", onClick = { replacingKey = false })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "The key is encrypted with Android Keystore and verified after saving. It is sent only to the Gemini API.",
                    style = MaterialTheme.typography.bodySmall,
                    color = hud.muted,
                )
            }

            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = { uri.openUri("https://aistudio.google.com/app/apikey") },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = hud.muted, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("GET A FREE KEY FROM AI STUDIO", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            }

            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 8.dp))
            Text("MODEL", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            Spacer(Modifier.height(6.dp))
            Box {
                OutlinedButton(
                    onClick = { modelMenu = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, hud.line),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = hud.panelHi, contentColor = hud.text),
                ) {
                    Text(s.model, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Choose model", tint = hud.muted)
                }
                DropdownMenu(
                    expanded = modelMenu,
                    onDismissRequest = { modelMenu = false },
                    modifier = Modifier.background(hud.panel),
                ) {
                    GEMINI_MODELS.forEach { m ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    m,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (m == s.model) hud.accent else hud.text,
                                )
                            },
                            onClick = {
                                vm.updateSettings(s.copy(model = m))
                                modelMenu = false
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                "TEMPERATURE  ·  ${"%.2f".format(s.temperature)}",
                style = MaterialTheme.typography.labelSmall,
                color = hud.muted,
            )
            Slider(
                value = s.temperature,
                onValueChange = { vm.updateSettings(s.copy(temperature = it)) },
                valueRange = 0f..1.5f,
                colors = sliderColors(),
            )
            Text(
                "REPLY LENGTH",
                style = MaterialTheme.typography.labelSmall,
                color = hud.muted,
            )
            Spacer(Modifier.height(6.dp))
            SegmentedChips(
                options = REPLY_STYLES,
                selected = s.replyStyle,
                onSelect = { vm.updateSettings(s.copy(replyStyle = it)) },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "HISTORY DEPTH  ·  ${s.historyLimit} MESSAGES",
                style = MaterialTheme.typography.labelSmall,
                color = hud.muted,
            )
            Slider(
                value = s.historyLimit.toFloat(),
                onValueChange = { vm.updateSettings(s.copy(historyLimit = it.roundToInt())) },
                valueRange = 6f..48f,
                colors = sliderColors(),
            )
        }

        // ── ALWAYS-ON ───────────────────────────────────────────────────────
        SettingSection(title = "Always-on sentry", icon = Icons.Rounded.Sensors) {
            SettingToggleRow(
                title = "Always-on wake word",
                subtitle = "Listens silently in the background for its name, then replies by voice. Shows an ongoing notification and pauses while this app is open.",
                checked = s.alwaysOn,
                onChange = { vm.setAlwaysOn(it) },
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PulsingDot(
                    color = if (state.alwaysOnRunning) hud.signal else hud.dim,
                    active = state.alwaysOnRunning,
                    size = 7,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        state.alwaysOnRunning -> "ACTIVE  ·  WAKE WORD \"${s.wakeWord.uppercase()}\""
                        s.alwaysOn -> "STARTING SENTRY…"
                        else -> "INACTIVE"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.alwaysOnRunning) hud.text else hud.muted,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text("WAKE WORD", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = wakeInput,
                    onValueChange = { wakeInput = it.take(20) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = hud.text),
                    colors = fieldColors(),
                )
                ActionButton(
                    text = "SET",
                    onClick = {
                        val w = wakeInput.trim().ifBlank { "ultron" }
                        wakeInput = w
                        vm.updateWakeWord(w)
                    },
                    enabled = wakeInput.trim().isNotBlank() && wakeInput.trim() != s.wakeWord,
                    filled = true,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Say \"${s.wakeWord}\" followed by a command, or just the wake word and wait for the prompt. Speech recognition uses Android's speech service; battery consumption is higher while active. On Android 13+, allow notifications so the sentry status is visible.",
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )
            TextButton(
                onClick = { vm.requestNotificationPermission() },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("ALLOW NOTIFICATIONS", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            }
        }

        // ── VOICE ───────────────────────────────────────────────────────────
        SettingSection(title = "Voice", icon = Icons.Rounded.GraphicEq) {
            SettingToggleRow(
                title = "Speak replies",
                subtitle = "Read every answer aloud using the Deep-Vocal voice warp.",
                checked = s.voiceReplies,
                onChange = { vm.updateSettings(s.copy(voiceReplies = it)) },
            )
            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 8.dp))
            SettingToggleRow(
                title = "Auto-listen",
                subtitle = "Re-open the microphone after a voice-initiated reply.",
                checked = s.autoListen,
                onChange = { vm.updateSettings(s.copy(autoListen = it)) },
            )
            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 8.dp))
            Text(
                "WARP INTENSITY  ·  ${(s.voiceWarp * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = hud.muted,
            )
            Slider(
                value = s.voiceWarp,
                onValueChange = { vm.updateSettings(s.copy(voiceWarp = it)) },
                valueRange = 0f..1f,
                colors = sliderColors(),
            )
            Text(
                "0% natural voice  ·  55% default  ·  100% full sub-octave",
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )
            Spacer(Modifier.height(12.dp))
            Text("RECOGNITION LANGUAGE", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            Spacer(Modifier.height(6.dp))
            SegmentedChips(
                options = SPEECH_LANGS,
                selected = s.speechLang,
                onSelect = { vm.updateSettings(s.copy(speechLang = it)) },
            )
            Spacer(Modifier.height(6.dp))
            TextButton(
                onClick = { vm.speakPreview() },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    if (state.speaking) "STOP VOICE" else "TEST VOICE",
                    style = MaterialTheme.typography.labelMedium,
                    color = hud.text,
                )
            }
        }

        // ── APPEARANCE ──────────────────────────────────────────────────────
        SettingSection(title = "Appearance", icon = Icons.Rounded.Tune) {
            Text("HUD THEME", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            Spacer(Modifier.height(6.dp))
            SegmentedChips(
                options = THEMES,
                selected = s.theme,
                onSelect = { vm.updateSettings(s.copy(theme = it)) },
            )
            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 10.dp))
            SettingToggleRow(
                title = "Reduced motion",
                subtitle = "Freezes background and HUD animations.",
                checked = s.reducedMotion,
                onChange = { vm.updateSettings(s.copy(reducedMotion = it)) },
            )
            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 8.dp))
            SettingToggleRow(
                title = "Haptic feedback",
                subtitle = "Subtle vibration on buttons and controls.",
                checked = s.haptics,
                onChange = { vm.updateSettings(s.copy(haptics = it)) },
            )
            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 8.dp))
            SettingToggleRow(
                title = "Keep screen on",
                subtitle = "Prevents the display from sleeping while ULTRON is open.",
                checked = s.keepScreenOn,
                onChange = { vm.updateSettings(s.copy(keepScreenOn = it)) },
            )
            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 10.dp))
            Text("CALLSIGN", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = callsign,
                    onValueChange = { callsign = it.take(24) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = hud.text),
                    colors = fieldColors(),
                )
                ActionButton(
                    text = "SET",
                    onClick = {
                        vm.updateSettings(s.copy(userName = callsign))
                        callsign = callsign.trim().ifBlank { "Boss" }
                    },
                    enabled = callsign.trim().isNotBlank() && callsign.trim() != s.userName,
                    filled = true,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "The name Ultron uses to address you.",
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )
        }

        // ── DATA ────────────────────────────────────────────────────────────
        SettingSection(title = "Data", icon = Icons.Rounded.Storage) {
            ActionRow(
                title = "Clear session",
                subtitle = "Remove all messages from this device.",
                onClick = { confirmClearChat = true },
            )
            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 6.dp))
            ActionRow(
                title = "Purge cache",
                subtitle = "Delete temporary files; memories and updates are kept.",
                onClick = { vm.purgeCacheNow() },
            )
            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 6.dp))
            ActionRow(
                title = "Export memories",
                subtitle = "Share the memory vault as plain text.",
                onClick = {
                    val text = vm.memoriesExportText()
                    if (text.isNotBlank()) {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "ULTRON memories")
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(Intent.createChooser(send, "Export memories"))
                    }
                },
            )
            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 6.dp))
            ActionRow(
                title = "Delete all memories",
                subtitle = "Permanently erase every entry in the vault.",
                onClick = { confirmWipeMemories = true },
                danger = true,
            )
            AnimatedVisibility(
                visible = state.dataStatus != null,
                enter = fadeIn(tween(200)) + expandVertically(tween(200)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(180)),
            ) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        state.dataStatus.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = hud.muted,
                    )
                }
            }
        }

        // ── SYSTEM ──────────────────────────────────────────────────────────
        SettingSection(title = "System", icon = Icons.Rounded.SystemUpdate) {
            ActionRow(
                title = "Capabilities",
                subtitle = "${vm.toolSpecs.size} on-device instruments",
                onClick = onOpenAbilities,
                trailingIcon = Icons.Rounded.Memory,
            )
            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 6.dp))
            SettingToggleRow(
                title = "Auto-check updates",
                subtitle = "Check GitHub Releases when ULTRON launches.",
                checked = s.autoCheckUpdates,
                onChange = { vm.updateSettings(s.copy(autoCheckUpdates = it)) },
            )
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActionButton(
                    text = "CHECK UPDATES",
                    onClick = { vm.checkForUpdates() },
                    icon = Icons.Rounded.Refresh,
                )
                state.update?.let { up ->
                    ActionButton(
                        text = if (state.updateProgress != null) {
                            "${((state.updateProgress ?: 0f) * 100).roundToInt()}%"
                        } else {
                            "INSTALL v${up.version}"
                        },
                        onClick = { vm.downloadAndInstallUpdate() },
                        enabled = state.updateProgress == null,
                        filled = true,
                        icon = Icons.Rounded.Download,
                    )
                }
            }
            state.updateStatus?.let { status ->
                Text(
                    status,
                    style = MaterialTheme.typography.labelSmall,
                    color = hud.muted,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            state.updateProgress?.let { p ->
                LinearProgressIndicator(
                    progress = { p },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    color = hud.accent,
                    trackColor = hud.panelHi,
                )
            }
        }

        // ── ABOUT ───────────────────────────────────────────────────────────
        SettingSection(title = "About", icon = Icons.Rounded.Info) {
            Text("ULTRON MOBILE", style = MaterialTheme.typography.titleMedium, color = hud.text)
            Spacer(Modifier.height(4.dp))
            Text(
                "Version ${BuildConfig.VERSION_NAME}  ·  Native Android\nKotlin, Jetpack Compose, Gemini function calling.\n${vm.toolSpecs.size} on-device instruments and a local memory vault.",
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )
            Spacer(Modifier.height(6.dp))
            TextButton(
                onClick = { uri.openUri("https://github.com/enternalrev/ultron-mobile") },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = hud.muted, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("GITHUB  ·  enternalrev/ultron-mobile", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            }
            Text(
                "Inspired by AbuZar-Ansarii/Ultron (MIT). Fonts: Doto and JetBrains Mono (SIL OFL 1.1).",
                style = MaterialTheme.typography.bodySmall,
                color = hud.dim,
            )
        }

        Spacer(Modifier.height(28.dp))
    }

    if (confirmClearChat) {
        ConfirmDialog(
            title = "CLEAR SESSION?",
            body = "All messages on this device will be removed. Stored memories are not affected.",
            confirmLabel = "CLEAR",
            onConfirm = {
                vm.clearChat()
                confirmClearChat = false
            },
            onDismiss = { confirmClearChat = false },
        )
    }
    if (confirmWipeMemories) {
        ConfirmDialog(
            title = "DELETE ALL MEMORIES?",
            body = "Every entry in the memory vault will be permanently erased. This cannot be undone.",
            confirmLabel = "DELETE ALL",
            onConfirm = {
                vm.deleteAllMemories()
                confirmWipeMemories = false
            },
            onDismiss = { confirmWipeMemories = false },
        )
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LocalHud.current.accent.copy(alpha = 0.7f),
    unfocusedBorderColor = LocalHud.current.line,
    focusedContainerColor = LocalHud.current.panel,
    unfocusedContainerColor = LocalHud.current.panel,
    cursorColor = LocalHud.current.accent,
)

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = LocalHud.current.accent,
    activeTrackColor = LocalHud.current.accent,
    inactiveTrackColor = LocalHud.current.panelHi,
)

@Composable
private fun ActionButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    filled: Boolean = false,
    danger: Boolean = false,
    icon: ImageVector? = null,
) {
    val hud = LocalHud.current
    val container = when {
        danger -> Color.Transparent
        filled -> hud.accent
        else -> Color.Transparent
    }
    val content = when {
        !enabled -> hud.dim
        danger -> hud.signal
        filled -> hud.onAccent
        else -> hud.text
    }
    if (filled) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = container,
                contentColor = content,
                disabledContainerColor = hud.panelHi,
                disabledContentColor = hud.dim,
            ),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            border = BorderStroke(1.dp, if (danger) hud.signal.copy(alpha = 0.5f) else hud.line),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.Transparent,
                contentColor = content,
                disabledContentColor = hud.dim,
            ),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun ActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    danger: Boolean = false,
    trailingIcon: ImageVector? = null,
) {
    val hud = LocalHud.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable(role = Role.Button, onClickLabel = title, onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = if (danger) hud.signal else hud.text,
            )
            Spacer(Modifier.height(3.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = hud.muted)
        }
        Spacer(Modifier.width(10.dp))
        Icon(
            trailingIcon ?: Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = if (danger) hud.signal else hud.dim,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val hud = LocalHud.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = hud.panel,
        title = { Text(title, style = MaterialTheme.typography.titleMedium, color = hud.text) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = hud.muted) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(confirmLabel, color = hud.signal, style = MaterialTheme.typography.labelMedium)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("CANCEL", color = hud.muted, style = MaterialTheme.typography.labelMedium)
            }
        },
    )
}
