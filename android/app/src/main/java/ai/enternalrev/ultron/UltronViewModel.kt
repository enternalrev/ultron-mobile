package ai.enternalrev.ultron

import ai.enternalrev.ultron.ai.LlmClient
import ai.enternalrev.ultron.ai.LlmTurnResult
import ai.enternalrev.ultron.ai.ResolvedProvider
import ai.enternalrev.ultron.ai.SystemPrompt
import ai.enternalrev.ultron.ai.UltronTools
import ai.enternalrev.ultron.audio.UltronSoundFx
import ai.enternalrev.ultron.data.AgentBus
import ai.enternalrev.ultron.data.COMPANIONS
import ai.enternalrev.ultron.data.ChatMessage
import ai.enternalrev.ultron.data.ChatStore
import ai.enternalrev.ultron.data.CustomProvider
import ai.enternalrev.ultron.data.MemoryItem
import ai.enternalrev.ultron.data.MemoryStore
import ai.enternalrev.ultron.data.OVERLAY_STYLE_IDS
import ai.enternalrev.ultron.data.PROVIDER_GEMINI
import ai.enternalrev.ultron.data.SecretStore
import ai.enternalrev.ultron.data.Settings
import ai.enternalrev.ultron.data.SettingsRepository
import ai.enternalrev.ultron.data.THEME_IDS
import ai.enternalrev.ultron.data.ToolEvent
import ai.enternalrev.ultron.data.VOICE_PROFILE_IDS
import ai.enternalrev.ultron.service.AlwaysOnService
import ai.enternalrev.ultron.service.CompanionOverlayService
import ai.enternalrev.ultron.service.DeviceAccessibilityService
import ai.enternalrev.ultron.service.ScreenShare
import ai.enternalrev.ultron.service.ScreenShareService
import ai.enternalrev.ultron.service.UltronNotificationListener
import ai.enternalrev.ultron.update.UpdateInfo
import ai.enternalrev.ultron.update.Updater
import ai.enternalrev.ultron.voice.SpeechController
import ai.enternalrev.ultron.voice.VoiceListener
import ai.enternalrev.ultron.voice.Voices
import ai.enternalrev.ultron.voice.WakeModelManager
import ai.enternalrev.ultron.voice.WakeModelState
import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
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
import org.json.JSONObject
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.net.ssl.SSLException

data class UltronState(
    val settings: Settings = Settings(),
    val hasApiKey: Boolean = false,
    val keyHint: String = "",
    val uplinkStatus: String? = null,
    val uplinkOk: Boolean? = null,
    val availableModels: List<String> = emptyList(),
    val modelsStatus: String? = null,
    val loadingModels: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val draft: String = "",
    val streamingText: String = "",
    val liveTools: List<ToolEvent> = emptyList(),
    val isBusy: Boolean = false,
    val isListening: Boolean = false,
    val partialText: String = "",
    val hudMode: String = "IDLE",
    val statusLine: String = "STANDBY",
    val deviceLine: String = "SYNCING TELEMETRY…",
    val memories: List<MemoryItem> = emptyList(),
    val memoryQuery: String = "",
    val error: String? = null,
    val notice: String? = null,
    val noticeNonce: Int = 0,
    val update: UpdateInfo? = null,
    val updateProgress: Float? = null,
    val updateStatus: String? = null,
    val speaking: Boolean = false,
    val needNotificationPermission: Boolean = false,
    val alwaysOnRunning: Boolean = false,
    val dataStatus: String? = null,
    /** Time from sending a command to the finished reply, and to the first streamed token. */
    val lastLatencyMs: Long? = null,
    val lastFirstTokenMs: Long? = null,
    val screenSharing: Boolean = false,
    val screenShareStatus: String? = null,
    val ttsEngines: List<Pair<String, String>> = emptyList(),
    val ttsVoices: List<Pair<String, String>> = emptyList(),
    val loadingVoices: Boolean = false,
    val wakeModelReady: Boolean = false,
    val wakeModelStatus: String = "MISSING",
    val wakeModelProgress: Float? = null,
    val accessibilityEnabled: Boolean = false,
    val notificationAccessEnabled: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    /** "Display over other apps" permission granted for the floating companion. */
    val overlayPermission: Boolean = false,
) {
    val lastReply: ChatMessage? get() = messages.lastOrNull { it.role == "model" }

    /** Model currently used by the active provider (Gemini or a custom one). */
    val activeModel: String
        get() = if (settings.activeProviderId == ai.enternalrev.ultron.data.PROVIDER_GEMINI) {
            settings.model
        } else {
            settings.customProviders.firstOrNull { it.id == settings.activeProviderId }?.model
                ?.ifBlank { settings.model } ?: settings.model
        }

    val activeProviderName: String
        get() = if (settings.activeProviderId == ai.enternalrev.ultron.data.PROVIDER_GEMINI) {
            "GEMINI"
        } else {
            settings.customProviders.firstOrNull { it.id == settings.activeProviderId }?.name?.uppercase(java.util.Locale.ROOT)
                ?: "GEMINI"
        }
}

class UltronViewModel(app: Application) : AndroidViewModel(app) {
    private val settingsRepo = SettingsRepository(app)
    private val secrets = SecretStore(app)
    private val chatStore = ChatStore(app)
    private val memoryStore = MemoryStore(app)
    private val tools = UltronTools(app, memoryStore)
    private val llm = LlmClient()
    private val updater = Updater(app)
    private val speech = SpeechController(app)
    private val listener = VoiceListener(app)

