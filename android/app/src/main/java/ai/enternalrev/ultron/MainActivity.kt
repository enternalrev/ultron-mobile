package ai.enternalrev.ultron

import ai.enternalrev.ultron.service.CompanionOverlayService
import ai.enternalrev.ultron.ui.AppRoot
import ai.enternalrev.ultron.util.UiBus
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: UltronViewModel by viewModels()
    private var pendingTalk = false

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && pendingTalk) {
            pendingTalk = false
            vm.beginListening()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                UiBus.brightness.collect { value ->
                    window.attributes = window.attributes.apply {
                        screenBrightness = value ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    }
                }
            }
        }
        setContent {
            AppRoot(vm)
        }
        publishShortcuts()
        handleShortcut(intent)
    }

    /** Launcher long-press shortcuts: talk now, or toggle the sentry. */
    private fun publishShortcuts() {
        try {
            val sm = getSystemService(ShortcutManager::class.java) ?: return
            val icon = Icon.createWithResource(this, R.drawable.ic_stat_ultron)
            val talk = ShortcutInfo.Builder(this, "talk")
                .setShortLabel(getString(R.string.shortcut_talk_short))
                .setLongLabel(getString(R.string.shortcut_talk_long))
                .setIcon(icon)
                .setIntent(Intent(this, MainActivity::class.java).setAction(ACTION_TALK))
                .build()
            val toggle = ShortcutInfo.Builder(this, "toggle_sentry")
                .setShortLabel(getString(R.string.shortcut_sentry_short))
                .setLongLabel(getString(R.string.shortcut_sentry_long))
                .setIcon(icon)
                .setIntent(Intent(this, MainActivity::class.java).setAction(ACTION_TOGGLE_SENTRY))
                .build()
            sm.dynamicShortcuts = listOf(talk, toggle)
        } catch (_: Exception) {
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShortcut(intent)
    }

    /** Handles launcher shortcuts: start talking, or toggle the always-on sentry. */
    private fun handleShortcut(intent: Intent?) {
        when (intent?.action) {
            ACTION_TOGGLE_SENTRY -> {
                intent.action = null
                val s = vm.state.value.settings
                vm.setAlwaysOn(!s.alwaysOn)
            }
            ACTION_TALK -> {
                intent.action = null
                val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted) {
                    vm.beginListening()
                } else {
                    pendingTalk = true
                    micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.setAppForeground(true)
        vm.refreshSystemAccess()
        CompanionOverlayService.sync(this)
    }

    override fun onStop() {
        super.onStop()
        vm.setAppForeground(false)
    }

    override fun onDestroy() {
        if (isFinishing) UiBus.resetBrightness()
        super.onDestroy()
    }

    companion object {
        const val ACTION_TALK = "ai.enternalrev.ultron.action.TALK"
        const val ACTION_TOGGLE_SENTRY = "ai.enternalrev.ultron.action.TOGGLE_SENTRY"
    }
}
