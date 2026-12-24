package eu.kanade.tachiyomi.data.download

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import tachiyomi.domain.download.service.DownloadPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/**
 * 69 mod: keeps the phone cool while downloading.
 * A slow but endless download never lets the Wi-Fi or the processor sleep, so real breaks help more than a low speed:
 * one after every chapter, and one whenever the phone gets warmer than you want.
 */
object Mod69Cooler {
    sealed interface Break {
        /** @param until when it goes on (System.currentTimeMillis) */
        data class Rest(val until: Long) : Break

        data class Warm(val now: Float, val goOnBelow: Float) : Break
    }

    private val _state = MutableStateFlow<Break?>(null)
    val state = _state.asStateFlow()

    private val prefs by lazy { Injekt.get<DownloadPreferences>() }

    @Volatile
    private var restUntil = 0L

    /** Temperature of the battery in °C, or null when the phone doesn't tell. */
    fun temperature(context: Context): Float? =
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)?.takeIf { it > 0 }?.div(10f)

    fun chapterDone() {
        val rest = prefs.mod69RestSeconds().get()
        if (rest > 0) restUntil = System.currentTimeMillis() + rest * 1000L
    }

    /** Called before every picture; returns when downloading may go on. */
    suspend fun waitUntilReady() {
        try {
            while (true) {
                val until = restUntil
                // the setting can be turned off during a break
                val left = if (prefs.mod69RestSeconds().get() > 0) until - System.currentTimeMillis() else 0
                if (left <= 0) break
                _state.value = Break.Rest(until)
                delay(left.coerceAtMost(2000))
            }
            var goOnBelow = Float.MAX_VALUE
            while (true) {
                val max = prefs.mod69MaxTemperature().get()
                if (max <= 0) return
                val now = temperature(Injekt.get<Application>()) ?: return
                if (goOnBelow == Float.MAX_VALUE) {
                    if (now < max) return
                    goOnBelow = max - 2f
                }
                if (now <= goOnBelow || now < max - 2f) return
                _state.value = Break.Warm(now, max - 2f)
                delay(10_000)
            }
        } finally {
            _state.value = null
        }
    }
}
// KMK <--
