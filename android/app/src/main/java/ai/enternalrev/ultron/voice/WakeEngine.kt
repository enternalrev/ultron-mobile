package ai.enternalrev.ultron.voice

/**
 * Common surface for the always-on wake-word engines.
 * Implementations keep listening until [stop] is called; [pause]/[resume] are
 * used only to hand the microphone to a command capture or the in-app mic,
 * while [suppress] mutes detection without releasing the microphone.
 */
interface WakeEngine {
    fun start(words: List<String>, sensitivity: Float)
    fun pause()
    fun resume()
    fun stop()
    fun suppress(on: Boolean)
}
