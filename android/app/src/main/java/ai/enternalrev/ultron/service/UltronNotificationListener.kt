package ai.enternalrev.ultron.service

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import java.util.Locale

data class UltronNotification(
    val app: String,
    val title: String,
    val text: String,
    val time: Long,
)

/**
 * Optional notification-access service. Keeps an in-memory list of the current
 * notifications so ULTRON can summarise what the Boss missed, without storing
 * anything to disk.
 */
class UltronNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        refresh()
    }

    override fun onListenerDisconnected() {
        connected = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refresh()
    }

    private fun refresh() {
        val out = ArrayList<UltronNotification>()
        try {
            val list = activeNotifications ?: emptyArray()
            val pm = packageManager
            for (sbn in list) {
                if (sbn.packageName == packageName) continue
                val n: Notification = sbn.notification
                val extras = n.extras ?: continue
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                    ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
                    ?.trim().orEmpty()
                if (title.isEmpty() && text.isEmpty()) continue
                val app = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString()
                } catch (_: Exception) {
                    sbn.packageName
                }
                out.add(UltronNotification(app, title, text, sbn.postTime))
            }
        } catch (_: Exception) {
        }
        latest = out.sortedByDescending { it.time }.take(30)
    }

    companion object {
        @Volatile
        private var connected = false

        @Volatile
        private var latest: List<UltronNotification> = emptyList()

        fun isEnabled(context: Context): Boolean {
            if (connected) return true
            return try {
                NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
            } catch (_: Exception) {
                false
            }
        }

        fun notifications(): List<UltronNotification> = latest

        fun summary(limit: Int): String {
            val items = latest.take(limit.coerceIn(1, 20))
            if (items.isEmpty()) return "No active notifications."
            return items.joinToString("\n") { n ->
                val t = if (n.title.isNotEmpty()) "${n.title}: " else ""
                "[${n.app}] $t${n.text}".trim().take(220)
            }
        }
    }
}
