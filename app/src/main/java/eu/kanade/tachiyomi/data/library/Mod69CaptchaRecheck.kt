package eu.kanade.tachiyomi.data.library

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import eu.kanade.tachiyomi.source.online.HttpSource
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/**
 * 69 mod U1: entries whose library update failed because a site asked for a CAPTCHA / Cloudflare check
 * are remembered, and checked again as soon as a check for that site is passed (in the background
 * or by you in the web view).
 */
object Mod69CaptchaRecheck {

    private const val KEY = "pending"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("mod69_captcha_recheck", Context.MODE_PRIVATE)

    /** "example.com" for "www.api.example.com". */
    fun domain(host: String): String = host.lowercase().removePrefix("www.").split('.')
        .filter(String::isNotEmpty).takeLast(2).joinToString(".")

    private fun isCaptcha(e: Throwable): Boolean {
        var cause: Throwable? = e
        var depth = 0
        while (cause != null && depth < 6) {
            val text = (cause.javaClass.simpleName + " " + cause.message.orEmpty()).lowercase()
            if ("cloudflare" in text || "captcha" in text || "challenge" in text ||
                "http error 403" in text || "http error 503" in text
            ) {
                return true
            }
            cause = cause.cause
            depth++
        }
        return false
    }

    /** Called when updating [manga] failed. */
    fun failed(context: Context, manga: Manga, e: Throwable) {
        if (!isCaptcha(e)) return
        val source = Injekt.get<SourceManager>().get(manga.source) as? HttpSource ?: return
        val host = runCatching { java.net.URI(source.baseUrl).host }.getOrNull() ?: return
        val p = prefs(context)
        synchronized(this) {
            val now = p.getStringSet(KEY, emptySet()).orEmpty()
            p.edit().putStringSet(KEY, now + "${manga.id}|${domain(host)}").apply()
        }
    }

    /** Called when [manga] updated fine. */
    fun done(context: Context, manga: Manga) {
        val p = prefs(context)
        synchronized(this) {
            val now = p.getStringSet(KEY, emptySet()).orEmpty()
            val left = now.filterNot { it.startsWith("${manga.id}|") }.toSet()
            if (left.size != now.size) p.edit().putStringSet(KEY, left).apply()
        }
    }

    /** A check for [host] was passed: update the entries that were waiting for it. */
    fun onSolved(context: Context, host: String) {
        val target = domain(host)
        if (target.isEmpty()) return
        val p = prefs(context)
        val ids = synchronized(this) {
            p.getStringSet(KEY, emptySet()).orEmpty()
                .filter { it.substringAfter('|') == target }
                .mapNotNull { it.substringBefore('|').toLongOrNull() }
        }
        if (ids.isEmpty()) return
        val started = LibraryUpdateJob.startNow(context.applicationContext, mangaIds = ids)
        if (!started) return
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(
                context.applicationContext,
                context.stringResource(KMR.strings.mod69_captcha_recheck, ids.size, target),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
}
// KMK <--
