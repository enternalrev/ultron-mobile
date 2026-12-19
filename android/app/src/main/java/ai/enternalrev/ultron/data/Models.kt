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
