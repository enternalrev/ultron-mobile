package ai.enternalrev.ultron.voice

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Project Deep-Vocal (mobile chassis): Android TTS with a pitch/cadence warp.
 * Warp 0 = natural voice, warp 1 = full sub-octave Spader growl (lower pitch,
 * slightly slower cadence).
 */
class SpeechController(context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var failed = false
    private var pending: (() -> Unit)? = null
    private var currentId: String? = null
    private var currentDone: (() -> Unit)? = null
    private val counter = AtomicInteger(0)

    var onSpeakingChanged: ((Boolean) -> Unit)? = null

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                main.post {
                    ready = status == TextToSpeech.SUCCESS
                    failed = !ready
                    if (ready) {
                        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                if (utteranceId == currentId) {
                                    main.post { onSpeakingChanged?.invoke(true) }
                                }
                            }

                            override fun onDone(utteranceId: String?) {
                                finish(utteranceId)
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                finish(utteranceId)
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                finish(utteranceId)
                            }

                            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                finish(utteranceId)
                            }
                        })
                    }
                    val queued = pending
                    pending = null
                    queued?.invoke()
                }
            }
        } catch (_: Exception) {
            failed = true
            ready = false
        }
    }

    private fun finish(utteranceId: String?) {
        main.post {
            if (utteranceId == null || utteranceId != currentId) return@post
            val done = currentDone
            currentId = null
            currentDone = null
            onSpeakingChanged?.invoke(false)
            try {
                done?.invoke()
            } catch (_: Exception) {
            }
        }
    }

    fun speak(text: String, lang: String, warp: Float, onDone: (() -> Unit)? = null) {
        val clean = text
            .replace(Regex("[*_#`>|]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isEmpty()) {
            onDone?.invoke()
            return
        }
        val action: () -> Unit = {
            val engine = tts
            if (engine == null || !ready) {
                if (failed) onDone?.invoke()
            } else {
                val w = warp.coerceIn(0f, 1f)
                try {
                    engine.setPitch((1f - 0.58f * w).coerceIn(0.35f, 1f))
                    engine.setSpeechRate((1f - 0.14f * w).coerceIn(0.6f, 1.2f))
                    val devanagari = Regex("[\\u0900-\\u097F]").containsMatchIn(clean)
                    val locale = if (devanagari) {
                        Locale("hi", "IN")
                    } else {
                        Locale.forLanguageTag(lang.ifBlank { "en-IN" })
                    }
                    val res = engine.setLanguage(locale)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale.US)
                    }
                    val id = "ultron-${counter.incrementAndGet()}"
                    currentId = id
                    currentDone = onDone
                    val params = Bundle().apply {
                        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f)
                    }
                    val spoken = engine.speak(clean.take(4000), TextToSpeech.QUEUE_FLUSH, params, id)
                    if (spoken != TextToSpeech.SUCCESS) {
                        if (currentId == id) {
                            currentId = null
                            currentDone = null
                        }
                        onDone?.invoke()
                    }
                } catch (_: Exception) {
                    currentId = null
                    currentDone = null
                    onDone?.invoke()
                }
            }
        }
        main.post {
            if (ready || failed) action() else pending = action
        }
    }

    fun stop() {
        main.post {
            try {
                tts?.stop()
            } catch (_: Exception) {
            }
        }
    }

    fun shutdown() {
        main.post {
            try {
                tts?.stop()
                tts?.shutdown()
            } catch (_: Exception) {
            }
            tts = null
            ready = false
        }
    }
}
