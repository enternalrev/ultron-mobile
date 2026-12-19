package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.BuildConfig
import ai.enternalrev.ultron.UltronState
import ai.enternalrev.ultron.UltronViewModel
import ai.enternalrev.ultron.data.GEMINI_MODELS
import ai.enternalrev.ultron.data.SPEECH_LANGS
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
    val s = state.settings
    val uri = LocalUriHandler.current
    val scroll = rememberScrollState()

    var keyInput by remember { mutableStateOf("") }
    var keyVisible by remember { mutableStateOf(false) }
    var keyJustSaved by remember { mutableStateOf(false) }
    var callsign by remember(s.userName) { mutableStateOf(s.userName) }
    var modelMenu by remember { mutableStateOf(false) }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text("SYSTEM CONFIG", style = MaterialTheme.typography.titleLarge, color = Crimson)
        Text(
            "ULTRON MOBILE · v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )

        // ── Gemini uplink ───────────────────────────────────────────────────
        SettingsSection(title = "GEMINI UPLINK", icon = Icons.Rounded.Key, tint = Crimson) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .background(if (state.hasApiKey) Cyan else Amber, CircleShape),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (state.hasApiKey) "KEY SEALED IN ANDROID KEYSTORE" else "NO KEY CONFIGURED",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.hasApiKey) Cyan else Amber,
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = keyInput,
                onValueChange = {
                    keyInput = it
                    keyJustSaved = false
                },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        if (state.hasApiKey) "Paste a new key to replace…" else "AIza…",
                        color = TextMuted,
                        fontSize = 13.sp,
                    )
                },
                singleLine = true,
                visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (keyInput.isNotBlank()) {
                        vm.saveApiKey(keyInput)
                        keyInput = ""
                        keyJustSaved = true
                    }
                }),
                trailingIcon = {
                    IconButton(onClick = { keyVisible = !keyVisible }) {
                        Icon(
                            if (keyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (keyVisible) "Hide API key" else "Show API key",
                            tint = TextMuted,
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                colors = fieldColors(Crimson),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        if (keyInput.isNotBlank()) {
                            vm.saveApiKey(keyInput)
                            keyInput = ""
                            keyJustSaved = true
                        }
                    },
                    enabled = keyInput.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Crimson,
                        contentColor = OnCrimson,
                        disabledContainerColor = PanelHi,
                        disabledContentColor = TextMuted,
                    ),
                ) {
                    Text("SEAL KEY", style = MaterialTheme.typography.labelMedium)
                }
                if (state.hasApiKey) {
                    TextButton(
                        onClick = {
                            vm.clearApiKey()
                            keyJustSaved = false
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("REMOVE", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                    }
                }
            }
            if (keyJustSaved) {
                Text(
                    "KEY SEALED. ULTRON IS LISTENING.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Cyan,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            TextButton(
                onClick = { uri.openUri("https://aistudio.google.com/app/apikey") },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = Cyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("GET A FREE KEY FROM AI STUDIO", style = MaterialTheme.typography.labelSmall, color = Cyan)
            }
            Text("MODEL", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Spacer(Modifier.height(4.dp))
            Box {
                OutlinedButton(
                    onClick = { modelMenu = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, OutlineDark),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Panel, contentColor = TextPrimary),
                ) {
                    Text(s.model, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Choose model", tint = TextMuted)
                }
                DropdownMenu(
                    expanded = modelMenu,
                    onDismissRequest = { modelMenu = false },
                    modifier = Modifier.background(Panel),
                ) {
                    GEMINI_MODELS.forEach { m ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    m,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (m == s.model) Crimson else TextPrimary,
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
        }

        // ── Voice chassis ───────────────────────────────────────────────────
        SettingsSection(title = "VOICE CHASSIS", icon = Icons.Rounded.GraphicEq, tint = Cyan) {
            SettingToggleRow(
                title = "SPEAK REPLIES",
                subtitle = "Ultron reads every answer aloud through the Deep-Vocal warp.",
                checked = s.voiceReplies,
                onChange = { vm.updateSettings(s.copy(voiceReplies = it)) },
            )
            HorizontalDivider(color = OutlineDark, modifier = Modifier.padding(vertical = 8.dp))
            Text(
                "WARP INTENSITY · ${(s.voiceWarp * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
            Slider(
                value = s.voiceWarp,
                onValueChange = { vm.updateSettings(s.copy(voiceWarp = it)) },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = Crimson,
                    activeTrackColor = Crimson,
                    inactiveTrackColor = PanelHi,
                ),
            )
            Text(
                "0% natural voice · 55% Spader chassis · 100% full sub-octave growl",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            Spacer(Modifier.height(10.dp))
            Text("RECOGNITION LANGUAGE", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SPEECH_LANGS.forEach { (code, label) ->
                    QuickChip(
                        label = label,
                        accent = Cyan,
                        selected = s.speechLang == code,
                        onClick = { vm.updateSettings(s.copy(speechLang = code)) },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            TextButton(
                onClick = { vm.speakPreview() },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    if (state.speaking) "STOP VOICE" else "TEST VOICE CHASSIS",
                    style = MaterialTheme.typography.labelMedium,
                    color = Cyan,
                )
            }
        }

        // ── Interface ───────────────────────────────────────────────────────
        SettingsSection(title = "INTERFACE", icon = Icons.Rounded.Tune, tint = Violet) {
            Text("BOSS CALLSIGN", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Spacer(Modifier.height(4.dp))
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
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                    colors = fieldColors(Violet),
                )
                Button(
                    onClick = {
                        vm.updateSettings(s.copy(userName = callsign))
                        callsign = callsign.trim().ifBlank { "Boss" }
                    },
                    enabled = callsign.trim().isNotBlank() && callsign.trim() != s.userName,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Violet,
                        contentColor = Void,
                        disabledContainerColor = PanelHi,
                        disabledContentColor = TextMuted,
                    ),
                ) {
                    Text("SET", style = MaterialTheme.typography.labelMedium)
                }
            }
            HorizontalDivider(color = OutlineDark, modifier = Modifier.padding(vertical = 8.dp))
            SettingToggleRow(
                title = "REDUCED MOTION",
                subtitle = "Freeze the HUD animation phase for calmer frames.",
                checked = s.reducedMotion,
                onChange = { vm.updateSettings(s.copy(reducedMotion = it)) },
            )
        }

        // ── System ──────────────────────────────────────────────────────────
        SettingsSection(title = "SYSTEM", icon = Icons.Rounded.SystemUpdate, tint = Amber) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(role = Role.Button, onClickLabel = "Open the arsenal", onClick = onOpenAbilities),
            ) {
                Icon(Icons.Rounded.Memory, contentDescription = null, tint = Amber, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("ARSENAL", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        "${vm.toolSpecs.size} on-device instruments",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
                Text("›", style = MaterialTheme.typography.titleLarge, color = TextMuted)
            }
            HorizontalDivider(color = OutlineDark, modifier = Modifier.padding(vertical = 6.dp))
            SettingToggleRow(
                title = "AUTO-CHECK UPDATES",
                subtitle = "Look for new GitHub releases on launch.",
                checked = s.autoCheckUpdates,
                onChange = { vm.updateSettings(s.copy(autoCheckUpdates = it)) },
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                OutlinedButton(
                    onClick = { vm.checkForUpdates() },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, OutlineDark),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Panel, contentColor = TextPrimary),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Amber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("CHECK UPDATES", style = MaterialTheme.typography.labelMedium)
                }
                state.update?.let { up ->
                    Button(
                        onClick = { vm.downloadAndInstallUpdate() },
                        enabled = state.updateProgress == null,
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Cyan,
                            contentColor = Void,
                            disabledContainerColor = PanelHi,
                            disabledContentColor = TextMuted,
                        ),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        val pct = state.updateProgress
                        Text(
                            if (pct != null) "${(pct * 100).roundToInt()}%" else "INSTALL v${up.version}",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
            state.updateStatus?.let { status ->
                Text(
                    status,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            state.updateProgress?.let { p ->
                LinearProgressIndicator(
                    progress = { p },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    color = Cyan,
                    trackColor = PanelHi,
                )
            }
            TextButton(
                onClick = { uri.openUri("https://github.com/enternalrev/ultron-mobile") },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("GITHUB · enternalrev/ultron-mobile", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            "Mobile port inspired by AbuZar-Ansarii/Ultron (MIT). No strings attached.",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun fieldColors(accent: Color) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = accent,
    unfocusedBorderColor = OutlineDark,
    focusedContainerColor = Panel,
    unfocusedContainerColor = Panel,
    cursorColor = accent,
)

@Composable
private fun SettingsSection(
    title: String,
    icon: ImageVector,
    tint: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    Spacer(Modifier.height(18.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.labelLarge, color = tint)
    }
    Spacer(Modifier.height(8.dp))
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Panel,
        border = BorderStroke(1.dp, OutlineDark),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), content = content)
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch, onClickLabel = title, onClick = { onChange(!checked) })
            .padding(vertical = 4.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnCrimson,
                checkedTrackColor = Crimson,
                checkedBorderColor = Crimson,
                uncheckedThumbColor = TextMuted,
                uncheckedTrackColor = PanelHi,
                uncheckedBorderColor = OutlineDark,
            ),
        )
    }
}
