package com.gor69.aquarium

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick settings tile: one tap and all fish burst away. */
class ScatterTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        val t = qsTile ?: return
        t.state = if (AquaSettings.prefs(this).getBoolean("running", false)) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE
        t.updateTile()
    }

    override fun onClick() {
        super.onClick()
        AquaSettings.prefs(this).edit().putLong("scatterPing", System.currentTimeMillis()).apply()
    }
}
