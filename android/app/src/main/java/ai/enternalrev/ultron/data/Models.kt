package ai.enternalrev.ultron.data

data class Settings(
    val model: String = "gemini-2.5-flash",
    val userName: String = "Boss",
    val voiceReplies: Boolean = true,
    /** 0 = natural TTS voice, 1 = full Deep-Vocal chassis warp. */
    val voiceWarp: Float = 0.55f,
    val speechLang: String = "en-IN",
    val reducedMotion: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val temperature: Float = 0.85f,
    /** "mono" (default, minimalist monochrome) or "crimson" (classic Ultron HUD). */
    val theme: String = "mono",
    /** Always-on wake-word sentry (foreground microphone service). */
    val alwaysOn: Boolean = false,
    val wakeWord: String = "ultron",
    /** Re-open the microphone automatically after a voice-initiated reply. */
    val autoListen: Boolean = true,
    val haptics: Boolean = true,
    val keepScreenOn: Boolean = false,
    /** "concise" | "balanced" | "detailed" — controls reply length in the prompt. */
    val replyStyle: String = "balanced",
    /** Number of previous messages sent to the model as context. */
    val historyLimit: Int = 24,
)

val GEMINI_MODELS = listOf(
    "gemini-2.5-flash",
    "gemini-2.5-pro",
    "gemini-2.5-flash-lite",
    "gemini-2.0-flash",
    "gemini-2.0-flash-lite",
)

val SPEECH_LANGS = listOf(
    "en-IN" to "EN-IN",
    "en-US" to "EN-US",
    "hi-IN" to "HI-IN",
)

val THEMES = listOf(
    "mono" to "MONO",
    "crimson" to "CRIMSON",
)

val REPLY_STYLES = listOf(
    "concise" to "CONCISE",
    "balanced" to "BALANCED",
    "detailed" to "DETAILED",
)

data class ToolEvent(
    val name: String,
    val summary: String,
    val ok: Boolean,
)

data class ChatMessage(
    val id: Long,
    val role: String, // "user" | "model" | "error"
    val text: String,
    val tools: List<ToolEvent> = emptyList(),
    val time: Long = System.currentTimeMillis(),
)

data class MemoryItem(
    val id: Long,
    val category: String,
    val key: String,
    val value: String,
    val createdAt: Long,
)
