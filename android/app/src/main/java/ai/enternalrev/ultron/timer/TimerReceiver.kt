package ai.enternalrev.ultron.timer

import ai.enternalrev.ultron.MainActivity
import ai.enternalrev.ultron.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

class TimerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val label = intent.getStringExtra(EXTRA_LABEL)?.takeIf { it.isNotBlank() } ?: "Timer"
        val message = "$label — time is up, Boss."

        // A toast always works, even if notifications are muted or not yet allowed.
        try {
            Toast.makeText(context.applicationContext, "ULTRON: $message", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
        }

        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Ultron timers",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Countdown alarms armed by Ultron"
                    enableVibration(true)
                }
                nm.createNotificationChannel(channel)
            }

            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP,
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_timer)
                .setContentTitle("ULTRON // TIMER")
                .setContentText(message)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()

            val compat = NotificationManagerCompat.from(context)
            if (compat.areNotificationsEnabled()) {
                compat.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
            }
        } catch (_: SecurityException) {
            // Notification permission missing — the toast above still fires.
        } catch (_: Exception) {
        }
    }

    companion object {
        const val ACTION_TIMER = "ai.enternalrev.ultron.action.TIMER"
        const val EXTRA_LABEL = "label"
        const val CHANNEL_ID = "ultron_timers"
    }
}
