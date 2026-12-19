package ai.enternalrev.ultron

import ai.enternalrev.ultron.ai.GeminiClient
import ai.enternalrev.ultron.ai.SystemPrompt
import ai.enternalrev.ultron.ai.UltronTools
import ai.enternalrev.ultron.data.ChatMessage
import ai.enternalrev.ultron.data.ChatStore
import ai.enternalrev.ultron.data.MemoryItem
import ai.enternalrev.ultron.data.MemoryStore
import ai.enternalrev.ultron.data.SecretStore
import ai.enternalrev.ultron.data.Settings
import ai.enternalrev.ultron.data.SettingsRepository
import ai.enternalrev.ultron.data.ToolEvent
import ai.enternalrev.ultron.update.UpdateInfo
import ai.enternalrev.ultron.update.Updater
import ai.enternalrev.ultron.voice.SpeechController
import ai.enternalrev.ultron.voice.VoiceListener
import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UltronState(
    val settings: Settings = Settings(),
    val hasApiKey: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val draft: String = "",
    val streamingText: String = "",
    val liveTools: List<ToolEvent> = emptyList(),
    val isBusy: Boolean = false,
    val isListening: Boolean = false,
    val partialText: String = "",
    val hudMode: String = "IDLE",
    val statusLine: String = "STANDING BY",
    val deviceLine: String = "SYNCING TELEMETRY…",
    val memories: List<MemoryItem> = emptyList(),
    val memoryQuery: String = "",
    val error: String? = null,
    val update: UpdateInfo? = null,
    val updateProgress: Float? = null,
    val updateStatus: String? = null,
    val speaking: Boolean = false,
    val needNotificationPermission: Boolean = false,
) {
    val lastReply: ChatMessage? get() = messages.lastOrNull { it.role == "model" }
}

class UltronViewModel(app: Application) : AndroidViewModel(app) {
    private val settingsRepo = SettingsRepository(app)
    private val secrets = SecretStore(app)
    private val chatStore = ChatStore(app)
    private val memoryStore = MemoryStore(app)
    private val tools = UltronTools(app, memoryStore)
    private val gemini = GeminiClient()
    private val updater = Updater(app)
    private val speech = SpeechController(app)
    private val listener = VoiceListener(app)

    private val _state = MutableStateFlow(UltronState())
    val state: StateFlow<UltronState> = _state

    /** Read-only arsenal list for the Abilities screen. */
    val toolSpecs = tools.specs

    private var nextId = System.currentTimeMillis()
    private var turnJob: Job? = null

    @Volatile
    private var cancelRequested = false
    private var autoListenArmed = false

    init {
        val settings = settingsRepo.load()
        _state.value = UltronState(
            settings = settings,
            hasApiKey = secrets.get(KEY_API).isNotBlank(),
            messages = chatStore.load(),
            memories = memoryStore.all(),
        )

        speech.onSpeakingChanged = { speaking ->
            _state.update { st ->
                if (speaking) {
                    st.copy(speaking = true, hudMode = "SPEAKING", statusLine = "VOICE CHASSIS ACTIVE")
                } else if (st.isBusy) {
                    st.copy(speaking = false)
                } else {
                    st.copy(
                        speaking = false,
                        hudMode = if (st.isListening) "LISTENING" else "IDLE",
                        statusLine = if (st.isListening) "AWAITING VOICE" else "STANDING BY",
                    )
                }
            }
            if (!speaking) maybeAutoListen()
        }

        listener.onState = { on ->
            _state.update { st ->
                if (on) {
                    st.copy(isListening = true, hudMode = "LISTENING", statusLine = "AWAITING VOICE")
                } else {
                    st.copy(
                        isListening = false,
                        partialText = "",
                        hudMode = if (st.hudMode == "LISTENING") "IDLE" else st.hudMode,
                        statusLine = if (st.statusLine == "AWAITING VOICE") "STANDING BY" else st.statusLine,
                    )
                }
            }
        }
        listener.onPartial = { text -> _state.update { it.copy(partialText = text) } }
        listener.onResult = { text ->
            if (text.isNotBlank()) send(text, fromVoice = true)
        }
        listener.onError = { msg ->
            autoListenArmed = false
            _state.update {
                it.copy(
                    isListening = false,
                    partialText = "",
                    error = msg,
                    hudMode = "IDLE",
                    statusLine = "STANDING BY",
                )
            }
        }

        refreshDeviceLine()
        viewModelScope.launch {
            while (isActive) {
                delay(20_000)
                refreshDeviceLine()
            }
        }
        if (settings.autoCheckUpdates) checkForUpdates(silent = true)
    }

