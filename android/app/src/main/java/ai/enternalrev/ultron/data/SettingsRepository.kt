package ai.enternalrev.ultron.data

import android.content.Context
import android.content.SharedPreferences

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): Settings {
        val d = Settings()
        return Settings(
            model = prefs.getString("model", d.model) ?: d.model,
            userName = prefs.getString("user_name", d.userName) ?: d.userName,
            voiceReplies = prefs.getBoolean("voice_replies", d.voiceReplies),
            voiceWarp = prefs.getFloat("voice_warp", d.voiceWarp).coerceIn(0f, 1f),
            speechLang = prefs.getString("speech_lang", d.speechLang) ?: d.speechLang,
            reducedMotion = prefs.getBoolean("reduced_motion", d.reducedMotion),
            autoCheckUpdates = prefs.getBoolean("auto_check_updates", d.autoCheckUpdates),
            temperature = prefs.getFloat("temperature", d.temperature).coerceIn(0f, 2f),
            theme = prefs.getString("theme", d.theme) ?: d.theme,
            alwaysOn = prefs.getBoolean("always_on", d.alwaysOn),
            wakeWord = prefs.getString("wake_word", d.wakeWord) ?: d.wakeWord,
            autoListen = prefs.getBoolean("auto_listen", d.autoListen),
            haptics = prefs.getBoolean("haptics", d.haptics),
            keepScreenOn = prefs.getBoolean("keep_screen_on", d.keepScreenOn),
            replyStyle = prefs.getString("reply_style", d.replyStyle) ?: d.replyStyle,
            historyLimit = prefs.getInt("history_limit", d.historyLimit).coerceIn(6, 60),
        )
    }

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
            .putString("theme", s.theme)
            .putBoolean("always_on", s.alwaysOn)
            .putString("wake_word", s.wakeWord)
            .putBoolean("auto_listen", s.autoListen)
            .putBoolean("haptics", s.haptics)
            .putBoolean("keep_screen_on", s.keepScreenOn)
            .putString("reply_style", s.replyStyle)
            .putInt("history_limit", s.historyLimit.coerceIn(6, 60))
            .apply()
    }
}
