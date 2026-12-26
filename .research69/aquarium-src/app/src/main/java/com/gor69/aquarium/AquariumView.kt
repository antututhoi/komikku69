package com.gor69.aquarium

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import kotlin.math.hypot
import kotlin.math.max

/**
 * Draws the pond. Light on battery:
 * - wakes up only at the chosen frame rate (a timer, not every screen refresh) and tells
 *   Android 15+ that it only needs that rate
 * - stops completely while paused (screen off, battery saver)
 * - shadow blur runs on the GPU at a quarter of the size
 * - pixel styles draw a small picture and scale it up
 *
 * The pond lives in "upright phone" coordinates. When the phone turns sideways the picture stays
 * where it was ([world] turns it), only the shadow direction follows the screen.
 *
 * [preview] = the tank inside the app: a small copy of the screen; touch the fish, tap to feed.
 * It shows the very same pond as the overlay ([SharedPond]): same fish, same places.
 */
class AquariumView(context: Context, private val preview: Boolean = false, shared: Boolean = preview) : View(context) {

    val pond = if (shared) SharedPond.pond(context) else Pond(context)
    /** the side view (tank), made when first needed */
    val tank by lazy { if (shared) SharedPond.tank(context) else Tank(pond) }
    /** preview: how small the picture is (1 = the real size) */
    private var zoom = 1f
    private var fishNode: Any? = null
    private var fishFxKey = ""
    /** cuts away what is under an object, so a see-through object never shows other objects through it */
    private val punch = Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT) }
    /** makes everything black (for shadows of things that have their own colors) */
    private val blackLayer = Paint().apply {
        colorFilter = android.graphics.ColorMatrixColorFilter(floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
    }
    private val sv = FloatArray(2)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.BLACK }
    private val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x66FFFFFF
        strokeWidth = resources.displayMetrics.density
        pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
    }
    private val pixelPaint = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val shadowNodes = arrayOfNulls<Any>(2)
    private val shadowBlurSet = floatArrayOf(-1f, -1f)
    private var pixelBmp: Bitmap? = null
    private var pixelCanvas: Canvas? = null
    private val dst = Rect()
    /** pond -> the small pixel picture, and what bends it where ripples pass */
    private val toDots = Matrix()
    private val refract = Refract()

    private var running = false
    private var lastStep = 0L

    /** last time a frame was worked on (for the "frozen?" check) */
    @Volatile
    var lastFrameUptime = 0L
        private set
    val isRunning get() = running

    var settings: AquaSettings
        get() = pond.settings
        set(value) {
            // while the overlay is there, it decides (it also knows about the low battery look)
            if (!preview || SharedPond.overlay == null) pond.setSettings(value)
            if (Build.VERSION.SDK_INT >= 35) runCatching { requestedFrameRate = value.fps.toFloat() }
            updateBounds()
            invalidate()
        }

    /** Always On Display: dimmer, fewer frames, and a slow drift so nothing burns into the screen */
    private var ambient = false
    fun setAmbient(on: Boolean, dim: Float) {
        if (on == ambient && (!on || alpha == dim)) return
        ambient = on
        alpha = if (on) dim else 1f
        if (!on) { translationX = 0f; translationY = 0f }
        if (running) WaterSound.use(context, this, pond, !on)
    }
    /** the last time you touched the phone (or the screen came on) */
    private var lastTouch = SystemClock.uptimeMillis()

    /** you touched the phone somewhere: full speed again */
    fun wake() { lastTouch = SystemClock.uptimeMillis() }

    /** smart speed: nobody touched the phone for a while and no fish is doing something fast */
    private val calm get() = !preview && pond.settings.smartFps &&
        SystemClock.uptimeMillis() - lastTouch > CALM_AFTER && !pond.busy()
    private val fps: Int
        get() {
            // the preview shows the overlay's own pond: no more frames than it makes
            if (preview) SharedPond.running?.let { return it.fps }
            val f = pond.settings.fps
            return if (ambient) minOf(10, f) else if (calm) minOf(f, max(10, f * 6 / 10)) else f
        }
    private var driftT = 0f

    /** the wallpaper and the screen saver: the pond is the whole picture */
    var scene = false

    /** one step of the world (also used by the wallpaper and the screen saver) */
    fun step(dt: Float) {
        if (pond.settings.side) { pond.life.tank = tank; tank.update(dt); pond.schools.update(dt) } else pond.update(dt)
        pond.tickLife(dt)
        if (ambient) {
            driftT += dt
            val d = resources.displayMetrics.density * 4f
            translationX = kotlin.math.sin(driftT / 47f) * d
            translationY = kotlin.math.cos(driftT / 61f) * d
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val now = SystemClock.uptimeMillis()
            val dt = if (lastStep == 0L) 1f / fps else ((now - lastStep) / 1000f).coerceIn(0.001f, 0.12f)
            lastStep = now
            lastFrameUptime = now
            if (width > 0) {
                // one pond, one clock: the preview only moves it while the overlay doesn't
                if (!preview || SharedPond.running == null) step(dt)
                invalidate()
            }
            postDelayed(this, (1000L / fps).coerceAtLeast(8L))
        }
    }

    // ---------------------------------------------------------------- where the pond is

    /** upright phone -> this view */
    private val world = Matrix()
    private val inverse = Matrix()
    private val pt = FloatArray(2)
    private var winX = 0
    private var winY = 0
    /** overlay: the area in upright phone pixels and the frame thickness */
    private val area = FloatArray(4)
    private var ringPx = 0f
    private var areaSet = false
    private var natW0 = 1
    private var natH0 = 1
    /** preview: how big the real screen is, held upright (the preview is a small copy of it) */
    var screenW = 1
    var screenH = 1

    /**
     * Overlay: where the pond is. [rotation] = the screen's turn now, [natW] x [natH] = the upright
     * screen, (x, y) = this window on the screen now. The area (l, t, r, b) is in upright pixels.
     */
    fun place(rotation: Int, natW: Int, natH: Int, x: Int, y: Int, l: Float, t: Float, r: Float, b: Float, ring: Float) {
        world.reset()
        when (rotation) {
            Surface.ROTATION_90 -> world.setValues(floatArrayOf(0f, 1f, 0f, -1f, 0f, natW.toFloat(), 0f, 0f, 1f))
            Surface.ROTATION_180 -> world.setValues(floatArrayOf(-1f, 0f, natW.toFloat(), 0f, -1f, natH.toFloat(), 0f, 0f, 1f))
            Surface.ROTATION_270 -> world.setValues(floatArrayOf(0f, -1f, natH.toFloat(), 1f, 0f, 0f, 0f, 0f, 1f))
        }
        world.postTranslate(-x.toFloat(), -y.toFloat())
        world.invert(inverse)
        winX = x; winY = y
        pond.shadowTurn = when (rotation) {
            Surface.ROTATION_90 -> (Math.PI / 2).toFloat()
            Surface.ROTATION_180 -> Math.PI.toFloat()
            Surface.ROTATION_270 -> (-Math.PI / 2).toFloat()
            else -> 0f
        }
        natW0 = natW; natH0 = natH
        area[0] = l; area[1] = t; area[2] = r; area[3] = b
        ringPx = ring
        areaSet = true
        updateBounds()
        invalidate()
    }

    fun updateBounds() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f) return
        val s = pond.settings
        val d = resources.displayMetrics.density
        if (preview) {
            // the pond has the size of the real screen, here it is only drawn smaller
            val o = SharedPond.overlay
            val sw = (if (o != null && o.areaSet) o.natW0 else screenW).toFloat()
            val sh = (if (o != null && o.areaSet) o.natH0 else screenH).toFloat()
            zoom = minOf(w / sw, h / sh).coerceIn(0.05f, 2f)
            world.reset()
            world.setScale(zoom, zoom)
            if (o != null) return
            pond.shadowTurn = 0f
            pond.slack = OverlayController.margin(d, s)
            if (s.frame) pond.setBounds(0f, 0f, sw, sh, s.edgeThick / 100f * minOf(sw, sh))
            else if (s.fullArea) pond.setBounds(0f, 0f, sw, sh)
            else pond.setBounds(sw * s.areaLeft, sh * s.areaTop, max(sw * (1f - s.areaRight), sw * s.areaLeft + 48f), max(sh * (1f - s.areaBottom), sh * s.areaTop + 48f))
        } else if (areaSet) {
            pond.slack = OverlayController.margin(d, s)
            pond.setBounds(area[0], area[1], area[2], area[3], ringPx)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateBounds()
    }

    fun start() {
        if (running) return
        running = true
        lastStep = 0L
        lastFrameUptime = SystemClock.uptimeMillis()
        wake()
        removeCallbacks(tick)
        post(tick)
        WaterSound.use(context, this, pond, !ambient)
    }

    fun stop() {
        running = false
        removeCallbacks(tick)
        WaterSound.use(context, this, pond, false)
    }

    /** Restart the frame loop (used when frames stopped coming). */
    fun kick() {
        stop()
        start()
        invalidate()
    }

    // ---------------------------------------------------------------- drawing

    /** paused in a full-screen app: draw nothing */
    var blank = false

    override fun onDraw(canvas: Canvas) {
        if (blank) return
        if (pond.fish.isEmpty()) return
        val s = pond.settings
        val px = s.pixel
        // pixel filter: a smooth picture made blocky; real pixels: flat solid shapes made for dots
        pond.pixel = px > 1
        pond.art = px > 1 && s.pixelMode == 1
        pond.artPx = if (px > 1) px.toFloat() else 1f
        if (s.side) { tank.prepare(); SideArt.pond_night = pond.night } else pond.prepare()
        if (preview) updateBounds()
        if (px > 1) {
            // (the preview has as many blocks as the real screen, only smaller ones)
            val block = px * zoom
            val bw = max(1, (width / block).toInt())
            val bh = max(1, (height / block).toInt())
            var bmp = pixelBmp
            if (bmp == null || bmp.width != bw || bmp.height != bh) {
                bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                pixelBmp = bmp
                pixelCanvas = Canvas(bmp)
            }
            bmp.eraseColor(Color.TRANSPARENT)
            val c = pixelCanvas!!
            c.save()
            c.scale(1f / block, 1f / block)
            toDots.set(world)
            toDots.postScale(1f / block, 1f / block)
            drawWorld(c, false)
            c.restore()
            dst.set(0, 0, (bw * block).toInt(), (bh * block).toInt())
            // the time of day colors the finished picture
            pixelPaint.colorFilter = pond.life.dayTint()?.colorFilter
            canvas.drawBitmap(bmp, null, dst, pixelPaint)
        } else {
            pixelBmp = null
            pixelCanvas = null
            drawScene(canvas, canvas.isHardwareAccelerated)
        }
        if (preview && !s.fullArea && !s.side) {
            val z = zoom
            canvas.drawRect(pond.left * z, pond.top * z, pond.right * z, pond.bottom * z, areaPaint)
            if (pond.isRing) canvas.drawRect(pond.holeL * z, pond.holeT * z, pond.holeR * z, pond.holeB * z, areaPaint)
        }
    }

    private inline fun inWorld(c: Canvas, block: (Canvas) -> Unit) {
        c.save()
        c.concat(world)
        block(c)
        c.restore()
    }

    /**
     * Order, bottom to top: pond floor, fish shadows, fish, plant shadows (they fall on the fish and
     * the floor), then ripples and the plants themselves.
     */
    private fun drawScene(c: Canvas, hw: Boolean) {
        // time of day: warm dawn and dusk, blue night (one color layer over everything)
        val tint = pond.life.dayTint()
        if (tint != null) c.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), tint)
        drawWorld(c, hw)
        if (tint != null) c.restore()
    }

    /** light lines over all the water (the wallpaper's own water always has a few) */
    private fun lines(c: Canvas, s: AquaSettings) {
        val n = max(s.waterLight, if (scene && s.sceneWater) 3 else 0)
        if (n > 0) inWorld(c) { pond.waterLight(it, n) }
    }

    private fun drawWorld(c: Canvas, hw: Boolean) {
        val s = pond.settings
        val aa = !pond.art
        fill.isAntiAlias = aa
        stroke.isAntiAlias = aa
        shadowPaint.isAntiAlias = aa
        if (s.side) {
            // side view: water and floor behind, (drop shadow), fish, then the surface and what floats on it
            inWorld(c) { tank.drawBack(it) }
            val drop = s.shadowOn && s.shadowDark > 0f && s.sideShadow == 0
            if (drop) pond.shadowVec(s.shadowDist * pond.density, sv)
            if (s.minimal) {
                // flat look: the floor things' shadow stays behind them, so they keep one clean color
                if (drop && pond.decorList().isNotEmpty()) shadowPass(c, hw, 1) {
                    it.translate(sv[0], sv[1])
                    it.saveLayer(null, blackLayer)
                    tank.drawFloorCasters(it)
                    it.restore()
                }
                inWorld(c) { tank.drawFloorThings(it) }
            }
            if (drop) {
                shadowPass(c, hw, 0) {
                    it.translate(sv[0], sv[1])
                    it.saveLayer(null, blackLayer)
                    tank.drawCasters(it)
                    it.restore()
                }
            }
            fishPass(c, hw) { pond.schools.draw(it, fill); tank.drawFish(it) }
            lines(c, s)
            inWorld(c) { tank.drawSurface(it) }
            solid(c, s.plantOpacity) { inWorld(it) { w -> tank.drawFloating(w) } }
            inWorld(c) { pond.life.drawAir(it, fill, stroke) { _, _ -> } }
            return
        }
        inWorld(c) {
            // 2.5D: the deep floor shifts a little the other way when you tilt the phone
            if (s.depth25 && s.tilt) it.translate(-pond.tiltX * pond.density * 7f, -pond.tiltY * pond.density * 7f)
            pond.drawFloor(it)
        }
        val shadows = s.shadowOn && s.shadowDark > 0f
        if (shadows) {
            shadowPass(c, hw, 0) { pond.drawFishShadows(it, shadowPaint); if (!s.plantShade) pond.drawPlantShadows(it, shadowPaint) }
        }
        fishPass(c, hw) { pond.drawFish(it, fill, stroke) }
        if (s.rays > 0) inWorld(c) { pond.life.drawRays(it, fill) }
        if (shadows && s.plantShade) shadowPass(c, hw, 1, plantShadowDue()) { pond.drawPlantShadows(it, shadowPaint) }
        lines(c, s)
        inWorld(c) { pond.drawTop(it, fill, stroke) }
        // pixel looks: the ripples bend all that is under the water (leaves and flowers are above it)
        if (pond.pixel && s.rippleBend) pixelBmp?.let { pond.refract(refract, it, toDots) }
        inWorld(c) { pond.drawRipples(it, stroke) }
        solid(c, s.plantOpacity) { inWorld(it) { w -> pond.drawPlants(w) } }
        // above the water: petals, leaves, snow, the frog, a jumping koi, dragonflies, fireflies
        inWorld(c) { pond.life.drawAir(it, fill, stroke) { cc, f -> pond.drawJumper(cc, f, fill, stroke) } }
    }

    /**
     * Draws one kind (fish, plants) as one see-through piece: first it cuts away what is under it
     * (shadows, floor, other things), then draws itself see-through. So only the app behind shows.
     * At 100% it is drawn directly (no extra cost).
     */
    private inline fun solid(c: Canvas, alpha: Float, draw: (Canvas) -> Unit) {
        if (alpha >= 0.99f) { draw(c); return }
        c.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), punch)
        draw(c)
        c.restore()
        c.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (alpha * 255).toInt())
        draw(c)
        c.restore()
    }

    /** gives every fish color a little of the water color. Done on the colors themselves: no extra picture, no cost */
    private var fishTintKey = ""
    private var fishTint: android.graphics.ColorFilter? = null
    private fun tintFish(f: android.graphics.ColorFilter?) {
        fill.colorFilter = f
        stroke.colorFilter = f
        if (pond.settings.side) tank.setFilter(f)
    }

    /**
     * The fish, with the deep water look made lighter (they swim near the surface): a little of the
     * water color. Only when asked for (fish's own look): blur and moving light, which need an
     * extra full-size picture every frame.
     */
    @SuppressLint("NewApi")
    private inline fun fishPass(c: Canvas, hw: Boolean, draw: (Canvas) -> Unit) {
        val s = pond.settings
        // the fish's own deep water look, or (linked) a lighter copy of the floor's
        val tint = if (!s.fishFx) 0f else if (s.fishLink) s.floorTint / 10f * (if (pond.pix) 0.12f else 0.35f) else s.fishTint / 10f * 0.6f
        val blur = if (!s.fishFx || pond.pixel || s.fishLink) 0f else s.fishBlur * 0.45f * pond.density * zoom
        val light = if (!s.fishFx || pond.art) 0 else if (s.fishLink) s.caustics * 4 else s.fishLight * 6
        val water = if (s.fishLink) s.waterColor else s.fishWater
        val op = s.fishOpacity
        val tk = "$tint|$water"
        if (tk != fishTintKey) {
            fishTintKey = tk
            fishTint = if (tint > 0f) android.graphics.ColorMatrixColorFilter(Blur.water(water, tint)) else null
        }
        tintFish(fishTint)
        if (!hw || Build.VERSION.SDK_INT < 31 || (blur < 0.5f && light == 0)) {
            solid(c, op) { inWorld(it, draw) }
        } else {
            val node = (fishNode as? RenderNode) ?: RenderNode("fish").also { fishNode = it }
            node.setPosition(0, 0, width, height)
            val key = "$blur"
            if (key != fishFxKey) {
                fishFxKey = key
                node.setRenderEffect(if (blur >= 0.5f) RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.DECAL) else null)
            }
            val rc = node.beginRecording()
            if (light > 0) rc.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
            rc.concat(world)
            draw(rc)
            if (light > 0) { pond.light(rc, -width / zoom, -height / zoom, width * 2f / zoom, height * 2f / zoom, light); rc.restore() }
            node.endRecording()
            solid(c, op) { it.drawRenderNode(node) }
        }
        tintFish(null)
    }

    private var plantShadowAt = 0L

    /** plants move slowly: their shadow is made 5 times a second, or every frame while they are pushed */
    private fun plantShadowDue(): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - plantShadowAt < 190 && !pond.plantsPushed()) return false
        plantShadowAt = now
        return true
    }

    /** one see-through shadow layer (GPU blur at quarter size when possible) */
    @SuppressLint("NewApi")
    private inline fun shadowPass(c: Canvas, hw: Boolean, slot: Int, fresh: Boolean = true, draw: (Canvas) -> Unit) {
        val s = pond.settings
        if (hw && Build.VERSION.SDK_INT >= 31 && s.shadowBlur >= 0.5f && !pond.pixel) {
            val blurPx = s.shadowBlur * pond.density * zoom
            // a soft shadow needs few pixels: a wide blur can be drawn even smaller
            val q = if (blurPx >= 9f) 6f else 4f
            val node = (shadowNodes[slot] as? RenderNode) ?: RenderNode("shadow$slot").also { shadowNodes[slot] = it }
            node.setPosition(0, 0, max(1, (width / q).toInt()), max(1, (height / q).toInt()))
            val blur = blurPx / q
            if (blur != shadowBlurSet[slot]) {
                shadowBlurSet[slot] = blur
                node.setRenderEffect(RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.DECAL))
            }
            node.alpha = s.shadowDark
            // not fresh = Android reuses the finished (already blurred) picture from before
            if (fresh || !node.hasDisplayList()) {
                val rc = node.beginRecording()
                rc.scale(1f / q, 1f / q)
                rc.concat(world)
                shadowPaint.alpha = 255
                draw(rc)
                node.endRecording()
            }
            c.save()
            c.scale(q, q)
            c.drawRenderNode(node)
            c.restore()
        } else {
            // all shadows in one see-through layer, so overlapping shadows don't get darker
            val a = (255 * s.shadowDark).toInt().coerceIn(0, 255)
            c.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), a)
            c.concat(world)
            shadowPaint.alpha = 255
            draw(c)
            c.restore()
        }
    }

    // ---------------------------------------------------------------- touch

    /** overlay: a touch happened somewhere on the phone (place unknown) */
    var onOutside: (() -> Unit)? = null

    private var downX = 0f
    private var downY = 0f
    private var downT = 0L

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!preview) {
            // the overlay never takes touches, but Android tells it that one happened
            if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) onOutside?.invoke()
            return false
        }
        if (e.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
        SharedPond.lastPreviewTouch = SystemClock.uptimeMillis()
        SharedPond.overlay?.wake()
        handle(e.actionMasked, e.x / zoom, e.y / zoom, true)
        return true
    }

    private fun handle(action: Int, x: Float, y: Float, feed: Boolean) {
        if (pond.settings.side) {
            when (action) {
                MotionEvent.ACTION_DOWN -> { downX = x; downY = y; downT = SystemClock.uptimeMillis(); tank.touchDown(x, y); if (pond.settings.reactTouch) pond.schools.scare(x, y) }
                MotionEvent.ACTION_MOVE -> tank.touchMove(x, y)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tank.touchUp()
                    val tap = SystemClock.uptimeMillis() - downT < 300 && hypot(x - downX, y - downY) < 24 * pond.density / zoom
                    if (feed && tap && action == MotionEvent.ACTION_UP && x > pond.left && x < pond.right && y > pond.top && y < pond.bottom) tank.dropFood(x)
                }
            }
            return
        }
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                downX = x; downY = y; downT = SystemClock.uptimeMillis()
                pond.touchDown(x, y, feed)
            }
            MotionEvent.ACTION_MOVE -> pond.touchMove(x, y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                pond.touchUp()
                val tap = SystemClock.uptimeMillis() - downT < 300 && hypot(x - downX, y - downY) < 24 * pond.density / zoom
                if (feed && tap && action == MotionEvent.ACTION_UP && pond.inside(x, y)) pond.dropFood(x, y)
            }
        }
    }

    /**
     * A touch on the screen at (sx, sy) in screen pixels: read through Shizuku (touches still reach
     * the apps), or caught in touch mode ([feed] = a tap drops food).
     */
    fun externalTouch(action: Int, sx: Float, sy: Float, feed: Boolean) {
        wake()
        // the finger is on the preview: it already touches this same pond there
        if (SharedPond.previewTouched()) return
        // screen -> this window -> upright pond pixels
        pt[0] = sx - winX; pt[1] = sy - winY
        inverse.mapPoints(pt)
        handle(action, pt[0], pt[1], feed)
    }

    /** food falls in at a random spot (a new notification) */
    fun feedRandom() {
        if (pond.width <= 2f) return
        if (pond.settings.side) tank.dropFood(pond.left + pond.width * (0.15f + 0.7f * Math.random().toFloat()))
        else { val p = pond.randomPoint(kotlin.random.Random, pond.density * 30f); pond.dropFood(p[0], p[1]) }
    }

    /** all fish burst away */
    fun scatter() { wake(); if (pond.width > 2f) { if (pond.settings.side) tank.scatter() else pond.scatter() } }

    /** a tap somewhere on the phone (overlay: we only know that it happened) */
    fun tapAnywhere() {
        if (pond.settings.reactTouch) pond.startle()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    companion object {
        /** smart speed: slow down this long (ms) after your last touch */
        const val CALM_AFTER = 10_000L
    }
}

