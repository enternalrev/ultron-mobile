package ai.enternalrev.ultron.timer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** Arms a one-shot wake-up alarm that fires [TimerReceiver]. */
object AlarmScheduler {
    fun schedule(context: Context, seconds: Int, label: String): Long {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = System.currentTimeMillis() + seconds * 1000L
        val intent = Intent(context, TimerReceiver::class.java).apply {
            action = TimerReceiver.ACTION_TIMER
            putExtra(TimerReceiver.EXTRA_LABEL, label)
        }
        val requestCode = (System.currentTimeMillis() % 1_000_000L).toInt() + 1000
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
        return triggerAt
    }
}
