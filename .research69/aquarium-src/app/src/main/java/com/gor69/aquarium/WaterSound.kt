package com.gor69.aquarium

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper

/**
 * The sound of the water (off by default), and rain while it rains. Both sounds were made for this
 * app. It plays only while the fish swim on the screen, and goes silent while music, a video or a
 * game makes sound, so it never talks over them.
 */
object WaterSound {
    private val main = Handler(Looper.getMainLooper())
    private val users = HashSet<Any>()
    private var ctx: Context? = null
    private var stream: MediaPlayer? = null
    private var rain: MediaPlayer? = null
    private var volStream = 0f
    private var volRain = 0f
    private var others = false
    private var watching = false
    private var pond: Pond? = null
    private var ticking = false

    /** [who] shows swimming fish now (or not anymore) */
    fun use(c: Context, who: Any, p: Pond, on: Boolean) {
        ctx = c.applicationContext
        if (on) { users.add(who); pond = p } else users.remove(who)
        check()
    }

    /** the settings changed */
    fun check() {
        if (!ticking && (wanted() || stream != null)) { ticking = true; main.post(tick) }
    }

    private fun wanted() = users.isNotEmpty() && pond?.settings?.sound == true

    private val listener = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) { others = heard(configs) }
    }

    /** does another app make sound? (ours has its own mark) */
    private fun heard(l: List<AudioPlaybackConfiguration>?) = l?.any {
        val a = it.audioAttributes
        (a.usage == AudioAttributes.USAGE_MEDIA || a.usage == AudioAttributes.USAGE_GAME || a.usage == AudioAttributes.USAGE_VOICE_COMMUNICATION || a.usage == AudioAttributes.USAGE_ALARM) &&
            !(a.usage == MARK.usage && a.contentType == MARK.contentType)
    } == true

    private val MARK = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

    private fun player(res: Int): MediaPlayer? = runCatching {
        MediaPlayer.create(ctx, res, MARK, 0)?.apply { isLooping = true; setVolume(0f, 0f) }
    }.getOrNull()

    private val tick = object : Runnable {
        override fun run() {
            val c = ctx
            val p = pond
            if (c == null || p == null) { ticking = false; return }
            val on = wanted()
            if (on && !watching) {
                watching = true
                val am = c.getSystemService(AudioManager::class.java)
                others = heard(runCatching { am.activePlaybackConfigurations }.getOrNull())
                runCatching { am.registerAudioPlaybackCallback(listener, main) }
            }
            val v = if (on && !others) p.settings.soundVol / 10f * 0.8f else 0f
            volStream = glide(volStream, v)
            volRain = glide(volRain, v * p.weather.rain * 1.1f)
            if (v > 0f && stream == null) stream = player(R.raw.pond_stream)
            if (v > 0f && p.weather.rain > 0.03f && rain == null) rain = player(R.raw.pond_rain)
            stream = apply(stream, volStream)
            rain = apply(rain, volRain)
            if (!on && stream == null && rain == null) {
                watching = false
                runCatching { c.getSystemService(AudioManager::class.java).unregisterAudioPlaybackCallback(listener) }
                ticking = false
                return
            }
            // quick steps while the loudness changes, else a look now and then
            main.postDelayed(this, if (volStream != v) 60L else 500L)
        }
    }

    private fun glide(a: Float, b: Float) = if (kotlin.math.abs(a - b) < 0.02f) b else a + (b - a) * 0.12f

    /** silent = let go of the player, so it costs nothing */
    private fun apply(m: MediaPlayer?, vol: Float): MediaPlayer? {
        if (m == null) return null
        if (vol <= 0f) { runCatching { m.release() }; return null }
        runCatching { val q = vol.coerceIn(0f, 1f); m.setVolume(q, q); if (vol > 0f && !m.isPlaying) m.start() }
        return m
    }
}
