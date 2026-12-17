package com.gor69.aquarium

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.Surface
import android.view.WindowManager
import rikka.shizuku.Shizuku
import java.io.InputStream

/**
 * Reads where the finger is on the whole screen through Shizuku, without blocking any app:
 * the touch still goes to the app below, we only listen to the touch screen (like `getevent`).
 *
 * It runs one tiny "cat" of the touch screen device as the shell user and reads its raw events.
 * It stops when the screen is off. Nothing is read while nobody touches the screen.
 */
class TouchReader(private val ctx: Context, private val onTouch: (action: Int, x: Float, y: Float) -> Unit) {

    private val main = Handler(Looper.getMainLooper())
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    @Volatile private var proc: Process? = null
    @Volatile private var running = false
    private var thread: Thread? = null

    /** one touch screen: its path, name and X/Y ranges (some phones have more than one) */
    private class Dev(val path: String, val name: String, val minX: Int, val maxX: Int, val minY: Int, val maxY: Int) {
        var slot = 0; var rawX = -1; var rawY = -1; var down = false; var wasDown = false; var lastMove = 0L
    }
    private var devs: Map<String, Dev> = emptyMap()

    val isRunning get() = running

    fun start() {
        if (running) return
        if (!ready()) { state = "waiting for Shizuku"; return }
        running = true
        thread = Thread({ loop() }, "69-touch").apply { isDaemon = true; start() }
    }

    fun stop() {
        if (running) state = "off"
        running = false
        runCatching { proc?.destroy() }
        proc = null
        thread?.interrupt()
        thread = null
    }

    private fun loop() {
        try {
            state = "looking for the touch screen"
            if (devs.isEmpty() && !findDevices()) { state = "touch screen not found"; running = false; return }
            // `getevent` (no options) prints every event of every device as text: "/dev/input/event3: 0003 0035 00000abc"
            val p = newProcess(arrayOf("getevent")) ?: run { state = "Shizuku could not start the reader"; running = false; return }
            proc = p
            state = if (devs.size == 1) "listening to ${devs.values.first().name}" else "listening to ${devs.size} touch screens"
            read(p.inputStream)
            state = "reader stopped"
        } catch (t: Throwable) {
            if (running) state = "error: ${t.javaClass.simpleName} ${t.message ?: ""}".take(80)
        } finally {
            runCatching { proc?.destroy() }
            proc = null
            if (running) {
                // the reader stopped by itself (Shizuku restarted?): try again a bit later
                running = false
                main.postDelayed({ start() }, 3000)
            }
        }
    }

    /** `getevent -p` lists the input devices; touch screens are the ones with multi-touch X and Y */
    private fun findDevices(): Boolean {
        val p = newProcess(arrayOf("getevent", "-p")) ?: return false
        val text = p.inputStream.bufferedReader().readText()
        runCatching { p.waitFor() }
        val found = LinkedHashMap<String, Dev>()
        var cur: String? = null
        var curName = ""
        var x: IntArray? = null
        var y: IntArray? = null
        val range = Regex("min (-?\\d+), max (-?\\d+)")
        fun close() {
            val c = cur; val xx = x; val yy = y
            if (c != null && xx != null && yy != null && xx[1] > xx[0] && yy[1] > yy[0]) found[c] = Dev(c, curName.ifEmpty { c }, xx[0], xx[1], yy[0], yy[1])
        }
        for (line in text.lines()) {
            val t = line.trim()
            if (t.startsWith("add device")) {
                close()
                cur = t.substringAfter(": ").trim(); curName = ""; x = null; y = null
                continue
            }
            if (t.startsWith("name:")) curName = t.substringAfter("\"").substringBefore("\"")
            // ABS_MT_POSITION_X = 0035, ABS_MT_POSITION_Y = 0036
            if (Regex("(^|\\s)0035\\s+:").containsMatchIn(t)) range.find(t)?.let { x = intArrayOf(it.groupValues[1].toInt(), it.groupValues[2].toInt()) }
            if (Regex("(^|\\s)0036\\s+:").containsMatchIn(t)) range.find(t)?.let { y = intArrayOf(it.groupValues[1].toInt(), it.groupValues[2].toInt()) }
        }
        close()
        devs = found
        return found.isNotEmpty()
    }

