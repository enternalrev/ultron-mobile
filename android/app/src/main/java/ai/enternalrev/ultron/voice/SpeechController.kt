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
 * Project Deep-Vocal (mobile chassis): Android TTS with selectable engine and
 * voice, six character presets, sentence-level prosody (human-like cadence),
 * and a streaming mode that starts speaking while the model is still writing.
 */
class SpeechController(context: Context) {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var failed = false
    private var enginePackage = ""
    private var engineToken = 0
    private val pending = ArrayDeque<() -> Unit>()
    private var currentId: String? = null
    private var currentDone: (() -> Unit)? = null
    private var session = 0
    @Volatile
    private var generation = 0
    private var streaming = false
    private var sessionFinished = true
    private var speakingNotified = false
    private val counter = AtomicInteger(0)

    var onSpeakingChanged: ((Boolean) -> Unit)? = null

    init {
        main.post { createEngine("") }
    }

    private fun createEngine(pkg: String) {
        try {
            tts?.let {
                runCatching { it.stop() }
                runCatching { it.shutdown() }
            }
        } catch (_: Exception) {
        }
        tts = null
        ready = false
        failed = false
        enginePackage = pkg
        val token = ++engineToken
        val listener = TextToSpeech.OnInitListener { status ->
            main.post {
                // Ignore callbacks from an engine instance that has already been replaced.
                if (token != engineToken) return@post
                ready = status == TextToSpeech.SUCCESS
                failed = !ready
                if (ready) {
                    runCatching { tts?.setOnUtteranceProgressListener(progress) }
                }
                val queued = pending.toList()
                pending.clear()
                queued.forEach { action -> runCatching { action() } }
            }
        }
        try {
            tts = if (pkg.isBlank()) {
                TextToSpeech(appContext, listener)
            } else {
                TextToSpeech(appContext, listener, pkg)
            }
        } catch (_: Exception) {
            if (token != engineToken) return
            tts = null
            ready = false
            failed = true
            main.post {
                if (token != engineToken) return@post
                val queued = pending.toList()
                pending.clear()
                queued.forEach { action -> runCatching { action() } }
            }
        }
    }

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            if (utteranceId == null || !utteranceId.startsWith("u-")) return
            main.post {
                if (!speakingNotified) {
                    speakingNotified = true
                    runCatching { onSpeakingChanged?.invoke(true) }
                }
            }
        }

        override fun onDone(utteranceId: String?) {
            complete(utteranceId)
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            complete(utteranceId)
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            complete(utteranceId)
        }

        override fun onStop(utteranceId: String?, interrupted: Boolean) {
            complete(utteranceId)
        }
    }

    private fun complete(utteranceId: String?) {
        main.post {
            if (utteranceId == null || utteranceId != currentId) return@post
            val done = currentDone
            currentDone = null
            currentId = null
            streaming = false
            sessionFinished = true
            notifyStopped()
            runCatching { done?.invoke() }
        }
    }

    private fun notifyStopped() {
        if (speakingNotified) {
            speakingNotified = false
            runCatching { onSpeakingChanged?.invoke(false) }
        }
    }

    private fun withEngine(pkg: String, action: () -> Unit) {
        val target = pkg.trim()
        if (target != enginePackage) {
            pending.add(action)
            createEngine(target)
            return
        }
        if (ready || failed) action() else pending.add(action)
    }

    private fun applyVoice(engine: TextToSpeech, config: VoiceConfig, sentence: String) {
        val devanagari = Regex("[\\u0900-\\u097F]").containsMatchIn(sentence)
        val locale = if (devanagari) Locale("hi", "IN") else Locale.forLanguageTag(config.lang.ifBlank { "en-IN" })
        val chosen = config.voiceName.takeIf { it.isNotBlank() }?.let { name ->
            runCatching { engine.voices?.firstOrNull { it.name == name } }.getOrNull()
        }
        if (chosen != null && chosen.locale.language.equals(locale.language, ignoreCase = true)) {
            val res = runCatching { engine.setVoice(chosen) }.getOrDefault(TextToSpeech.ERROR)
            if (res == TextToSpeech.SUCCESS) return
        }
        val res = runCatching { engine.setLanguage(locale) }.getOrDefault(TextToSpeech.ERROR)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            runCatching { engine.setLanguage(Locale.US) }
        }
    }

    private fun speakChunks(engine: TextToSpeech, mySession: Int, config: VoiceConfig, chunks: List<String>, gapFirst: Boolean) {
        val (basePitch, baseRate) = Voices.tuning(config.profile, config.warp, config.pitchMul, config.rateMul)
        if (gapFirst && config.humanize) {
            runCatching { engine.playSilentUtterance(170L, TextToSpeech.QUEUE_ADD, "s-$mySession-g${counter.incrementAndGet()}") }
        }
        chunks.forEachIndexed { i, chunk ->
            val prosody = when {
                chunk.endsWith("?") -> 1.06f
                chunk.endsWith("!") -> 1.05f
                else -> 1f
            }
            val pitch = (basePitch * prosody).coerceIn(0.35f, 1.8f)
            val rate = baseRate.coerceIn(0.55f, 1.6f)
            try {
                engine.setPitch(pitch)
                engine.setSpeechRate(rate)
                applyVoice(engine, config, chunk)
                val id = "u-$mySession-${counter.incrementAndGet()}"
                val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f) }
                val res = engine.speak(chunk, TextToSpeech.QUEUE_ADD, params, id)
                if (res == TextToSpeech.SUCCESS) {
                    currentId = id
                    if (config.humanize && i < chunks.lastIndex) {
                        val pause = if (chunk.endsWith(",") || chunk.endsWith(";")) 90L else 190L
                        runCatching { engine.playSilentUtterance(pause, TextToSpeech.QUEUE_ADD, "s-$mySession-${counter.incrementAndGet()}") }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun beginSession(config: VoiceConfig, chunks: List<String>, onDone: (() -> Unit)?, flush: Boolean): Boolean {
        val engine = tts
        if (engine == null || !ready) {
            if (failed) {
                currentDone = null
                currentId = null
                streaming = false
                sessionFinished = true
                runCatching { onDone?.invoke() }
            }
            return false
        }
        if (flush) {
            runCatching { engine.stop() }
        }
        session++
        val mySession = session
        sessionFinished = false
        currentDone = onDone
        currentId = null
        speakChunks(engine, mySession, config, chunks, gapFirst = false)
        if (currentId == null) {
            sessionFinished = true
            streaming = false
            currentDone = null
            notifyStopped()
            runCatching { onDone?.invoke() }
            return false
        }
        return true
    }

    /** True once the TTS engine has finished loading and can accept speech. */
    fun isReady(): Boolean = ready

    fun speak(text: String, config: VoiceConfig, onDone: (() -> Unit)? = null) {
        val chunks = Voices.chunks(text)
        if (chunks.isEmpty()) {
            main.post { runCatching { onDone?.invoke() } }
            return
        }
        val gen = ++generation
        main.post {
            if (gen != generation) return@post
            withEngine(config.engine) {
                if (gen != generation) return@withEngine
                streaming = false
                beginSession(config, chunks, onDone, flush = true)
            }
        }
    }

    /** Streaming TTS: enqueues sentences without cutting off what is already playing. */
    fun speakChunk(text: String, config: VoiceConfig) {
        val chunks = Voices.chunks(text)
        if (chunks.isEmpty()) return
        val gen = generation
        main.post {
            // Drop chunks queued before a stop() or a newer full speak().
            if (gen != generation) return@post
            withEngine(config.engine) {
                if (gen != generation || !ready) return@withEngine
                if (streaming && !sessionFinished) {
                    speakChunks(tts ?: return@withEngine, session, config, chunks, gapFirst = true)
                } else {
                    streaming = true
                    beginSession(config, chunks, null, flush = true)
                }
            }
        }
    }

    /** Marks the end of a streamed reply; [onDone] fires when the last chunk finishes. */
    fun finishStreaming(onDone: (() -> Unit)?) {
        val gen = generation
        main.post {
            if (gen != generation) {
                streaming = false
                sessionFinished = true
                runCatching { onDone?.invoke() }
                return@post
            }
            // If the engine is still initialising, wait for queued chunks to be
            // enqueued first so onDone never fires before the reply is spoken.
            if (pending.isNotEmpty()) {
                pending.add { finishStreaming(onDone) }
                return@post
            }
            if (sessionFinished || currentId == null) {
                streaming = false
                sessionFinished = true
                runCatching { onDone?.invoke() }
            } else {
                currentDone = onDone
                streaming = false
            }
        }
    }

    fun stop() {
        generation++
        main.post {
            session++
            currentId = null
            currentDone = null
            sessionFinished = true
            streaming = false
            runCatching { tts?.stop() }
            notifyStopped()
        }
    }

    fun listEngines(onResult: (List<Pair<String, String>>) -> Unit) {
        main.post {
            withEngine(enginePackage) {
                val out = mutableListOf<Pair<String, String>>()
                if (ready) {
                    val list = runCatching { tts?.engines }.getOrNull().orEmpty()
                    list.forEach { e ->
                        val pkg = e.name ?: return@forEach
                        val label = e.label?.takeIf { it.isNotBlank() } ?: pkg
                        if (out.none { it.first == pkg }) out += pkg to label
                    }
                }
                runCatching { onResult(out) }
            }
        }
    }

    fun listVoices(lang: String, enginePkg: String, onResult: (List<Pair<String, String>>) -> Unit) {
        main.post {
            withEngine(enginePkg) {
                val out = mutableListOf<Pair<String, String>>()
                if (ready) {
                    val prefix = lang.substringBefore('-').lowercase(Locale.ROOT)
                    val voices = runCatching { tts?.voices }.getOrNull().orEmpty()
                    voices
                        .filter { it.locale.language.lowercase(Locale.ROOT) == prefix }
                        .sortedWith(compareBy({ it.locale.country }, { it.name }))
                        .forEach { v ->
                            val tag = buildString {
                                append(v.locale.toLanguageTag())
                                append(if (v.isNetworkConnectionRequired) " · NET" else " · LOCAL")
                            }
                            if (out.none { it.first == v.name }) out += v.name to "${v.name}  ($tag)"
                        }
                }
                runCatching { onResult(out) }
            }
        }
    }

    fun shutdown() {
        generation++
        main.post {
            session++
            currentId = null
            currentDone = null
            sessionFinished = true
            streaming = false
            pending.clear()
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
            tts = null
            ready = false
            failed = false
            enginePackage = ""
            notifyStopped()
        }
    }
}
