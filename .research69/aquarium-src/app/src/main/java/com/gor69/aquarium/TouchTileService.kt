package com.gor69.aquarium

import android.content.SharedPreferences
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick settings tile: turns touch mode (play with the fish) on and off. */
class TouchTileService : TileService(), SharedPreferences.OnSharedPreferenceChangeListener {

    override fun onStartListening() {
        super.onStartListening()
        AquaSettings.prefs(this).registerOnSharedPreferenceChangeListener(this)
        paint()
    }

    override fun onStopListening() {
        AquaSettings.prefs(this).unregisterOnSharedPreferenceChangeListener(this)
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val p = AquaSettings.prefs(this)
        p.edit().putBoolean("touchMode", !p.getBoolean("touchMode", false)).apply()
        paint()
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        if (key == "touchMode" || key == "running") paint()
    }

    private fun paint() {
        val t = qsTile ?: return
        val p = AquaSettings.prefs(this)
        val running = p.getBoolean("running", false)
        t.state = when {
            !running -> Tile.STATE_UNAVAILABLE
            p.getBoolean("touchMode", false) -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        t.label = "Fish touch"
        t.icon = Icon.createWithResource(this, R.drawable.ic_touch)
        t.updateTile()
    }
}
