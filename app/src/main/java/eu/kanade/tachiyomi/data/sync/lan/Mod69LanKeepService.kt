package eu.kanade.tachiyomi.data.sync.lan

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.Mod69AppIcon
import eu.kanade.tachiyomi.util.system.notificationBuilder
import exh.log.xLogE
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.kmk.KMR

// KMK -->
/** 69 mod FRK-23: keeps the app reachable for the paired devices while it is closed. It only waits. */
class Mod69LanKeepService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val notification = notificationBuilder(Notifications.CHANNEL_SYNC_LIBRARY) {
            setSmallIcon(/* KMK --> */ Mod69AppIcon.notification() /* KMK <-- */)
            setContentTitle(stringResource(KMR.strings.mod69_lan_waiting))
            setContentText(stringResource(KMR.strings.mod69_lan_waiting_text))
            setOngoing(true)
            setShowWhen(false)
            setContentIntent(
                PendingIntent.getActivity(
                    this@Mod69LanKeepService,
                    0,
                    Intent(this@Mod69LanKeepService, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }.build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        } else {
            0
        }
        runCatching { ServiceCompat.startForeground(this, Notifications.ID_MOD69_LAN, notification, type) }.onFailure {
            xLogE("69 LAN: can't stay reachable", it)
            stopSelf()
            return
        }
        Mod69Lan.onServed(this, true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android may bring it back by itself after the setting was turned off
        if (!Mod69Lan.isOn || !Mod69Lan.alwaysReachable.get()) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        Mod69Lan.onServed(this, false)
        super.onDestroy()
    }

    companion object {
        /** Only while the app is open: Android refuses to start it otherwise. */
        internal fun set(context: Context, isWanted: Boolean) {
            val intent = Intent(context, Mod69LanKeepService::class.java)
            runCatching {
                if (isWanted) ContextCompat.startForegroundService(context, intent) else context.stopService(intent)
            }.onFailure { xLogE("69 LAN: service", it) }
        }
    }
}
// KMK <--
