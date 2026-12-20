package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.BuildConfig
import ai.enternalrev.ultron.UltronState
import ai.enternalrev.ultron.UltronViewModel
import ai.enternalrev.ultron.data.GEMINI_MODELS
import ai.enternalrev.ultron.data.REPLY_STYLES
import ai.enternalrev.ultron.data.SPEECH_LANGS
import ai.enternalrev.ultron.data.THEMES
import ai.enternalrev.ultron.data.VOICE_PROFILES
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
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TouchApp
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
    onToggleScreenShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hud = LocalHud.current
    val s = state.settings
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    val scroll = rememberScrollState()

    var callsign by remember(s.userName) { mutableStateOf(s.userName) }
    var wakeInput by remember(s.wakeWord) { mutableStateOf(s.wakeWord) }
    var confirmClearChat by remember { mutableStateOf(false) }
    var confirmWipeMemories by remember { mutableStateOf(false) }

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

        UplinkSection(state = state, vm = vm)

        // ── ALWAYS-ON ───────────────────────────────────────────────────────
        SettingSection(title = "Always-on sentry", icon = Icons.Rounded.Sensors) {
            SettingToggleRow(
                title = "Always-on wake word",
                subtitle = "Stays on until you switch it off. The mic stays open continuously in the background, reacts when you say \"${s.wakeWord}\", runs tasks like WhatsApp messages or YouTube playback hands-free, speaks the result, then goes quiet and keeps listening.",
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
            Spacer(Modifier.height(12.dp))
            Text("WAKE ENGINE", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            Spacer(Modifier.height(6.dp))
            SegmentedChips(
                options = listOf("vosk" to "OFFLINE · CONTINUOUS", "system" to "ANDROID SPEECH"),
                selected = s.wakeEngine,
                onSelect = { vm.updateSettings(s.copy(wakeEngine = it)) },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                when {
                    s.wakeEngine == "system" -> "Android's speech service restarts after every silence, so the mic indicator can blink off and on. Use the offline engine for a truly continuous background mic."
                    state.wakeModelReady -> "Offline wake model ready. The microphone stays open continuously with no restart flicker and works without internet."
                    state.wakeModelStatus == "DOWNLOADING" -> "Downloading offline wake model… ${((state.wakeModelProgress ?: 0f) * 100).roundToInt()}% (41 MB, one-time). Android speech bridges until it finishes."
                    state.wakeModelStatus == "FAILED" -> "Offline wake model download failed. Tap download to retry; Android speech bridges meanwhile."
                    else -> "Offline wake model not installed yet (41 MB, one-time download). Until then Android speech bridges; download it to enable the continuous offline mic."
                },
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )
            if (s.wakeEngine == "vosk" && !state.wakeModelReady) {
                Spacer(Modifier.height(8.dp))
                state.wakeModelProgress?.let { p ->
                    LinearProgressIndicator(
                        progress = { p },
                        modifier = Modifier.fillMaxWidth(),
                        color = hud.accent,
                        trackColor = hud.panelHi,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                ActionButton(
                    text = if (state.wakeModelStatus == "DOWNLOADING") "DOWNLOADING…" else "DOWNLOAD OFFLINE MODEL (41 MB)",
                    onClick = { vm.downloadWakeModel() },
                    enabled = state.wakeModelStatus != "DOWNLOADING",
                    filled = true,
                    icon = Icons.Rounded.Download,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "MIC SENSITIVITY  ·  ${(s.wakeSensitivity * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = hud.muted,
            )
            Slider(
                value = s.wakeSensitivity,
                onValueChange = { vm.updateSettings(s.copy(wakeSensitivity = it)) },
                onValueChangeFinished = { vm.restartSentry() },
                valueRange = 0f..1f,
                colors = sliderColors(),
            )
            Text(
                "Lower ignores quiet rooms and background noise; higher catches softer voices.",
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PulsingDot(
                    color = if (state.batteryUnrestricted) hud.signal else hud.dim,
                    active = state.batteryUnrestricted,
                    size = 7,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (state.batteryUnrestricted) "BATTERY UNRESTRICTED  ·  SENTRY CAN RUN FOREVER"
                    else "BATTERY OPTIMIZATION MAY PAUSE THE SENTRY",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.batteryUnrestricted) hud.text else hud.muted,
                )
            }
            if (!state.batteryUnrestricted) {
                Spacer(Modifier.height(6.dp))
                ActionButton(
                    text = "ALLOW BACKGROUND ALWAYS",
                    onClick = {
                        try {
                            val i = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                .setData(android.net.Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(i)
                        } catch (_: Exception) {
                            try {
                                context.startActivity(
                                    Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            } catch (_: Exception) {
                            }
                        }
                    },
                    filled = true,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Say \"${s.wakeWord}\" followed by a command, or just the wake word and wait for the prompt. The sentry keeps listening in the foreground and background, re-arms after every task, restores itself after a reboot and only turns off when you toggle it off (or tap STOP in its notification / Quick Settings tile). On Android 13+, allow notifications so the sentry status is visible.",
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

        // ── SCREEN SHARE ────────────────────────────────────────────────────
        SettingSection(title = "Screen share", icon = Icons.Rounded.ScreenShare) {
            SettingToggleRow(
                title = "Share screen with Ultron",
                subtitle = "Lets Ultron see what is on your screen when you ask. Android shows a consent prompt; a silent ongoing notification stays visible while sharing. Frames are kept in memory only and never saved to disk.",
                checked = state.screenSharing,
                onChange = { onToggleScreenShare() },
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PulsingDot(
                    color = if (state.screenSharing) hud.signal else hud.dim,
                    active = state.screenSharing,
                    size = 7,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        state.screenSharing -> "ACTIVE  ·  ULTRON CAN SEE YOUR SCREEN"
                        !state.screenShareStatus.isNullOrBlank() -> state.screenShareStatus.orEmpty()
                        else -> "INACTIVE"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.screenSharing) hud.text else hud.muted,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "While sharing, tap SEE SCREEN on the HUD or simply ask \"Ultron, what is on my screen?\" / \"Ultron, read this and reply to it\". Stop sharing any time from this switch or the notification.",
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )
        }

        // ── DEVICE CONTROL ──────────────────────────────────────────────────
        SettingSection(title = "Device control", icon = Icons.Rounded.TouchApp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PulsingDot(
                    color = if (state.accessibilityEnabled) hud.signal else hud.dim,
                    active = state.accessibilityEnabled,
                    size = 7,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (state.accessibilityEnabled) "ACCESSIBILITY ACTIVE  ·  CAN TAP, TYPE & PLAY"
                    else "ACCESSIBILITY OFF",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.accessibilityEnabled) hud.text else hud.muted,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Lets Ultron operate the phone on command: \"play Tadipar on YouTube\" opens YouTube, searches and taps the first result; \"tap Settings\" taps on-screen text; \"go back\", \"go home\", \"show notifications\", \"scroll down\", \"type hello\" and screen reading all work through this service.",
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )
            Spacer(Modifier.height(8.dp))
            ActionButton(
                text = if (state.accessibilityEnabled) "OPEN ACCESSIBILITY SETTINGS" else "ENABLE DEVICE CONTROL",
                onClick = {
                    try {
                        context.startActivity(
                            Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    } catch (_: Exception) {
                    }
                },
                filled = !state.accessibilityEnabled,
                icon = Icons.Rounded.OpenInNew,
            )
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = hud.line)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PulsingDot(
                    color = if (state.notificationAccessEnabled) hud.signal else hud.dim,
                    active = state.notificationAccessEnabled,
                    size = 7,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (state.notificationAccessEnabled) "NOTIFICATION ACCESS ACTIVE"
                    else "NOTIFICATION ACCESS OFF",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.notificationAccessEnabled) hud.text else hud.muted,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Lets Ultron read your active notifications when you ask \"what did I miss?\" — for example missed WhatsApp messages and reminders.",
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )
            Spacer(Modifier.height(8.dp))
            ActionButton(
                text = if (state.notificationAccessEnabled) "OPEN NOTIFICATION ACCESS" else "ENABLE NOTIFICATION ACCESS",
                onClick = {
                    try {
                        context.startActivity(
                            Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    } catch (_: Exception) {
                        try {
                            context.startActivity(
                                Intent(android.provider.Settings.ACTION_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        } catch (_: Exception) {
                        }
                    }
                },
                filled = !state.notificationAccessEnabled,
                icon = Icons.Rounded.OpenInNew,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "On some phones notification access is under Settings → Notifications → Device & app notifications. After enabling, come back to ULTRON to refresh the status. A Quick Settings tile and launcher shortcuts (long-press the ULTRON icon) let you toggle the sentry or start talking instantly.",
                style = MaterialTheme.typography.bodySmall,
                color = hud.dim,
            )
        }

        // ── VOICE ───────────────────────────────────────────────────────────
        SettingSection(title = "Voice studio", icon = Icons.Rounded.GraphicEq) {
            SettingToggleRow(
                title = "Speak replies",
                subtitle = "Read every answer aloud in your chosen Ultron voice.",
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
            Text("VOICE CHARACTER", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            Spacer(Modifier.height(6.dp))
            SegmentedChips(
                options = VOICE_PROFILES.map { it.id to it.label },
                selected = s.voiceProfile,
                onSelect = { vm.updateSettings(s.copy(voiceProfile = it)) },
            )
            Spacer(Modifier.height(6.dp))
            val profileSpec = VOICE_PROFILES.firstOrNull { it.id == s.voiceProfile } ?: VOICE_PROFILES.first()
            Text(profileSpec.blurb, style = MaterialTheme.typography.bodySmall, color = hud.muted)
            Spacer(Modifier.height(10.dp))
            Text(
                "DEPTH / WARP  ·  ${(s.voiceWarp * 100).roundToInt()}%",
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
                "0% natural  ·  55% default  ·  100% full sub-octave",
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "FINE-TUNE PITCH  ·  ${(s.voicePitch * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = hud.muted,
            )
            Slider(
                value = s.voicePitch,
                onValueChange = { vm.updateSettings(s.copy(voicePitch = it)) },
                valueRange = 0.7f..1.3f,
                colors = sliderColors(),
            )
            Text(
                "FINE-TUNE RATE  ·  ${(s.voiceRate * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = hud.muted,
            )
            Slider(
                value = s.voiceRate,
                onValueChange = { vm.updateSettings(s.copy(voiceRate = it)) },
                valueRange = 0.7f..1.3f,
                colors = sliderColors(),
            )
            Spacer(Modifier.height(10.dp))
            SettingToggleRow(
                title = "Human cadence",
                subtitle = "Adds natural sentence pauses and light question/exclamation inflection.",
                checked = s.voiceHumanize,
                onChange = { vm.updateSettings(s.copy(voiceHumanize = it)) },
            )
            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 8.dp))
            SettingToggleRow(
                title = "Speak while streaming",
                subtitle = "Starts speaking the first sentence while the rest of the reply is still being written.",
                checked = s.streamSpeech,
                onChange = { vm.updateSettings(s.copy(streamSpeech = it)) },
            )
            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 8.dp))
            SettingToggleRow(
                title = "Fast mode",
                subtitle = "Lower-latency replies: compact prompt, shorter context and a smaller token budget.",
                checked = s.fastMode,
                onChange = { vm.updateSettings(s.copy(fastMode = it)) },
            )

            Spacer(Modifier.height(12.dp))
            Text("TTS ENGINE", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            Spacer(Modifier.height(6.dp))
            var engineMenu by remember { mutableStateOf(false) }
            val engineLabel = state.ttsEngines.firstOrNull { it.first == s.voiceEngine }?.second
                ?: if (s.voiceEngine.isBlank()) "SYSTEM DEFAULT" else s.voiceEngine
            Box {
                OutlinedButton(
                    onClick = {
                        vm.refreshTtsEngines()
                        engineMenu = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, hud.line),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = hud.text),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        engineLabel,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = hud.muted)
                }
                DropdownMenu(
                    expanded = engineMenu,
                    onDismissRequest = { engineMenu = false },
                    containerColor = hud.panel,
                ) {
                    DropdownMenuItem(
                        text = { Text("SYSTEM DEFAULT", style = MaterialTheme.typography.labelMedium, color = hud.text) },
                        onClick = {
                            engineMenu = false
                            vm.setVoiceEngine("")
                        },
                    )
                    state.ttsEngines.forEach { (pkg, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    label.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (pkg == s.voiceEngine) hud.accent else hud.text,
                                )
                            },
                            onClick = {
                                engineMenu = false
                                vm.setVoiceEngine(pkg)
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("VOICE", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            Spacer(Modifier.height(6.dp))
            var voiceMenu by remember { mutableStateOf(false) }
            val voiceLabel = state.ttsVoices.firstOrNull { it.first == s.voiceName }?.first
                ?: if (s.voiceName.isBlank()) "AUTOMATIC FOR LANGUAGE" else s.voiceName
            Box(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        vm.refreshTtsVoices()
                        voiceMenu = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, hud.line),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = hud.text),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        if (state.loadingVoices) "LOADING VOICES…" else voiceLabel,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = hud.muted)
                }
                DropdownMenu(
                    expanded = voiceMenu,
                    onDismissRequest = { voiceMenu = false },
                    containerColor = hud.panel,
                    modifier = Modifier.heightIn(max = 320.dp),
                ) {
                    DropdownMenuItem(
                        text = { Text("AUTOMATIC FOR LANGUAGE", style = MaterialTheme.typography.labelMedium, color = hud.text) },
                        onClick = {
                            voiceMenu = false
                            vm.setVoiceName("")
                        },
                    )
                    state.ttsVoices.forEach { (name, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (name == s.voiceName) hud.accent else hud.text,
                                )
                            },
                            onClick = {
                                voiceMenu = false
                                vm.setVoiceName(name)
                            },
                        )
                    }
                    if (state.ttsVoices.isEmpty()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "NO VOICES FOUND — TAP TO REFRESH",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = hud.muted,
                                )
                            },
                            onClick = {
                                voiceMenu = false
                                vm.refreshTtsVoices()
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("RECOGNITION LANGUAGE", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            Spacer(Modifier.height(6.dp))
            SegmentedChips(
                options = SPEECH_LANGS,
                selected = s.speechLang,
                onSelect = { vm.updateSettings(s.copy(speechLang = it)) },
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                TextButton(
                    onClick = { vm.speakPreview("I am Ultron. This is how I sound now, Boss.") },
                    enabled = !state.speaking,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        "PREVIEW LINE",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.speaking) hud.dim else hud.muted,
                    )
                }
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
            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 8.dp))
            SettingToggleRow(
                title = "Sound effects",
                subtitle = "Procedural sci-fi earcons for wake, standby, task success and errors.",
                checked = s.soundFx,
                onChange = { vm.updateSettings(s.copy(soundFx = it)) },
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

        CompanionSection(state = state, vm = vm)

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
                title = "Export session",
                subtitle = "Share the conversation log as plain text.",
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
                "Version ${BuildConfig.VERSION_NAME}  ·  Native Android\nKotlin, Jetpack Compose, streaming function calling.\n${vm.toolSpecs.size} on-device instruments, Voice Studio, screen sharing and a local memory vault.",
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
                "Inspired by AbuZar-Ansarii/Ultron (MIT). Fonts: Doto and JetBrains Mono (SIL OFL 1.1).\nFloating task overlay, YouTube automation and earcons adapted from the JARVIS tutorial by Tech GPTx (https://github.com/techgptx/Playlist).",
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
