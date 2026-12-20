package ai.enternalrev.ultron.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Continuous, silent wake-word listener built on Android's SpeechRecognizer.
 * It never keeps an audio file: results are checked in memory for the wake
 * word and then discarded. When the wake word is heard, [onWake] receives the
 * text that followed it (possibly empty) and listening stops until [resume].
 */
class WakeWordListener(
    private val context: Context,
    private val onWake: (String) -> Unit,
    private val onStatus: (String) -> Unit = {},
) : WakeEngine {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private var paused = false
    private var wakeWords: List<String> = listOf("ultron")
    private var restartToken = 0
    private var lastWakeAt = 0L
    @Volatile private var suppressed = false

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            if (!running || paused) return
            when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    onStatus("permission")
                    return
                }
                SpeechRecognizer.ERROR_CLIENT -> scheduleRestart(600)
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> scheduleRestart(1400)
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> scheduleRestart(2600)
                SpeechRecognizer.ERROR_SERVER -> scheduleRestart(1800)
                else -> scheduleRestart(350)
            }
        }

        override fun onResults(results: Bundle?) {
            if (!running || paused || suppressed) return
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (!handle(text)) scheduleRestart(280)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!running || paused || suppressed) return
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (text.isNotBlank()) handle(text)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    override fun start(words: List<String>, sensitivity: Float) {
        wakeWords = normalizeWords(words)
        running = true
        paused = false
        suppressed = false
        lastWakeAt = 0L
        main.post { begin() }
    }

    override fun pause() {
        paused = true
        restartToken++
        main.post { cancelInternal() }
    }

    override fun resume() {
        if (!running) return
        paused = false
        restartToken++
        main.post { begin() }
    }

    override fun stop() {
        running = false
        paused = false
        suppressed = false
        restartToken++
        main.post {
            cancelInternal()
            destroyInternal()
        }
    }

    override fun suppress(on: Boolean) {
        suppressed = on
    }

    private fun begin() {
        if (!running || paused) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onStatus("unavailable")
            return
        }
        try {
            val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also {
                it.setRecognitionListener(listener)
                recognizer = it
            }
            r.startListening(intent())
            onStatus("listening")
        } catch (_: Exception) {
            destroyInternal()
            scheduleRestart(1600)
        }
    }

    private fun intent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
    }

    /** Returns true if the wake word was matched and [onWake] was invoked. */
    private fun handle(raw: String): Boolean {
        if (suppressed) return false
        val normalized = normalize(raw)
        if (normalized.isBlank()) return false
        val hit = wakeWords.firstOrNull { containsPhrase(normalized, it) } ?: return false
        val now = System.currentTimeMillis()
        if (now - lastWakeAt < 2200L) return true
        lastWakeAt = now
        val command = normalized
            .substringAfter(hit, "")
            .trim()
            .trim(',', '.', ':', '-', '!', '?', '।')
            .trim()
        restartToken++
        cancelInternal()
        onWake(command)
        return true
    }

    private fun scheduleRestart(delayMs: Long) {
        val token = ++restartToken
        main.postDelayed({
            if (token == restartToken && running && !paused) begin()
        }, delayMs)
    }

    private fun cancelInternal() {
        try {
            recognizer?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun destroyInternal() {
        try {
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }

    companion object {
        private fun normalize(text: String): String =
            text.lowercase(Locale.ROOT)
                .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        private fun normalizeWords(words: List<String>): List<String> =
            words.map { normalize(it) }
                .filter { it.isNotBlank() }
                .distinct()
                .sortedByDescending { it.length }

        private fun containsPhrase(text: String, phrase: String): Boolean {
            if (phrase.isBlank()) return false
            var from = 0
            while (true) {
                val idx = text.indexOf(phrase, from)
                if (idx < 0) return false
                val beforeOk = idx == 0 || text[idx - 1] == ' '
                val end = idx + phrase.length
                val afterOk = end >= text.length || text[end] == ' '
                if (beforeOk && afterOk) return true
                from = idx + 1
            }
        }

        /** Wake-word variants for a configured wake word. */
        fun wordsFor(wakeWord: String): List<String> {
            val w = wakeWord.trim().lowercase(Locale.ROOT).ifBlank { "ultron" }
            val list = mutableListOf(w, "hey $w", "ok $w", "okay $w")
            if (w == "ultron") {
                list += listOf(
                    "ultron", "hey ultron", "ok ultron", "okay ultron",
                    "अल्ट्रॉन", "अल्ट्रोन", "अल्टरॉन", "हे अल्ट्रॉन",
                )
            }
            return list
        }
    }
}
