package ai.enternalrev.ultron.data

import android.content.Context
import android.content.SharedPreferences

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): Settings = Settings(
        model = prefs.getString("model", "gemini-2.5-flash") ?: "gemini-2.5-flash",
        userName = prefs.getString("user_name", "Boss") ?: "Boss",
        voiceReplies = prefs.getBoolean("voice_replies", true),
        voiceWarp = prefs.getFloat("voice_warp", 0.55f),
        speechLang = prefs.getString("speech_lang", "en-IN") ?: "en-IN",
        reducedMotion = prefs.getBoolean("reduced_motion", false),
        autoCheckUpdates = prefs.getBoolean("auto_check_updates", true),
        temperature = prefs.getFloat("temperature", 0.85f),
    )

    fun save(s: Settings) {
        prefs.edit()
            .putString("model", s.model)
            .putString("user_name", s.userName)
            .putBoolean("voice_replies", s.voiceReplies)
            .putFloat("voice_warp", s.voiceWarp.coerceIn(0f, 1f))
            .putString("speech_lang", s.speechLang)
            .putBoolean("reduced_motion", s.reducedMotion)
            .putBoolean("auto_check_updates", s.autoCheckUpdates)
            .putFloat("temperature", s.temperature.coerceIn(0f, 2f))
            .apply()
    }
}
