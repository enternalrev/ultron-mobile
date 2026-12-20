package ai.enternalrev.ultron.service

import ai.enternalrev.ultron.R
import ai.enternalrev.ultron.data.SettingsRepository
import android.content.Context
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Quick Settings tile that turns the always-on wake-word sentry on or off
 * straight from the system shade.
 */
class UltronTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val repo = SettingsRepository(this)
        val s = repo.load()
        if (s.alwaysOn) {
            repo.save(s.copy(alwaysOn = false))
            AlwaysOnService.stop(this)
        } else {
            val wake = s.wakeWord.ifBlank { "ultron" }
            repo.save(s.copy(alwaysOn = true))
            runCatching { AlwaysOnService.start(this, wake) }
        }
        updateTile()
    }

    private fun updateTile() {
        val tile: Tile = qsTile ?: return
        val on = try {
            SettingsRepository(this).load().alwaysOn || AlwaysOnService.running.value
        } catch (_: Exception) {
            false
        }
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Ultron sentry"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_ultron)
        tile.contentDescription = if (on) "Ultron sentry on" else "Ultron sentry off"
        tile.updateTile()
    }
}