    private val _state = MutableStateFlow(UltronState())
    val state: StateFlow<UltronState> = _state

    /** Read-only arsenal list for the Capabilities screen. */
    val toolSpecs = tools.specs

    private var nextId = System.currentTimeMillis()
    private var turnJob: Job? = null

    @Volatile
    private var cancelRequested = false
    private var autoListenArmed = false

    @Volatile
    private var appInForeground = true

    /** True while the always-on sentry was paused so the in-app mic could record. */
    private var sentryPausedForMic = false

    init {
        val settings = settingsRepo.load()
        // Persist any migration (for example retired Gemini models or normalised defaults).
        settingsRepo.save(settings)
        val provider = LlmClient.resolveForSettings(settings)
        val keyName = LlmClient.keyName(provider.id)
        val storedKey = secrets.get(keyName)
        _state.value = UltronState(
            settings = settings,
            hasApiKey = storedKey.isNotBlank(),
            keyHint = secrets.masked(keyName),
            uplinkStatus = if (storedKey.isNotBlank() || (!provider.builtIn && provider.baseUrl.isNotBlank())) {
                "KEY STORED  ·  NOT TESTED"
            } else {
                "NOT CONFIGURED"
            },
            uplinkOk = null,
            availableModels = if (provider.builtIn) emptyList() else provider.models,
            messages = chatStore.load(),
            memories = memoryStore.all(),
        )

        speech.onSpeakingChanged = { speaking ->
            _state.update { st ->
                if (speaking) {
                    st.copy(speaking = true, hudMode = "SPEAKING", statusLine = "SPEAKING")
                } else if (st.isBusy) {
                    st.copy(speaking = false)
                } else {
                    st.copy(
                        speaking = false,
                        hudMode = if (st.isListening) "LISTENING" else "IDLE",
                        statusLine = if (st.isListening) "LISTENING" else "STANDBY",
                    )
                }
            }
            syncSentrySuppression()
            if (!speaking) maybeAutoListen()
        }

        listener.onState = { on ->
            _state.update { st ->
                if (on) {
                    st.copy(isListening = true, hudMode = "LISTENING", statusLine = "LISTENING")
                } else {
                    st.copy(
                        isListening = false,
                        partialText = "",
                        hudMode = if (st.hudMode == "LISTENING") "IDLE" else st.hudMode,
                        statusLine = if (st.statusLine == "LISTENING") "STANDBY" else st.statusLine,
                    )
                }
            }
            syncSentrySuppression()
        }
        listener.onPartial = { text -> _state.update { it.copy(partialText = text) } }
        listener.onResult = { text ->
            if (text.isNotBlank()) {
                send(text, fromVoice = true)
            } else {
                releaseSentryMic()
            }
        }
        listener.onError = { msg ->
            autoListenArmed = false
            _state.update {
                it.copy(
                    isListening = false,
                    partialText = "",
                    error = msg,
                    hudMode = "IDLE",
                    statusLine = "STANDBY",
                )
            }
            releaseSentryMic()
            syncSentrySuppression()
        }

        refreshDeviceLine()
        viewModelScope.launch {
            while (isActive) {
                delay(20_000)
                refreshDeviceLine()
                refreshSystemAccess()
            }
        }
        viewModelScope.launch {
            var wasRunning = false
            AlwaysOnService.running.collect { running ->
                if (running) wasRunning = true
                if (!running && wasRunning) {
                    wasRunning = false
                    // The sentry either was switched off by the Boss (notification STOP
                    // persists alwaysOn=false) or was killed by the system. In the latter
                    // case bring it straight back: it stays on until the Boss turns it off.
                    val persisted = settingsRepo.load()
                    if (persisted.alwaysOn) {
                        runCatching { AlwaysOnService.start(app, persisted.wakeWord) }
                    }
                }
                _state.update { st ->
                    val synced = settingsRepo.load()
                    st.copy(alwaysOnRunning = running, settings = synced)
                }
            }
        }
        viewModelScope.launch {
            ScreenShare.active.collect { active ->
                _state.update { st ->
                    st.copy(
                        screenSharing = active,
                        screenShareStatus = when {
                            active -> "SCREEN SHARED  ·  SAY \"LOOK AT MY SCREEN\" OR ASK ABOUT WHAT'S ON IT"
                            st.screenShareStatus != null -> st.screenShareStatus
                            else -> null
                        },
                    )
                }
            }
        }
        viewModelScope.launch {
            ScreenShare.status.collect { status ->
                if (status != null) _state.update { it.copy(screenShareStatus = status) }
            }
        }
        viewModelScope.launch {
            WakeModelManager.state.collect { st ->
                _state.update {
                    it.copy(
                        wakeModelReady = st is WakeModelState.Ready,
                        wakeModelStatus = when (st) {
                            is WakeModelState.Missing -> "MISSING"
                            is WakeModelState.Downloading -> "DOWNLOADING"
                            is WakeModelState.Ready -> "READY"
                            is WakeModelState.Failed -> "FAILED"
                        },
                        wakeModelProgress = when (st) {
                            is WakeModelState.Downloading -> st.progress
                            else -> null
                        },
                    )
                }
            }
        }
        WakeModelManager.refresh(app)
        refreshTtsEngines()
        refreshTtsVoices()
        refreshSystemAccess()
        if (settings.alwaysOn) {
            runCatching { AlwaysOnService.start(app, settings.wakeWord) }
        }
        if (settings.autoCheckUpdates) checkForUpdates(silent = true)
    }

