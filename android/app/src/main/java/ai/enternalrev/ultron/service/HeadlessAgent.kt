package ai.enternalrev.ultron.service

import ai.enternalrev.ultron.ai.LlmClient
import ai.enternalrev.ultron.ai.SystemPrompt
import ai.enternalrev.ultron.ai.UltronTools
import ai.enternalrev.ultron.audio.UltronSoundFx
import ai.enternalrev.ultron.data.AgentBus
import ai.enternalrev.ultron.data.ChatMessage
import ai.enternalrev.ultron.data.ChatStore
import ai.enternalrev.ultron.data.MemoryStore
import ai.enternalrev.ultron.data.SecretStore
import ai.enternalrev.ultron.data.Settings
import ai.enternalrev.ultron.data.SettingsRepository
import ai.enternalrev.ultron.voice.SpeechController
import ai.enternalrev.ultron.voice.VoiceListener
import ai.enternalrev.ultron.voice.Voices
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Handles a wake-word turn without opening the UI: prompt -> listen (if needed)
 * -> model with on-device tools -> spoken reply. Messages are written to the
 * same session log the app shows, so background conversations appear in SESSION.
 * When the turn completes the agent goes idle and the sentry silently re-arms
 * for the next wake word — it never turns itself off.
 */
class HeadlessAgent(
    context: Context,
    private val onStatus: (String) -> Unit,
    private val onIdle: () -> Unit,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val settingsRepo = SettingsRepository(appContext)
    private val secrets = SecretStore(appContext)
    private val chatStore = ChatStore(appContext)
    private val memoryStore = MemoryStore(appContext)
    private val tools = UltronTools(appContext, memoryStore)
    private val llm = LlmClient()
    private val speech = SpeechController(appContext)
    private val listener = VoiceListener(appContext)

    private var settings: Settings = settingsRepo.load()
    private var captureJob: Job? = null
    private var turnJob: Job? = null
    private var watchdogJob: Job? = null
    private var speakJob: Job? = null
    private var active = false
    private var nextId = System.currentTimeMillis()

    init {
        listener.onResult = { text ->
            captureJob?.cancel()
            if (active) {
                if (text.isBlank()) speakAndFinish("I didn't catch that, Boss.") else process(text)
            }
        }
        listener.onError = { _ ->
            captureJob?.cancel()
            if (active) finish()
        }
        speech.onSpeakingChanged = { speaking ->
            if (active && speaking) onStatus("SPEAKING")
        }
    }

    fun handle(command: String) {
        active = true
        settings = settingsRepo.load()
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            delay(150_000)
            if (active) finish()
        }
        val provider = LlmClient.resolveForSettings(settings)
        val key = secrets.get(LlmClient.keyName(provider.id)).trim()
        if (provider.protocol == "gemini" && key.isBlank()) {
            speakAndFinish("The Gemini uplink is not configured, Boss.")
            return
        }
        if (!provider.builtIn && (provider.baseUrl.isBlank() || provider.model.isBlank())) {
            speakAndFinish("The selected provider is not configured, Boss.")
            return
        }
        if (command.isNotBlank()) {
            process(command)
        } else {
            onStatus("RESPONDING")
            speech.speak("Yes, Boss?", Voices.config(settings)) {
                if (active) startCapture()
            }
        }
    }

    private fun startCapture() {
        onStatus("LISTENING")
        listener.start(settings.speechLang)
        captureJob = scope.launch {
            delay(9000)
            listener.cancel()
            if (active) finish()
        }
    }

    private fun process(text: String) {
        captureJob?.cancel()
        onStatus("PROCESSING")
        turnJob = scope.launch {
            settings = settingsRepo.load()
            val provider = LlmClient.resolveForSettings(settings)
            val key = secrets.get(LlmClient.keyName(provider.id)).trim()
            if (provider.protocol == "gemini" && key.isBlank()) {
                speakAndFinish("The Gemini uplink is not configured, Boss.")
                return@launch
            }
            if (!provider.builtIn && (provider.baseUrl.isBlank() || provider.model.isBlank())) {
                speakAndFinish("The selected provider is not configured, Boss.")
                return@launch
            }
            val history = chatStore.load()
            val now = System.currentTimeMillis()
            val userMsg = ChatMessage(nextId++, "user", text, time = now)
            val withUser = history + userMsg
            chatStore.save(withUser)
            AgentBus.begin(text)

            val deviceLine = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
            val time = SimpleDateFormat("EEEE, dd MMMM yyyy · HH:mm", Locale.getDefault()).format(Date(now))
            val sysPrompt = SystemPrompt.build(
                userName = settings.userName,
                deviceLine = deviceLine,
                memoryBlock = memoryStore.promptBlock(),
                localTime = time,
                replyStyle = settings.replyStyle,
                extraInstructions = settings.extraInstructions,
                compact = settings.fastMode,
            )

            val streamVoice = settings.voiceReplies && settings.streamSpeech
            val voiceConfig = Voices.config(settings)
            val speakBuffer = StringBuilder()
            var spokeAny = false
            val historyLimit = if (settings.fastMode) settings.historyLimit.coerceIn(6, 14) else settings.historyLimit.coerceIn(6, 60)

            val result = try {
                withContext(Dispatchers.IO) {
                    llm.runTurn(
                        apiKey = key,
                        provider = provider,
                        settings = settings,
                        systemPrompt = sysPrompt,
                        history = history.takeLast(historyLimit),
                        userText = text,
                        declarations = tools.declarations(),
                        executor = { name, args ->
                            val step = AgentBus.labelFor(name, args)
                            AgentBus.stepStart(step)
                            val res = tools.execute(name, args)
                            AgentBus.stepDone(step, res.ok)
                            res
                        },
                        isCancelled = { !active },
                        onDelta = { piece ->
                            if (streamVoice && active) {
                                speakBuffer.append(piece)
                                while (true) {
                                    val sentence = Voices.takeSentence(speakBuffer) ?: break
                                    if (sentence.isNotBlank()) {
                                        speech.speakChunk(sentence, voiceConfig)
                                        spokeAny = true
                                    }
                                }
                            }
                        },
                        onTool = { ev ->
                            onStatus("RUNNING ${ev.name.uppercase(Locale.ROOT)}")
                        },
                        onMode = {},
                        modeFor = { name -> tools.modeFor(name) },
                    )
                }
            } catch (e: Exception) {
                if (!active) return@launch
                val msg = "I could not complete that request: ${e.message ?: "link error"}."
                chatStore.save(withUser + ChatMessage(nextId++, "error", msg))
                AgentBus.finish(false)
                runCatching { UltronSoundFx.error(appContext) }
                speakAndFinish(msg)
                return@launch
            }
            if (!active) return@launch
            val reply = result.text.ifBlank { if (result.toolEvents.isNotEmpty()) "Done, Boss." else "…" }
            chatStore.save(withUser + ChatMessage(nextId++, "model", reply, result.toolEvents))
            AgentBus.finish(!result.cancelled)
            runCatching { if (result.cancelled) UltronSoundFx.standby(appContext) else UltronSoundFx.success(appContext) }

            if (!settings.voiceReplies) {
                finish()
                return@launch
            }
            if (streamVoice && (spokeAny || speakBuffer.isNotEmpty())) {
                val tail = Voices.clean(speakBuffer.toString())
                if (tail.isNotBlank()) speech.speakChunk(tail, voiceConfig)
                onStatus("SPEAKING")
                armSpeakWatchdog(reply.length)
                if (spokeAny || tail.isNotBlank()) {
                    speech.finishStreaming { if (active) finish() }
                } else {
                    speech.speak(reply, voiceConfig) { if (active) finish() }
                }
            } else {
                speakAndFinish(reply)
            }
        }
    }

    private fun armSpeakWatchdog(chars: Int) {
        speakJob?.cancel()
        speakJob = scope.launch {
            delay((chars * 85L + 5000L).coerceIn(6000L, 90_000L))
            if (active) finish()
        }
    }

    private fun speakAndFinish(text: String) {
        if (!active) return
        if (!settings.voiceReplies) {
            finish()
            return
        }
        onStatus("SPEAKING")
        armSpeakWatchdog(text.length)
        speech.speak(text, Voices.config(settings)) {
            if (active) finish()
        }
    }

    private fun finish() {
        if (!active) return
        active = false
        watchdogJob?.cancel()
        speakJob?.cancel()
        captureJob?.cancel()
        turnJob?.cancel()
        listener.cancel()
        // Make sure no stray TTS tail keeps playing while the wake listener re-arms.
        runCatching { speech.stop() }
        onStatus("STANDBY")
        onIdle()
    }

    fun cancel() {
        active = false
        AgentBus.clear()
        watchdogJob?.cancel()
        speakJob?.cancel()
        captureJob?.cancel()
        turnJob?.cancel()
        listener.cancel()
        speech.stop()
    }

    fun shutdown() {
        active = false
        watchdogJob?.cancel()
        speakJob?.cancel()
        captureJob?.cancel()
        turnJob?.cancel()
        listener.cancel()
        listener.destroy()
        speech.shutdown()
        scope.cancel()
    }
}
