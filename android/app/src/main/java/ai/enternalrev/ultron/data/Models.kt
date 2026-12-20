package ai.enternalrev.ultron.data

const val PROVIDER_GEMINI = "gemini"
const val DEFAULT_GEMINI_MODEL = "gemini-3.8-flash"

/** A user-added model endpoint (for example a FreeLLMAPI or OpenAI-compatible gateway). */
data class CustomProvider(
    val id: String,
    val name: String,
    /** "openai" = OpenAI-compatible /chat/completions, "gemini" = Gemini-compatible API. */
    val protocol: String = "openai",
    val baseUrl: String = "",
    val model: String = "",
    val models: List<String> = emptyList(),
)

data class Settings(
    val model: String = DEFAULT_GEMINI_MODEL,
    val userName: String = "Boss",
    val voiceReplies: Boolean = true,
    /** 0 = natural TTS voice, 1 = full Deep-Vocal chassis warp. */
    val voiceWarp: Float = 0.55f,
    /** Voice character preset: spader | smooth | calm | bright | narrator | soft. */
    val voiceProfile: String = "spader",
    /** TTS engine package (empty = system default). */
    val voiceEngine: String = "",
    /** TTS voice name (empty = automatic for the language). */
    val voiceName: String = "",
    /** Natural sentence pauses and light prosody. */
    val voiceHumanize: Boolean = true,
    /** Fine-tune multipliers on top of the voice preset (0.7..1.3). */
    val voicePitch: Float = 1f,
    val voiceRate: Float = 1f,
    /** Start speaking the first sentences while the reply is still streaming. */
    val streamSpeech: Boolean = true,
    /** Latency-first mode: shorter context, smaller token budget and compact prompt. */
    val fastMode: Boolean = true,
    val speechLang: String = "en-IN",
    val reducedMotion: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val temperature: Float = 0.85f,
    /** "mono" (default), "crimson", "amber" or "emerald". */
    val theme: String = "mono",
    /** Always-on wake-word sentry (foreground microphone service). */
    val alwaysOn: Boolean = false,
    val wakeWord: String = "ultron",
    /** "vosk" = continuous offline engine (default), "system" = Android speech service. */
    val wakeEngine: String = "vosk",
    /** Wake-word VAD sensitivity 0 = low (fewer false wakes) .. 1 = high. */
    val wakeSensitivity: Float = 0.5f,
    /** Re-open the microphone automatically after a voice-initiated reply. */
    val autoListen: Boolean = true,
    val haptics: Boolean = true,
    val keepScreenOn: Boolean = false,
    /** "concise" | "balanced" | "detailed" — controls reply length in the prompt. */
    val replyStyle: String = "balanced",
    /** Number of previous messages sent to the model as context. */
    val historyLimit: Int = 24,
    /** Extra user directives appended to the system prompt. */
    val extraInstructions: String = "",
    /** Additional model providers; keys live in SecretStore under provider_key_<id>. */
    val customProviders: List<CustomProvider> = emptyList(),
    /** PROVIDER_GEMINI or a CustomProvider id. */
    val activeProviderId: String = PROVIDER_GEMINI,
    /** Floating companion settings. */
    val companionEnabled: Boolean = true,
    val companionId: String = "pikachu",
    /** Empty = use the species name. */
    val companionName: String = "",
    /** Scale multiplier 0.75..1.4. */
    val companionSize: Float = 1f,
    val companionChatter: Boolean = true,
    val companionBond: Int = 0,
    /** Normalised position on screen (0..1). */
    val companionX: Float = 0.76f,
    val companionY: Float = 0.60f,
    /** Procedural sci-fi earcons for wake, actions, success and errors. */
    val soundFx: Boolean = true,
    /** Floating companion over other apps ("Display over other apps" permission). */
    val companionOverlayEnabled: Boolean = false,
    /** "working" = shown while Ultron runs a task/action, "always" = persistent floating companion. */
    val companionOverlayMode: String = "working",
    /** "right" | "left" | "top" | "bottom" */
    val companionOverlayEdge: String = "right",
    /** "companion" | "ghost" | "cat" | "star" | "hexagon" | "blob" | "orb" | "alien" */
    val companionOverlayStyle: String = "companion",
    /** Free overlay position in pixels (-1 = use edge preset). */
    val companionOverlayX: Int = -1,
    val companionOverlayY: Int = -1,
)

val GEMINI_MODELS = listOf(
    "gemini-3.8-flash",
    "gemini-2.5-flash",
    "gemini-2.5-pro",
    "gemini-2.5-flash-lite",
)

/** Retired model ids that older installs may still have stored. */
val DEPRECATED_GEMINI_MODELS = setOf(
    "gemini-2.0-flash",
    "gemini-2.0-flash-lite",
    "gemini-1.5-flash",
    "gemini-1.5-pro",
    "gemini-1.5-flash-8b",
)

data class VoiceProfileSpec(
    val id: String,
    val label: String,
    val blurb: String,
    val pitch: Float,
    val rate: Float,
)

val VOICE_PROFILES = listOf(
    VoiceProfileSpec("spader", "DEEP-VOCAL", "Sub-octave Spader growl, slow and theatrical.", 0.62f, 0.90f),
    VoiceProfileSpec("smooth", "SMOOTH", "Warm, natural human delivery.", 0.95f, 1.00f),
    VoiceProfileSpec("calm", "CALM", "Measured analyst — low, steady, precise.", 0.86f, 0.94f),
    VoiceProfileSpec("bright", "BRIGHT", "Lighter, quicker and more expressive.", 1.12f, 1.08f),
    VoiceProfileSpec("narrator", "NARRATOR", "Cinematic trailer baritone.", 0.74f, 0.91f),
    VoiceProfileSpec("soft", "SOFT", "Quiet late-night companion.", 0.82f, 0.88f),
)

val VOICE_PROFILE_IDS = VOICE_PROFILES.map { it.id }.toSet()

val SPEECH_LANGS = listOf(
    "en-IN" to "EN-IN",
    "en-US" to "EN-US",
    "hi-IN" to "HI-IN",
)

val THEMES = listOf(
    "mono" to "MONO",
    "crimson" to "CRIMSON",
    "amber" to "AMBER",
    "emerald" to "EMERALD",
)

val THEME_IDS = THEMES.map { it.first }.toSet()

val OVERLAY_STYLES = listOf(
    "companion" to "COMPANION",
    "ghost" to "GHOST",
    "cat" to "CAT",
    "star" to "STAR",
    "hexagon" to "HEXAGON",
    "blob" to "BLOB",
    "orb" to "ORB",
    "alien" to "ALIEN",
)
val OVERLAY_STYLE_IDS = OVERLAY_STYLES.map { it.first }.toSet()

val REPLY_STYLES = listOf(
    "concise" to "CONCISE",
    "balanced" to "BALANCED",
    "detailed" to "DETAILED",
)

val PROVIDER_PROTOCOLS = listOf(
    "openai" to "OPENAI-COMPATIBLE",
    "gemini" to "GEMINI-COMPATIBLE",
)

data class ToolEvent(
    val name: String,
    val summary: String,
    val ok: Boolean,
    /** Short step label shown in the floating companion's task panel. */
    val detail: String = "",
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