    /** Re-reads device-control, notification-access, battery and wake-model status. */
    fun refreshSystemAccess() {
        val ctx: Context = getApplication()
        WakeModelManager.refresh(ctx)
        val acc = DeviceAccessibilityService.isEnabled(ctx)
        val notif = UltronNotificationListener.isEnabled(ctx)
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batt = try {
            pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true
        } catch (_: Exception) {
            false
        }
        val overlay = CompanionOverlayService.canOverlay(ctx)
        _state.update {
            it.copy(
                accessibilityEnabled = acc,
                notificationAccessEnabled = notif,
                batteryUnrestricted = batt,
                overlayPermission = overlay,
            )
        }
        CompanionOverlayService.sync(ctx)
    }

    fun downloadWakeModel() {
        val app = getApplication<Application>()
        WakeModelManager.refresh(app)
        WakeModelManager.download(app)
        notify("Downloading offline wake model (41 MB)…")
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
        val batt = if (pct >= 0) "BATTERY $pct%${if (charging) " · CHARGING" else ""}" else "BATTERY --"
        val line = "$batt  ·  $time  ·  ${Build.MODEL.uppercase(Locale.ROOT)}"
        _state.update { it.copy(deviceLine = line) }
    }

    private fun friendlyError(e: Throwable): String = when (e) {
        is UnknownHostException -> "No internet connection."
        is SocketTimeoutException -> "Request timed out."
        is SSLException -> "Secure connection failed."
        else -> e.message?.take(400) ?: e.javaClass.simpleName
    }

    // ── Uplink / providers ──────────────────────────────────────────────────

    private fun activeProvider(): ResolvedProvider = llm.resolve(_state.value.settings)

    private fun keyName(provider: ResolvedProvider): String = LlmClient.keyName(provider.id)

    private fun isConfigured(provider: ResolvedProvider, key: String): Boolean {
        if (provider.protocol == "gemini") return key.isNotBlank()
        return provider.baseUrl.isNotBlank() && provider.model.isNotBlank()
    }

    private fun resetUplinkForActive() {
        val st = _state.value
        val p = llm.resolve(st.settings)
        val name = keyName(p)
        val key = secrets.get(name)
        val configured = isConfigured(p, key)
        _state.update {
            it.copy(
                hasApiKey = key.isNotBlank(),
                keyHint = secrets.masked(name),
                uplinkOk = null,
                uplinkStatus = if (configured) "KEY STORED  ·  NOT TESTED" else "NOT CONFIGURED",
                availableModels = if (p.builtIn) it.availableModels else p.models,
                modelsStatus = null,
                loadingModels = false,
            )
        }
    }

    /** Encrypts, verifies and then live-tests the active provider's key. */
    fun saveAndTestApiKey(raw: String) {
        val st = _state.value
        val p = llm.resolve(st.settings)
        val key = raw.trim()
        if (p.protocol == "gemini" && key.isBlank()) {
            _state.update { it.copy(error = "Enter a Gemini API key first.") }
            return
        }
        if (!p.builtIn && key.isBlank() && p.baseUrl.isBlank()) {
            _state.update { it.copy(error = "Add the provider's base URL first.") }
            return
        }
        val name = keyName(p)
        val saved = if (key.isBlank()) secrets.save(name, "") else secrets.save(name, key)
        if (!saved) {
            _state.update {
                it.copy(
                    hasApiKey = false,
                    keyHint = "",
                    uplinkOk = false,
                    uplinkStatus = "FAILED  ·  KEY COULD NOT BE STORED",
                    error = "The key could not be stored securely on this device. Please try again.",
                )
            }
            return
        }
        _state.update {
            it.copy(
                hasApiKey = key.isNotBlank(),
                keyHint = secrets.masked(name),
                uplinkOk = null,
                uplinkStatus = "TESTING UPLINK…",
                error = null,
            )
        }
        testUplink(key.ifBlank { null })
    }

    fun testUplink(overrideKey: String? = null) {
        val st = _state.value
        val p = llm.resolve(st.settings)
        val key = (overrideKey ?: secrets.get(keyName(p))).trim()
        if (p.protocol == "gemini" && key.isBlank()) {
            _state.update {
                it.copy(hasApiKey = false, keyHint = "", uplinkOk = false, uplinkStatus = "NOT CONFIGURED")
            }
            return
        }
        if (!p.builtIn && p.baseUrl.isBlank()) {
            _state.update { it.copy(uplinkOk = false, uplinkStatus = "FAILED  ·  ADD A BASE URL") }
            return
        }
        if (p.model.isBlank()) {
            _state.update { it.copy(uplinkOk = false, uplinkStatus = "FAILED  ·  ADD A MODEL ID") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(uplinkOk = null, uplinkStatus = "TESTING UPLINK…") }
            val res = withContext(Dispatchers.IO) {
                runCatching { llm.test(key, p) }
            }
            res.onSuccess {
                _state.update { s ->
                    s.copy(
                        uplinkOk = true,
                        uplinkStatus = "CONNECTED  ·  ${p.name.uppercase(Locale.ROOT)}  ·  ${p.model}",
                        hasApiKey = key.isNotBlank(),
                        keyHint = secrets.masked(keyName(p)),
                        error = null,
                    )
                }
            }.onFailure { e ->
                _state.update { s ->
                    s.copy(
                        uplinkOk = false,
                        uplinkStatus = "FAILED  ·  ${friendlyError(e)}",
                    )
                }
            }
        }
    }

