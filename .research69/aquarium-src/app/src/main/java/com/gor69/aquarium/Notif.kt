package com.gor69.aquarium

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * The aquarium's notification, in both modes: Touch on/off and Stop buttons.
 * (A new channel: the first one may have been turned off or minimized.)
 */
object Notif {
    const val CHANNEL = "aquarium_v2"
    const val ID = 1
    const val ACTION_TOUCH = "com.gor69.aquarium.TOUCH"
    const val ACTION_STOP = "com.gor69.aquarium.STOP"
    const val ACTION_PAUSE = "com.gor69.aquarium.PAUSE"

    fun channel(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        runCatching { nm.deleteNotificationChannel("aquarium") }
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Aquarium", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                description = "Pause, Touch on/off and Stop buttons"
            },
        )
    }

    /** are notifications allowed for this app and the channel? */
    fun allowed(c: Context): Boolean {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return false
        val ch = nm.getNotificationChannel(CHANNEL) ?: return true
        return ch.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun build(c: Context): Notification {
        channel(c)
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val touch = PendingIntent.getBroadcast(c, 2, Intent(c, NotifReceiver::class.java).setAction(ACTION_TOUCH), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getBroadcast(c, 1, Intent(c, NotifReceiver::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val pause = PendingIntent.getBroadcast(c, 3, Intent(c, NotifReceiver::class.java).setAction(ACTION_PAUSE), PendingIntent.FLAG_IMMUTABLE)
        val touchOn = AquaSettings.prefs(c).getBoolean("touchMode", false)
        val paused = AquaSettings.prefs(c).getBoolean("paused", false)
        val power = OverlayController.powerState
        return Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(if (paused) "69-Aquarium · paused" else if (power == 2) "69-Aquarium · resting, battery under 15%" else if (touchOn) "69-Aquarium · touch mode on" else "69-Aquarium is swimming")
            .setContentText(if (paused) "Tap Resume to bring the fish back" else if (power == 2) "The fish come back when you charge" else if (power == 1) "Battery under 30%: simple look, fewer frames" else if (touchOn) "Hold 2 s on the water, or tap Touch off" else "Tap to open the settings")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, if (paused) "Resume" else "Pause", pause).build())
            .apply { if (!paused) addAction(Notification.Action.Builder(null, if (touchOn) "Touch off" else "Touch on", touch).build()) }
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    /** show it (full visibility mode; normal mode shows it as its foreground notification) */
    fun post(c: Context) {
        runCatching { c.getSystemService(NotificationManager::class.java).notify(ID, build(c)) }
    }

    fun cancel(c: Context) {
        runCatching { c.getSystemService(NotificationManager::class.java).cancel(ID) }
    }
}

/** the notification's buttons */
class NotifReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val p = AquaSettings.prefs(c)
        when (i.action) {
            Notif.ACTION_TOUCH -> p.edit().putBoolean("touchMode", !p.getBoolean("touchMode", false)).apply()
            Notif.ACTION_STOP -> p.edit().putBoolean("touchMode", false).putBoolean("running", false).putBoolean("paused", false).apply()
            Notif.ACTION_PAUSE -> p.edit().putBoolean("touchMode", false).putBoolean("paused", !p.getBoolean("paused", false)).apply()
        }
    }
}
