package ai.enternalrev.ultron.voice

import ai.enternalrev.ultron.data.Settings
import ai.enternalrev.ultron.data.VOICE_PROFILES

/** Everything the TTS layer needs to render one reply in the Boss's chosen voice. */
data class VoiceConfig(
    val profile: String,
    val warp: Float,
    val engine: String,
    val voiceName: String,
    val humanize: Boolean,
    val lang: String,
    val pitchMul: Float = 1f,
    val rateMul: Float = 1f,
)

/**
 * Voice Studio helpers: preset tuning, prosody-aware text chunking and
 * markdown stripping so the spoken answer sounds human instead of reading
 * syntax aloud.
 */
object Voices {
    fun config(settings: Settings): VoiceConfig = VoiceConfig(
        profile = settings.voiceProfile,
        warp = settings.voiceWarp,
        engine = settings.voiceEngine,
        voiceName = settings.voiceName,
        humanize = settings.voiceHumanize,
        lang = settings.speechLang,
        pitchMul = settings.voicePitch,
        rateMul = settings.voiceRate,
    )

    /** Returns (pitch, rate) for a preset blended by the depth/warp slider and fine-tune multipliers. */
    fun tuning(
        profile: String,
        warp: Float,
        pitchMul: Float = 1f,
        rateMul: Float = 1f,
    ): Pair<Float, Float> {
        val spec = VOICE_PROFILES.firstOrNull { it.id == profile } ?: VOICE_PROFILES.first()
        val w = warp.coerceIn(0f, 1f)
        // Deep-Vocal uses the full warp range; other presets keep their own
        // character and only bend slightly with the depth slider.
        val depth = if (spec.id == "spader") 1f else 0.45f
        val pitch = (1f - (1f - spec.pitch) * w * depth) * pitchMul.coerceIn(0.7f, 1.3f)
        val rate = (1f - (1f - spec.rate) * w * depth) * rateMul.coerceIn(0.7f, 1.3f)
        return pitch.coerceIn(0.35f, 1.8f) to rate.coerceIn(0.5f, 1.7f)
    }

    fun clean(text: String): String {
        var t = text
        t = t.replace(Regex("```[\\s\\S]*?```"), " ")
        t = t.replace(Regex("`([^`]*)`"), "$1")
        t = t.replace(Regex("!\\[[^\\]]*\\]\\([^)]*\\)"), " ")
        t = t.replace(Regex("\\[([^\\]]+)\\]\\([^)]*\\)"), "$1")
        t = t.replace(Regex("https?://\\S+"), "link")
        t = t.replace(Regex("(?m)^\\s{0,3}(#{1,6}|[-*+>]|\\d+\\.)\\s+"), " ")
        t = t.replace(Regex("[*_#|>~]+"), " ")
        t = t.replace(Regex("\\s+"), " ")
        return t.trim()
    }

    /** Splits a full reply into speakable sentence/clause chunks. */
    fun chunks(text: String): List<String> {
        val cleaned = clean(text)
        if (cleaned.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        val parts = cleaned.split(Regex("(?<=[.!?।])\\s+"))
        for (p in parts) {
            val s = p.trim()
            if (s.isEmpty()) continue
            if (s.length <= 220) {
                out += s
            } else {
                val sub = s.split(Regex("(?<=[,;:])\\s+"))
                val sb = StringBuilder()
                for (piece in sub) {
                    if (sb.isNotEmpty() && sb.length + piece.length > 180) {
                        out += sb.toString().trim()
                        sb.clear()
                    }
                    if (sb.isNotEmpty()) sb.append(' ')
                    sb.append(piece)
                }
                if (sb.isNotEmpty()) out += sb.toString().trim()
            }
        }
        return out
    }

    /**
     * Pops one complete sentence from [buffer] when a sentence boundary has
     * arrived (streaming TTS). Returns null when more text is needed.
     */
    fun takeSentence(buffer: StringBuilder): String? {
        val text = buffer.toString()
        var cut = -1
        for (i in text.indices) {
            val c = text[i]
            if (c == '\n') {
                if (i >= 8) {
                    cut = i
                    break
                }
            } else if (c == '.' || c == '!' || c == '?' || c == '।') {
                val next = text.getOrNull(i + 1) ?: continue
                if (next.isWhitespace() && i >= 8) {
                    cut = i
                    break
                }
            }
        }
        if (cut < 0) return null
        val sentence = text.substring(0, cut + 1).trim()
        buffer.delete(0, cut + 1)
        return sentence.ifBlank { null }
    }
}