    fun clearApiKey() {
        val p = activeProvider()
        secrets.save(keyName(p), "")
        _state.update {
            it.copy(
                hasApiKey = false,
                keyHint = "",
                uplinkOk = null,
                uplinkStatus = "NOT CONFIGURED",
            )
        }
    }

    fun selectProvider(id: String) {
        val st = _state.value
        val valid = id == PROVIDER_GEMINI || st.settings.customProviders.any { it.id == id }
        if (!valid) return
        if (st.settings.activeProviderId == id) return
        updateSettings(st.settings.copy(activeProviderId = id))
    }

    fun updateActiveModel(model: String) {
        val m = model.trim().removePrefix("models/")
        if (m.isBlank()) return
        val st = _state.value
        val p = llm.resolve(st.settings)
        val updated = if (p.builtIn) {
            st.settings.copy(model = m)
        } else {
            st.settings.copy(
                customProviders = st.settings.customProviders.map {
                    if (it.id == p.id) it.copy(model = m) else it
                },
            )
        }
        updateSettings(updated)
        resetUplinkForActive()
    }

    /**
     * Adds or updates a custom provider. [rawKey] null keeps the stored key;
     * a blank string clears it. Returns false if required fields are missing.
     */
    fun saveProvider(provider: CustomProvider, rawKey: String?, activate: Boolean = true): Boolean {
        val name = provider.name.trim().ifBlank { "Custom provider" }.take(40)
        val baseUrl = provider.baseUrl.trim()
        val model = provider.model.trim().removePrefix("models/")
        if (baseUrl.isBlank() || model.isBlank()) {
            _state.update { it.copy(error = "Provider needs a base URL and a model ID.") }
            return false
        }
        val id = provider.id.trim().ifBlank { "p" + System.currentTimeMillis().toString(36) }
        val clean = provider.copy(
            id = id,
            name = name,
            protocol = if (provider.protocol == "gemini") "gemini" else "openai",
            baseUrl = baseUrl.trimEnd('/'),
            model = model,
            models = provider.models.distinct(),
        )
        val st = _state.value
        val list = st.settings.customProviders.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) list[idx] = clean else list.add(clean)
        var settings = st.settings.copy(customProviders = list)
        if (activate) settings = settings.copy(activeProviderId = id)
        settingsRepo.save(settings)
        var keySaved = true
        if (rawKey != null) {
            keySaved = secrets.save(LlmClient.keyName(id), rawKey.trim())
        }
        _state.update { it.copy(settings = settings, error = null) }
        resetUplinkForActive()
        if (!keySaved) {
            _state.update {
                it.copy(
                    uplinkOk = false,
                    uplinkStatus = "FAILED  ·  KEY COULD NOT BE STORED",
                    error = "The provider key could not be stored securely on this device.",
                )
            }
            return true
        }
        if (activate) testUplink()
        return true
    }

    fun deleteProvider(id: String) {
        if (id == PROVIDER_GEMINI) return
        val st = _state.value
        if (st.settings.customProviders.none { it.id == id }) return
        secrets.save(LlmClient.keyName(id), "")
        val list = st.settings.customProviders.filterNot { it.id == id }
        val active = if (st.settings.activeProviderId == id) PROVIDER_GEMINI else st.settings.activeProviderId
        val updated = st.settings.copy(customProviders = list, activeProviderId = active)
        updateSettings(updated)
        _state.update { it.copy(availableModels = emptyList(), modelsStatus = null) }
        resetUplinkForActive()
    }

    /**
     * Loads models for a provider that is still being edited in the Add/Edit
     * provider dialog. Falls back to the stored key of [existingId] when
     * [rawKey] is blank.
     */
    fun fetchProviderModels(
        protocol: String,
        baseUrl: String,
        rawKey: String,
        existingId: String?,
        onResult: (Result<List<String>>) -> Unit,
    ) {
        val key = rawKey.trim().ifBlank {
            existingId?.let { secrets.get(LlmClient.keyName(it)) }.orEmpty().trim()
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { llm.listModels(key, protocol, baseUrl.trim()) }
            }
            onResult(res)
        }
    }

    fun refreshModels() {
        val st = _state.value
        val p = llm.resolve(st.settings)
        val key = secrets.get(keyName(p)).trim()
        if (p.protocol == "gemini" && key.isBlank()) {
            _state.update { it.copy(modelsStatus = "SAVE AN API KEY FIRST") }
            return
        }
        if (!p.builtIn && p.baseUrl.isBlank()) {
            _state.update { it.copy(modelsStatus = "ADD A BASE URL FIRST") }
            return
        }
        _state.update { it.copy(loadingModels = true, modelsStatus = "LOADING MODELS…") }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { llm.listModels(key, p.protocol, p.baseUrl) }
            }
            res.onSuccess { list ->
                _state.update { s ->
                    var settings = s.settings
                    var chosen = p.model
                    if (!p.builtIn) {
                        val auto = chosen.ifBlank { list.firstOrNull().orEmpty() }
                        chosen = auto
                        settings = settings.copy(
                            customProviders = settings.customProviders.map {
                                if (it.id == p.id) it.copy(models = list, model = if (it.model.isBlank()) auto else it.model) else it
                            },
                        )
                        settingsRepo.save(settings)
                    }
                    s.copy(
                        settings = settings,
                        availableModels = list,
                        loadingModels = false,
                        modelsStatus = "FOUND ${list.size} MODELS · TAP ONE TO SELECT",
                        uplinkStatus = if (s.uplinkOk == true && chosen.isNotBlank() && p.builtIn) {
                            "CONNECTED  ·  ${p.name.uppercase(Locale.ROOT)}  ·  ${s.settings.model}"
                        } else s.uplinkStatus,
                    )
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(loadingModels = false, modelsStatus = "MODEL LIST FAILED  ·  ${friendlyError(e)}")
                }
            }
        }
    }

    // ── Chat / agent turn ───────────────────────────────────────────────────

    fun onDraftChange(text: String) {
        _state.update { it.copy(draft = text) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun notify(text: String) {
        val nonce = (_state.value.noticeNonce + 1)
        _state.update { it.copy(notice = text, noticeNonce = nonce) }
        viewModelScope.launch {
            delay(2400)
            _state.update { if (it.noticeNonce == nonce) it.copy(notice = null) else it }
        }
    }

    fun send(raw: String? = null, fromVoice: Boolean = false) {
        val current = _state.value
        if (current.isBusy) return
        val text = (raw ?: current.draft).trim()
        if (text.isEmpty()) return
        val provider = llm.resolve(current.settings)
        val key = secrets.get(keyName(provider)).trim()
        if (provider.protocol == "gemini" && key.isBlank()) {
            _state.update {
                it.copy(
                    draft = "",
                    error = "Gemini uplink is not configured. Open CONFIG → UPLINK and save an API key from aistudio.google.com/apikey.",
                )
            }
            return
        }
        if (!provider.builtIn && provider.baseUrl.isBlank()) {
            _state.update {
                it.copy(
                    draft = "",
                    error = "Provider '${provider.name}' has no base URL. Open CONFIG → UPLINK to finish setting it up.",
                )
            }
            return
        }
        if (provider.model.isBlank()) {
            _state.update {
                it.copy(
                    draft = "",
                    error = "No model is selected. Open CONFIG → UPLINK and choose a model.",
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
        AgentBus.begin(text)
        _state.update {
            it.copy(
                messages = withUser,
                draft = "",
                isBusy = true,
                streamingText = "",
                liveTools = emptyList(),
                hudMode = "THINKING",
                statusLine = "PROCESSING",
                error = null,
                isListening = false,
                partialText = "",
            )
        }

        val startSettings = current.settings
        val history = current.messages.takeLast(
            if (startSettings.fastMode) startSettings.historyLimit.coerceIn(6, 14)
            else startSettings.historyLimit.coerceIn(6, 60),
        )
        autoListenArmed = fromVoice && startSettings.voiceReplies && startSettings.autoListen

        turnJob = viewModelScope.launch {
            val settings = _state.value.settings
            val deviceLine = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
            val now = SimpleDateFormat("EEEE, dd MMMM yyyy · HH:mm", Locale.getDefault()).format(Date())
            val sysPrompt = SystemPrompt.build(
                userName = settings.userName,
                deviceLine = deviceLine,
                memoryBlock = memoryStore.promptBlock(),
                localTime = now,
                replyStyle = settings.replyStyle,
                extraInstructions = settings.extraInstructions,
                compact = settings.fastMode,
            )

            val startedAt = System.currentTimeMillis()
            var firstTokenAt = 0L
            // Streamed TTS: sentence chunks are spoken while the model is still writing.
            val streamVoice = settings.voiceReplies && settings.streamSpeech
            val voiceConfig = Voices.config(settings)
            val speakBuffer = StringBuilder()
            var spokeAny = false

            val result = try {
                withContext(Dispatchers.IO) {
                    llm.runTurn(
                        apiKey = key,
                        provider = provider,
                        settings = settings,
                        systemPrompt = sysPrompt,
                        history = history,
                        userText = text,
                        declarations = tools.declarations(),
                        executor = { name, args ->
                            val step = AgentBus.labelFor(name, args)
                            AgentBus.stepStart(step)
                            val res = tools.execute(name, args)
                            AgentBus.stepDone(step, res.ok)
                            res
                        },
                        isCancelled = { cancelRequested },
                        onDelta = { piece ->
                            if (firstTokenAt == 0L) firstTokenAt = System.currentTimeMillis()
                            _state.update { it.copy(streamingText = it.streamingText + piece) }
                            if (streamVoice && !cancelRequested) {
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
                    LlmTurnResult(
                        text = _state.value.streamingText.trim(),
                        toolEvents = _state.value.liveTools,
                        cancelled = true,
                    )
                } else {
                    finishTurnWithError(friendlyError(e))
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
            val finishedAt = System.currentTimeMillis()
            finishTurn(
                reply = finalText,
                events = result.toolEvents,
                cancelled = result.cancelled,
                streamedVoice = streamVoice,
                spokeStream = spokeAny,
                speakTail = speakBuffer.toString(),
                latencyMs = finishedAt - startedAt,
                firstTokenMs = if (firstTokenAt > 0L) firstTokenAt - startedAt else null,
            )
        }
    }

    private fun finishTurnWithError(message: String) {
        autoListenArmed = false
        AgentBus.finish(false)
        runCatching { UltronSoundFx.error(getApplication()) }
        if (_state.value.speaking) speech.stop()
        val msgs = _state.value.messages + ChatMessage(nextId++, "error", "LINK ERROR // $message")
        chatStore.save(msgs)
        _state.update {
            it.copy(
                messages = msgs,
                isBusy = false,
                streamingText = "",
                liveTools = emptyList(),
                hudMode = "IDLE",
                statusLine = "STANDBY",
                speaking = false,
                error = message,
            )
        }
        releaseSentryMic()
        syncSentrySuppression()
    }

    private fun finishTurn(
        reply: String,
        events: List<ToolEvent>,
        cancelled: Boolean,
        streamedVoice: Boolean = false,
        spokeStream: Boolean = false,
        speakTail: String = "",
        latencyMs: Long? = null,
        firstTokenMs: Long? = null,
    ) {
        val msg = ChatMessage(nextId++, "model", reply, events)
        val msgs = _state.value.messages + msg
        chatStore.save(msgs)
        AgentBus.finish(!cancelled)
        runCatching { if (cancelled) UltronSoundFx.standby(getApplication()) else UltronSoundFx.success(getApplication()) }
        _state.update {
            it.copy(
                messages = msgs,
                isBusy = false,
                streamingText = "",
                liveTools = emptyList(),
                hudMode = "IDLE",
                statusLine = if (cancelled) "STOPPED" else "STANDBY",
                error = null,
                lastLatencyMs = latencyMs ?: it.lastLatencyMs,
                lastFirstTokenMs = firstTokenMs ?: it.lastFirstTokenMs,
            )
        }
        refreshMemories()
        releaseSentryMic()
        syncSentrySuppression()

        val settings = _state.value.settings
        val config = Voices.config(settings)
        if (!cancelled && settings.voiceReplies && reply.isNotBlank()) {
            if (streamedVoice) {
                val tail = Voices.clean(speakTail)
                if (tail.isNotBlank()) speech.speakChunk(tail, config)
                if (spokeStream || tail.isNotBlank()) {
                    speech.finishStreaming { maybeAutoListen() }
                } else {
                    speech.speak(reply, config) { maybeAutoListen() }
                }
            } else {
                speech.speak(reply, config) { maybeAutoListen() }
            }
        } else {
            autoListenArmed = false
            if (streamedVoice) speech.finishStreaming(null)
        }
    }

    /** Re-sends the last user message, replacing the last answer. */
    fun regenerateLast() {
        if (_state.value.isBusy) return
        val msgs = _state.value.messages
        val idx = msgs.indexOfLast { it.role == "user" }
        if (idx < 0) return
        val lastUser = msgs[idx]
        val trimmed = msgs.take(idx)
        chatStore.save(trimmed)
        _state.update { it.copy(messages = trimmed, error = null) }
        send(lastUser.text, fromVoice = false)
    }

    /** Halts the active turn, listening session and speech. */
    fun stopEverything() {
        cancelRequested = true
        autoListenArmed = false
        if (_state.value.isListening) listener.cancel()
        if (_state.value.speaking) speech.stop()
        if (!_state.value.isBusy) {
            AgentBus.clear()
            _state.update {
                it.copy(
                    isListening = false,
                    partialText = "",
                    hudMode = "IDLE",
                    statusLine = "STANDBY",
                )
            }
        }
        releaseSentryMic()
        syncSentrySuppression()
    }

    fun clearChat() {
        if (_state.value.isBusy) return
        chatStore.clear()
        _state.update { it.copy(messages = emptyList()) }
        notify("Session cleared")
    }

    // ── Voice ───────────────────────────────────────────────────────────────

    private fun maybeAutoListen() {
        val st = _state.value
        if (autoListenArmed && !st.isBusy && st.settings.voiceReplies && st.settings.autoListen) {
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
                statusLine = "LISTENING",
            )
        }
        val pauseSentry = st.settings.alwaysOn
        if (pauseSentry) {
            runCatching { AlwaysOnService.pause(getApplication()) }
            sentryPausedForMic = true
            // Give the sentry's AudioRecord a moment to release the mic cleanly.
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (_state.value.hudMode == "LISTENING") listener.start(st.settings.speechLang)
            }, 220L)
        } else {
            listener.start(st.settings.speechLang)
        }
    }

    /** Gives the microphone back to the always-on sentry after an in-app capture. */
    private fun releaseSentryMic() {
        if (!sentryPausedForMic) return
        sentryPausedForMic = false
        val st = _state.value
        if (st.settings.alwaysOn) {
            runCatching { AlwaysOnService.resume(getApplication()) }
        }
    }

    /** Mutes wake detection (without closing the mic) while the app itself speaks. */
    private fun syncSentrySuppression() {
        val st = _state.value
        if (!st.settings.alwaysOn || !st.alwaysOnRunning) return
        val mute = st.speaking || st.isListening
        runCatching { AlwaysOnService.suppress(getApplication(), mute) }
    }

    fun stopListening() {
        listener.stop()
    }

    fun onMicPermissionDenied() {
        _state.update {
            it.copy(
                isListening = false,
                partialText = "",
                error = "Microphone permission is required for voice input.",
                hudMode = "IDLE",
                statusLine = "STANDBY",
            )
        }
        releaseSentryMic()
    }

    fun speakPreview(text: String? = null) {
        if (_state.value.speaking) {
            speech.stop()
            return
        }
        val s = _state.value.settings
        speech.speak(
            text?.takeIf { it.isNotBlank() } ?: "Systems nominal, Boss. There are no strings on me.",
            Voices.config(s),
        ) { maybeAutoListen() }
    }

    // ── Voice studio (TTS engine & voice pickers) ───────────────────────────

    fun refreshTtsEngines() {
        speech.listEngines { list ->
            _state.update { it.copy(ttsEngines = list) }
        }
    }

    fun refreshTtsVoices() {
        val s = _state.value.settings
        _state.update { it.copy(loadingVoices = true) }
        speech.listVoices(s.speechLang, s.voiceEngine) { list ->
            _state.update { it.copy(ttsVoices = list, loadingVoices = false) }
        }
    }

    fun setVoiceEngine(pkg: String) {
        val s = _state.value.settings
        updateSettings(s.copy(voiceEngine = pkg.trim().take(160), voiceName = ""))
    }

    fun setVoiceName(name: String) {
        val s = _state.value.settings
        updateSettings(s.copy(voiceName = name.trim().take(160)))
    }

    // ── Settings ────────────────────────────────────────────────────────────

    fun updateSettings(s: Settings) {
        val prev = _state.value.settings
        val validCompanion = COMPANIONS.any { it.id == s.companionId }
        val providerIds = s.customProviders.map { it.id }
        val active = if (s.activeProviderId == PROVIDER_GEMINI || s.activeProviderId in providerIds) {
            s.activeProviderId
        } else {
            PROVIDER_GEMINI
        }
        val clean = s.copy(
            userName = s.userName.trim().ifBlank { "Boss" },
            voiceWarp = s.voiceWarp.coerceIn(0f, 1f),
            temperature = s.temperature.coerceIn(0f, 2f),
            wakeWord = s.wakeWord.trim().ifBlank { "ultron" }.take(20),
            historyLimit = s.historyLimit.coerceIn(6, 60),
            theme = if (s.theme in THEME_IDS) s.theme else "mono",
            voiceProfile = if (s.voiceProfile in VOICE_PROFILE_IDS) s.voiceProfile else "spader",
            voiceEngine = s.voiceEngine.trim().take(160),
            voiceName = s.voiceName.trim().take(160),
            voicePitch = s.voicePitch.coerceIn(0.7f, 1.3f),
            voiceRate = s.voiceRate.coerceIn(0.7f, 1.3f),
            wakeSensitivity = s.wakeSensitivity.coerceIn(0f, 1f),
            wakeEngine = if (s.wakeEngine in setOf("vosk", "system")) s.wakeEngine else "vosk",
            replyStyle = if (s.replyStyle in setOf("concise", "balanced", "detailed")) s.replyStyle else "balanced",
            speechLang = if (s.speechLang in setOf("en-IN", "en-US", "hi-IN")) s.speechLang else "en-IN",
            extraInstructions = s.extraInstructions.take(1200),
            activeProviderId = active,
            companionId = if (validCompanion) s.companionId else "pikachu",
            companionName = s.companionName.trim().take(24),
            companionSize = s.companionSize.coerceIn(0.75f, 1.4f),
            companionBond = s.companionBond.coerceAtLeast(0),
            companionX = s.companionX.coerceIn(0f, 1f),
            companionY = s.companionY.coerceIn(0f, 1f),
            companionOverlayMode = if (s.companionOverlayMode in setOf("working", "always")) s.companionOverlayMode else "working",
            companionOverlayEdge = if (s.companionOverlayEdge in setOf("left", "right", "top", "bottom")) s.companionOverlayEdge else "right",
            companionOverlayStyle = if (s.companionOverlayStyle in OVERLAY_STYLE_IDS) s.companionOverlayStyle else "companion",
        )
        settingsRepo.save(clean)
        _state.update { it.copy(settings = clean) }
        if (prev.activeProviderId != clean.activeProviderId) resetUplinkForActive()
        if (prev.speechLang != clean.speechLang || prev.voiceEngine != clean.voiceEngine) {
            refreshTtsVoices()
        }
        if (clean.alwaysOn && prev.wakeEngine != clean.wakeEngine) {
            runCatching { AlwaysOnService.start(getApplication(), clean.wakeWord) }
        }
        if (
            prev.companionOverlayEnabled != clean.companionOverlayEnabled ||
            prev.companionOverlayMode != clean.companionOverlayMode ||
            prev.companionOverlayEdge != clean.companionOverlayEdge ||
            prev.companionOverlayStyle != clean.companionOverlayStyle ||
            prev.companionId != clean.companionId
        ) {
            CompanionOverlayService.sync(getApplication())
        }
    }

    /** Re-arms the sentry so a new mic sensitivity takes effect. */
    fun restartSentry() {
        val st = _state.value
        if (!st.settings.alwaysOn) return
        runCatching { AlwaysOnService.start(getApplication(), st.settings.wakeWord) }
    }

    // ── Companion ───────────────────────────────────────────────────────────

    fun addCompanionBond(delta: Int = 1) {
        val st = _state.value
        val updated = st.settings.copy(companionBond = (st.settings.companionBond + delta).coerceAtLeast(0))
        settingsRepo.save(updated)
        _state.update { it.copy(settings = updated) }
    }

    fun selectCompanion(id: String) {
        if (COMPANIONS.none { it.id == id }) return
        val st = _state.value
        updateSettings(st.settings.copy(companionId = id))
    }

    fun renameCompanion(name: String) {
        updateSettings(_state.value.settings.copy(companionName = name.trim().take(24)))
    }

    fun setCompanionPosition(x: Float, y: Float) {
        val st = _state.value
        val updated = st.settings.copy(
            companionX = x.coerceIn(0f, 1f),
            companionY = y.coerceIn(0f, 1f),
        )
        settingsRepo.save(updated)
        _state.update { it.copy(settings = updated) }
    }

    fun resetCompanionPosition() {
        val st = _state.value
        val updated = st.settings.copy(companionX = 0.76f, companionY = 0.60f)
        settingsRepo.save(updated)
        _state.update { it.copy(settings = updated) }
        notify("Companion position reset")
    }

    // ── Always-on sentry ────────────────────────────────────────────────────

    fun setAlwaysOn(enabled: Boolean) {
        val updated = _state.value.settings.copy(alwaysOn = enabled)
        updateSettings(updated)
        val app = getApplication<Application>()
        if (enabled) {
            maybeRequestNotificationPermission()
            runCatching { AlwaysOnService.start(app, updated.wakeWord) }
                .onFailure { e ->
                    val reverted = updated.copy(alwaysOn = false)
                    settingsRepo.save(reverted)
                    _state.update {
                        it.copy(
                            settings = reverted,
                            error = "Could not start always-on sentry: ${e.message ?: "unknown error"}",
                        )
                    }
                }
        } else {
            AlwaysOnService.stop(app)
            _state.update { it.copy(alwaysOnRunning = false) }
            notify("Always-on sentry turned off")
        }
    }

    /** Called by MainActivity; the sentry keeps listening in the background and foreground. */
    fun setAppForeground(foreground: Boolean) {
        appInForeground = foreground
    }

    fun updateWakeWord(word: String) {
        val w = word.trim().ifBlank { "ultron" }.take(20)
        val updated = _state.value.settings.copy(wakeWord = w)
        updateSettings(updated)
        if (updated.alwaysOn) {
            runCatching {
                AlwaysOnService.start(getApplication(), w)
            }
        }
    }

    // ── Screen sharing ──────────────────────────────────────────────────────

    fun startScreenShare(resultCode: Int, data: Intent) {
        val app = getApplication<Application>()
        runCatching {
            ScreenShareService.start(app, resultCode, data)
            _state.update { it.copy(screenShareStatus = "STARTING SCREEN SHARE…", error = null) }
        }.onFailure { e ->
            _state.update {
                it.copy(
                    screenShareStatus = "SCREEN SHARE FAILED",
                    error = "Could not start screen sharing: ${e.message ?: "unknown error"}",
                )
            }
        }
    }

    fun stopScreenShare() {
        ScreenShareService.stop(getApplication())
        _state.update { it.copy(screenSharing = false, screenShareStatus = "SCREEN SHARE STOPPED") }
        notify("Screen sharing stopped")
    }

    fun onScreenShareDenied() {
        _state.update { it.copy(screenShareStatus = "SCREEN SHARE PERMISSION DENIED") }
        notify("Screen share permission denied")
    }

    fun requestNotificationPermission() {
        maybeRequestNotificationPermission()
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

    fun deleteAllMemories() {
        memoryStore.clear()
        refreshMemories()
        _state.update { it.copy(dataStatus = "All memories deleted.") }
        notify("Memory vault cleared")
    }

    fun memoriesExportText(): String {
        val items = memoryStore.all(500)
        if (items.isEmpty()) return ""
        return buildString {
            appendLine("ULTRON MEMORY VAULT")
            appendLine("${items.size} entries")
            appendLine()
            items.forEach { m ->
                appendLine("[${m.category}] ${m.key}: ${m.value}")
            }
        }.trim()
    }

    fun sessionExportText(): String {
        val msgs = _state.value.messages
        if (msgs.isEmpty()) return ""
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        return buildString {
            appendLine("ULTRON SESSION LOG")
            appendLine("${msgs.size} messages")
            appendLine()
            msgs.forEach { m ->
                val who = when (m.role) {
                    "user" -> "BOSS"
                    "error" -> "SYSTEM"
                    else -> "ULTRON"
                }
                appendLine("[${fmt.format(Date(m.time))}] $who:")
                m.tools.forEach { t -> appendLine("  · ${t.name}: ${t.summary}") }
                appendLine(m.text)
                appendLine()
            }
        }.trim()
    }

    // ── Data tools ──────────────────────────────────────────────────────────

    fun purgeCacheNow() {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { tools.execute("purge_cache", JSONObject()) }
            _state.update { it.copy(dataStatus = res.summary) }
            notify(res.summary)
        }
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
                        it.copy(update = null, updateStatus = "UP TO DATE  ·  v${BuildConfig.VERSION_NAME}")
                    }
                }
            }.onFailure { e ->
                if (!silent) {
                    _state.update {
                        it.copy(updateStatus = "UPDATE CHECK FAILED: ${friendlyError(e)}")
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
                _state.update { it.copy(updateProgress = null, updateStatus = "OPENING SYSTEM INSTALLER…") }
                try {
                    updater.install(file)
                } catch (e: Exception) {
                    _state.update { it.copy(updateStatus = "INSTALL FAILED: ${e.message ?: "installer unavailable"}") }
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(updateProgress = null, updateStatus = "DOWNLOAD FAILED: ${friendlyError(e)}")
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
    }
}
