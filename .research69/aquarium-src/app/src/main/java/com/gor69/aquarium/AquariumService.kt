package com.gor69.aquarium

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.WindowManager

/**
 * Normal mode: keeps the fish layer on top of every app with "Display over other apps".
 * (Full visibility mode uses [AquaAccessibilityService] instead.)
 */
class AquariumService : Service(), SharedPreferences.OnSharedPreferenceChangeListener {

    private var overlay: OverlayController? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground()
        val s = AquaSettings.load(this)
        if (intent?.action == ACTION_STOP || !s.running || s.fullMode || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (overlay == null) {
            overlay = OverlayController(this, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY).also { it.show() }
            AquaSettings.prefs(this).registerOnSharedPreferenceChangeListener(this)
        }
        return START_STICKY
    }

    /** stop when the user presses Stop or switches to full visibility */
    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        if (key == "touchMode" || key == "paused") Notif.post(this)
        if (key == "running" || key == "fullMode") {
            val s = AquaSettings.load(this)
            if (!s.running || s.fullMode) stopSelf()
        }
    }

    private fun startInForeground() {
        val n = Notif.build(this)
        if (Build.VERSION.SDK_INT >= 34) startForeground(Notif.ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(Notif.ID, n)
    }

    override fun onDestroy() {
        AquaSettings.prefs(this).unregisterOnSharedPreferenceChangeListener(this)
        overlay?.hide()
        overlay = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = Notif.ACTION_STOP
    }
}
