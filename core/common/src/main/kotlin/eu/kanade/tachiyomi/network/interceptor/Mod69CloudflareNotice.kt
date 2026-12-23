package eu.kanade.tachiyomi.network.interceptor

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.webkit.CookieManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.kmk.KMR
import java.util.concurrent.ConcurrentHashMap

// KMK -->
/**
 * 69 mod: quiet messages for Cloudflare checks. Each site that needs a tap from you gets one notification
 * with "Solve" and "Ignore for 24 hours" (nothing opens full screen by itself).
 * Sites whose check is passed share one single notification.
 */
object Mod69CloudflareNotice {

    private const val TAG = "mod69_cloudflare"
    private const val TAG_SOLVED = "mod69_cloudflare_solved"
    private const val HOUR = 60 * 60 * 1000L

    /** Sites waiting for you, and sites passed lately with the time. */
    private val waiting = ConcurrentHashMap.newKeySet<String>()
    private val solved = ConcurrentHashMap<String, Long>()

    /** U1: told when a check for a site is passed, so entries that failed on it can be checked again. */
    @Volatile
    var onPassed: ((Context, String) -> Unit)? = null

    /** "example.com" for "www.api.example.com", so one site never shows twice. */
    fun site(host: String): String {
        val parts = host.lowercase().split('.').filter(String::isNotEmpty)
        // "example.co.uk" needs three parts
        val keep = if (parts.size > 2 && parts.last().length == 2 && parts[parts.size - 2].length <= 3) 3 else 2
        return parts.takeLast(keep).joinToString(".")
    }

    private fun ignored(context: Context) =
        context.applicationContext.getSharedPreferences("mod69_cloudflare_ignored", Context.MODE_PRIVATE)

    fun ignore(context: Context, site: String, hours: Int) {
        ignored(context).edit().putLong(site, System.currentTimeMillis() + hours * HOUR).apply()
        waiting.remove(site)
        runCatching { NotificationManagerCompat.from(context).cancel(TAG, site.hashCode()) }
    }

    fun passed(context: Context, host: String) {
        runCatching { onPassed?.invoke(context, host) }
        val site = site(host)
        waiting.remove(site)
        ignored(context).edit().remove(site).apply()
        val now = System.currentTimeMillis()
        val isNew = solved.put(site, now)?.let { now - it > HOUR } ?: true
        solved.entries.removeAll { now - it.value > HOUR }
        runCatching {
            val manager = NotificationManagerCompat.from(context)
            manager.cancel(TAG, site.hashCode())
            if (!isNew) return
            val names = solved.entries.sortedByDescending { it.value }.joinToString { it.key }
            val notification = NotificationCompat.Builder(context, "common_channel")
                .setSmallIcon(android.R.drawable.checkbox_on_background)
                .setContentTitle(context.stringResource(KMR.strings.mod69_cloudflare_solved))
                .setContentText(names)
                .setStyle(NotificationCompat.BigTextStyle().bigText(names))
                .setGroup(TAG_SOLVED)
                .setSilent(true)
                .setAutoCancel(true)
                .setTimeoutAfter(HOUR)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            @Suppress("MissingPermission")
            manager.notify(TAG_SOLVED, 1, notification)
        }
    }

    /** You opened [url] in the web view and closed it again. */
    fun openedByYou(context: Context, url: String, host: String) {
        val site = site(host)
        val wasWaiting = site in waiting || ignored(context).contains(site)
        ignored(context).edit().remove(site).apply()
        val cleared = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
            ?.contains("cf_clearance") == true
        if (wasWaiting && cleared) passed(context, host)
    }

    fun needsYou(context: Context, url: String, host: String) {
        val site = site(host)
        if (ignored(context).getLong(site, 0L) > System.currentTimeMillis()) return
        waiting += site
        runCatching {
            val open = Intent().apply {
                setClassName(context.packageName, "eu.kanade.tachiyomi.ui.webview.WebViewActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("url_key", url)
                putExtra("title_key", host)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val solve = PendingIntent.getActivity(context, site.hashCode(), open, flags)

            fun ignoreFor(hours: Int): PendingIntent {
                val intent = Intent(context, Mod69CloudflareReceiver::class.java)
                    .setAction("$site/$hours")
                    .putExtra("site", site)
                    .putExtra("hours", hours)
                return PendingIntent.getBroadcast(context, site.hashCode(), intent, flags)
            }

            val notification = NotificationCompat.Builder(context, "common_channel")
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(context.stringResource(KMR.strings.mod69_cloudflare_needs_you, site))
                .setContentText(context.stringResource(KMR.strings.mod69_cloudflare_needs_you_summary))
                .setContentIntent(solve)
                .addAction(0, context.stringResource(KMR.strings.mod69_cloudflare_solve), solve)
                .addAction(0, context.stringResource(KMR.strings.mod69_cloudflare_ignore), ignoreFor(24))
                // swiped away: leave this site alone for an hour, or it would come straight back
                .setDeleteIntent(ignoreFor(1))
                // a group of its own, or Android folds all sites into one
                .setGroup("$TAG/$site")
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(context).notify(TAG, site.hashCode(), notification)
        }
    }
}

/** "Ignore" on a site's notification. */
class Mod69CloudflareReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val site = intent.getStringExtra("site") ?: return
        Mod69CloudflareNotice.ignore(context, site, intent.getIntExtra("hours", 24))
    }
}
// KMK <--