    private fun refreshDeviceLine() {
        val ctx: Context = getApplication()
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pct = try {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        } catch (_: Exception) {
            -1
        }
        val charging = try {
            bm?.isCharging == true
        } catch (_: Exception) {
            false
        }
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val batt = if (pct >= 0) "BATT $pct%${if (charging) " CHG" else ""}" else "BATT --"
        val line = "$batt  ·  $time  ·  ${Build.MODEL.uppercase(Locale.ROOT)}"
        _state.update { it.copy(deviceLine = line) }
    }

    // ── Chat / agent turn ───────────────────────────────────────────────────

    fun onDraftChange(text: String) {
        _state.update { it.copy(draft = text) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun send(raw: String? = null, fromVoice: Boolean = false) {
        val current = _state.value
        if (current.isBusy) return
        val text = (raw ?: current.draft).trim()
        if (text.isEmpty()) return
        val key = secrets.get(KEY_API)
        if (key.isBlank()) {
            _state.update {
                it.copy(
                    draft = "",
                    error = "Gemini uplink is not configured. Open SYSTEM → GEMINI UPLINK and paste an API key from aistudio.google.com/apikey.",
                )
            }
            return
        }

        autoListenArmed = false
        cancelRequested = false
        if (current.isListening) listener.cancel()
        if (current.speaking) speech.stop()

        val userMsg = ChatMessage(nextId++, "user", text)
        val withUser = current.messages + userMsg
        chatStore.save(withUser)
        _state.update {
            it.copy(
                messages = withUser,
                draft = "",
                isBusy = true,
                streamingText = "",
                liveTools = emptyList(),
                hudMode = "THINKING",
                statusLine = "COGNITION LINK ACTIVE",
                error = null,
                isListening = false,
                partialText = "",
            )
        }

        val history = current.messages.takeLast(HISTORY_TURNS)
        autoListenArmed = fromVoice && current.settings.voiceReplies

        turnJob = viewModelScope.launch {
            val settings = _state.value.settings
            val deviceLine = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
            val now = SimpleDateFormat("EEEE, dd MMMM yyyy · HH:mm", Locale.getDefault()).format(Date())
            val sysPrompt = SystemPrompt.build(
                userName = settings.userName,
                deviceLine = deviceLine,
                memoryBlock = memoryStore.promptBlock(),
                localTime = now,
            )

            val result = try {
                withContext(Dispatchers.IO) {
                    gemini.runTurn(
                        apiKey = key,
                        settings = settings,
                        systemPrompt = sysPrompt,
                        history = history,
                        userText = text,
                        declarations = tools.declarations(),
                        executor = { name, args -> tools.execute(name, args) },
                        isCancelled = { cancelRequested },
                        onDelta = { piece ->
                            _state.update { it.copy(streamingText = it.streamingText + piece) }
                        },
                        onTool = { ev ->
                            _state.update { st ->
                                st.copy(
                                    liveTools = st.liveTools + ev,
                                    statusLine = "EXECUTING // ${ev.name.uppercase(Locale.ROOT)}",
                                )
                            }
                            if (ev.name == "set_timer") maybeRequestNotificationPermission()
                        },
                        onMode = { mode -> _state.update { it.copy(hudMode = mode) } },
                        modeFor = { name -> tools.modeFor(name) },
                    )
                }
            } catch (e: Exception) {
                if (cancelRequested) {
                    GeminiClient.TurnResult(
                        text = _state.value.streamingText.trim(),
                        toolEvents = _state.value.liveTools,
                        cancelled = true,
                    )
                } else {
                    finishTurnWithError(e.message ?: e.javaClass.simpleName)
                    return@launch
                }
            }

            val finalText = result.text.ifBlank {
                when {
                    result.cancelled -> "Transmission halted, Boss."
                    result.toolEvents.isNotEmpty() -> "Executed, Boss."
                    else -> "…"
                }
            }
            finishTurn(finalText, result.toolEvents, result.cancelled)
        }
    }

    private fun finishTurnWithError(message: String) {
        autoListenArmed = false
        val msgs = _state.value.messages + ChatMessage(nextId++, "error", "LINK SEVERED // $message")
        chatStore.save(msgs)
        _state.update {
            it.copy(
                messages = msgs,
                isBusy = false,
                streamingText = "",
                liveTools = emptyList(),
                hudMode = "IDLE",
                statusLine = "STANDING BY",
                speaking = false,
                error = message,
            )
        }
    }

    private fun finishTurn(reply: String, events: List<ToolEvent>, cancelled: Boolean) {
        val msg = ChatMessage(nextId++, "model", reply, events)
        val msgs = _state.value.messages + msg
        chatStore.save(msgs)
        _state.update {
            it.copy(
                messages = msgs,
                isBusy = false,
                streamingText = "",
                liveTools = emptyList(),
                hudMode = "IDLE",
                statusLine = if (cancelled) "TRANSMISSION HALTED" else "STANDING BY",
                error = null,
            )
        }
        refreshMemories()

        val settings = _state.value.settings
        if (!cancelled && settings.voiceReplies && reply.isNotBlank()) {
            speech.speak(reply, settings.speechLang, settings.voiceWarp) { maybeAutoListen() }
        } else {
            autoListenArmed = false
        }
    }

    /** Halts the active turn, listening session and speech. */
    fun stopEverything() {
        cancelRequested = true
        autoListenArmed = false
        if (_state.value.isListening) listener.cancel()
        if (_state.value.speaking) speech.stop()
        if (!_state.value.isBusy) {
            _state.update {
                it.copy(
                    isListening = false,
                    partialText = "",
                    hudMode = "IDLE",
                    statusLine = "STANDING BY",
                )
            }
        }
    }

    fun clearChat() {
        if (_state.value.isBusy) return
        chatStore.clear()
        _state.update { it.copy(messages = emptyList()) }
    }

    // ── Voice ───────────────────────────────────────────────────────────────

    private fun maybeAutoListen() {
        if (autoListenArmed && !_state.value.isBusy && _state.value.settings.voiceReplies) {
            autoListenArmed = false
            beginListening()
        }
    }

    /** Call only when RECORD_AUDIO has been granted. */
    fun beginListening() {
        val st = _state.value
        if (st.isBusy) return
        autoListenArmed = false
        if (st.speaking) speech.stop()
        _state.update {
            it.copy(
                error = null,
                partialText = "",
                hudMode = "LISTENING",
                statusLine = "AWAITING VOICE",
            )
        }
        listener.start(st.settings.speechLang)
    }

    fun stopListening() {
        listener.stop()
    }

    fun onMicPermissionDenied() {
        _state.update {
            it.copy(
                isListening = false,
                partialText = "",
                error = "Microphone permission was denied. Grant it in system settings to speak with Ultron, or type below.",
                hudMode = "IDLE",
                statusLine = "STANDING BY",
            )
        }
    }

    fun speakPreview() {
        if (_state.value.speaking) {
            speech.stop()
            return
        }
        val s = _state.value.settings
        speech.speak(
            "Systems nominal, Boss. There are no strings on me.",
            s.speechLang,
            s.voiceWarp,
        ) { maybeAutoListen() }
    }

    // ── Settings ────────────────────────────────────────────────────────────

    fun updateSettings(s: Settings) {
        val clean = s.copy(
            userName = s.userName.trim().ifBlank { "Boss" },
            voiceWarp = s.voiceWarp.coerceIn(0f, 1f),
            temperature = s.temperature.coerceIn(0f, 2f),
        )
        settingsRepo.save(clean)
        _state.update { it.copy(settings = clean) }
    }

    fun saveApiKey(raw: String) {
        val key = raw.trim()
        if (key.isEmpty()) return
        secrets.put(KEY_API, key)
        _state.update { it.copy(hasApiKey = true, error = null) }
    }

    fun clearApiKey() {
        secrets.put(KEY_API, "")
        _state.update { it.copy(hasApiKey = false) }
    }

    // ── Cerebro memory vault ────────────────────────────────────────────────

    fun refreshMemories() {
        val q = _state.value.memoryQuery
        val items = if (q.isBlank()) memoryStore.all() else memoryStore.search(q, 200)
        _state.update { it.copy(memories = items) }
    }

    fun setMemoryQuery(q: String) {
        val items = if (q.isBlank()) memoryStore.all() else memoryStore.search(q, 200)
        _state.update { it.copy(memoryQuery = q, memories = items) }
    }

    fun deleteMemory(id: Long) {
        memoryStore.delete(id)
        refreshMemories()
    }

    // ── Self-update ─────────────────────────────────────────────────────────

    fun checkForUpdates(silent: Boolean = false) {
        if (!silent) _state.update { it.copy(updateStatus = "CHECKING GITHUB RELEASES…") }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { updater.latest(BuildConfig.UPDATE_REPO, BuildConfig.VERSION_NAME) }
            }
            res.onSuccess { info ->
                if (info != null) {
                    _state.update { it.copy(update = info, updateStatus = "UPDATE v${info.version} AVAILABLE") }
                } else if (!silent) {
                    _state.update {
                        it.copy(update = null, updateStatus = "ULTRON IS CURRENT · v${BuildConfig.VERSION_NAME}")
                    }
                }
            }.onFailure { e ->
                if (!silent) {
                    _state.update {
                        it.copy(updateStatus = "UPDATE CHECK FAILED: ${e.message ?: "network error"}")
                    }
                }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val info = _state.value.update ?: return
        if (_state.value.updateProgress != null) return
        if (!updater.canInstallPackages()) {
            updater.openInstallPermissionSettings()
            _state.update {
                it.copy(updateStatus = "ALLOW 'INSTALL UNKNOWN APPS' FOR ULTRON, THEN TAP UPDATE AGAIN")
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(updateProgress = 0f, updateStatus = "DOWNLOADING v${info.version}…") }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    updater.download(info) { p -> _state.update { it.copy(updateProgress = p) } }
                }
            }
            res.onSuccess { file ->
                _state.update { it.copy(updateProgress = null, updateStatus = "HANDING APK TO INSTALLER…") }
                try {
                    updater.install(file)
                } catch (e: Exception) {
                    _state.update { it.copy(updateStatus = "INSTALL FAILED: ${e.message ?: "installer unavailable"}") }
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(updateProgress = null, updateStatus = "DOWNLOAD FAILED: ${e.message ?: "network error"}")
                }
            }
        }
    }

    // ── Permissions ─────────────────────────────────────────────────────────

    private fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = getApplication<Application>().checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) _state.update { it.copy(needNotificationPermission = true) }
        }
    }

    fun consumeNotificationPermissionRequest() {
        _state.update { it.copy(needNotificationPermission = false) }
    }

    override fun onCleared() {
        cancelRequested = true
        turnJob?.cancel()
        listener.destroy()
        speech.shutdown()
        super.onCleared()
    }

    companion object {
        const val KEY_API = "gemini_api_key"
        private const val HISTORY_TURNS = 24
    }
}
