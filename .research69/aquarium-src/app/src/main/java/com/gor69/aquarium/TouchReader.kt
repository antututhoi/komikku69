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
import java.io.DataInputStream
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

    // touch screen info (found once)
    private var device: String? = null
    private var minX = 0; private var maxX = 1; private var minY = 0; private var maxY = 1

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
            if (device == null && !findDevice()) { state = "touch screen not found"; running = false; return }
            val p = newProcess(arrayOf("cat", device!!)) ?: run { state = "Shizuku could not start the reader"; running = false; return }
            proc = p
            state = "listening to $deviceName"
            read(p.inputStream)
            state = "reader stopped"
        } catch (t: Throwable) {
            state = "error: ${t.javaClass.simpleName} ${t.message ?: ""}".take(80)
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

    /** `getevent -p` lists the input devices; the touch screen is the one with multi-touch X and Y */
    private fun findDevice(): Boolean {
        val p = newProcess(arrayOf("getevent", "-p")) ?: return false
        val text = p.inputStream.bufferedReader().readText()
        runCatching { p.waitFor() }
        var cur: String? = null
        var name = ""
        var curName = ""
        var hasX = false
        var hasY = false
        var x0 = 0; var x1 = 0; var y0 = 0; var y1 = 0
        val range = Regex("min (-?\\d+), max (-?\\d+)")
        for (line in text.lines()) {
            if (line.startsWith("add device")) {
                if (cur != null && hasX && hasY) break
                cur = line.substringAfter(": ").trim()
                curName = ""
                hasX = false; hasY = false
                continue
            }
            if (line.trim().startsWith("name:")) { curName = line.substringAfter("\"").substringBefore("\""); name = curName }
            // ABS_MT_POSITION_X = 0035, ABS_MT_POSITION_Y = 0036
            val t = line.trim()
            if (t.contains("0035  :") || t.startsWith("0035 ") || t.contains(" 0035 ")) {
                range.find(t)?.let { hasX = true; x0 = it.groupValues[1].toInt(); x1 = it.groupValues[2].toInt() }
            }
            if (t.contains("0036  :") || t.startsWith("0036 ") || t.contains(" 0036 ")) {
                range.find(t)?.let { hasY = true; y0 = it.groupValues[1].toInt(); y1 = it.groupValues[2].toInt() }
            }
        }
        if (cur == null || !hasX || !hasY || x1 <= x0 || y1 <= y0) return false
        device = cur
        deviceName = curName.ifEmpty { cur }
        minX = x0; maxX = x1; minY = y0; maxY = y1
        return true
    }

    /** raw input events: time (16 bytes on 64-bit), type, code, value */
    private fun read(input: InputStream) {
        val inp = DataInputStream(input.buffered(4096))
        val timeBytes = if (Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()) 16 else 8
        val buf = ByteArray(timeBytes + 8)
        var slot = 0
        var rawX = -1
        var rawY = -1
        var down = false
        var wasDown = false
        var lastMove = 0L
        while (running) {
            inp.readFully(buf)
            val o = timeBytes
            val type = (buf[o].toInt() and 0xFF) or ((buf[o + 1].toInt() and 0xFF) shl 8)
            val code = (buf[o + 2].toInt() and 0xFF) or ((buf[o + 3].toInt() and 0xFF) shl 8)
            val value = (buf[o + 4].toInt() and 0xFF) or ((buf[o + 5].toInt() and 0xFF) shl 8) or
                ((buf[o + 6].toInt() and 0xFF) shl 16) or ((buf[o + 7].toInt() and 0xFF) shl 24)
            events++
            when (type) {
                EV_ABS -> when (code) {
                    ABS_MT_SLOT -> slot = value
                    ABS_MT_TRACKING_ID -> if (slot == 0) down = value != -1
                    ABS_MT_POSITION_X -> if (slot == 0) rawX = value
                    ABS_MT_POSITION_Y -> if (slot == 0) rawY = value
                }
                EV_KEY -> if (code == BTN_TOUCH) down = value != 0
                EV_SYN -> if (code == SYN_REPORT && rawX >= 0 && rawY >= 0) {
                    val now = SystemClock.uptimeMillis()
                    val action = when {
                        down && !wasDown -> MotionEvent.ACTION_DOWN
                        !down && wasDown -> MotionEvent.ACTION_UP
                        down && now - lastMove > 33 -> MotionEvent.ACTION_MOVE
                        else -> -1
                    }
                    wasDown = down
                    if (action >= 0) {
                        if (action == MotionEvent.ACTION_DOWN) touches++
                        lastMove = now
                        val fx = (rawX - minX).toFloat() / (maxX - minX)
                        val fy = (rawY - minY).toFloat() / (maxY - minY)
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

    private var deviceName = ""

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
