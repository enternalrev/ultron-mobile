package ai.enternalrev.ultron.service

import ai.enternalrev.ultron.data.SettingsRepository
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Re-arms the always-on sentry after a reboot or app update if the Boss left
 * always-on enabled. It stays on until explicitly switched off.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }
        val settings = try {
            SettingsRepository(context).load()
        } catch (_: Exception) {
            return
        }
        if (!settings.alwaysOn) return
        runCatching { AlwaysOnService.start(context, settings.wakeWord) }
    }
}
