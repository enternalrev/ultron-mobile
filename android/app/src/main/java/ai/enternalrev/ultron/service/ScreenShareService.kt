package ai.enternalrev.ultron.service

import ai.enternalrev.ultron.MainActivity
import ai.enternalrev.ultron.R
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * Screen sharing with Ultron. Runs as a mediaProjection foreground service,
 * mirrors the display into an ImageReader and keeps only the latest JPEG frame
 * in memory so the see_screen tool can attach it to a model turn. Frames are
 * never written to disk.
 */
class ScreenShareService : Service() {
    private var projection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private val stopping = AtomicBoolean(false)

    @Volatile private var frameWidth = 0
    @Volatile private var frameHeight = 0
    @Volatile private var latestJpeg: ByteArray? = null
    @Volatile private var latestAt = 0L
    @Volatile private var lastCaptureAt = 0L
    @Volatile private var pendingLatch: CountDownLatch? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ScreenShare.attach(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopShare(fromSystem = false)
                return START_NOT_STICKY
            }
        }
        // A foreground service of type mediaProjection must be running before
        // getMediaProjection() is called on Android 14+.
        startForegroundCompat()
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (data == null || resultCode == 0) {
            stopShare(fromSystem = false)
            ScreenShare.onStatus("SCREEN SHARE NEEDS PERMISSION")
            return START_NOT_STICKY
        }
        stopping.set(false)
        val t = HandlerThread("ultron-screen").also { it.start() }
        thread = t
        val h = Handler(t.looper)
        handler = h
        h.post { startProjection(resultCode, data) }
        return START_NOT_STICKY
    }

    private fun startProjection(resultCode: Int, data: Intent) {
        try {
            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val mp = mpm.getMediaProjection(resultCode, data)
            if (mp == null) {
                fail("SCREEN SHARE FAILED")
                return
            }
            projection = mp
            val cb = object : MediaProjection.Callback() {
                override fun onStop() {
                    stopShare(fromSystem = true)
                }
            }
            projectionCallback = cb
            mp.registerCallback(cb, handler)

            val dm = resources.displayMetrics
            val rawW = max(1, dm.widthPixels)
            val rawH = max(1, dm.heightPixels)
            val scale = (720f / max(rawW, rawH)).coerceAtMost(1f)
            frameWidth = ((rawW * scale).toInt().coerceAtLeast(2)) and 1.inv()
            frameHeight = ((rawH * scale).toInt().coerceAtLeast(2)) and 1.inv()

            val reader = ImageReader.newInstance(frameWidth, frameHeight, PixelFormat.RGBA_8888, 2)
            imageReader = reader
            reader.setOnImageAvailableListener({ r -> onFrame(r) }, handler)
            virtualDisplay = mp.createVirtualDisplay(
                "ultron-screen",
                frameWidth,
                frameHeight,
                dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler,
            )
            ScreenShare.onActive(frameWidth, frameHeight)
            setStatus("SCREEN SHARED  ·  ${frameWidth}×${frameHeight}")
        } catch (e: Exception) {
            fail("SCREEN SHARE FAILED: ${e.message ?: "capture error"}")
        }
    }

    private fun onFrame(reader: ImageReader) {
        val image = try {
            reader.acquireLatestImage()
        } catch (_: Exception) {
            null
        } ?: return
        try {
            val now = SystemClock.elapsedRealtime()
            val waiting = pendingLatch != null
            if (!waiting && now - lastCaptureAt < 400L) return
            lastCaptureAt = now
            val bmp = imageToBitmap(image) ?: return
            val out = ByteArrayOutputStream(64 * 1024)
            bmp.compress(Bitmap.CompressFormat.JPEG, 55, out)
            bmp.recycle()
            latestJpeg = out.toByteArray()
            latestAt = now
            pendingLatch?.countDown()
        } catch (_: Exception) {
        } finally {
            try {
                image.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val w = image.width
        val h = image.height
        val rowPadding = rowStride - pixelStride * w
        val paddedWidth = w + rowPadding / pixelStride
        val padded = Bitmap.createBitmap(paddedWidth, h, Bitmap.Config.ARGB_8888)
        buffer.rewind()
        padded.copyPixelsFromBuffer(buffer)
        return if (paddedWidth == w) {
            padded
        } else {
            val cropped = Bitmap.createBitmap(padded, 0, 0, w, h)
            padded.recycle()
            cropped
        }
    }

    /** Called from the see_screen tool on a background thread. */
    fun requestFrame(timeoutMs: Long): ByteArray? {
        val existing = latestJpeg
        val age = SystemClock.elapsedRealtime() - latestAt
        if (existing != null && age in 0..3500L) return existing
        val latch = CountDownLatch(1)
        pendingLatch = latch
        try {
            latch.await(timeoutMs.coerceIn(200L, 4000L), TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
        } finally {
            pendingLatch = null
        }
        return latestJpeg ?: existing
    }

    private fun fail(message: String) {
        stopShare(fromSystem = false)
        ScreenShare.onStatus(message)
    }

    private fun stopShare(fromSystem: Boolean) {
        if (!stopping.compareAndSet(false, true)) return
        ScreenShare.onStatus("SCREEN SHARE STOPPED")
        pendingLatch?.countDown()
        pendingLatch = null
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null
        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (_: Exception) {
        }
        imageReader = null
        if (!fromSystem) {
            try {
                projection?.stop()
            } catch (_: Exception) {
            }
        }
        try {
            projectionCallback?.let { projection?.unregisterCallback(it) }
        } catch (_: Exception) {
        }
        projectionCallback = null
        projection = null
        latestJpeg = null
        latestAt = 0L
        ScreenShare.onInactive()
        try {
            handler?.removeCallbacksAndMessages(null)
            thread?.quitSafely()
        } catch (_: Exception) {
        }
        handler = null
        thread = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        NotificationManagerCompat.from(this).cancel(NOTIF_ID)
        stopSelf()
    }

    override fun onDestroy() {
        stopping.set(true)
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        try {
            imageReader?.close()
        } catch (_: Exception) {
        }
        try {
            projection?.stop()
        } catch (_: Exception) {
        }
        try {
            thread?.quitSafely()
        } catch (_: Exception) {
        }
        ScreenShare.onInactive()
        ScreenShare.detach(this)
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Ultron screen share",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Shown while the phone screen is shared with Ultron"
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun startForegroundCompat() {
        val notif = buildNotification("SCREEN SHARED WITH ULTRON")
        try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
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
        } catch (_: Exception) {
        }
    }

    private fun buildNotification(status: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP,
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            11,
            Intent(this, ScreenShareService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ultron)
            .setContentTitle("ULTRON  //  SCREEN SHARE")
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
        const val ACTION_STOP = "ai.enternalrev.ultron.action.SCREEN_STOP"
        const val EXTRA_RESULT_CODE = "screen_result_code"
        const val EXTRA_RESULT_DATA = "screen_result_data"
        private const val CHANNEL_ID = "ultron_screen"
        private const val NOTIF_ID = 4202

        fun start(context: Context, resultCode: Int, data: Intent) {
            val i = Intent(context, ScreenShareService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, data)
            ContextCompat.startForegroundService(context, i)
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, ScreenShareService::class.java)) }
            ScreenShare.onInactive()
            ScreenShare.onStatus("SCREEN SHARE STOPPED")
        }

        private const val ACTION_START = "ai.enternalrev.ultron.action.SCREEN_START"
    }
}

/**
 * Process-wide screen share bridge. Holds the latest captured frame only in
 * memory and exposes capture/status helpers to the rest of the app.
 */
object ScreenShare {
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status

    @Volatile private var service: ScreenShareService? = null
    @Volatile var frameWidth: Int = 0
        private set
    @Volatile var frameHeight: Int = 0
        private set

    fun attach(svc: ScreenShareService) {
        service = svc
    }

    fun detach(svc: ScreenShareService) {
        if (service === svc) service = null
    }

    fun onActive(w: Int, h: Int) {
        frameWidth = w
        frameHeight = h
        _active.value = true
    }

    fun onInactive() {
        _active.value = false
    }

    fun onStatus(text: String?) {
        _status.value = text
    }

    /** Blocks briefly for a fresh frame and returns JPEG bytes, or null when not sharing. */
    fun captureNow(timeoutMs: Long = 1800L): ByteArray? {
        val svc = service ?: return null
        return try {
            svc.requestFrame(timeoutMs)
        } catch (_: Exception) {
            null
        }
    }
}
