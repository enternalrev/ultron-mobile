package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.UltronViewModel
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

@Composable
fun AppRoot(vm: UltronViewModel) {
    val state by vm.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf("hud") }
    var showArsenal by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) vm.beginListening() else vm.onMicPermissionDenied()
    }
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        vm.consumeNotificationPermissionRequest()
    }

    LaunchedEffect(state.needNotificationPermission) {
        if (state.needNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (state.needNotificationPermission) {
            vm.consumeNotificationPermissionRequest()
        }
    }

    val onMic: () -> Unit = {
        when {
            state.isListening -> vm.stopListening()
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED -> vm.beginListening()
            else -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    micLauncher.launch(
                        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS),
                    )
                } else {
                    micLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                }
            }
        }
    }

    BackHandler(enabled = showArsenal) { showArsenal = false }

    val tabs = listOf(
        Triple("hud", "HUD", Icons.Rounded.Bolt),
        Triple("chat", "CHAT", Icons.Rounded.ChatBubbleOutline),
        Triple("cerebro", "CEREBRO", Icons.Rounded.Psychology),
        Triple("settings", "SYSTEM", Icons.Rounded.Settings),
    )

    Scaffold(
        containerColor = Void,
        contentColor = TextPrimary,
        bottomBar = {
            if (!showArsenal) {
                NavigationBar(
                    containerColor = Panel,
                    contentColor = TextMuted,
                    tonalElevation = 0.dp,
                ) {
                    tabs.forEach { (id, label, icon) ->
                        val selected = tab == id
                        NavigationBarItem(
                            selected = selected,
                            onClick = { tab = id },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Crimson,
                                selectedTextColor = Crimson,
                                indicatorColor = Crimson.copy(alpha = 0.16f),
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
        ) {
            when {
                showArsenal -> AbilitiesScreen(vm = vm, onBack = { showArsenal = false })
                tab == "hud" -> HomeScreen(
                    state = state,
                    vm = vm,
                    onMic = onMic,
                    onOpenChat = { tab = "chat" },
                    onOpenMemory = { tab = "cerebro" },
                )
                tab == "chat" -> ChatScreen(state = state, vm = vm, onMic = onMic)
                tab == "cerebro" -> MemoryScreen(state = state, vm = vm)
                else -> SettingsScreen(
                    state = state,
                    vm = vm,
                    onOpenAbilities = { showArsenal = true },
                )
            }
        }
    }
}
