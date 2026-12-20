package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.UltronState
import ai.enternalrev.ultron.UltronViewModel
import ai.enternalrev.ultron.data.CustomProvider
import ai.enternalrev.ultron.data.GEMINI_MODELS
import ai.enternalrev.ultron.data.PROVIDER_GEMINI
import ai.enternalrev.ultron.data.PROVIDER_PROTOCOLS
import ai.enternalrev.ultron.data.REPLY_STYLES
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.CloudQueue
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
private fun providerFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LocalHud.current.accent.copy(alpha = 0.7f),
    unfocusedBorderColor = LocalHud.current.line,
    focusedContainerColor = LocalHud.current.panel,
    unfocusedContainerColor = LocalHud.current.panel,
    cursorColor = LocalHud.current.accent,
)

@Composable
private fun providerSliderColors() = SliderDefaults.colors(
    thumbColor = LocalHud.current.accent,
    activeTrackColor = LocalHud.current.accent,
    inactiveTrackColor = LocalHud.current.panelHi,
)

@Composable
private fun SmallButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    filled: Boolean = false,
    danger: Boolean = false,
    icon: ImageVector? = null,
) {
    val hud = LocalHud.current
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
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = hud.accent,
                contentColor = hud.onAccent,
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
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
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

/**
 * UPLINK section: built-in Gemini + any number of user-added providers
 * (FreeLLMAPI, OpenRouter, Groq, Ollama, any OpenAI-compatible gateway).
 */
@Composable
fun UplinkSection(state: UltronState, vm: UltronViewModel) {
    val hud = LocalHud.current
    val s = state.settings
    val uri = LocalUriHandler.current

    val activeCustom = if (s.activeProviderId == PROVIDER_GEMINI) {
        null
    } else {
        s.customProviders.firstOrNull { it.id == s.activeProviderId }
    }
    val isGemini = activeCustom == null
    val activeProtocol = activeCustom?.protocol ?: "gemini"
    val activeModel = activeCustom?.model ?: s.model

    var keyInput by remember(s.activeProviderId) { mutableStateOf("") }
    var keyVisible by remember { mutableStateOf(false) }
    var replacingKey by remember(s.activeProviderId) { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }
    var modelInput by remember(activeModel, s.activeProviderId) { mutableStateOf(activeModel) }
    var extraInput by remember(s.extraInstructions) { mutableStateOf(s.extraInstructions) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingProvider by remember { mutableStateOf<CustomProvider?>(null) }
    var deletingProvider by remember { mutableStateOf<CustomProvider?>(null) }

    fun submitKey() {
        if (isGemini && keyInput.isBlank()) return
        vm.saveAndTestApiKey(keyInput)
        keyInput = ""
        keyVisible = false
        replacingKey = false
    }

    SettingSection(title = "Uplink", icon = Icons.Rounded.Key) {
        val statusColor = when {
            state.uplinkOk == true -> hud.text
            state.uplinkOk == false -> hud.signal
            state.hasApiKey -> hud.muted
            else -> hud.signal
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).background(statusColor, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(
                state.uplinkStatus ?: if (state.hasApiKey) "KEY STORED · NOT TESTED" else "NOT CONFIGURED",
                style = MaterialTheme.typography.labelSmall,
                color = statusColor,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))

        // ── Provider chips ────────────────────────────────────────────────
        Text("PROVIDER", style = MaterialTheme.typography.labelSmall, color = hud.muted)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QuickChip(
                label = "GEMINI",
                selected = s.activeProviderId == PROVIDER_GEMINI,
                onClick = { vm.selectProvider(PROVIDER_GEMINI) },
            )
            s.customProviders.forEach { p ->
                QuickChip(
                    label = p.name.take(16),
                    selected = s.activeProviderId == p.id,
                    onClick = { vm.selectProvider(p.id) },
                )
            }
            QuickChip(
                label = "+ ADD",
                onClick = {
                    editingProvider = null
                    showAddDialog = true
                },
            )
        }
        Spacer(Modifier.height(12.dp))

        // ── Key management ────────────────────────────────────────────────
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
                SmallButton(text = "TEST UPLINK", onClick = { vm.testUplink() }, filled = true)
                SmallButton(text = "REPLACE", onClick = { replacingKey = true })
                SmallButton(
                    text = "REMOVE",
                    onClick = {
                        vm.clearApiKey()
                        replacingKey = false
                    },
                    danger = true,
                )
            }
        } else {
            val placeholder = when {
                isGemini -> "Paste Gemini API key (AIza…)"
                activeProtocol == "openai" -> "API key (optional for local servers)"
                else -> "API key for this gateway (if required)"
            }
            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(placeholder, color = hud.dim, fontSize = 13.sp) },
                singleLine = true,
                visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                shape = RoundedCornerShape(12.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = hud.text),
                colors = providerFieldColors(),
                trailingIcon = {
                    IconButton(onClick = { keyVisible = !keyVisible }) {
                        Icon(
                            if (keyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (keyVisible) "Hide key" else "Show key",
                            tint = hud.muted,
                        )
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton(
                    text = "SAVE & TEST",
                    onClick = { submitKey() },
                    enabled = keyInput.isNotBlank() || !isGemini,
                    filled = true,
                )
                if (state.hasApiKey) {
                    SmallButton(text = "CANCEL", onClick = { replacingKey = false })
                }
                if (state.uplinkOk != true && state.uplinkStatus?.startsWith("TESTING") != true) {
                    if (!state.hasApiKey) {
                        SmallButton(text = "TEST", onClick = { vm.testUplink() })
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (isGemini) {
                    "The key is encrypted with Android Keystore and verified after saving. It is sent only to the Gemini API."
                } else {
                    "The key is encrypted with Android Keystore and sent only to ${activeCustom?.name ?: "this provider"}."
                },
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )
        }

        if (isGemini) {
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = { uri.openUri("https://aistudio.google.com/app/apikey") },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = hud.muted, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("GET A FREE KEY FROM AI STUDIO", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            }
        }

        HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 8.dp))

        // ── Model selection ───────────────────────────────────────────────
        Text("MODEL", style = MaterialTheme.typography.labelSmall, color = hud.muted)
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(
                    onClick = { modelMenu = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, hud.line),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = hud.panelHi, contentColor = hud.text),
                ) {
                    Text(
                        activeModel.ifBlank { "Choose model" },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Choose model", tint = hud.muted)
                }
                DropdownMenu(
                    expanded = modelMenu,
                    onDismissRequest = { modelMenu = false },
                    modifier = Modifier.background(hud.panel),
                ) {
                    val base = when {
                        state.availableModels.isNotEmpty() -> state.availableModels
                        isGemini -> GEMINI_MODELS
                        else -> activeCustom?.models ?: emptyList()
                    }
                    val options = (base + listOfNotNull(activeModel.takeIf { it.isNotBlank() && it !in base })).distinct()
                    if (options.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("No models yet — tap FETCH", style = MaterialTheme.typography.bodySmall, color = hud.muted) },
                            onClick = {},
                        )
                    }
                    options.forEach { m ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    m,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (m == activeModel) hud.accent else hud.text,
                                )
                            },
                            onClick = {
                                vm.updateActiveModel(m)
                                modelMenu = false
                            },
                        )
                    }
                }
            }
            SmallButton(
                text = if (state.loadingModels) "…" else "FETCH",
                onClick = { vm.refreshModels() },
                enabled = !state.loadingModels,
                icon = Icons.Rounded.Refresh,
            )
        }
        state.modelsStatus?.let { status ->
            Spacer(Modifier.height(6.dp))
            Text(
                status,
                style = MaterialTheme.typography.labelSmall,
                color = if (status.contains("FAILED")) hud.signal else hud.muted,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = modelInput,
                onValueChange = { modelInput = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("Custom model ID", color = hud.dim, fontSize = 13.sp) },
                shape = RoundedCornerShape(12.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = hud.text),
                colors = providerFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
            SmallButton(
                text = "SET",
                onClick = { vm.updateActiveModel(modelInput) },
                enabled = modelInput.trim().isNotBlank() && modelInput.trim() != activeModel,
                filled = true,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            if (isGemini) {
                "Gemini 2.0 models are retired. Tap FETCH to load every model your key can use, or type any model ID."
            } else {
                "Tap FETCH to read the provider's model list, or type the model ID shown on the provider's dashboard."
            },
            style = MaterialTheme.typography.bodySmall,
            color = hud.muted,
        )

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
            colors = providerSliderColors(),
        )
        Text("REPLY LENGTH", style = MaterialTheme.typography.labelSmall, color = hud.muted)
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
            colors = providerSliderColors(),
        )

        HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 8.dp))
        Text("BOSS DIRECTIVES", style = MaterialTheme.typography.labelSmall, color = hud.muted)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = extraInput,
            onValueChange = { extraInput = it.take(1200) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Extra instructions added to the system prompt…", color = hud.dim, fontSize = 13.sp) },
            shape = RoundedCornerShape(12.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(color = hud.text),
            colors = providerFieldColors(),
            minLines = 2,
            maxLines = 5,
        )
        Spacer(Modifier.height(8.dp))
        SmallButton(
            text = "SAVE DIRECTIVES",
            onClick = { vm.updateSettings(s.copy(extraInstructions = extraInput)) },
            enabled = extraInput.trim() != s.extraInstructions.trim(),
            filled = true,
        )
    }

    // ── CUSTOM PROVIDERS LIST ──────────────────────────────────────────────
    SettingSection(title = "Custom providers", icon = Icons.Rounded.CloudQueue) {
        if (s.customProviders.isEmpty()) {
            Text(
                "Add any OpenAI-compatible or Gemini-compatible endpoint — FreeLLMAPI, OpenRouter, Groq, Ollama or your own gateway. Each provider keeps its own encrypted key and model.",
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )
        } else {
            s.customProviders.forEachIndexed { index, p ->
                if (index > 0) HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 10.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            p.name.uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = hud.text,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (p.id == s.activeProviderId) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Active provider",
                                tint = hud.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = hud.accent)
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${if (p.protocol == "gemini") "GEMINI-COMPATIBLE" else "OPENAI-COMPATIBLE"}  ·  ${p.model.ifBlank { "no model" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = hud.muted,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        p.baseUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = hud.dim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallButton(
                            text = if (p.id == s.activeProviderId) "SELECTED" else "USE",
                            onClick = { vm.selectProvider(p.id) },
                            enabled = p.id != s.activeProviderId,
                            filled = p.id != s.activeProviderId,
                        )
                        SmallButton(
                            text = "EDIT",
                            onClick = {
                                editingProvider = p
                                showAddDialog = true
                            },
                            icon = Icons.Rounded.Edit,
                        )
                        SmallButton(
                            text = "DELETE",
                            onClick = { deletingProvider = p },
                            danger = true,
                            icon = Icons.Rounded.Delete,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        SmallButton(
            text = "ADD PROVIDER",
            onClick = {
                editingProvider = null
                showAddDialog = true
            },
            filled = true,
            icon = Icons.Rounded.Add,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "FreeLLMAPI tip: use the base URL from your FreeLLMAPI dashboard (it usually ends with /v1), paste your key, then tap FETCH MODELS and pick one.",
            style = MaterialTheme.typography.bodySmall,
            color = hud.muted,
        )
    }

    if (showAddDialog) {
        ProviderDialog(
            initial = editingProvider,
            vm = vm,
            onDismiss = {
                showAddDialog = false
                editingProvider = null
            },
        )
    }

    deletingProvider?.let { p ->
        AlertDialog(
            onDismissRequest = { deletingProvider = null },
            containerColor = hud.panel,
            title = { Text("DELETE ${p.name.uppercase()}?", style = MaterialTheme.typography.titleMedium, color = hud.text) },
            text = {
                Text(
                    "The provider, its model list and its encrypted key will be removed from this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = hud.muted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deleteProvider(p.id)
                        deletingProvider = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("DELETE", color = hud.signal, style = MaterialTheme.typography.labelMedium)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingProvider = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("CANCEL", color = hud.muted, style = MaterialTheme.typography.labelMedium)
                }
            },
        )
    }
}

@Composable
private fun ProviderDialog(
    initial: CustomProvider?,
    vm: UltronViewModel,
    onDismiss: () -> Unit,
) {
    val hud = LocalHud.current
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var protocol by remember { mutableStateOf(initial?.protocol ?: "openai") }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: "") }
    var model by remember { mutableStateOf(initial?.model ?: "") }
    var apiKey by remember { mutableStateOf("") }
    var keyVisible by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf(initial?.models ?: emptyList()) }
    var fetching by remember { mutableStateOf(false) }
    var fetchStatus by remember { mutableStateOf<String?>(null) }
    var modelMenu by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = hud.panel,
        title = {
            Text(
                if (initial == null) "ADD PROVIDER" else "EDIT PROVIDER",
                style = MaterialTheme.typography.titleMedium,
                color = hud.text,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Display name", color = hud.muted, fontSize = 12.sp) },
                    placeholder = { Text("FreeLLMAPI", color = hud.dim, fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = hud.text),
                    colors = providerFieldColors(),
                )
                Spacer(Modifier.height(10.dp))
                Text("PROTOCOL", style = MaterialTheme.typography.labelSmall, color = hud.muted)
                Spacer(Modifier.height(6.dp))
                SegmentedChips(
                    options = PROVIDER_PROTOCOLS,
                    selected = protocol,
                    onSelect = {
                        protocol = it
                        models = emptyList()
                        fetchStatus = null
                    },
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it.trim() },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Base URL", color = hud.muted, fontSize = 12.sp) },
                    placeholder = {
                        Text(
                            if (protocol == "openai") "https://api.example.com/v1" else "https://generativelanguage.googleapis.com",
                            color = hud.dim,
                            fontSize = 12.sp,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(color = hud.text),
                    colors = providerFieldColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("API key (optional)", color = hud.muted, fontSize = 12.sp) },
                    placeholder = {
                        Text(
                            if (initial != null) "Leave blank to keep the stored key" else "Paste key",
                            color = hud.dim,
                            fontSize = 12.sp,
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = hud.text),
                    colors = providerFieldColors(),
                    trailingIcon = {
                        IconButton(onClick = { keyVisible = !keyVisible }) {
                            Icon(
                                if (keyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (keyVisible) "Hide key" else "Show key",
                                tint = hud.muted,
                            )
                        }
                    },
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { modelMenu = true },
                            enabled = models.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, hud.line),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = hud.panelHi,
                                contentColor = hud.text,
                                disabledContentColor = hud.dim,
                            ),
                        ) {
                            Text(
                                models.size.takeIf { it > 0 }?.let { "$it models — pick one" } ?: "No models loaded",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Choose model", tint = hud.muted)
                        }
                        DropdownMenu(
                            expanded = modelMenu,
                            onDismissRequest = { modelMenu = false },
                            modifier = Modifier.background(hud.panel),
                        ) {
                            models.forEach { m ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            m,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (m == model) hud.accent else hud.text,
                                        )
                                    },
                                    onClick = {
                                        model = m
                                        modelMenu = false
                                    },
                                )
                            }
                        }
                    }
                    SmallButton(
                        text = if (fetching) "…" else "FETCH",
                        onClick = {
                            localError = null
                            if (baseUrl.isBlank()) {
                                localError = "Enter the base URL first."
                                return@SmallButton
                            }
                            fetching = true
                            fetchStatus = "LOADING MODELS…"
                            vm.fetchProviderModels(protocol, baseUrl, apiKey, initial?.id) { res ->
                                fetching = false
                                res.onSuccess { list ->
                                    models = list
                                    if (model.isBlank()) model = list.firstOrNull().orEmpty()
                                    fetchStatus = "FOUND ${list.size} MODELS"
                                }.onFailure { e ->
                                    fetchStatus = "FAILED · ${e.message?.take(140) ?: "unknown error"}"
                                }
                            }
                        },
                        enabled = !fetching && baseUrl.isNotBlank(),
                        icon = Icons.Rounded.Refresh,
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it.trim() },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Model ID", color = hud.muted, fontSize = 12.sp) },
                    placeholder = { Text("Type or fetch a model ID", color = hud.dim, fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(color = hud.text),
                    colors = providerFieldColors(),
                )
                fetchStatus?.let { status ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        status,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status.startsWith("FAILED")) hud.signal else hud.muted,
                    )
                }
                localError?.let { err ->
                    Spacer(Modifier.height(6.dp))
                    Text(err, style = MaterialTheme.typography.bodySmall, color = hud.signal)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "OpenAI-compatible endpoints use POST {base}/chat/completions. Gemini-compatible endpoints use the Google generateContent API.",
                    style = MaterialTheme.typography.bodySmall,
                    color = hud.dim,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (baseUrl.isBlank() || model.isBlank()) {
                        localError = "Base URL and model ID are required."
                        return@TextButton
                    }
                    val provider = CustomProvider(
                        id = initial?.id ?: "",
                        name = name.trim().ifBlank { "Custom provider" },
                        protocol = protocol,
                        baseUrl = baseUrl.trim(),
                        model = model.trim(),
                        models = models,
                    )
                    val rawKey = if (apiKey.isNotBlank() || initial == null) apiKey.trim() else null
                    val ok = vm.saveProvider(provider, rawKey = rawKey, activate = true)
                    if (ok) onDismiss() else localError = "Could not save the provider. Check the URL and model."
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("SAVE & TEST", color = hud.text, style = MaterialTheme.typography.labelMedium)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("CANCEL", color = hud.muted, style = MaterialTheme.typography.labelMedium)
            }
        },
    )
}