    /** text events from `getevent`: "/dev/input/eventN: type code value" in hex */
    private fun read(input: InputStream) {
        val r = input.bufferedReader()
        while (running) {
            val line = r.readLine() ?: break
            val colon = line.indexOf(": ")
            if (colon < 0) continue
            val d = devs[line.substring(0, colon)] ?: continue
            val parts = line.substring(colon + 2).trim().split(' ').filter { it.isNotEmpty() }
            if (parts.size < 3) continue
            val type = parts[0].toIntOrNull(16) ?: continue
            val code = parts[1].toIntOrNull(16) ?: continue
            val value = parts[2].toLongOrNull(16)?.toInt() ?: continue
            events++
            when (type) {
                EV_ABS -> when (code) {
                    ABS_MT_SLOT -> d.slot = value
                    ABS_MT_TRACKING_ID -> if (d.slot == 0) d.down = value != -1
                    ABS_MT_POSITION_X -> if (d.slot == 0) d.rawX = value
                    ABS_MT_POSITION_Y -> if (d.slot == 0) d.rawY = value
                }
                EV_KEY -> if (code == BTN_TOUCH) d.down = value != 0
                EV_SYN -> if (code == SYN_REPORT && d.rawX >= 0 && d.rawY >= 0) {
                    val now = SystemClock.uptimeMillis()
                    val action = when {
                        d.down && !d.wasDown -> MotionEvent.ACTION_DOWN
                        !d.down && d.wasDown -> MotionEvent.ACTION_UP
                        d.down && now - d.lastMove > 33 -> MotionEvent.ACTION_MOVE
                        else -> -1
                    }
                    d.wasDown = d.down
                    if (action >= 0) {
                        if (action == MotionEvent.ACTION_DOWN) touches++
                        d.lastMove = now
                        val fx = (d.rawX - d.minX).toFloat() / (d.maxX - d.minX)
                        val fy = (d.rawY - d.minY).toFloat() / (d.maxY - d.minY)
                        main.post { deliver(action, fx, fy) }
                    }
                }
            }
        }
    }

    /** turn the 0..1 touch screen spot into a screen spot (the touch screen doesn't turn with the screen) */
    @Suppress("DEPRECATION")
    private fun deliver(action: Int, fx: Float, fy: Float) {
        if (!running) return
        val (w, h) = if (Build.VERSION.SDK_INT >= 30) wm.maximumWindowMetrics.bounds.let { it.width() to it.height() }
        else android.util.DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }.let { it.widthPixels to it.heightPixels }
        val rot = wm.defaultDisplay.rotation
        val (x, y) = when (rot) {
            Surface.ROTATION_90 -> fy * w to (1f - fx) * h
            Surface.ROTATION_180 -> (1f - fx) * w to (1f - fy) * h
            Surface.ROTATION_270 -> (1f - fy) * w to fx * h
            else -> fx * w to fy * h
        }
        onTouch(action, x, y)
    }

    private fun newProcess(cmd: Array<String>): Process? = runCatching {
        val m = Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
        m.isAccessible = true
        m.invoke(null, cmd, null, null) as Process
    }.getOrNull()

    companion object {
        /** for the settings screen: what the reader is doing, and what it saw */
        @Volatile var state = "off"
            set(v) {
                if (field != v) {
                    synchronized(steps) {
                        steps.addLast(java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date()) + " " + v)
                        while (steps.size > 3) steps.removeFirst()
                    }
                }
                field = v
            }
        /** the last 3 things the reader did, with times */
        val steps = ArrayDeque<String>()
        fun lastSteps(): String = synchronized(steps) { steps.joinToString("\n") }
        @Volatile var events = 0L
        @Volatile var touches = 0
        private const val EV_SYN = 0
        private const val EV_KEY = 1
        private const val EV_ABS = 3
        private const val SYN_REPORT = 0
        private const val BTN_TOUCH = 0x14a
        private const val ABS_MT_SLOT = 0x2f
        private const val ABS_MT_POSITION_X = 0x35
        private const val ABS_MT_POSITION_Y = 0x36
        private const val ABS_MT_TRACKING_ID = 0x39

        /** Shizuku is running and we may use it */
        fun ready(): Boolean = runCatching {
            Shizuku.pingBinder() && !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        /** text for the settings screen */
        fun status(): String = runCatching {
            when {
                !Shizuku.pingBinder() -> "Shizuku is not running"
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> "Needs permission · tap to allow"
                else -> "Working"
            }
        }.getOrDefault("Shizuku is not installed")
    }
}
