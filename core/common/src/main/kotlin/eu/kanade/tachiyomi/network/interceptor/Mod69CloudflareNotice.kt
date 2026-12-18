package eu.kanade.tachiyomi.network.interceptor

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.kmk.KMR
import java.util.concurrent.ConcurrentHashMap

// KMK -->
/**
 * 69 mod: quiet messages for Cloudflare checks. A check passed in the background shows a small toast.
 * A check that needs a tap from you shows a notification (nothing opens full screen by itself);
 * tapping it opens the site so you can pass the check.
 */
object Mod69CloudflareNotice {

    private val lastToast = ConcurrentHashMap<String, Long>()

    /** U1: told when a check for a site is passed, so entries that failed on it can be checked again. */
    @Volatile
    var onPassed: ((Context, String) -> Unit)? = null

    fun passed(context: Context, host: String) {
        runCatching { onPassed?.invoke(context, host) }
        val now = System.currentTimeMillis()
        val last = lastToast[host] ?: 0L
        if (now - last < 60_000) return
        lastToast[host] = now
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(
                context.applicationContext,
                context.stringResource(KMR.strings.mod69_cloudflare_passed, host),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun needsYou(context: Context, url: String, host: String) {
        runCatching {
            val open = Intent().apply {
                setClassName(context.packageName, "eu.kanade.tachiyomi.ui.webview.WebViewActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("url_key", url)
                putExtra("title_key", host)
            }
            val pending = PendingIntent.getActivity(
                context,
                host.hashCode(),
                open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, "common_channel")
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(context.stringResource(KMR.strings.mod69_cloudflare_needs_you, host))
                .setContentText(context.stringResource(KMR.strings.mod69_cloudflare_needs_you_summary))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(context).notify("mod69_cloudflare", host.hashCode(), notification)
        }
    }
}
// KMK <--
