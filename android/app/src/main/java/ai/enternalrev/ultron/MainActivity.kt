package ai.enternalrev.ultron

import ai.enternalrev.ultron.service.AlwaysOnService
import ai.enternalrev.ultron.ui.AppRoot
import ai.enternalrev.ultron.util.UiBus
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: UltronViewModel by viewModels()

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
    }

    override fun onStart() {
        super.onStart()
        vm.setAppForeground(true)
        // The in-app microphone and the always-on sentry never compete for audio.
        val s = vm.state.value.settings
        if (s.alwaysOn) runCatching { AlwaysOnService.pause(this) }
    }

    override fun onStop() {
        super.onStop()
        vm.setAppForeground(false)
        val s = vm.state.value.settings
        if (s.alwaysOn) {
            runCatching {
                if (AlwaysOnService.running.value) {
                    AlwaysOnService.resume(this)
                } else {
                    AlwaysOnService.start(this, s.wakeWord, paused = false)
                }
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) UiBus.resetBrightness()
        super.onDestroy()
    }
}
