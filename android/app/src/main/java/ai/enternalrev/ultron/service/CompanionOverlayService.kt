package ai.enternalrev.ultron.service

import ai.enternalrev.ultron.MainActivity
import ai.enternalrev.ultron.R
import ai.enternalrev.ultron.data.AgentBus
import ai.enternalrev.ultron.data.AgentTask
import ai.enternalrev.ultron.data.CompanionAction
import ai.enternalrev.ultron.data.CompanionSpec
import ai.enternalrev.ultron.data.Settings
import ai.enternalrev.ultron.data.SettingsRepository
import ai.enternalrev.ultron.data.companionById
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings as AndroidSettings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/**
 * Floating companion that lives on top of every app (overlay concept adapted
 * from the JARVIS tutorial by Tech GPTx, https://github.com/techgptx/Playlist,
 * under TAMCL v1.0): ("Display over other
 * apps"). It glides to wherever Ultron taps or swipes on the phone, hops on
 * every action, and expands into a live task-progress panel with the goal,
 * steps and percentage. Draggable, double-tap toggles avatar/panel.
 */
class CompanionOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var view: CompanionView? = null
    private var attached = false
    private var avatarMode = true
    private var settings = Settings()
    private var currentTask: AgentTask? = null
    private var displayedTaskId: Long? = null
    private var hideRunnable: Runnable? = null
    private var moveAnimator: ValueAnimator? = null
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createChannel()
        reloadSettings()
        scope.launch {
            AgentBus.task.collect { t -> onTaskChanged(t) }
        }
        scope.launch {
            AgentBus.actions.collect { act -> onCompanionAction(act) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundCompat()
        reloadSettings()
        if (!settings.companionOverlayEnabled || !canOverlay(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val task = AgentBus.task.value
        currentTask = task
        if (attached) {
            view?.updateStyle(companionById(settings.companionId), settings.companionOverlayStyle)
            placeFromSettings()
            applyMode()
            view?.setTask(task)
        }
        if (task != null && task.status == "working") {
            ensureAttached()
            setAvatarMode(true, force = true)
            view?.setTask(task)
        } else if (settings.companionOverlayMode == "always") {
            ensureAttached()
            view?.setTask(null)
        } else {
            detach()
        }
        return START_STICKY
    }

    private fun reloadSettings() {
        settings = try {
            SettingsRepository(this).load()
        } catch (_: Exception) {
            Settings()
        }
        view?.updateStyle(companionById(settings.companionId), settings.companionOverlayStyle)
    }

    private fun cancelHide() {
        hideRunnable?.let { handler.removeCallbacks(it) }
        hideRunnable = null
    }

    private fun scheduleHide(delayMs: Long) {
        cancelHide()
        val r = Runnable {
            hideRunnable = null
            if (settings.companionOverlayMode != "always") {
                detach()
            }
        }
        hideRunnable = r
        handler.postDelayed(r, delayMs)
    }

    private fun onTaskChanged(t: AgentTask?) {
        currentTask = t
        if (!settings.companionOverlayEnabled || !canOverlay(this)) return
        cancelHide()
        if (t == null) {
            view?.setTask(null)
            if (settings.companionOverlayMode == "always") {
                ensureAttached()
                setAvatarMode(true, force = false)
                view?.setTask(null)
            } else if (attached) {
                scheduleHide(1400L)
            }
            return
        }
        ensureAttached()
        if (displayedTaskId != t.id) {
            displayedTaskId = t.id
            setAvatarMode(true, force = false)
        }
        view?.setTask(t)
        if (t.status == "working") {
            cancelHide()
        } else if (settings.companionOverlayMode == "always") {
            scheduleHide(2800L)
        } else {
            scheduleHide(2800L)
        }
    }

    private fun onCompanionAction(act: CompanionAction) {
        if (!settings.companionOverlayEnabled || !canOverlay(this)) return
        cancelHide()
        ensureAttached()
        view?.onAction(act)
        if (avatarMode) followAction(act)
        val taskActive = currentTask?.status == "working"
        if (!taskActive && settings.companionOverlayMode != "always") {
            scheduleHide(2400L)
        }
    }

    private fun ensureAttached() {
        if (attached) return
        val v = CompanionView(this)
        view = v
        v.setAvatar(avatarMode)
        v.updateStyle(companionById(settings.companionId), settings.companionOverlayStyle)
        applySize()
        placeFromSettings()
        try {
            windowManager.addView(v, params)
            attached = true
        } catch (_: Exception) {
            attached = false
            view = null
        }
    }

    private fun detach() {
        cancelHide()
        moveAnimator?.cancel()
        moveAnimator = null
        if (attached) {
            try {
                view?.let { windowManager.removeView(it) }
            } catch (_: Exception) {
            }
            attached = false
        }
        view = null
    }

    private fun applySize() {
        val wm = resources.displayMetrics.widthPixels
        params.width = if (avatarMode) dp(96) else min(dp(252), wm - dp(16))
        params.height = if (avatarMode) dp(96) else dp(156)
    }

    private fun applyMode() {
        val v = view ?: return
        v.setAvatar(avatarMode)
        applySize()
        val clamped = clamp(params.x, params.y)
        params.x = clamped.first
        params.y = clamped.second
        if (attached) {
            try {
                windowManager.updateViewLayout(v, params)
            } catch (_: Exception) {
            }
        }
    }

    private fun setAvatarMode(on: Boolean, force: Boolean) {
        if (avatarMode == on && !force) return
        avatarMode = on
        applyMode()
    }

    private fun toggleMode() {
        avatarMode = !avatarMode
        applyMode()
    }

    private fun placeFromSettings() {
        val dm = resources.displayMetrics
        val maxX = (dm.widthPixels - params.width).coerceAtLeast(0)
        val maxY = (dm.heightPixels - params.height).coerceAtLeast(0)
        if (settings.companionOverlayX >= 0 && settings.companionOverlayY >= 0) {
            params.x = settings.companionOverlayX.coerceIn(0, maxX)
            params.y = settings.companionOverlayY.coerceIn(dp(24), maxY)
            return
        }
        when (settings.companionOverlayEdge) {
            "left" -> {
                params.x = dp(8)
                params.y = (dm.heightPixels * 0.34f).toInt()
            }
            "top" -> {
                params.x = maxX / 2
                params.y = dp(48)
            }
            "bottom" -> {
                params.x = maxX / 2
                params.y = (maxY - dp(72)).coerceAtLeast(dp(24))
            }
            else -> {
                params.x = (maxX - dp(8)).coerceAtLeast(0)
                params.y = (dm.heightPixels * 0.34f).toInt()
            }
        }
    }

    private fun clamp(x: Int, y: Int): Pair<Int, Int> {
        val dm = resources.displayMetrics
        val maxX = (dm.widthPixels - params.width).coerceAtLeast(0)
        val maxY = (dm.heightPixels - params.height).coerceAtLeast(0)
        return Pair(
            x.coerceIn(0, maxX),
            y.coerceIn(dp(24), maxY.coerceAtLeast(dp(24))),
        )
    }

    private fun setWindowPos(x: Int, y: Int) {
        params.x = x
        params.y = y
        if (attached) {
            try {
                view?.let { windowManager.updateViewLayout(it, params) }
            } catch (_: Exception) {
            }
        }
    }

    private fun glideTo(tx: Int, ty: Int, durationMs: Long, then: (() -> Unit)? = null) {
        moveAnimator?.cancel()
        val sx = params.x
        val sy = params.y
        if (sx == tx && sy == ty) {
            then?.invoke()
            return
        }
        val anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator()
            addUpdateListener { a ->
                val f = a.animatedValue as Float
                setWindowPos(
                    (sx + (tx - sx) * f).toInt(),
                    (sy + (ty - sy) * f).toInt(),
                )
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    then?.invoke()
                }
            })
        }
        moveAnimator = anim
        anim.start()
    }

    private fun followAction(act: CompanionAction) {
        if (!attached) return
        val x = act.x ?: return
        val y = act.y ?: return
        val endX = act.x2 ?: x
        val endY = act.y2 ?: y
        val end = clamp(
            (endX - params.width * 0.5f).toInt(),
            (endY - params.height * 0.62f).toInt(),
        )
        if (act.x2 != null && act.y2 != null) {
            val start = clamp(
                (x - params.width * 0.5f).toInt(),
                (y - params.height * 0.62f).toInt(),
            )
            glideTo(start.first, start.second, 220L) {
                glideTo(end.first, end.second, 420L)
            }
        } else {
            glideTo(end.first, end.second, 380L)
        }
    }

    private fun savePosition(x: Int, y: Int) {
        try {
            val repo = SettingsRepository(this)
            val s = repo.load()
            repo.save(s.copy(companionOverlayX = x, companionOverlayY = y))
            settings = settings.copy(companionOverlayX = x, companionOverlayY = y)
        } catch (_: Exception) {
        }
    }

    private fun openApp() {
        try {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        cancelHide()
        moveAnimator?.cancel()
        detach()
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
                    "Ultron companion overlay",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Floating companion that follows Ultron's actions"
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(): Notification {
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
            Intent(this, CompanionOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ultron)
            .setContentTitle("ULTRON  //  COMPANION")
            .setContentText("Floating over your apps · follows Ultron's moves")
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

    private fun startForegroundCompat() {
        val notif = buildNotification()
        try {
            val type = if (Build.VERSION.SDK_INT >= 34) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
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

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    // ── The overlay view ────────────────────────────────────────────────────

    private inner class CompanionView(ctx: Context) : View(ctx) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.LEFT
        }
        private val density = resources.displayMetrics.density
        private val touchSlop = ViewConfiguration.get(ctx).scaledTouchSlop
        private var spec: CompanionSpec = companionById(settings.companionId)
        private var style: String = settings.companionOverlayStyle
        private var task: AgentTask? = null
        private var avatar = true
        private var label: String? = null
        private var labelUntil = 0L
        private var hopStart = 0L
        private var lastActionAt = 0L
        private var downRawX = 0f
        private var downRawY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false
        private var lastTapAt = 0L
        private var pendingTap: Runnable? = null

        init {
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = "Ultron companion overlay. Drag to move, tap to open Ultron, double-tap for task panel."
        }

        fun updateStyle(newSpec: CompanionSpec, newStyle: String) {
            spec = newSpec
            style = newStyle
            invalidate()
        }

        fun setTask(t: AgentTask?) {
            task = t
            invalidate()
        }

        fun setAvatar(on: Boolean) {
            avatar = on
            invalidate()
        }

        fun onAction(act: CompanionAction) {
            label = act.label.take(26)
            val now = SystemClock.uptimeMillis()
            labelUntil = now + 1900L
            hopStart = now
            lastActionAt = now
            invalidate()
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragging = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (dragging || abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        dragging = true
                        pendingTap?.let { handler.removeCallbacks(it) }
                        pendingTap = null
                        moveAnimator?.cancel()
                        val c = clamp((startX + dx).toInt(), (startY + dy).toInt())
                        setWindowPos(c.first, c.second)
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        dragging = false
                        savePosition(params.x, params.y)
                        return true
                    }
                    val now = SystemClock.uptimeMillis()
                    if (now - lastTapAt <= 340L) {
                        lastTapAt = 0L
                        pendingTap?.let { handler.removeCallbacks(it) }
                        pendingTap = null
                        toggleMode()
                        return true
                    }
                    lastTapAt = now
                    val r = Runnable {
                        pendingTap = null
                        lastTapAt = 0L
                        openApp()
                    }
                    pendingTap = r
                    handler.postDelayed(r, 300L)
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    dragging = false
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun onDraw(canvas: Canvas) {
            val now = SystemClock.uptimeMillis()
            if (avatar) drawAvatar(canvas, now) else drawPanel(canvas)
            val animating = avatar || now < labelUntil || now - lastActionAt < 900L || now - hopStart < 430L
            if (animating) postInvalidateDelayed(50L)
        }

        private fun drawAvatar(canvas: Canvas, now: Long) {
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val phase = (now % 2600L) / 2600f
            val bob = if (settings.reducedMotion) 0f else sin(phase * 2f * Math.PI).toFloat() * dp(2f)
            val hopT = ((now - hopStart).coerceIn(0L, 430L) / 430f)
            val hop = if (hopT < 1f) sin(hopT * Math.PI).toFloat() * dp(11f) else 0f
            val cy = h * 0.63f - bob - hop
            val r = min(w, h) * 0.26f

            // Action pulse ring.
            val since = now - lastActionAt
            if (since in 0..860) {
                val f = since / 860f
                stroke.color = Color.argb(((1f - f) * 180).toInt(), 255, 255, 255)
                stroke.strokeWidth = dp(1.5f)
                canvas.drawCircle(cx, cy, r * (1.08f + f * 0.72f), stroke)
            }
            // Task progress ring.
            val t = task
            if (t != null && t.status == "working") {
                stroke.color = Color.argb(55, 230, 234, 240)
                stroke.strokeWidth = dp(2.5f)
                val ringRect = RectF(cx - r * 1.28f, cy - r * 1.28f, cx + r * 1.28f, cy + r * 1.28f)
                canvas.drawArc(ringRect, -90f, 360f, false, stroke)
                stroke.color = spec.accent.asColor()
                canvas.drawArc(ringRect, -90f, 360f * (t.progress / 100f), false, stroke)
            }

            when (style) {
                "ghost" -> drawGhost(canvas, cx, cy, r)
                "cat" -> drawCat(canvas, cx, cy, r)
                "star" -> drawStar(canvas, cx, cy, r)
                "hexagon" -> drawHexagon(canvas, cx, cy, r)
                "blob" -> drawBlob(canvas, cx, cy, r)
                "orb" -> drawOrb(canvas, cx, cy, r, now)
                "alien" -> drawAlien(canvas, cx, cy, r)
                else -> drawCompanion(canvas, cx, cy, r)
            }

            val lbl = label
            if (lbl != null && now < labelUntil) {
                text.textAlign = Paint.Align.CENTER
                text.textSize = dp(8.5f)
                text.typeface = Typeface.MONOSPACE
                val shown = if (lbl.length > 18) lbl.take(17) + "…" else lbl
                val tw = text.measureText(shown)
                val bw = (tw + dp(14f)).coerceAtMost(w - dp(4f))
                val bh = dp(19f)
                val top = dp(2f)
                val rect = RectF(cx - bw / 2f, top, cx + bw / 2f, top + bh)
                fill.color = Color.argb(230, 10, 11, 14)
                canvas.drawRoundRect(rect, dp(9f), dp(9f), fill)
                stroke.color = Color.argb(80, 235, 240, 248)
                stroke.strokeWidth = dp(0.8f)
                canvas.drawRoundRect(rect, dp(9f), dp(9f), stroke)
                text.color = Color.rgb(240, 244, 250)
                canvas.drawText(shown, cx, top + bh * 0.68f, text)
            }
        }

        private fun drawCompanion(canvas: Canvas, cx: Float, cy: Float, r: Float) {
            // Ears
            fill.color = spec.accent.asColor()
            val ear = Path()
            ear.moveTo(cx - r * 0.82f, cy - r * 0.42f)
            ear.lineTo(cx - r * 0.62f, cy - r * 1.18f)
            ear.lineTo(cx - r * 0.16f, cy - r * 0.78f)
            ear.close()
            canvas.drawPath(ear, fill)
            val ear2 = Path()
            ear2.moveTo(cx + r * 0.82f, cy - r * 0.42f)
            ear2.lineTo(cx + r * 0.62f, cy - r * 1.18f)
            ear2.lineTo(cx + r * 0.16f, cy - r * 0.78f)
            ear2.close()
            canvas.drawPath(ear2, fill)
            // Body + belly
            fill.color = spec.primary.asColor()
            canvas.drawCircle(cx, cy, r, fill)
            fill.color = spec.secondary.asColor(215)
            canvas.drawOval(RectF(cx - r * 0.52f, cy - r * 0.08f, cx + r * 0.52f, cy + r * 0.86f), fill)
            // Cheeks
            fill.color = spec.accent.asColor(170)
            canvas.drawCircle(cx - r * 0.62f, cy + r * 0.14f, r * 0.16f, fill)
            canvas.drawCircle(cx + r * 0.62f, cy + r * 0.14f, r * 0.16f, fill)
            drawEyes(canvas, cx, cy, r)
            stroke.color = Color.rgb(35, 35, 40)
            stroke.strokeWidth = r * 0.07f
            canvas.drawArc(RectF(cx - r * 0.22f, cy + r * 0.02f, cx + r * 0.22f, cy + r * 0.34f), 15f, 150f, false, stroke)
        }

        private fun drawGhost(canvas: Canvas, cx: Float, cy: Float, r: Float) {
            val body = Path()
            body.moveTo(cx - r * 0.9f, cy + r * 0.85f)
            body.lineTo(cx - r * 0.9f, cy - r * 0.1f)
            body.quadTo(cx - r * 0.9f, cy - r * 1.05f, cx, cy - r * 1.05f)
            body.quadTo(cx + r * 0.9f, cy - r * 1.05f, cx + r * 0.9f, cy - r * 0.1f)
            body.lineTo(cx + r * 0.9f, cy + r * 0.85f)
            body.quadTo(cx + r * 0.55f, cy + r * 1.05f, cx + r * 0.3f, cy + r * 0.8f)
            body.quadTo(cx, cy + r * 0.58f, cx - r * 0.3f, cy + r * 0.8f)
            body.quadTo(cx - r * 0.55f, cy + r * 1.05f, cx - r * 0.9f, cy + r * 0.85f)
            body.close()
            fill.color = spec.secondary.asColor()
            canvas.drawPath(body, fill)
            stroke.color = spec.primary.asColor()
            stroke.strokeWidth = r * 0.09f
            canvas.drawPath(body, stroke)
            fill.color = Color.rgb(30, 32, 40)
            canvas.drawOval(RectF(cx - r * 0.48f, cy - r * 0.38f, cx - r * 0.1f, cy + r * 0.02f), fill)
            canvas.drawOval(RectF(cx + r * 0.1f, cy - r * 0.38f, cx + r * 0.48f, cy + r * 0.02f), fill)
            fill.color = Color.WHITE
            canvas.drawCircle(cx - r * 0.34f, cy - r * 0.22f, r * 0.07f, fill)
            canvas.drawCircle(cx + r * 0.24f, cy - r * 0.22f, r * 0.07f, fill)
            fill.color = spec.accent.asColor(170)
            canvas.drawCircle(cx - r * 0.55f, cy + r * 0.24f, r * 0.11f, fill)
            canvas.drawCircle(cx + r * 0.55f, cy + r * 0.24f, r * 0.11f, fill)
        }

        private fun drawCat(canvas: Canvas, cx: Float, cy: Float, r: Float) {
            fill.color = spec.primary.asColor()
            val e1 = Path().apply {
                moveTo(cx - r * 0.78f, cy - r * 0.35f)
                lineTo(cx - r * 0.58f, cy - r * 1.08f)
                lineTo(cx - r * 0.12f, cy - r * 0.72f)
                close()
            }
            val e2 = Path().apply {
                moveTo(cx + r * 0.78f, cy - r * 0.35f)
                lineTo(cx + r * 0.58f, cy - r * 1.08f)
                lineTo(cx + r * 0.12f, cy - r * 0.72f)
                close()
            }
            canvas.drawPath(e1, fill)
            canvas.drawPath(e2, fill)
            canvas.drawCircle(cx, cy, r * 0.92f, fill)
            fill.color = spec.secondary.asColor(200)
            canvas.drawOval(RectF(cx - r * 0.42f, cy + r * 0.02f, cx + r * 0.42f, cy + r * 0.66f), fill)
            drawEyes(canvas, cx, cy, r)
            fill.color = spec.accent.asColor()
            val nose = Path().apply {
                moveTo(cx - r * 0.11f, cy + r * 0.2f)
                lineTo(cx + r * 0.11f, cy + r * 0.2f)
                lineTo(cx, cy + r * 0.34f)
                close()
            }
            canvas.drawPath(nose, fill)
            stroke.color = Color.argb(150, 40, 40, 46)
            stroke.strokeWidth = r * 0.05f
            for (i in 0..1) {
                val y = cy + r * (0.28f + i * 0.12f)
                canvas.drawLine(cx - r * 0.36f, y, cx - r * 1.02f, y - r * 0.06f, stroke)
                canvas.drawLine(cx + r * 0.36f, y, cx + r * 1.02f, y - r * 0.06f, stroke)
            }
        }

        private fun drawStar(canvas: Canvas, cx: Float, cy: Float, r: Float) {
            val path = Path()
            val outer = r * 1.08f
            val inner = r * 0.5f
            for (i in 0 until 10) {
                val rad = if (i % 2 == 0) outer else inner
                val ang = (-90f + i * 36f) * Math.PI.toFloat() / 180f
                val x = cx + rad * kotlin.math.cos(ang)
                val y = cy + rad * kotlin.math.sin(ang)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            fill.color = spec.primary.asColor()
            canvas.drawPath(path, fill)
            stroke.color = spec.accent.asColor()
            stroke.strokeWidth = r * 0.08f
            canvas.drawPath(path, stroke)
            drawEyes(canvas, cx, cy + r * 0.05f, r * 0.72f)
        }

        private fun drawHexagon(canvas: Canvas, cx: Float, cy: Float, r: Float) {
            val path = Path()
            for (i in 0 until 6) {
                val ang = (i * 60f - 90f) * Math.PI.toFloat() / 180f
                val x = cx + r * 1.02f * kotlin.math.cos(ang)
                val y = cy + r * 1.02f * kotlin.math.sin(ang)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            fill.color = spec.primary.asColor()
            canvas.drawPath(path, fill)
            stroke.color = spec.accent.asColor()
            stroke.strokeWidth = r * 0.09f
            canvas.drawPath(path, stroke)
            fill.color = spec.secondary.asColor(210)
            canvas.drawCircle(cx, cy, r * 0.62f, fill)
            drawEyes(canvas, cx, cy, r * 0.8f)
        }

        private fun drawBlob(canvas: Canvas, cx: Float, cy: Float, r: Float) {
            fill.color = spec.secondary.asColor()
            canvas.drawCircle(cx - r * 0.3f, cy + r * 0.08f, r * 0.74f, fill)
            canvas.drawCircle(cx + r * 0.34f, cy + r * 0.02f, r * 0.68f, fill)
            canvas.drawCircle(cx, cy - r * 0.32f, r * 0.64f, fill)
            fill.color = spec.primary.asColor(220)
            canvas.drawCircle(cx, cy, r * 0.5f, fill)
            drawEyes(canvas, cx, cy, r * 0.72f)
        }

        private fun drawOrb(canvas: Canvas, cx: Float, cy: Float, r: Float, now: Long) {
            fill.color = Color.argb(45, 255, 255, 255)
            canvas.drawCircle(cx, cy, r * 1.1f, fill)
            stroke.color = spec.primary.asColor()
            stroke.strokeWidth = r * 0.14f
            canvas.drawCircle(cx, cy, r * 0.86f, stroke)
            stroke.color = spec.accent.asColor()
            stroke.strokeWidth = r * 0.09f
            val spin = ((now % 2200L) / 2200f) * 360f
            canvas.drawArc(RectF(cx - r * 0.86f, cy - r * 0.86f, cx + r * 0.86f, cy + r * 0.86f), spin, 110f, false, stroke)
            fill.color = spec.secondary.asColor()
            canvas.drawCircle(cx, cy, r * 0.42f, fill)
            fill.color = Color.rgb(20, 22, 28)
            canvas.drawCircle(cx - r * 0.15f, cy, r * 0.09f, fill)
            canvas.drawCircle(cx + r * 0.15f, cy, r * 0.09f, fill)
        }

        private fun drawAlien(canvas: Canvas, cx: Float, cy: Float, r: Float) {
            stroke.color = spec.accent.asColor()
            stroke.strokeWidth = r * 0.07f
            canvas.drawLine(cx - r * 0.35f, cy - r * 0.72f, cx - r * 0.62f, cy - r * 1.18f, stroke)
            canvas.drawLine(cx + r * 0.35f, cy - r * 0.72f, cx + r * 0.62f, cy - r * 1.18f, stroke)
            fill.color = spec.accent.asColor()
            canvas.drawCircle(cx - r * 0.62f, cy - r * 1.18f, r * 0.12f, fill)
            canvas.drawCircle(cx + r * 0.62f, cy - r * 1.18f, r * 0.12f, fill)
            fill.color = spec.primary.asColor()
            canvas.drawOval(RectF(cx - r * 0.82f, cy - r * 0.82f, cx + r * 0.82f, cy + r * 0.9f), fill)
            fill.color = Color.rgb(18, 20, 26)
            canvas.drawOval(RectF(cx - r * 0.58f, cy - r * 0.42f, cx - r * 0.08f, cy + r * 0.2f), fill)
            canvas.drawOval(RectF(cx + r * 0.08f, cy - r * 0.42f, cx + r * 0.58f, cy + r * 0.2f), fill)
            fill.color = Color.WHITE
            canvas.drawCircle(cx - r * 0.34f, cy - r * 0.2f, r * 0.08f, fill)
            canvas.drawCircle(cx + r * 0.34f, cy - r * 0.2f, r * 0.08f, fill)
            stroke.color = Color.rgb(24, 26, 32)
            stroke.strokeWidth = r * 0.06f
            canvas.drawArc(RectF(cx - r * 0.2f, cy + r * 0.34f, cx + r * 0.2f, cy + r * 0.6f), 20f, 140f, false, stroke)
        }

        private fun drawEyes(canvas: Canvas, cx: Float, cy: Float, r: Float) {
            fill.color = Color.rgb(22, 24, 30)
            canvas.drawCircle(cx - r * 0.3f, cy - r * 0.08f, r * 0.14f, fill)
            canvas.drawCircle(cx + r * 0.3f, cy - r * 0.08f, r * 0.14f, fill)
            fill.color = Color.WHITE
            canvas.drawCircle(cx - r * 0.26f, cy - r * 0.13f, r * 0.05f, fill)
            canvas.drawCircle(cx + r * 0.34f, cy - r * 0.13f, r * 0.05f, fill)
        }

        private fun drawPanel(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val pad = dp(12f)
            fill.color = Color.argb(236, 8, 9, 12)
            canvas.drawRoundRect(RectF(0f, 0f, w, h), dp(16f), dp(16f), fill)
            stroke.color = Color.argb(75, 225, 230, 238)
            stroke.strokeWidth = dp(1f)
            canvas.drawRoundRect(RectF(dp(0.5f), dp(0.5f), w - dp(0.5f), h - dp(0.5f)), dp(16f), dp(16f), stroke)

            text.textAlign = Paint.Align.LEFT
            text.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            text.textSize = dp(8.5f)
            text.color = Color.rgb(150, 156, 166)
            canvas.drawText("ULTRON  ·  TASK", pad, pad + dp(8f), text)

            val t = task
            if (t == null) {
                text.color = Color.rgb(232, 237, 244)
                text.textSize = dp(11f)
                canvas.drawText("Companion ready", pad, pad + dp(30f), text)
                text.color = Color.rgb(150, 156, 166)
                text.textSize = dp(9f)
                canvas.drawText("Say \"Ultron\" or ask me to act", pad, pad + dp(48f), text)
                return
            }

            text.color = Color.rgb(242, 246, 252)
            text.textSize = dp(11f)
            text.typeface = Typeface.DEFAULT_BOLD
            canvas.drawText(ellipsize(t.goal, w - pad * 2f, text), pad, pad + dp(26f), text)

            text.typeface = Typeface.MONOSPACE
            text.textSize = dp(9.5f)
            var y = pad + dp(45f)
            val visible = t.steps.takeLast(4)
            if (visible.isEmpty()) {
                text.color = Color.rgb(170, 176, 186)
                canvas.drawText("Working…", pad, y, text)
            } else {
                for (s in visible) {
                    if (y > h - dp(36f)) break
                    val mark = when (s.status) {
                        "done" -> "✓"
                        "failed" -> "!"
                        else -> "…"
                    }
                    text.color = when (s.status) {
                        "done" -> Color.rgb(175, 210, 188)
                        "failed" -> Color.rgb(255, 120, 120)
                        else -> Color.rgb(235, 240, 246)
                    }
                    canvas.drawText(mark, pad, y, text)
                    canvas.drawText(ellipsize(s.title, w - pad * 2f - dp(16f), text), pad + dp(16f), y, text)
                    y += dp(14f)
                }
            }

            val barTop = h - dp(28f)
            val barH = dp(3f)
            fill.color = Color.argb(60, 230, 234, 240)
            canvas.drawRoundRect(RectF(pad, barTop, w - pad, barTop + barH), barH, barH, fill)
            fill.color = spec.accent.asColor()
            val p = (t.progress / 100f).coerceIn(0f, 1f)
            canvas.drawRoundRect(RectF(pad, barTop, pad + (w - pad * 2f) * p, barTop + barH), barH, barH, fill)

            text.color = Color.rgb(170, 176, 186)
            text.textSize = dp(8.5f)
            val done = t.steps.count { it.status != "running" }
            canvas.drawText("$done/${t.steps.size} done  ·  ${t.progress}%", pad, h - dp(11f), text)
        }

        private fun ellipsize(value: String, maxWidth: Float, p: Paint): String {
            if (p.measureText(value) <= maxWidth) return value
            var t = value
            while (t.length > 1 && p.measureText("$t…") > maxWidth) t = t.dropLast(1)
            return "$t…"
        }

        private fun dp(v: Float): Float = v * density
    }

    companion object {
        const val ACTION_REFRESH = "ai.enternalrev.ultron.action.COMPANION_REFRESH"
        const val ACTION_STOP = "ai.enternalrev.ultron.action.COMPANION_STOP"
        private const val CHANNEL_ID = "ultron_companion"
        private const val NOTIF_ID = 4302

        @Volatile
        private var instance: CompanionOverlayService? = null

        fun canOverlay(context: Context): Boolean = try {
            AndroidSettings.canDrawOverlays(context)
        } catch (_: Exception) {
            false
        }

        /** Starts the overlay service when enabled + permitted, otherwise stops it. */
        fun sync(context: Context) {
            val app = context.applicationContext
            val s = try {
                SettingsRepository(app).load()
            } catch (_: Exception) {
                return
            }
            if (s.companionOverlayEnabled && canOverlay(app)) {
                val i = Intent(app, CompanionOverlayService::class.java).setAction(ACTION_REFRESH)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        app.startForegroundService(i)
                    } else {
                        app.startService(i)
                    }
                } catch (_: Exception) {
                    try {
                        app.startService(i)
                    } catch (_: Exception) {
                    }
                }
            } else {
                try {
                    app.stopService(Intent(app, CompanionOverlayService::class.java))
                } catch (_: Exception) {
                }
            }
        }
    }
}

private fun Long.asColor(alpha: Int = 255): Int {
    val c = this and 0xFFFFFFL
    return Color.argb(
        alpha,
        ((c shr 16) and 0xFF).toInt(),
        ((c shr 8) and 0xFF).toInt(),
        (c and 0xFF).toInt(),
    )
}
