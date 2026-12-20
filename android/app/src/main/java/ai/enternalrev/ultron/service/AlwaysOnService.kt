package ai.enternalrev.ultron.service

import ai.enternalrev.ultron.MainActivity
import ai.enternalrev.ultron.R
import ai.enternalrev.ultron.audio.UltronSoundFx
import ai.enternalrev.ultron.data.SettingsRepository
import ai.enternalrev.ultron.voice.VoskWakeListener
import ai.enternalrev.ultron.voice.WakeEngine
import ai.enternalrev.ultron.voice.WakeModelManager
import ai.enternalrev.ultron.voice.WakeModelState
import ai.enternalrev.ultron.voice.WakeWordListener
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Always-on sentry. Runs as a microphone foreground service, silently listening
 * for the wake word. On detection it hands the turn to [HeadlessAgent], which
 * replies by voice and executes tools without opening the UI.
 *
 * The microphone stays genuinely open the entire time always-on is enabled:
 * the default offline Vosk engine holds a single AudioRecord open, so there is
 * no restart flicker. It only pauses briefly while a command is being captured
 * or while the in-app microphone is in use, then re-arms itself silently.
 */
class AlwaysOnService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var engine: WakeEngine? = null
    private var usingVosk = false
    private var engineStarted = false
    private var agent: HeadlessAgent? = null
    private var busy = false
    private var pausedByApp = false
    private var suppressed = false
    private var pendingSwap = false
    private var wakeWord = "ultron"
    private var wakeSensitivity = 0.5f
    private var wakeEnginePref = "vosk"

    override fun onCreate() {
        super.onCreate()
        instance = this
        createChannel()
        WakeModelManager.refresh(this)
        scope.launch {
            WakeModelManager.state.collect { st ->
                if (st is WakeModelState.Ready && _running.value && wakeEnginePref == "vosk" && !usingVosk) {
                    if (!busy && !pausedByApp) {
                        swapToVosk()
                    } else {
                        pendingSwap = true
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        when (action) {
            ACTION_STOP -> {
                runCatching { UltronSoundFx.standby(this) }
                stopSentry()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                enterPaused()
                return START_STICKY
            }
            ACTION_RESUME -> {
                enterResumed()
                return START_STICKY
            }
            ACTION_SUPPRESS -> {
                setSuppressed(intent?.getBooleanExtra(EXTRA_SUPPRESSED, false) ?: false)
                return START_STICKY
            }
            else -> {
                val settings = SettingsRepository(this).load()
                wakeWord = intent?.getStringExtra(EXTRA_WAKE_WORD)
                    ?.trim()
                    ?.ifBlank { settings.wakeWord }
                    ?: settings.wakeWord
                wakeSensitivity = settings.wakeSensitivity.coerceIn(0f, 1f)
                wakeEnginePref = settings.wakeEngine
                startForegroundCompat(if (pausedByApp) "PAUSED — MIC IN USE" else "STARTING SENTRY…")
                _running.value = true
                ensureEngine()
                if (!busy && !pausedByApp) {
                    engine?.start(WakeWordListener.wordsFor(wakeWord), wakeSensitivity)
                    engineStarted = true
                    if (suppressed) engine?.suppress(true)
                }
            }
        }
        return START_STICKY
    }

    private fun ensureEngine() {
        val wantVosk = wakeEnginePref == "vosk"
        if (wantVosk && !WakeModelManager.isReady(this)) {
            // Download the offline model once in the background; the system
            // recogniser bridges the gap until it is ready.
            WakeModelManager.refresh(this)
            WakeModelManager.download(this)
        }
        val shouldUseVosk = wantVosk && WakeModelManager.isReady(this)
        val currentIsVosk = usingVosk
        if (engine == null || shouldUseVosk != currentIsVosk) {
            engine?.stop()
            engine = createEngine(shouldUseVosk)
            usingVosk = shouldUseVosk
            engineStarted = false
        }
    }

    private fun createEngine(vosk: Boolean): WakeEngine {
        val onStatus: (String) -> Unit = { status ->
            when (status) {
                "listening" -> if (!busy && !pausedByApp) setStatus("LISTENING FOR WAKE WORD")
                "permission" -> setStatus("MICROPHONE PERMISSION REQUIRED")
                "unavailable" -> setStatus("SPEECH SERVICE UNAVAILABLE")
                "no_model" -> setStatus("OFFLINE WAKE MODEL MISSING")
                "retrying" -> setStatus("MIC RECOVERING…")
            }
        }
        return if (vosk) {
            VoskWakeListener(
                context = this,
                onWake = { command -> onWakeDetected(command) },
                onStatus = onStatus,
            )
        } else {
            WakeWordListener(
                context = this,
                onWake = { command -> onWakeDetected(command) },
                onStatus = onStatus,
            )
        }
    }

    private fun swapToVosk() {
        pendingSwap = false
        val wasStarted = engineStarted
        engine?.stop()
        engine = createEngine(true)
        usingVosk = true
        engineStarted = false
        if (wasStarted && !busy && !pausedByApp) {
            engine?.start(WakeWordListener.wordsFor(wakeWord), wakeSensitivity)
            engineStarted = true
            if (suppressed) engine?.suppress(true)
        }
    }

    private fun enterPaused() {
        pausedByApp = true
        engine?.pause()
        setStatus("PAUSED — MIC IN USE")
    }

    private fun enterResumed() {
        pausedByApp = false
        if (engine == null) {
            ensureEngine()
            engine?.start(WakeWordListener.wordsFor(wakeWord), wakeSensitivity)
            engineStarted = true
        } else if (!engineStarted) {
            engine?.start(WakeWordListener.wordsFor(wakeWord), wakeSensitivity)
            engineStarted = true
        } else {
            engine?.resume()
        }
        engine?.suppress(suppressed)
        if (!busy) setStatus("LISTENING FOR WAKE WORD")
    }

    private fun setSuppressed(on: Boolean) {
        suppressed = on
        engine?.suppress(on)
    }

    private fun onWakeDetected(command: String) {
        if (busy) return
        busy = true
        try {
            engine?.pause()
        } catch (_: Exception) {
        }
        setStatus("WAKE WORD DETECTED")
        runCatching { UltronSoundFx.wake(this) }
        val a = agent ?: HeadlessAgent(
            context = this,
            onStatus = { s -> setStatus(s) },
            onIdle = {
                busy = false
                if (pendingSwap && wakeEnginePref == "vosk" && WakeModelManager.isReady(this)) {
                    pendingSwap = false
                    swapToVosk()
                }
                if (!pausedByApp) {
                    setStatus("LISTENING FOR WAKE WORD")
                    main.postDelayed({
                        if (!busy && !pausedByApp) {
                            if (engine != null && !engineStarted) {
                                engine?.start(WakeWordListener.wordsFor(wakeWord), wakeSensitivity)
                                engineStarted = true
                            } else {
                                engine?.resume()
                            }
                            engine?.suppress(suppressed)
                        }
                    }, 350)
                } else {
                    setStatus("PAUSED — MIC IN USE")
                }
            },
        ).also { agent = it }
        a.handle(command)
    }

    private fun stopSentry() {
        busy = false
        engineStarted = false
        try {
            engine?.stop()
        } catch (_: Exception) {
        }
        engine = null
        try {
            agent?.shutdown()
        } catch (_: Exception) {
        }
        agent = null
        // Persist the off state BEFORE flipping running so observers never see a
        // transient "stopped but still enabled" state and restart the service.
        try {
            val repo = SettingsRepository(this)
            val s = repo.load()
            if (s.alwaysOn) repo.save(s.copy(alwaysOn = false))
        } catch (_: Exception) {
        }
        _running.value = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        NotificationManagerCompat.from(this).cancel(NOTIF_ID)
        stopSelf()
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        _running.value = false
        engineStarted = false
        try {
            engine?.stop()
        } catch (_: Exception) {
        }
        engine = null
        try {
            agent?.shutdown()
        } catch (_: Exception) {
        }
        agent = null
        scope.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        NotificationManagerCompat.from(this).cancel(NOTIF_ID)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Ultron sentry",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Always-on wake word sentry status"
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun startForegroundCompat(status: String) {
        val notif = buildNotification(status)
        try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIF_ID, notif, type)
        } catch (_: Exception) {
            try {
                startForeground(NOTIF_ID, notif)
            } catch (_: Exception) {
            }
        }
    }

    private fun setStatus(status: String) {
        try {
            NotificationManagerCompat.from(this).notify(NOTIF_ID, buildNotification(status))
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }

    private fun buildNotification(status: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP,
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, AlwaysOnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ultron)
            .setContentTitle("ULTRON  //  SENTRY")
            .setContentText(status)
            .setContentIntent(open)
            .addAction(0, "STOP", stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        const val ACTION_START = "ai.enternalrev.ultron.action.SENTRY_START"
        const val ACTION_STOP = "ai.enternalrev.ultron.action.SENTRY_STOP"
        const val ACTION_PAUSE = "ai.enternalrev.ultron.action.SENTRY_PAUSE"
        const val ACTION_RESUME = "ai.enternalrev.ultron.action.SENTRY_RESUME"
        const val ACTION_SUPPRESS = "ai.enternalrev.ultron.action.SENTRY_SUPPRESS"
        const val EXTRA_WAKE_WORD = "wake_word"
        const val EXTRA_PAUSED = "paused"
        const val EXTRA_SUPPRESSED = "suppressed"
        private const val CHANNEL_ID = "ultron_sentry"
        private const val NOTIF_ID = 4201

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running

        @Volatile
        private var instance: AlwaysOnService? = null

        fun start(context: Context, wakeWord: String, paused: Boolean = false) {
            val i = Intent(context, AlwaysOnService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_WAKE_WORD, wakeWord)
                .putExtra(EXTRA_PAUSED, paused)
            ContextCompat.startForegroundService(context, i)
        }

        fun stop(context: Context) {
            val svc = instance
            if (svc != null) {
                svc.main.post { svc.stopSentry() }
            } else {
                runCatching { context.stopService(Intent(context, AlwaysOnService::class.java)) }
            }
            _running.value = false
        }

        fun pause(context: Context) {
            val svc = instance
            if (svc != null) {
                svc.main.post { svc.enterPaused() }
                return
            }
            if (!_running.value) return
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, AlwaysOnService::class.java).setAction(ACTION_PAUSE),
                )
            }
        }

        fun resume(context: Context) {
            val svc = instance
            if (svc != null) {
                svc.main.post { svc.enterResumed() }
                return
            }
            if (!_running.value) return
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, AlwaysOnService::class.java).setAction(ACTION_RESUME),
                )
            }
        }

        /** Mute/unmute wake detection without releasing the microphone. */
        fun suppress(context: Context, on: Boolean) {
            val svc = instance
            if (svc != null) {
                svc.main.post { svc.setSuppressed(on) }
                return
            }
            if (!_running.value) return
            runCatching {
                context.startService(
                    Intent(context, AlwaysOnService::class.java)
                        .setAction(ACTION_SUPPRESS)
                        .putExtra(EXTRA_SUPPRESSED, on),
                )
            }
        }
    }
}
