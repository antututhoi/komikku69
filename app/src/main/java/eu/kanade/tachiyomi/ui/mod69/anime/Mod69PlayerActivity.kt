package eu.kanade.tachiyomi.ui.mod69.anime

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.animesource.model.ChapterType
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.abs

// KMK -->
/**
 * 69 mod CMP-OT-4 (steps 4a + 4b): built-in anime player (Media3 / ExoPlayer).
 * Sends the source's web headers, lets you pick the quality, and has touch controls:
 * left side up/down = brightness, right side up/down = volume, sideways = seek, double-tap = ±10 s,
 * plus fit/zoom/stretch and a lock. Speed, audio track and subtitles are in the player's ⚙ and CC buttons.
 */
@UnstableApi
class Mod69PlayerActivity : ComponentActivity() {

    /** What to play. Videos can't go through an Intent, so they wait here. */
    data class Session(
        val sourceId: Long,
        val title: String,
        val videos: List<Video>,
        val index: Int,
        // 4c: the anime and its episodes, for resume and auto next
        val anime: SAnime? = null,
        val episode: SEpisode? = null,
        val episodes: List<SEpisode> = emptyList(),
    )

    companion object {
        @Volatile
        var pending: Session? = null

        fun start(context: Context, session: Session) {
            pending = session
            context.startActivity(Intent(context, Mod69PlayerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private var session: Session? = null
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var info: TextView
    private lateinit var topBar: LinearLayout
    private lateinit var lockButton: ImageButton
    private lateinit var fitButton: TextView
    private var index = 0
    private var locked = false
    private var resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
    private val hideInfo = Runnable { info.visibility = View.GONE }
    private val hideLock = Runnable { if (locked) lockButton.visibility = View.GONE }
    private lateinit var titleView: TextView
    private lateinit var skipButton: TextView
    private var skipTo = -1L
    private var lastSaved = 0L
    private var nextJob: Job? = null
    private val ticker = object : Runnable {
        override fun run() {
            onTick()
            playerView.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // a plain video link also works (used for testing: am start with a URL)
        val s = pending ?: savedSession ?: intent?.data?.let { uri ->
            Session(-1L, uri.lastPathSegment ?: uri.toString(), listOf(Video(videoUrl = uri.toString(), videoTitle = "Video")), 0)
        }
        if (s == null) {
            finish()
            return
        }
        savedSession = s
        session = s
        index = savedInstanceState?.getInt("index") ?: s.index
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        buildViews(s)
        hideSystemBars()
        val start = savedInstanceState?.getLong("position") ?: resumePosition(s)
        play(start)
        if (savedInstanceState == null && start > 0) showInfo(stringResource(KMR.strings.mod69_player_resumed, time(start)))
        playerView.post(ticker)
    }

    // ---------- 4c: resume, skip, auto next, picture-in-picture ----------

    private fun resumePosition(s: Session): Long {
        val ep = s.episode ?: return 0L
        val (pos, duration) = Mod69Anime.position(this, s.sourceId, ep.url)
        // start again when it was almost finished
        return if (pos < 5_000 || (duration > 0 && pos > duration - 15_000)) 0L else pos
    }

    private fun savePosition() {
        val s = session ?: return
        val ep = s.episode ?: return
        val p = player ?: return
        if (p.duration <= 0) return
        Mod69Anime.savePosition(this, s.sourceId, ep.url, p.currentPosition, p.duration)
    }

    private fun onTick() {
        val p = player ?: return
        val video = session?.videos?.getOrNull(index)
        val seconds = p.currentPosition / 1000.0
        val stamp = video?.timestamps?.firstOrNull { seconds >= it.start && seconds < it.end - 1 }
        if (stamp != null && !isInPictureInPictureMode) {
            skipTo = (stamp.end * 1000).toLong()
            skipButton.text = when (stamp.type) {
                ChapterType.Opening -> stringResource(KMR.strings.mod69_player_skip_intro)
                ChapterType.Ending -> stringResource(KMR.strings.mod69_player_skip_ending)
                else -> stringResource(KMR.strings.mod69_player_skip_named, stamp.name.ifBlank { "…" })
            }
            skipButton.visibility = View.VISIBLE
        } else {
            skipTo = -1L
            skipButton.visibility = View.GONE
        }
        if (System.currentTimeMillis() - lastSaved > 5_000) {
            lastSaved = System.currentTimeMillis()
            savePosition()
        }
    }

    /** The episode after this one: by episode number when the source gives them, else the list order. */
    private fun nextEpisode(s: Session): SEpisode? {
        val current = s.episode ?: return null
        val list = s.episodes
        val numbered = list.all { it.episode_number > 0 } && list.map { it.episode_number }.toSet().size == list.size
        return if (numbered) {
            list.filter { it.episode_number > current.episode_number }.minByOrNull { it.episode_number }
        } else {
            // sources usually list the newest first
            list.indexOfFirst { it.url == current.url }.takeIf { it > 0 }?.let { list[it - 1] }
        }
    }

    private fun playNext() {
        val s = session ?: return
        val next = nextEpisode(s) ?: return
        val source = Mod69Anime.source(s.sourceId) ?: return
        val anime = s.anime ?: return
        nextJob?.cancel()
        showInfo(stringResource(KMR.strings.mod69_player_next, next.name), keep = true)
        nextJob = lifecycleScope.launch {
            val videos = runCatching { Mod69Anime.videos(source, next) }.getOrDefault(emptyList())
            if (videos.isEmpty()) {
                showInfo(stringResource(KMR.strings.mod69_anime_no_video))
                return@launch
            }
            // keep the same quality when the next episode has it
            val oldTitle = s.videos.getOrNull(index)?.videoTitle
            val newIndex = videos.indexOfFirst { it.videoTitle == oldTitle }.takeIf { it >= 0 } ?: 0
            savePosition()
            Mod69Anime.addHistory(this@Mod69PlayerActivity, s.sourceId, anime, next)
            Mod69Anime.setWatched(this@Mod69PlayerActivity, s.sourceId, next.url, true)
            val newSession = s.copy(title = "${anime.title} - ${next.name}", videos = videos, index = newIndex, episode = next)
            session = newSession
            savedSession = newSession
            index = newIndex
            titleView.text = newSession.title
            play(resumePosition(newSession))
            info.postDelayed(hideInfo, 900)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        enterPip()
    }

    private fun enterPip() {
        val p = player ?: return
        if (!p.isPlaying || android.os.Build.VERSION.SDK_INT < 26) return
        if (!packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val size = p.videoSize
        val ratio = if (size.width > 0 && size.height > 0) {
            android.util.Rational(size.width, size.height).let {
                // Android only allows ratios between 1:2.39 and 2.39:1
                val r = it.toFloat()
                when {
                    r > 2.39f -> android.util.Rational(239, 100)
                    r < 1 / 2.39f -> android.util.Rational(100, 239)
                    else -> it
                }
            }
        } else {
            android.util.Rational(16, 9)
        }
        runCatching {
            enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().setAspectRatio(ratio).build())
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) {
            playerView.hideController()
            playerView.useController = false
            topBar.visibility = View.GONE
            skipButton.visibility = View.GONE
            info.visibility = View.GONE
        } else {
            playerView.useController = !locked
        }
    }

    override fun onStop() {
        super.onStop()
        savePosition()
        player?.pause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("index", index)
        outState.putLong("position", player?.currentPosition ?: 0L)
    }

    override fun onPause() {
        super.onPause()
        savePosition()
        // keep playing in the small picture-in-picture window
        if (!isInPictureInPictureMode) player?.pause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onDestroy() {
        if (::playerView.isInitialized) playerView.removeCallbacks(ticker)
        savePosition()
        player?.release()
        player = null
        if (isFinishing) {
            pending = null
            savedSession = null
        }
        super.onDestroy()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun iconButton(icon: Int, label: String, onClick: () -> Unit) = ImageButton(this).apply {
        setImageResource(icon)
        setColorFilter(Color.WHITE)
        background = null
        contentDescription = label
        setPadding(dp(12), dp(12), dp(12), dp(12))
        setOnClickListener { onClick() }
    }

    private fun textButton(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 14f
        setPadding(dp(12), dp(12), dp(12), dp(12))
        setOnClickListener { onClick() }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildViews(s: Session) {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        playerView = PlayerView(this).apply {
            setShowSubtitleButton(true)
            setShowNextButton(false)
            setShowPreviousButton(false)
            controllerAutoShow = true
            setControllerVisibilityListener(
                PlayerView.ControllerVisibilityListener { visibility ->
                    if (!locked) topBar.visibility = visibility
                },
            )
        }
        root.addView(playerView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0x66000000)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            titleView = TextView(this@Mod69PlayerActivity)
            addView(
                titleView.apply {
                    text = s.title
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(dp(8), 0, dp(8), 0)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(
                textButton("+85 s") {
                    player?.let { it.seekTo(it.currentPosition + 85_000) }
                    showInfo("+85 s")
                },
            )
            if (s.episode != null && nextEpisode(s) != null) {
                addView(textButton(stringResource(KMR.strings.mod69_player_next_button)) { playNext() })
            }
            if (s.videos.size > 1) {
                addView(textButton(stringResource(KMR.strings.mod69_player_quality)) { pickQuality() })
            }
            fitButton = textButton(stringResource(KMR.strings.mod69_player_fit)) { cycleResize() }
            addView(fitButton)
            addView(iconButton(R.drawable.ic_mod69_lock_24dp, stringResource(KMR.strings.mod69_player_lock)) { setLocked(true) })
        }
        root.addView(
            topBar,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP),
        )

        lockButton = iconButton(R.drawable.ic_mod69_lock_24dp, stringResource(KMR.strings.mod69_player_unlock)) { setLocked(false) }.apply {
            visibility = View.GONE
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x88000000.toInt())
            }
        }
        root.addView(
            lockButton,
            FrameLayout.LayoutParams(dp(56), dp(56), Gravity.START or Gravity.CENTER_VERTICAL).apply { marginStart = dp(24) },
        )

        info = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 20f
            visibility = View.GONE
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(0x99000000.toInt())
            }
        }
        root.addView(info, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        skipButton = textButton("") {
            if (skipTo > 0) player?.seekTo(skipTo)
        }.apply {
            visibility = View.GONE
            textSize = 16f
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(0xCC000000.toInt())
                setStroke(dp(1), Color.WHITE)
            }
        }
        root.addView(
            skipButton,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END)
                .apply { setMargins(0, 0, dp(32), dp(96)) },
        )

        setContentView(root)
        setupGestures()
    }

    private fun showInfo(text: String, keep: Boolean = false) {
        info.text = text
        info.visibility = View.VISIBLE
        info.removeCallbacks(hideInfo)
        if (!keep) info.postDelayed(hideInfo, 900)
    }

    private fun setLocked(value: Boolean) {
        locked = value
        playerView.useController = !value
        if (value) {
            playerView.hideController()
            topBar.visibility = View.GONE
            lockButton.visibility = View.VISIBLE
            lockButton.removeCallbacks(hideLock)
            lockButton.postDelayed(hideLock, 2000)
            showInfo(stringResource(KMR.strings.mod69_player_locked))
        } else {
            lockButton.visibility = View.GONE
            playerView.showController()
        }
    }

    private fun cycleResize() {
        resizeMode = when (resizeMode) {
            AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        playerView.resizeMode = resizeMode
        val name = stringResource(
            when (resizeMode) {
                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> KMR.strings.mod69_player_zoom
                AspectRatioFrameLayout.RESIZE_MODE_FILL -> KMR.strings.mod69_player_stretch
                else -> KMR.strings.mod69_player_fit
            },
        )
        fitButton.text = name
        showInfo(name)
    }

    private fun pickQuality() {
        val s = session ?: return
        val names = s.videos.mapIndexed { i, v -> (if (i == index) "✓ " else "") + v.videoTitle.ifBlank { "Video ${i + 1}" } }
        AlertDialog.Builder(this)
            .setTitle(stringResource(KMR.strings.mod69_player_quality))
            .setItems(names.toTypedArray()) { _, which ->
                if (which != index) {
                    val pos = player?.currentPosition ?: 0L
                    index = which
                    play(pos)
                }
            }
            .show()
    }

    // ---------- touch controls ----------

    private enum class Drag { NONE, SEEK, BRIGHTNESS, VOLUME }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupGestures() {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVolume = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        var drag = Drag.NONE
        var startX = 0f
        var startY = 0f
        var startValue = 0f
        var seekTarget = -1L

        val detector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean {
                    drag = Drag.NONE
                    seekTarget = -1L
                    startX = e.x
                    startY = e.y
                    return true
                }

                override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                    if (locked) {
                        lockButton.visibility = View.VISIBLE
                        lockButton.removeCallbacks(hideLock)
                        lockButton.postDelayed(hideLock, 2000)
                    } else if (playerView.isControllerFullyVisible) {
                        playerView.hideController()
                    } else {
                        playerView.showController()
                    }
                    return true
                }

                override fun onDoubleTap(e: MotionEvent): Boolean {
                    if (locked) return true
                    val p = player ?: return true
                    val forward = e.x > playerView.width / 2f
                    val duration = p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                    val target = (p.currentPosition + if (forward) 10_000 else -10_000).coerceIn(0, duration)
                    p.seekTo(target)
                    showInfo(if (forward) "+10 s" else "−10 s")
                    return true
                }

                override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
                    if (locked) return true
                    val p = player ?: return true
                    val dx = e2.x - startX
                    val dy = e2.y - startY
                    if (drag == Drag.NONE) {
                        if (abs(dx) < dp(16) && abs(dy) < dp(16)) return true
                        drag = when {
                            abs(dx) > abs(dy) -> Drag.SEEK
                            startX < playerView.width / 2f -> Drag.BRIGHTNESS
                            else -> Drag.VOLUME
                        }
                        startValue = when (drag) {
                            Drag.BRIGHTNESS -> window.attributes.screenBrightness.takeIf { it >= 0f } ?: 0.5f
                            Drag.VOLUME -> audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                            else -> p.currentPosition.toFloat()
                        }
                    }
                    when (drag) {
                        Drag.SEEK -> {
                            // one screen width = 90 seconds
                            val delta = (dx / playerView.width * 90_000).toLong()
                            val duration = p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                            seekTarget = (startValue.toLong() + delta).coerceIn(0, duration)
                            val sign = if (delta >= 0) "+" else "−"
                            showInfo("$sign${abs(delta) / 1000} s  (${time(seekTarget)})", keep = true)
                        }
                        Drag.BRIGHTNESS -> {
                            val value = (startValue - dy / playerView.height).coerceIn(0.01f, 1f)
                            window.attributes = window.attributes.apply { screenBrightness = value }
                            showInfo("☀ ${(value * 100).toInt()}%", keep = true)
                        }
                        Drag.VOLUME -> {
                            val value = (startValue - dy / playerView.height * maxVolume * 1.5f).coerceIn(0f, maxVolume.toFloat())
                            val before = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                            audio.setStreamVolume(AudioManager.STREAM_MUSIC, value.toInt(), 0)
                            // Android's safe headphone volume refuses big jumps up: step up and let it ask
                            if (value.toInt() > before && audio.getStreamVolume(AudioManager.STREAM_MUSIC) <= before) {
                                audio.adjustStreamVolume(
                                    AudioManager.STREAM_MUSIC,
                                    AudioManager.ADJUST_RAISE,
                                    AudioManager.FLAG_SHOW_UI,
                                )
                            }
                            showInfo("🔊 ${(value / maxVolume * 100).toInt()}%", keep = true)
                        }
                        Drag.NONE -> Unit
                    }
                    return true
                }
            },
        )

        playerView.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                if (drag == Drag.SEEK && seekTarget >= 0) player?.seekTo(seekTarget)
                if (drag != Drag.NONE) info.postDelayed(hideInfo, 600)
                drag = Drag.NONE
            }
            true
        }
    }

    private fun time(ms: Long): String {
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val sec = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }

    // ---------- playback ----------

    private fun mimeOf(url: String): String? {
        val path = Uri.parse(url).path.orEmpty().lowercase()
        return when {
            path.endsWith(".m3u8") || url.contains(".m3u8") -> MimeTypes.APPLICATION_M3U8
            path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            else -> null
        }
    }

    private fun subtitleMime(url: String): String {
        val path = Uri.parse(url).path.orEmpty().lowercase()
        return when {
            path.endsWith(".srt") -> MimeTypes.APPLICATION_SUBRIP
            path.endsWith(".ass") || path.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            path.endsWith(".ttml") || path.endsWith(".xml") -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.TEXT_VTT
        }
    }

    private fun play(position: Long) {
        val s = session ?: return
        val video = s.videos.getOrNull(index) ?: return
        val source = Mod69Anime.source(s.sourceId) as? AnimeHttpSource
        val client: OkHttpClient = source?.client ?: Injekt.get<NetworkHelper>().client
        val headers = (video.headers ?: source?.headers)?.let { h -> h.names().associateWith { h[it].orEmpty() } }.orEmpty()
        val dataSource = OkHttpDataSource.Factory(client).setDefaultRequestProperties(headers)
        val factory = DefaultMediaSourceFactory(this).setDataSourceFactory(dataSource)

        val item = MediaItem.Builder()
            .setUri(video.videoUrl)
            .apply { mimeOf(video.videoUrl)?.let { setMimeType(it) } }
            .setSubtitleConfigurations(
                video.subtitleTracks.map { track ->
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(track.url))
                        .setMimeType(subtitleMime(track.url))
                        .setLanguage(track.lang)
                        .setLabel(track.lang)
                        .build()
                },
            )
            .build()
        var media: MediaSource = factory.createMediaSource(item)
        if (video.audioTracks.isNotEmpty()) {
            val audios = video.audioTracks.map { track ->
                factory.createMediaSource(
                    MediaItem.Builder().setUri(track.url).apply { mimeOf(track.url)?.let { setMimeType(it) } }.build(),
                )
            }
            media = MergingMediaSource(true, media, *audios.toTypedArray())
        }

        val p = player ?: ExoPlayer.Builder(this)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
            .also { created ->
                player = created
                playerView.player = created
                created.addListener(
                    object : Player.Listener {
                        override fun onPlaybackStateChanged(state: Int) {
                            if (state == Player.STATE_ENDED) {
                                val s = session ?: return
                                s.episode?.let { Mod69Anime.savePosition(this@Mod69PlayerActivity, s.sourceId, it.url, 0L, 0L) }
                                // auto next episode
                                if (Mod69Anime.autoNext(this@Mod69PlayerActivity) && nextEpisode(s) != null) playNext()
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            Toast.makeText(
                                this@Mod69PlayerActivity,
                                stringResource(KMR.strings.mod69_player_error, error.errorCodeName),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                )
            }
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setPreferredTextLanguage(null)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
        p.setMediaSource(media, position)
        p.prepare()
        p.playWhenReady = true
    }
}

/** Survives the activity being re-made (screen turned), while [Mod69PlayerActivity.pending] is cleared on close. */
@Volatile
private var savedSession: Mod69PlayerActivity.Session? = null
// KMK <--
