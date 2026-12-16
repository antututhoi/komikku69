package com.gor69.aquarium

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager

/**
 * Keeps the aquarium layer on top of every app. Touches always go through to the app below.
 */
class AquariumService : Service(), SharedPreferences.OnSharedPreferenceChangeListener {

    private var view: AquariumView? = null
    private lateinit var wm: WindowManager
    private lateinit var pm: PowerManager
    private var settings = AquaSettings.defaults()
    private var screenOn = true

    private val events = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> screenOn = false
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> screenOn = true
            }
            applyRunState()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        pm = getSystemService(POWER_SERVICE) as PowerManager
        screenOn = pm.isInteractive
        settings = AquaSettings.load(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (view == null) addOverlay()
        return START_STICKY
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Aquarium", NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false)
            },
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, AquariumService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_fish)
            .setContentTitle("69-Aquarium is swimming")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun addOverlay() {
        val v = AquariumView(this)
        v.settings = settings
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // touches pass through only when the layer is at most 80% opaque (Android 12+)
            alpha = settings.opacity.coerceAtMost(AquaSettings.MAX_OPACITY)
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            title = "69-Aquarium"
        }
        wm.addView(v, lp)
        view = v

        AquariumService.running = true
        AquaSettings.prefs(this).registerOnSharedPreferenceChangeListener(this)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(events, filter, RECEIVER_NOT_EXPORTED) else registerReceiver(events, filter)
        applyRunState()
    }

    /** Draws only while the screen is on (and not in battery saver, if chosen). */
    private fun applyRunState() {
        val v = view ?: return
        val pause = !screenOn || (settings.pauseInSaver && pm.isPowerSaveMode)
        if (pause) {
            v.stop()
            v.visibility = android.view.View.INVISIBLE
        } else {
            v.visibility = android.view.View.VISIBLE
            v.start()
        }
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        settings = AquaSettings.load(this)
        val v = view ?: return
        v.settings = settings
        val lp = v.layoutParams as WindowManager.LayoutParams
        lp.alpha = settings.opacity.coerceAtMost(AquaSettings.MAX_OPACITY)
        wm.updateViewLayout(v, lp)
        applyRunState()
    }

    override fun onDestroy() {
        AquariumService.running = false
        AquaSettings.prefs(this).unregisterOnSharedPreferenceChangeListener(this)
        view?.let {
            it.stop()
            runCatching { unregisterReceiver(events) }
            runCatching { wm.removeView(it) }
        }
        view = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "aquarium"
        const val ACTION_STOP = "com.gor69.aquarium.STOP"

        @Volatile
        var running = false
    }
}
