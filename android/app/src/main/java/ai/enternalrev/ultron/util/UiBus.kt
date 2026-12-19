package ai.enternalrev.ultron.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Tiny bridge for effects that need the Activity window (screen brightness). */
object UiBus {
    private val _brightness = MutableStateFlow<Float?>(null)
    val brightness: StateFlow<Float?> = _brightness

    fun setBrightness(level: Float) {
        _brightness.value = level.coerceIn(0.02f, 1f)
    }

    fun resetBrightness() {
        _brightness.value = null
    }
}
