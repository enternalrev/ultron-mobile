package ai.enternalrev.ultron.service

import ai.enternalrev.ultron.MainActivity
import ai.enternalrev.ultron.R
import ai.enternalrev.ultron.data.SettingsRepository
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Always-on sentry. Runs as a microphone foreground service, silently listening
 * for the wake word. On detection it hands the turn to [HeadlessAgent], which
 * replies by voice and executes tools without opening the UI. The sentry pauses
 * while the app is in the foreground so the two never fight over the mic.
 */
class AlwaysOnService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var wake: WakeWordListener
    private var agent: HeadlessAgent? = null
    private var appForeground = false
    private var busy = false
    private var wakeWord = "ultron"

    override fun onCreate() {
        super.onCreate()
        instance = this
        createChannel()
        wake = WakeWordListener(
            context = this,
            onWake = { command -> onWakeDetected(command) },
            onStatus = { status ->
                when (status) {
                    "listening" -> if (!busy && !appForeground) setStatus("LISTENING FOR WAKE WORD")
                    "permission" -> setStatus("MICROPHONE PERMISSION REQUIRED")
                    "unavailable" -> setStatus("SPEECH SERVICE UNAVAILABLE")
                }
            },
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        when (action) {
            ACTION_STOP -> {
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
            else -> {
                val settings = SettingsRepository(this).load()
                wakeWord = intent?.getStringExtra(EXTRA_WAKE_WORD)
                    ?.trim()
                    ?.ifBlank { settings.wakeWord }
                    ?: settings.wakeWord
                appForeground = intent?.getBooleanExtra(EXTRA_PAUSED, false) ?: false
                startForegroundCompat(if (appForeground) "PAUSED — APP IN FOREGROUND" else "STARTING SENTRY…")
                _running.value = true
                // Always arm the listener first; pausing afterwards keeps resume() working.
                // If a task is mid-flight, leave the wake listener alone until onIdle re-arms it.
                if (!busy) {
                    wake.start(WakeWordListener.wordsFor(wakeWord))
                    if (appForeground) {
                        wake.pause()
                        setStatus("PAUSED — APP IN FOREGROUND")
                    }
                }
            }
        }
        return START_STICKY
    }

    private fun enterPaused() {
        appForeground = true
        startForegroundCompat("PAUSED — APP IN FOREGROUND")
        if (!busy) {
            wake.pause()
            setStatus("PAUSED — APP IN FOREGROUND")
        }
    }

    private fun enterResumed() {
        appForeground = false
        startForegroundCompat("LISTENING FOR WAKE WORD")
        if (!busy) {
            wake.resume()
            setStatus("LISTENING FOR WAKE WORD")
        }
    }

    private fun onWakeDetected(command: String) {
        if (busy) return
        busy = true
        try {
            wake.pause()
        } catch (_: Exception) {
        }
        setStatus("WAKE WORD DETECTED")
        val a = agent ?: HeadlessAgent(
            context = this,
            onStatus = { s -> setStatus(s) },
            onIdle = {
                busy = false
                if (!appForeground) {
                    setStatus("LISTENING FOR WAKE WORD")
                    main.postDelayed({
                        if (!busy && !appForeground) wake.resume()
                    }, 450)
                } else {
                    setStatus("PAUSED — APP IN FOREGROUND")
                }
            },
        ).also { agent = it }
        a.handle(command)
    }

    private fun stopSentry() {
        busy = false
        try {
            wake.stop()
        } catch (_: Exception) {
        }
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
        try {
            wake.stop()
        } catch (_: Exception) {
        }
        try {
            agent?.shutdown()
        } catch (_: Exception) {
        }
        agent = null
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
        const val EXTRA_WAKE_WORD = "wake_word"
        const val EXTRA_PAUSED = "paused"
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
            if (_running.value) {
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
    }
}
