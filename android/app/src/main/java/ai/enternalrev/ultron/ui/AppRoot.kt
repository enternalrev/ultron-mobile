package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.UltronViewModel
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

private data class TabItem(val id: String, val label: String, val icon: ImageVector)

@Composable
fun AppRoot(vm: UltronViewModel) {
    val state by vm.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf("hud") }
    var showArsenal by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val view = LocalView.current

    UltronTheme(theme = state.settings.theme) {
        CompositionLocalProvider(LocalHaptics provides state.settings.haptics) {
            AppContent(
                state = state,
                vm = vm,
                tab = tab,
                onTab = { tab = it },
                showArsenal = showArsenal,
                onShowArsenal = { showArsenal = it },
            )
        }
    }

    DisposableEffect(state.settings.keepScreenOn) {
        view.keepScreenOn = state.settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun AppContent(
    state: ai.enternalrev.ultron.UltronState,
    vm: UltronViewModel,
    tab: String,
    onTab: (String) -> Unit,
    showArsenal: Boolean,
    onShowArsenal: (Boolean) -> Unit,
) {
    val hud = LocalHud.current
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

    BackHandler(enabled = showArsenal) { onShowArsenal(false) }

    val tabs = listOf(
        TabItem("hud", "HUD", Icons.Rounded.Bolt),
        TabItem("chat", "SESSION", Icons.Rounded.Forum),
        TabItem("cerebro", "MEMORY", Icons.Rounded.Psychology),
        TabItem("settings", "CONFIG", Icons.Rounded.Tune),
    )

    Scaffold(
        containerColor = hud.background,
        contentColor = hud.text,
        bottomBar = {
            AnimatedVisibility(
                visible = !showArsenal,
                enter = fadeIn(tween(200)) + slideInVertically(tween(240)) { it / 2 },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(200)) { it / 2 },
            ) {
                BottomBar(tabs = tabs, selected = tab, onSelect = onTab)
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
        ) {
            AnimatedContent(
                targetState = if (showArsenal) "capabilities" else tab,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 16 }) togetherWith
                        (fadeOut(tween(140)) + slideOutHorizontally(tween(200)) { -it / 16 })
                },
                label = "screen-transition",
            ) { key ->
                when (key) {
                    "capabilities" -> AbilitiesScreen(vm = vm, onBack = { onShowArsenal(false) })
                    "hud" -> HomeScreen(
                        state = state,
                        vm = vm,
                        onMic = onMic,
                        onOpenChat = { onTab("chat") },
                        onOpenMemory = { onTab("cerebro") },
                    )
                    "chat" -> ChatScreen(state = state, vm = vm, onMic = onMic)
                    "cerebro" -> MemoryScreen(state = state, vm = vm)
                    else -> SettingsScreen(
                        state = state,
                        vm = vm,
                        onOpenAbilities = { onShowArsenal(true) },
                    )
                }
            }

            // Floating companion sits above every screen and can be dragged.
            if (state.settings.companionEnabled && !showArsenal) {
                CompanionOverlay(
                    state = state,
                    vm = vm,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun BottomBar(
    tabs: List<TabItem>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val hud = LocalHud.current
    Surface(
        color = hud.panel,
        contentColor = hud.text,
        border = androidx.compose.foundation.BorderStroke(1.dp, hud.line),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { item ->
                val isSelected = item.id == selected
                val alpha by animateFloatAsState(if (isSelected) 1f else 0.55f, tween(200), label = "tab-alpha")
                val iconScale by animateFloatAsState(if (isSelected) 1.12f else 1f, tween(220), label = "tab-scale")
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .pressClickable(
                            role = Role.Tab,
                            onClickLabel = item.label,
                            onClick = { onSelect(item.id) },
                        )
                        .padding(vertical = 6.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            item.icon,
                            contentDescription = item.label,
                            tint = if (isSelected) hud.text else hud.muted,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                                .alpha(alpha),
                        )
                    }
                    Spacer(Modifier.size(4.dp))
                    Text(
                        item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) hud.text else hud.muted,
                    )
                    Spacer(Modifier.size(3.dp))
                    Box(
                        Modifier
                            .size(width = 18.dp, height = 2.dp)
                            .graphicsLayer { this.alpha = if (isSelected) 1f else 0f }
                            .background(if (isSelected) hud.signal else Color.Transparent, RoundedCornerShape(50)),
                    )
                }
            }
        }
    }
}
