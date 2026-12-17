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
        if (intent?.action == ACTION_TOUCH) {
            AquaSettings.prefs(this).edit().putBoolean("touchMode", !s.touchMode).apply()
            return START_STICKY
        }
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
        if (key == "touchMode") startInForeground()
        if (key == "running" || key == "fullMode") {
            val s = AquaSettings.load(this)
            if (!s.running || s.fullMode) stopSelf()
        }
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Aquarium", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) },
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, AquariumService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val touch = PendingIntent.getService(
            this, 2, Intent(this, AquariumService::class.java).setAction(ACTION_TOUCH), PendingIntent.FLAG_IMMUTABLE,
        )
        val touchOn = AquaSettings.prefs(this).getBoolean("touchMode", false)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_fish)
            .setContentTitle(if (touchOn) "69-Aquarium · touch mode on" else "69-Aquarium is swimming")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, if (touchOn) "Touch off" else "Touch on", touch).build())
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
    }

    override fun onDestroy() {
        AquaSettings.prefs(this).unregisterOnSharedPreferenceChangeListener(this)
        overlay?.hide()
        overlay = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "aquarium"
        const val ACTION_STOP = "com.gor69.aquarium.STOP"
        const val ACTION_TOUCH = "com.gor69.aquarium.TOUCH"
    }
}
