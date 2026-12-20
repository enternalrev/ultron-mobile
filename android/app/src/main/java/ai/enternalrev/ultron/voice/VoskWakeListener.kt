package ai.enternalrev.ultron.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import org.json.JSONObject
import org.vosk.Recognizer
import java.util.Locale
import kotlin.math.sqrt

/**
 * Continuous offline wake-word listener backed by Vosk.
 *
 * Unlike Android's SpeechRecognizer (which ends after every utterance/timeout
 * and must be restarted, making the microphone indicator flicker off and on),
 * this engine keeps a single [AudioRecord] open for the entire time always-on
 * is enabled. The mic is genuinely always on until the Boss switches the sentry
 * off. Wake phrases are recognised with a tiny grammar on the small English
 * model; the actual command is then captured with the higher-quality system
 * recogniser by [ai.enternalrev.ultron.service.HeadlessAgent].
 */
class VoskWakeListener(
    private val context: Context,
    private val onWake: (String) -> Unit,
    private val onStatus: (String) -> Unit = {},
) : WakeEngine {
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var running = false
    @Volatile private var paused = false
    @Volatile private var suppressed = false
    @Volatile private var needsReset = false
    @Volatile private var sensitivity = 0.5f
    @Volatile private var wakeWords: List<String> = listOf("ultron")
    @Volatile private var generation = 0
    @Volatile private var audio: AudioRecord? = null
    @Volatile private var recognizer: Recognizer? = null
    @Volatile private var lastWakeAt = 0L
    @Volatile private var worker: Thread? = null

    override fun start(words: List<String>, sensitivity: Float) {
        wakeWords = normalizeWords(words)
        this.sensitivity = sensitivity.coerceIn(0f, 1f)
        running = true
        paused = false
        suppressed = false
        needsReset = false
        lastWakeAt = 0L
        startLoop()
    }

    override fun pause() {
        paused = true
        generation++
        runCatching { audio?.stop() }
    }

    override fun resume() {
        if (!running) return
        paused = false
        suppressed = false
        needsReset = true
        generation++
        val w = worker
        if (w != null && w.isAlive) {
            main.postDelayed({ if (running && !paused) startLoop() }, 140)
        } else {
            startLoop()
        }
    }

    override fun stop() {
        running = false
        paused = false
        generation++
        runCatching { audio?.stop() }
    }

    override fun suppress(on: Boolean) {
        if (suppressed == on) return
        suppressed = on
        if (!on) needsReset = true
    }

    private fun startLoop() {
        if (!running || paused) return
        val existing = worker
        if (existing != null && existing.isAlive) return
        val myGen = ++generation
        val t = Thread({ runLoop(myGen) }, "ultron-wake-vosk")
        t.isDaemon = true
        worker = t
        t.start()
    }

    @SuppressLint("MissingPermission")
    private fun runLoop(myGen: Int) {
        var fired = false
        var failed: String? = null
        try {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                onStatus("permission")
                paused = true
                return
            }
            val model = WakeModelManager.loadModel(context)
            if (model == null) {
                onStatus("no_model")
                paused = true
                return
            }
            if (!running || paused || myGen != generation) return

            // Free-form decoding: the small model has no "ultron" token, so a
            // grammar would ignore it. Fuzzy phonetic matching below catches the
            // model's closest transcriptions ("ultra", "altron", ...).
            val rec = Recognizer(model, SAMPLE_RATE.toFloat())
            recognizer = rec

            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) {
                failed = "audio"
                return
            }
            val ar = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf, SAMPLE_RATE / 4 * 2),
            )
            if (ar.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { ar.release() }
                failed = "audio"
                return
            }
            audio = ar
            try {
                ar.startRecording()
            } catch (e: Exception) {
                failed = "audio"
                return
            }
            if (ar.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                failed = "audio"
                return
            }
            onStatus("listening")

            val buf = ShortArray(2048)
            var frame = 0
            var quiet = 0
            while (running && !paused && myGen == generation) {
                if (suppressed) {
                    // Keep the microphone genuinely open and drain audio, but do
                    // not feed TTS/echo into the recognizer.
                    val n = ar.read(buf, 0, buf.size)
                    if (n < 0) {
                        failed = "read"
                        break
                    }
                    if (needsReset) {
                        needsReset = false
                        runCatching { rec.reset() }
                    }
                    continue
                }
                if (needsReset) {
                    needsReset = false
                    runCatching { rec.reset() }
                }
                val n = ar.read(buf, 0, buf.size)
                if (n < 0) {
                    failed = "read"
                    break
                }
                if (n == 0) continue
                val threshold = 750f - 600f * sensitivity
                if (rms(buf, n) < threshold) {
                    quiet++
                    // Speech may have just ended on a quiet frame; poll the pending
                    // partial result so the wake word is never missed at the tail.
                    if (frame > 0 && quiet % 3 == 0) {
                        val pending = extract(rec.partialResult, "partial")
                        if (pending.isNotBlank() && containsWake(pending)) {
                            val now = System.currentTimeMillis()
                            if (now - lastWakeAt > 1800L) {
                                lastWakeAt = now
                                fired = true
                                paused = true
                                break
                            }
                        }
                    }
                    continue
                }
                quiet = 0
                frame++
                val accepted = rec.acceptWaveForm(buf, n)
                val text = when {
                    accepted -> extract(rec.result, "text")
                    frame % 2 == 0 -> extract(rec.partialResult, "partial")
                    else -> ""
                }
                if (text.isNotBlank() && containsWake(text)) {
                    val now = System.currentTimeMillis()
                    if (now - lastWakeAt > 1800L) {
                        lastWakeAt = now
                        fired = true
                        paused = true
                        break
                    }
                }
            }
        } catch (e: Throwable) {
            failed = e.message ?: "error"
        } finally {
            runCatching { audio?.stop() }
            runCatching { audio?.release() }
            audio = null
            runCatching { recognizer?.close() }
            recognizer = null
            if (worker === Thread.currentThread()) worker = null
            if (fired) {
                main.post { onWake("") }
            } else if (running && !paused && myGen == generation) {
                // Unexpected audio/read failure: recover quietly without giving up.
                if (failed != null) onStatus("retrying")
                main.postDelayed({
                    if (running && !paused && myGen == generation) startLoop()
                }, 1500)
            }
        }
    }

    private fun rms(buf: ShortArray, n: Int): Float {
        var sum = 0.0
        for (i in 0 until n) {
            val v = buf[i].toDouble()
            sum += v * v
        }
        return sqrt(sum / n).toFloat()
    }

    private fun extract(json: String, key: String): String = try {
        JSONObject(json).optString(key, "")
    } catch (_: Exception) {
        ""
    }

    private fun containsWake(text: String): Boolean {
        val norm = normalize(text)
        if (norm.isBlank()) return false
        val tokens = norm.split(' ')
        for (w in wakeWords) {
            // Exact phrase and common "hey/ok <wake>" forms.
            if (containsPhrase(norm, w)) return true
            if (containsPhrase(norm, "hey $w")) return true
            if (containsPhrase(norm, "ok $w")) return true
            if (containsPhrase(norm, "okay $w")) return true
            // Phonetic aliases for OOV wake words (the model cannot spell "ultron").
            for (alias in aliasesFor(w)) {
                if (alias.contains(' ')) {
                    if (containsPhrase(norm, alias)) return true
                } else if (tokens.any { it == alias }) {
                    return true
                }
            }
            // Fuzzy match against single tokens (handles accent/transcription drift).
            if (w.length >= 5) {
                val tolerance = if (w == "ultron") 2 else 1
                for (t in tokens) {
                    if (t.length >= 5 && levenshtein(t, w) <= tolerance) return true
                }
            }
        }
        return false
    }

    private fun aliasesFor(w: String): List<String> = when (w) {
        "ultron" -> listOf(
            "ultra", "ultron", "altron", "ultro", "ultram", "ultran", "ultrons",
            "ultra's", "all tron", "al tron", "ultra on", "ultra one", "ultra and",
            "ultra own", "ultra in", "ultra won", "ultron's",
        )
        else -> emptyList()
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[b.length]
    }

    companion object {
        private const val SAMPLE_RATE = 16000

        private fun normalize(text: String): String =
            text.lowercase(Locale.ROOT)
                .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        private fun normalizeWords(words: List<String>): List<String> {
            val base = words.map { normalize(it) }
                .filter { it.isNotBlank() && it.all { c -> c.code < 128 } }
            // The helper list includes "hey ultron" etc.; keep only base words here
            // because containsWake adds the hey/ok variants itself.
            val singles = base.filter { !it.contains(' ') }
            val result = singles.ifEmpty { base }.ifEmpty { listOf("ultron") }
            return result.distinct().sortedByDescending { it.length }
        }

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
    }
}
