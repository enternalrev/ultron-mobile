package ai.enternalrev.ultron.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): Settings {
        val d = Settings()
        val storedModel = prefs.getString("model", d.model)?.trim().orEmpty()
        val model = when {
            storedModel.isBlank() -> DEFAULT_GEMINI_MODEL
            storedModel in DEPRECATED_GEMINI_MODELS -> DEFAULT_GEMINI_MODEL
            else -> storedModel
        }
        val storedTheme = prefs.getString("theme", d.theme) ?: d.theme
        val theme = if (storedTheme in THEME_IDS) storedTheme else "mono"
        val storedStyle = prefs.getString("reply_style", d.replyStyle) ?: d.replyStyle
        val replyStyle = if (storedStyle in setOf("concise", "balanced", "detailed")) storedStyle else "balanced"
        val storedProfile = prefs.getString("voice_profile", d.voiceProfile) ?: d.voiceProfile
        val voiceProfile = if (storedProfile in VOICE_PROFILE_IDS) storedProfile else d.voiceProfile
        val storedLang = prefs.getString("speech_lang", d.speechLang) ?: d.speechLang
        val speechLang = if (storedLang in setOf("en-IN", "en-US", "hi-IN")) storedLang else "en-IN"
        return Settings(
            model = model,
            userName = prefs.getString("user_name", d.userName) ?: d.userName,
            voiceReplies = prefs.getBoolean("voice_replies", d.voiceReplies),
            voiceWarp = prefs.getFloat("voice_warp", d.voiceWarp).coerceIn(0f, 1f),
            voiceProfile = voiceProfile,
            voiceEngine = prefs.getString("voice_engine", d.voiceEngine) ?: d.voiceEngine,
            voiceName = prefs.getString("voice_name", d.voiceName) ?: d.voiceName,
            voicePitch = prefs.getFloat("voice_pitch", d.voicePitch).coerceIn(0.7f, 1.3f),
            voiceRate = prefs.getFloat("voice_rate", d.voiceRate).coerceIn(0.7f, 1.3f),
            voiceHumanize = prefs.getBoolean("voice_humanize", d.voiceHumanize),
            streamSpeech = prefs.getBoolean("stream_speech", d.streamSpeech),
            fastMode = prefs.getBoolean("fast_mode", d.fastMode),
            speechLang = speechLang,
            reducedMotion = prefs.getBoolean("reduced_motion", d.reducedMotion),
            autoCheckUpdates = prefs.getBoolean("auto_check_updates", d.autoCheckUpdates),
            temperature = prefs.getFloat("temperature", d.temperature).coerceIn(0f, 2f),
            theme = theme,
            alwaysOn = prefs.getBoolean("always_on", d.alwaysOn),
            wakeWord = prefs.getString("wake_word", d.wakeWord) ?: d.wakeWord,
            wakeEngine = prefs.getString("wake_engine", d.wakeEngine) ?: d.wakeEngine,
            wakeSensitivity = prefs.getFloat("wake_sensitivity", d.wakeSensitivity).coerceIn(0f, 1f),
            autoListen = prefs.getBoolean("auto_listen", d.autoListen),
            haptics = prefs.getBoolean("haptics", d.haptics),
            keepScreenOn = prefs.getBoolean("keep_screen_on", d.keepScreenOn),
            replyStyle = replyStyle,
            historyLimit = prefs.getInt("history_limit", d.historyLimit).coerceIn(6, 60),
            extraInstructions = prefs.getString("extra_instructions", d.extraInstructions) ?: d.extraInstructions,
            customProviders = parseProviders(prefs.getString("custom_providers", null)),
            activeProviderId = prefs.getString("active_provider", PROVIDER_GEMINI) ?: PROVIDER_GEMINI,
            companionEnabled = prefs.getBoolean("companion_enabled", d.companionEnabled),
            companionId = prefs.getString("companion_id", d.companionId) ?: d.companionId,
            companionName = prefs.getString("companion_name", d.companionName) ?: d.companionName,
            companionSize = prefs.getFloat("companion_size", d.companionSize).coerceIn(0.75f, 1.4f),
            companionChatter = prefs.getBoolean("companion_chatter", d.companionChatter),
            companionBond = prefs.getInt("companion_bond", d.companionBond).coerceAtLeast(0),
            companionX = prefs.getFloat("companion_x", d.companionX).coerceIn(0f, 1f),
            companionY = prefs.getFloat("companion_y", d.companionY).coerceIn(0f, 1f),
            soundFx = prefs.getBoolean("sound_fx", d.soundFx),
            companionOverlayEnabled = prefs.getBoolean("companion_overlay_enabled", d.companionOverlayEnabled),
            companionOverlayMode = prefs.getString("companion_overlay_mode", d.companionOverlayMode) ?: d.companionOverlayMode,
            companionOverlayEdge = prefs.getString("companion_overlay_edge", d.companionOverlayEdge) ?: d.companionOverlayEdge,
            companionOverlayStyle = prefs.getString("companion_overlay_style", d.companionOverlayStyle) ?: d.companionOverlayStyle,
            companionOverlayX = prefs.getInt("companion_overlay_x", d.companionOverlayX),
            companionOverlayY = prefs.getInt("companion_overlay_y", d.companionOverlayY),
        )
    }

    fun save(s: Settings) {
        prefs.edit()
            .putString("model", s.model)
            .putString("user_name", s.userName)
            .putBoolean("voice_replies", s.voiceReplies)
            .putFloat("voice_warp", s.voiceWarp.coerceIn(0f, 1f))
            .putString("voice_profile", s.voiceProfile)
            .putString("voice_engine", s.voiceEngine)
            .putString("voice_name", s.voiceName)
            .putFloat("voice_pitch", s.voicePitch.coerceIn(0.7f, 1.3f))
            .putFloat("voice_rate", s.voiceRate.coerceIn(0.7f, 1.3f))
            .putBoolean("voice_humanize", s.voiceHumanize)
            .putBoolean("stream_speech", s.streamSpeech)
            .putBoolean("fast_mode", s.fastMode)
            .putString("speech_lang", s.speechLang)
            .putBoolean("reduced_motion", s.reducedMotion)
            .putBoolean("auto_check_updates", s.autoCheckUpdates)
            .putFloat("temperature", s.temperature.coerceIn(0f, 2f))
            .putString("theme", s.theme)
            .putBoolean("always_on", s.alwaysOn)
            .putString("wake_word", s.wakeWord)
            .putString("wake_engine", s.wakeEngine)
            .putFloat("wake_sensitivity", s.wakeSensitivity.coerceIn(0f, 1f))
            .putBoolean("auto_listen", s.autoListen)
            .putBoolean("haptics", s.haptics)
            .putBoolean("keep_screen_on", s.keepScreenOn)
            .putString("reply_style", s.replyStyle)
            .putInt("history_limit", s.historyLimit.coerceIn(6, 60))
            .putString("extra_instructions", s.extraInstructions.take(1200))
            .putString("custom_providers", encodeProviders(s.customProviders))
            .putString("active_provider", s.activeProviderId)
            .putBoolean("companion_enabled", s.companionEnabled)
            .putString("companion_id", s.companionId)
            .putString("companion_name", s.companionName.take(24))
            .putFloat("companion_size", s.companionSize.coerceIn(0.75f, 1.4f))
            .putBoolean("companion_chatter", s.companionChatter)
            .putInt("companion_bond", s.companionBond.coerceAtLeast(0))
            .putFloat("companion_x", s.companionX.coerceIn(0f, 1f))
            .putFloat("companion_y", s.companionY.coerceIn(0f, 1f))
            .putBoolean("sound_fx", s.soundFx)
            .putBoolean("companion_overlay_enabled", s.companionOverlayEnabled)
            .putString("companion_overlay_mode", s.companionOverlayMode)
            .putString("companion_overlay_edge", s.companionOverlayEdge)
            .putString("companion_overlay_style", s.companionOverlayStyle)
            .putInt("companion_overlay_x", s.companionOverlayX)
            .putInt("companion_overlay_y", s.companionOverlayY)
            .apply()
    }

    private fun parseProviders(raw: String?): List<CustomProvider> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id").trim()
                if (id.isBlank()) return@mapNotNull null
                val modelsArr = o.optJSONArray("models")
                val models = if (modelsArr == null) emptyList() else (0 until modelsArr.length())
                    .mapNotNull { j -> modelsArr.optString(j).takeIf { it.isNotBlank() } }
                CustomProvider(
                    id = id,
                    name = o.optString("name").ifBlank { "Custom provider" },
                    protocol = if (o.optString("protocol") == "gemini") "gemini" else "openai",
                    baseUrl = o.optString("baseUrl"),
                    model = o.optString("model"),
                    models = models,
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeProviders(list: List<CustomProvider>): String {
        val arr = JSONArray()
        list.forEach { p ->
            val o = JSONObject()
                .put("id", p.id)
                .put("name", p.name)
                .put("protocol", p.protocol)
                .put("baseUrl", p.baseUrl)
                .put("model", p.model)
            val models = JSONArray()
            p.models.forEach { models.put(it) }
            o.put("models", models)
            arr.put(o)
        }
        return arr.toString()
    }
}