/**
 * The one pond of the app. The overlay and the preview in the app both show it, so the preview is
 * exactly what swims on your screen. (The live wallpaper and the screen saver have their own.)
 */
object SharedPond {
    private var pond: Pond? = null
    private var tank: Tank? = null

    fun pond(c: Context): Pond = pond ?: Pond(c.applicationContext).also { pond = it }
    fun tank(c: Context): Tank = tank ?: Tank(pond(c)).also { tank = it }

    /** the overlay's view while the aquarium is on (also while it is paused or hidden) */
    var overlay: AquariumView? = null
    /** the overlay, only while it really swims */
    val running get() = overlay?.takeIf { it.isRunning }

    var lastPreviewTouch = 0L
    fun previewTouched() = SystemClock.uptimeMillis() - lastPreviewTouch < 150
}

object Palettes {
    val names = listOf("Natural", "Mono", "Pastel", "Ocean", "Koi", "Custom")

    fun colors(name: String): IntArray = when (name) {
        "Pastel" -> intArrayOf(0xFFF7C5CC.toInt(), 0xFFC9E4DE.toInt(), 0xFFFDE2B3.toInt(), 0xFFC6DEF1.toInt(), 0xFFDBCDF0.toInt())
        "Ocean" -> intArrayOf(0xFF7FD8E6.toInt(), 0xFF4FA3C7.toInt(), 0xFFB8F1F8.toInt(), 0xFF3B7EA1.toInt())
        "Koi" -> intArrayOf(0xFFFF8A4C.toInt(), 0xFFF2F2F2.toInt(), 0xFFFFB37A.toInt(), 0xFFE8503A.toInt())
        "Natural" -> intArrayOf(0xFFF39A2B.toInt(), 0xFF2F5BD3.toInt(), 0xFFF2F0EA.toInt(), 0xFFE2452B.toInt())
        else -> intArrayOf(Color.WHITE, 0xFFDDE6EA.toInt(), 0xFFBFCACF.toInt())
    }

    /** blend a with b by f (0 = a, 1 = b), keeps a's alpha */
    fun mix(a: Int, b: Int, f: Float): Int {
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt()
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt()
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt()
        return Color.argb(Color.alpha(a), r, g, bl)
    }
}
