package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.UltronState
import ai.enternalrev.ultron.UltronViewModel
import ai.enternalrev.ultron.data.COMPANIONS
import ai.enternalrev.ultron.data.OVERLAY_STYLES
import ai.enternalrev.ultron.data.companionById
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Companion picker + customisation, shown in CONFIG. */
@Composable
fun CompanionSection(state: UltronState, vm: UltronViewModel) {
    val hud = LocalHud.current
    val context = LocalContext.current
    val s = state.settings
    val spec = companionById(s.companionId)
    var nameInput by remember(s.companionId, s.companionName) { mutableStateOf(s.companionName) }

    SettingSection(title = "Companion", icon = Icons.Rounded.Pets) {
        SettingToggleRow(
            title = "Floating companion",
            subtitle = "A small animated familiar that floats over every screen, reacts to commands and can be dragged anywhere.",
            checked = s.companionEnabled,
            onChange = { vm.updateSettings(s.copy(companionEnabled = it)) },
        )

        if (s.companionEnabled) {
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        spec.name.uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = hud.text,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "${spec.title}  ·  ${spec.element}",
                        style = MaterialTheme.typography.labelSmall,
                        color = hud.muted,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "BOND LV ${1 + s.companionBond / 10}",
                        style = MaterialTheme.typography.labelSmall,
                        color = hud.accent,
                    )
                    Text(
                        "${s.companionBond} PTS",
                        style = MaterialTheme.typography.labelSmall,
                        color = hud.muted,
                    )
                }
            }
            Text(
                spec.tagline,
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )

            Spacer(Modifier.height(12.dp))
            Text("CHOOSE YOUR COMPANION  ·  10 COLLECTIBLES", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            Spacer(Modifier.height(8.dp))
            COMPANIONS.chunked(2).forEach { rowSpecs ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowSpecs.forEach { c ->
                        val selected = c.id == s.companionId
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CompanionPreview(
                                spec = c,
                                selected = selected,
                                onClick = { vm.selectCompanion(c.id) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                c.name.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) hud.text else hud.muted,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                c.element,
                                style = MaterialTheme.typography.labelSmall,
                                color = hud.dim,
                                fontSize = 9.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    if (rowSpecs.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 8.dp))

            SettingToggleRow(
                title = "Chatter",
                subtitle = "Show a speech bubble when the companion reacts to replies and tools.",
                checked = s.companionChatter,
                onChange = { vm.updateSettings(s.copy(companionChatter = it)) },
            )

            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 8.dp))

            SettingToggleRow(
                title = "Overlay over other apps",
                subtitle = "Float the companion above every app while Ultron works. It glides to every tap and swipe Ultron makes and shows a live task panel.",
                checked = s.companionOverlayEnabled,
                onChange = { vm.updateSettings(s.copy(companionOverlayEnabled = it)) },
            )

            if (s.companionOverlayEnabled) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PulsingDot(
                        color = if (state.overlayPermission) hud.signal else hud.dim,
                        active = state.overlayPermission,
                        size = 7,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (state.overlayPermission) "OVERLAY PERMISSION GRANTED"
                        else "OVERLAY PERMISSION NEEDED",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.overlayPermission) hud.text else hud.muted,
                    )
                }
                if (!state.overlayPermission) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(
                                    Intent(
                                        AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            } catch (_: Exception) {
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, hud.line),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = hud.text),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(
                            Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = hud.muted,
                            modifier = Modifier.padding(end = 6.dp).height(16.dp),
                        )
                        Text("ALLOW DISPLAY OVER OTHER APPS", style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Grant \"Display over other apps\" so the floating companion can appear above YouTube, WhatsApp and other apps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = hud.muted,
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text("OVERLAY MODE", style = MaterialTheme.typography.labelSmall, color = hud.muted)
                Spacer(Modifier.height(6.dp))
                SegmentedChips(
                    options = listOf("working" to "WHILE WORKING", "always" to "ALWAYS"),
                    selected = s.companionOverlayMode,
                    onSelect = { vm.updateSettings(s.copy(companionOverlayMode = it)) },
                )

                Spacer(Modifier.height(10.dp))
                Text("OVERLAY STYLE", style = MaterialTheme.typography.labelSmall, color = hud.muted)
                Spacer(Modifier.height(6.dp))
                SegmentedChips(
                    options = OVERLAY_STYLES,
                    selected = s.companionOverlayStyle,
                    onSelect = { vm.updateSettings(s.copy(companionOverlayStyle = it)) },
                )

                Spacer(Modifier.height(10.dp))
                Text("STARTING EDGE", style = MaterialTheme.typography.labelSmall, color = hud.muted)
                Spacer(Modifier.height(6.dp))
                SegmentedChips(
                    options = listOf("left" to "LEFT", "right" to "RIGHT", "top" to "TOP", "bottom" to "BOTTOM"),
                    selected = s.companionOverlayEdge,
                    onSelect = {
                        vm.updateSettings(
                            s.copy(companionOverlayEdge = it, companionOverlayX = -1, companionOverlayY = -1),
                        )
                    },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Drag the floating companion anywhere; double-tap to expand or collapse the live task panel; single-tap opens ULTRON. It hops on every action and glides to taps, swipes and YouTube results as Ultron controls the device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = hud.muted,
                )
            }

            HorizontalDivider(color = hud.line, modifier = Modifier.padding(vertical = 8.dp))

            Text("NICKNAME", style = MaterialTheme.typography.labelSmall, color = hud.muted)
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it.take(24) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text(spec.name, color = hud.dim, fontSize = 13.sp) },
                    shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = hud.text),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = hud.accent.copy(alpha = 0.7f),
                        unfocusedBorderColor = hud.line,
                        focusedContainerColor = hud.panel,
                        unfocusedContainerColor = hud.panel,
                        cursorColor = hud.accent,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { vm.renameCompanion(nameInput) }),
                )
                Button(
                    onClick = { vm.renameCompanion(nameInput) },
                    enabled = nameInput.trim() != s.companionName,
                    modifier = Modifier.height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = hud.accent,
                        contentColor = hud.onAccent,
                        disabledContainerColor = hud.panelHi,
                        disabledContentColor = hud.dim,
                    ),
                ) {
                    Text("SET", style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Used in speech bubbles and the accessibility label.",
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )

            Spacer(Modifier.height(12.dp))
            Text(
                "SIZE  ·  ${(s.companionSize * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = hud.muted,
            )
            Slider(
                value = s.companionSize,
                onValueChange = { vm.updateSettings(s.copy(companionSize = it)) },
                valueRange = 0.75f..1.4f,
                colors = SliderDefaults.colors(
                    thumbColor = hud.accent,
                    activeTrackColor = hud.accent,
                    inactiveTrackColor = hud.panelHi,
                ),
            )

            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { vm.resetCompanionPosition() },
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, hud.line),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = hud.text),
                    modifier = Modifier.height(48.dp),
                ) {
                    androidx.compose.material3.Icon(
                        Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        tint = hud.muted,
                        modifier = Modifier.padding(end = 6.dp).height(16.dp),
                    )
                    Text("RESET POSITION", style = MaterialTheme.typography.labelMedium)
                }
                Text(
                    "Drag it anywhere on screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = hud.muted,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Tap the companion to make it wave and hop, double-tap for a bond bonus. It perks up when listening, thinks while ULTRON works, speaks with animated hands and droops on errors. Charizard breathes fire and flares his tail flame; Pikachu crackles with thunder bolts and cheek sparks.",
                style = MaterialTheme.typography.bodySmall,
                color = hud.muted,
            )
        }
    }
}
