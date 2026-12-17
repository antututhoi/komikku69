package com.gor69.aquarium

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Settings screen: live preview at the top (touch the fish, tap to feed), then cards with icons.
 * Every number has − / + arrows and can be typed in. Every change is saved at once and shows in
 * the preview and in the running aquarium.
 */
class MainActivity : Activity(), SharedPreferences.OnSharedPreferenceChangeListener {

    private class Ui(
        val bg: Int, val card: Int, val text: Int, val sub: Int, val line: Int,
        val accent: Int, val onAccent: Int, val chip: Int,
    )

    private lateinit var ui: Ui
    private lateinit var prefs: SharedPreferences
    private lateinit var preview: AquariumView
    private lateinit var startIcon: ImageView
    private lateinit var startText: TextView
    private lateinit var permText: TextView
    private lateinit var colorsBox: LinearLayout
    private lateinit var areaBox: LinearLayout
    private var dp = 1f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        prefs = AquaSettings.prefs(this)
        dp = resources.displayMetrics.density
        ui = pickUi(AquaSettings.load(this).theme)
        build()
        // status bar style: only after the screen exists
        window.statusBarColor = ui.bg
        window.navigationBarColor = ui.bg
        if (Build.VERSION.SDK_INT >= 30) {
            val light = ui.bg != Color.BLACK
            val both = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (light) both else 0, both)
        }
    }

    private fun pickUi(theme: String): Ui {
        val nightNow = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val black = theme == "Black" || (theme == "System" && nightNow)
        return if (black) {
            Ui(Color.BLACK, 0xFF111315.toInt(), 0xFFF2F4F5.toInt(), 0xFF8A9399.toInt(), 0xFF22272A.toInt(),
                0xFF7FD8E6.toInt(), 0xFF06272D.toInt(), 0xFF1B2023.toInt())
        } else {
            Ui(0xFFF4F6F7.toInt(), Color.WHITE, 0xFF15191B.toInt(), 0xFF5F6B72.toInt(), 0xFFE3E8EA.toInt(),
                0xFF167F97.toInt(), Color.WHITE, 0xFFEDF1F2.toInt())
        }
    }

    private fun put(k: String, v: Any) {
        val e = prefs.edit()
        when (v) {
            is Int -> e.putInt(k, v)
            is Float -> e.putFloat(k, v)
            is Boolean -> e.putBoolean(k, v)
            is String -> e.putString(k, v)
        }
        e.apply()
    }

    // ================================================================ layout

    private fun build() {
        val s = AquaSettings.load(this)
        val full = s.fullMode
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(18), px(18), px(18), px(28))
        }
        col.addView(text("69-Aquarium", 26f, ui.text, bold = true))
        col.addView(text("Living fish on top of every app", 14f, ui.sub).apply { setPadding(0, 0, 0, px(14)) })

        // live preview
        val tank = FrameLayout(this).apply {
            background = round(0xFF0B1A22.toInt(), 22f)
            clipToOutline = true
        }
        preview = AquariumView(this, preview = true)
        preview.settings = s
        preview.alpha = s.opacity
        tank.addView(preview, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        tank.addView(text("Touch the fish · tap to feed", 12f, 0x99FFFFFF.toInt()).apply { setPadding(px(14), px(10), 0, 0) },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(tank, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(280)))

        startIcon = ImageView(this)
        startText = text("", 16f, ui.onAccent, bold = true)
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = round(ui.accent, 28f)
            addView(startIcon, LinearLayout.LayoutParams(px(22), px(22)).apply { marginEnd = px(10) })
            addView(startText)
            setOnClickListener { toggle() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(56)).apply { topMargin = px(14) })
        permText = text("", 13f, ui.sub).apply { gravity = Gravity.CENTER; setPadding(0, px(8), 0, px(6)) }
        col.addView(permText)

        // ---- fish
        col.addView(section("Fish"))
        col.addView(card(
            number(R.drawable.ic_fishline, "Number of fish", s.count, 1, 60, 1, { "$it" }) { put("count", it) },
            divider(),
            number(R.drawable.ic_size, "Smallest fish", (s.sizeMin * 100).roundToInt(), 20, 300, 5, { "$it%" }) {
                put("sizeMin", it / 100f)
                if (prefs.getFloat("sizeMax", 1.3f) < it / 100f) put("sizeMax", it / 100f)
            },
            divider(),
            number(R.drawable.ic_size, "Biggest fish", (s.sizeMax * 100).roundToInt(), 20, 300, 5, { "$it%" }) {
                put("sizeMax", it / 100f)
                if (prefs.getFloat("sizeMin", 0.7f) > it / 100f) put("sizeMin", it / 100f)
            },
            divider(),
            speciesPicker(s),
        ))
        col.addView(section("Fish details"))
        col.addView(card(
            toggle(R.drawable.ic_eye, "Eyes", s.eyes) { put("eyes", it) },
            divider(),
            toggle(R.drawable.ic_fishline, "Mouth & breathing", s.mouth) { put("mouth", it) },
            divider(),
            number(R.drawable.ic_outline, "Fish outline", (s.fishOutline * 2).roundToInt(), 0, 8, 1, { if (it == 0) "Off" else "${it / 2f} dp" }) { put("fishOutline", it / 2f) },
        ))

        // ---- behaviour
        col.addView(section("Behaviour"))
        col.addView(card(
            toggle(R.drawable.ic_touch, "React to your touches", s.reactTouch) { put("reactTouch", it) },
            divider(),
            toggle(R.drawable.ic_speed, "Play & chase each other", s.chase) { put("chase", it) },
            divider(),
            toggle(R.drawable.ic_ripple, "Come up for air (ripples)", s.surface) { put("surface", it) },
            divider(),
            toggle(R.drawable.ic_leaf, "Nibble at plants", s.nibble) { put("nibble", it) },
            divider(),
            toggle(R.drawable.ic_theme, "Rest & hide under leaves", s.rest) { put("rest", it) },
        ))
        col.addView(note("On top of other apps, fish dart away when you tap the screen (Android doesn't say where). In the preview they follow or flee your finger, and a tap drops food."))

        // ---- colors
        col.addView(section("Colors"))
        colorsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(card(colorsBox))
        fillColors()

        // ---- plants
        col.addView(section("Plants"))
        col.addView(card(
            number(R.drawable.ic_leaf, "Number of plants", s.plantCount, 0, 40, 1, { "$it" }) { put("plantCount", it) },
            divider(),
            number(R.drawable.ic_size, "Plant size", (s.plantSize * 100).roundToInt(), 30, 300, 5, { "$it%" }) { put("plantSize", it / 100f) },
            divider(),
            plantPicker(s),
            divider(),
            segmented(R.drawable.ic_grow, "Grow in real time", listOf("Off", "Slow", "Normal", "Fast"), s.growth) { put("growth", it) },
            divider(),
            number(R.drawable.ic_outline, "Plant outline", (s.plantOutline * 2).roundToInt(), 0, 8, 1, { if (it == 0) "Off" else "${it / 2f} dp" }) { put("plantOutline", it / 2f) },
        ))
        col.addView(note("Slow = 3 days, Normal = 12 hours, Fast = 20 minutes to full size. Lotus flowers open in the day and close at night. Plants float above the fish and use the same shadow and visibility."))

        // ---- water
        col.addView(section("Water"))
        col.addView(card(
            toggle(R.drawable.ic_ripple, "Ripples", s.ripples) { put("ripples", it) },
            divider(),
            number(R.drawable.ic_ripple, "Random ripples", s.rippleRate, 0, 60, 1, { "$it / min" }) { put("rippleRate", it) },
        ))

        // ---- area
        col.addView(section("Area"))
        areaBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(card(areaBox))
        fillArea()
        col.addView(note("Fish and plants stay inside this area. A smaller area also uses less battery."))

        // ---- shadow
        col.addView(section("Shadow"))
        col.addView(card(
            toggle(R.drawable.ic_shadow, "Shadow on the screen", s.shadowOn) { put("shadowOn", it) },
            divider(),
            number(R.drawable.ic_size, "Distance", s.shadowDist.roundToInt(), 0, 40, 1, { "$it" }) { put("shadowDist", it.toFloat()) },
            divider(),
            number(R.drawable.ic_blur, "Blur", s.shadowBlur.roundToInt(), 0, 20, 1, { if (it == 0) "Sharp" else "$it" }) { put("shadowBlur", it.toFloat()) },
            divider(),
            number(R.drawable.ic_opacity, "Darkness", (s.shadowDark * 100).roundToInt(), 0, 90, 5, { "$it%" }) { put("shadowDark", it / 100f) },
        ))

        // ---- display
        col.addView(section("Display"))
        col.addView(card(
            number(R.drawable.ic_opacity, "Visibility", (s.opacity * 100).roundToInt().coerceAtMost(if (full) 100 else 80), 20, if (full) 100 else 80, 5, { "$it%" }) {
                put("opacity", it / 100f)
            },
            divider(),
            toggle(R.drawable.ic_eye, "Full visibility (100%)", full) { on ->
                put("fullMode", on)
                if (!on && prefs.getFloat("opacity", 0.8f) > 0.8f) put("opacity", 0.8f)
                if (on && !AquaAccessibilityService.isEnabled(this)) askAccessibility()
                if (!on && prefs.getBoolean("running", false)) startForegroundService(Intent(this, AquariumService::class.java))
                recreate()
            },
            divider(),
            steps(R.drawable.ic_pixel, "Pixel style", AquaSettings.PIXEL_STEPS, s.pixel, { if (it == 0) "Off" else "$it px" }) { put("pixel", it) },
        ))
        col.addView(note(if (full) "Full visibility: the fish can be 100% visible and touches still go through. It needs 69-Aquarium turned on in Accessibility. It reads nothing on your screen."
        else "Up to 80% in normal mode (Android's limit for layers you can touch through). Turn on Full visibility for 100%."))

        // ---- battery
        col.addView(section("Battery"))
        col.addView(card(
            steps(R.drawable.ic_speed, "Frames per second", AquaSettings.FPS_STEPS, s.fps, { "$it fps" }) { put("fps", it) },
            divider(),
            toggle(R.drawable.ic_battery, "Pause in battery saver", s.pauseInSaver) { put("pauseInSaver", it) },
        ))
        col.addView(note("Lower fps = less battery (20 is a good balance). The fish stop when the screen is off."))

        // ---- look
        col.addView(section("Look"))
        val themes = listOf("System", "Light", "Black")
        col.addView(card(
            segmented(R.drawable.ic_theme, "App theme", themes, themes.indexOf(s.theme).coerceAtLeast(0)) {
                put("theme", themes[it])
                recreate()
            },
        ))

        val scroll = ScrollView(this).apply {
            setBackgroundColor(ui.bg)
            isVerticalScrollBarEnabled = false
            addView(col)
            setOnApplyWindowInsetsListener { v, insets ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val b = insets.getInsets(WindowInsets.Type.systemBars())
                    v.setPadding(0, b.top, 0, b.bottom)
                }
                insets
            }
        }
        setContentView(scroll)
    }

    // ================================================================ fish types / plants / colors / area

    private fun chipGrid(items: List<String>, isOn: (Int) -> Boolean, onTap: (Int, TextView) -> Unit, paint: (TextView, Boolean) -> Unit): LinearLayout {
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var row: LinearLayout? = null
        for ((i, label) in items.withIndex()) {
            if (i % 3 == 0) {
                row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, px(3), 0, px(3)) }
                grid.addView(row)
            }
            val t = text(label, 12.5f, ui.text, bold = true).apply {
                gravity = Gravity.CENTER
                setPadding(px(4), px(10), px(4), px(10))
                maxLines = 1
            }
            paint(t, isOn(i))
            t.setOnClickListener { onTap(i, t) }
            row!!.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = px(3); marginEnd = px(3) })
        }
        while ((row?.childCount ?: 3) < 3) row!!.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = px(3); marginEnd = px(3) })
        return grid
    }

    private fun onOff(t: TextView, on: Boolean) {
        t.background = round(if (on) ui.accent else ui.chip, 14f)
        t.setTextColor(if (on) ui.onAccent else ui.text)
    }

    /** fish types, grouped; tap to switch each on or off (at least one stays on) */
    private fun speciesPicker(s: AquaSettings): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, px(10)) }
        val chosen = s.species.map { it.id }.toMutableSet()
        val chips = HashMap<String, TextView>()
        fun save() = put("species2", Fishes.all.filter { it.id in chosen }.joinToString(",") { it.id })
        box.addView(row(R.drawable.ic_fishline, "Fish types", null).apply {
            addView(smallButton("All") { chosen.addAll(Fishes.all.map { it.id }); chips.forEach { (id, t) -> onOff(t, id in chosen) }; save() })
            addView(smallButton("None") {
                chosen.clear(); chosen.add(Fishes.all[0].id); chips.forEach { (id, t) -> onOff(t, id in chosen) }; save()
            })
        })
        for (g in Fishes.groups) {
            val list = Fishes.all.filter { it.group == g }
            box.addView(text(if (g == "Fantasy") "Fantasy ✦ rare, with their own tricks" else g, 12.5f, ui.sub, bold = true).apply { setPadding(px(6), px(8), 0, px(2)) })
            box.addView(chipGrid(list.map { it.label }, { list[it].id in chosen }, { i, t ->
                val id = list[i].id
                if (id in chosen) { if (chosen.size > 1) chosen.remove(id) } else chosen.add(id)
                onOff(t, id in chosen)
                save()
            }, ::onOff).also { grid ->
                // remember chips for All / None
                var k = 0
                for (r in 0 until grid.childCount) {
                    val rowV = grid.getChildAt(r) as LinearLayout
                    for (c in 0 until rowV.childCount) {
                        val v = rowV.getChildAt(c)
                        if (v is TextView && k < list.size) { chips[list[k].id] = v; k++ }
                    }
                }
            })
        }
        return box
    }

    private fun plantPicker(s: AquaSettings): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, px(10)) }
        box.addView(row(R.drawable.ic_leaf, "Plant types", null))
        val chosen = s.plantTypes.toMutableSet()
        val all = PlantType.entries
        box.addView(chipGrid(all.map { it.label }, { all[it] in chosen }, { i, t ->
            val p = all[i]
            if (p in chosen) chosen.remove(p) else chosen.add(p)
            onOff(t, p in chosen)
            put("plantTypes", all.filter { it in chosen }.joinToString(",") { it.name })
        }, ::onOff))
        return box
    }

    /** color sets: 3 per row, with beveled square swatches centered in each button */
    private fun fillColors() {
        colorsBox.removeAllViews()
        val s = AquaSettings.load(this)
        colorsBox.addView(row(R.drawable.ic_palette, "Color set", null))
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, px(2), 0, px(10)) }
        var rowBox: LinearLayout? = null
        for ((idx, name) in Palettes.names.withIndex()) {
            if (idx % 3 == 0) {
                rowBox = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, px(3), 0, px(3)) }
                grid.addView(rowBox)
            }
            val cols = if (name == "Custom") s.custom.toIntArray() else Palettes.colors(name)
            val sel = name == s.palette
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(px(4), px(12), px(4), px(10))
                background = round(if (sel) ui.accent else ui.chip, 16f)
                val dots = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
                for (c in cols.take(4)) dots.addView(Swatch(context, c, ui.line), LinearLayout.LayoutParams(px(17), px(17)).apply { marginStart = px(2); marginEnd = px(2) })
                addView(dots, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL })
                addView(text(name, 12.5f, if (sel) ui.onAccent else ui.text, bold = sel).apply { gravity = Gravity.CENTER; setPadding(0, px(7), 0, 0) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL })
                setOnClickListener { put("palette", name); fillColors() }
            }
            rowBox!!.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = px(3); marginEnd = px(3) })
        }
        colorsBox.addView(grid)
        if (s.palette == "Custom") {
            colorsBox.addView(divider())
            colorsBox.addView(text("Your colors · tap to change, hold to remove", 12.5f, ui.sub).apply { setPadding(0, px(10), 0, px(8)) })
            val sw = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, px(10)) }
            s.custom.forEachIndexed { i, c ->
                sw.addView(Swatch(this, c, ui.line).apply {
                    setOnClickListener { editColor(i, c) }
                    setOnLongClickListener {
                        val list = AquaSettings.load(this@MainActivity).custom.toMutableList()
                        if (list.size > 1) { list.removeAt(i); put("custom", AquaSettings.encode(list)); fillColors() }
                        true
                    }
                }, LinearLayout.LayoutParams(px(38), px(38)).apply { marginEnd = px(10) })
            }
            if (s.custom.size < 8) {
                sw.addView(ImageView(this).apply {
                    setImageResource(R.drawable.ic_plus)
                    imageTintList = ColorStateList.valueOf(ui.text)
                    setPadding(px(9), px(9), px(9), px(9))
                    background = GradientDrawable().apply { cornerRadius = px(8).toFloat(); setStroke(px(1), ui.sub) }
                    setOnClickListener { editColor(-1, 0xFF7FD8E6.toInt()) }
                }, LinearLayout.LayoutParams(px(38), px(38)))
            }
            colorsBox.addView(sw)
        }
    }

    private fun fillArea() {
        areaBox.removeAllViews()
        val s = AquaSettings.load(this)
        areaBox.addView(row(R.drawable.ic_area, "Where the fish swim", null))
        val presets = listOf(
            "Full screen" to floatArrayOf(0f, 0f, 0f, 0f),
            "Bottom half" to floatArrayOf(0.5f, 0f, 0f, 0f),
            "Bottom strip" to floatArrayOf(0.72f, 0f, 0f, 0f),
            "Top strip" to floatArrayOf(0f, 0.72f, 0f, 0f),
            "Left side" to floatArrayOf(0f, 0f, 0f, 0.5f),
            "Right side" to floatArrayOf(0f, 0f, 0.5f, 0f),
            "Corner" to floatArrayOf(0.62f, 0.03f, 0.45f, 0.03f),
            "Middle band" to floatArrayOf(0.33f, 0.33f, 0f, 0f),
            "Edges only" to floatArrayOf(0.04f, 0.04f, 0.04f, 0.04f),
        )
        val cur = floatArrayOf(s.areaTop, s.areaBottom, s.areaLeft, s.areaRight)
        areaBox.addView(chipGrid(presets.map { it.first }, { i -> presets[i].second.contentEquals(cur) }, { i, _ ->
            val v = presets[i].second
            prefs.edit().putFloat("areaTop", v[0]).putFloat("areaBottom", v[1]).putFloat("areaLeft", v[2]).putFloat("areaRight", v[3]).apply()
            fillArea()
        }, ::onOff).apply { setPadding(0, 0, 0, px(8)) })
        for ((key, label) in listOf("areaTop" to "Keep free at top", "areaBottom" to "Keep free at bottom", "areaLeft" to "Keep free at left", "areaRight" to "Keep free at right")) {
            areaBox.addView(divider())
            areaBox.addView(number(R.drawable.ic_area, label, (prefs.getFloat(key, 0f) * 100).roundToInt(), 0, 90, 5, { "$it%" }) { put(key, it / 100f) })
        }
    }

    /** Color picker: hue, strength, brightness sliders with a live swatch, or a hex code. */
    private fun editColor(index: Int, start: Int) {
        val hsv = FloatArray(3)
        Color.colorToHSV(start, hsv)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(22), px(18), px(22), px(4)) }
        val swatch = View(this)
        box.addView(swatch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(56)))
        val hex = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setTextColor(ui.text); textSize = 15f; hint = "#RRGGBB"
        }
        var syncing = false
        fun update(fromHex: Boolean = false) {
            val c = Color.HSVToColor(hsv)
            swatch.background = round(c, 14f)
            if (!fromHex) { syncing = true; hex.setText(String.format("#%06X", 0xFFFFFF and c)); syncing = false }
        }
        fun bar(label: String, max: Int, value: Int, track: GradientDrawable?, on: (Int) -> Unit): SeekBar {
            box.addView(text(label, 13f, ui.sub).apply { setPadding(0, px(12), 0, px(2)) })
            return SeekBar(this).apply {
                this.max = max
                progress = value
                if (track != null) { progressDrawable = track; progressTintList = null } else progressTintList = ColorStateList.valueOf(ui.accent)
                thumbTintList = ColorStateList.valueOf(ui.text)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) { on(p); update() } }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
                box.addView(this, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(32)))
            }
        }
        val rainbow = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, IntArray(7) { Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f)) })
            .apply { cornerRadius = px(6).toFloat() }
        val hueBar = bar("Color", 360, hsv[0].toInt(), rainbow) { hsv[0] = it.toFloat() }
        val satBar = bar("Strength", 100, (hsv[1] * 100).toInt(), null) { hsv[1] = it / 100f }
        val valBar = bar("Brightness", 100, (hsv[2] * 100).toInt(), null) { hsv[2] = it / 100f }
        box.addView(text("Code", 13f, ui.sub).apply { setPadding(0, px(12), 0, 0) })
        box.addView(hex)
        hex.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(e: android.text.Editable?) {
                if (syncing) return
                val c = runCatching { Color.parseColor(e.toString().trim().let { if (it.startsWith("#")) it else "#$it" }) }.getOrNull() ?: return
                Color.colorToHSV(c, hsv)
                hueBar.progress = hsv[0].toInt(); satBar.progress = (hsv[1] * 100).toInt(); valBar.progress = (hsv[2] * 100).toInt()
                update(fromHex = true)
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        update()
        val d = dialog()
            .setTitle(if (index < 0) "Add a color" else "Change color")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val list = AquaSettings.load(this).custom.toMutableList()
                val c = Color.HSVToColor(hsv)
                if (index in list.indices) list[index] = c else list.add(c)
                put("custom", AquaSettings.encode(list))
                fillColors()
            }
            .setNegativeButton("Cancel", null)
            .create()
        d.show()
        d.window?.setBackgroundDrawable(round(ui.card, 24f))
    }

    private fun dialog() = AlertDialog.Builder(this, if (ui.bg == Color.BLACK) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)

    // ================================================================ state

    override fun onResume() {
        super.onResume()
        prefs.registerOnSharedPreferenceChangeListener(this)
        preview.settings = AquaSettings.load(this)
        preview.start()
        refresh()
    }

    override fun onPause() {
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        preview.stop()
        super.onPause()
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        val s = AquaSettings.load(this)
        preview.settings = s
        preview.alpha = s.opacity
    }

    private fun refresh() {
        val st = AquaSettings.load(this)
        val on = st.running
        val can = if (st.fullMode) AquaAccessibilityService.isEnabled(this) else Settings.canDrawOverlays(this)
        startText.text = when {
            on -> "Stop aquarium"
            !can && st.fullMode -> "Turn on full visibility"
            !can -> "Allow to show over apps"
            else -> "Start aquarium"
        }
        startIcon.setImageResource(if (on) R.drawable.ic_stop else R.drawable.ic_play)
        startIcon.imageTintList = ColorStateList.valueOf(ui.onAccent)
        permText.text = when {
            on && !can && st.fullMode -> "Waiting for 69-Aquarium to be turned on in Accessibility"
            on -> "Swimming over your apps · touches go through"
            !can && st.fullMode -> "Needs 69-Aquarium turned on in Accessibility"
            !can -> "Needs the \"Display over other apps\" permission"
            else -> if (st.fullMode) "Ready · full visibility" else "Ready"
        }
    }

    private fun toggle() {
        val st = AquaSettings.load(this)
        if (st.running) {
            put("running", false)
            startService(Intent(this, AquariumService::class.java).setAction(AquariumService.ACTION_STOP))
            refresh()
            return
        }
        if (st.fullMode) {
            put("running", true)
            if (!AquaAccessibilityService.isEnabled(this)) askAccessibility()
        } else {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                return
            }
            put("running", true)
            startForegroundService(Intent(this, AquariumService::class.java))
        }
        refresh()
    }

    private fun askAccessibility() {
        dialog()
            .setTitle("Turn on full visibility")
            .setMessage("1. Tap Open settings\n2. Installed apps → 69-Aquarium → turn it on\n\nIf Samsung says it's restricted: App info → ⋮ (top right) → Allow restricted settings, then try again.")
            .setPositiveButton("Open settings") { _, _ -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            .setNegativeButton("Later", null)
            .show()
    }

    // ================================================================ small parts

    private fun px(v: Int) = (v * dp).toInt()

    private fun round(color: Int, radiusDp: Float) = GradientDrawable().apply { setColor(color); cornerRadius = radiusDp * dp }

    private fun text(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t
        textSize = size
        setTextColor(color)
        typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.create("sans-serif", Typeface.NORMAL)
        letterSpacing = 0.01f
    }

    private fun section(t: String) = text(t, 13f, ui.sub, bold = true).apply { setPadding(px(6), px(22), 0, px(8)) }

    private fun note(t: String) = text(t, 12.5f, ui.sub).apply { setPadding(px(6), px(8), px(6), 0) }

    private fun card(vararg children: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = round(ui.card, 22f)
        setPadding(px(16), px(8), px(16), px(8))
        for (c in children) addView(c)
    }

    private fun divider() = View(this).apply {
        setBackgroundColor(ui.line)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, px(1) / 2 + 1))
    }

    private fun icon(res: Int) = ImageView(this).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(ui.accent)
        background = round(ui.chip, 12f)
        setPadding(px(7), px(7), px(7), px(7))
    }

    private fun row(iconRes: Int, title: String, value: View?) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, px(10), 0, px(6))
        addView(icon(iconRes), LinearLayout.LayoutParams(px(36), px(36)).apply { marginEnd = px(12) })
        addView(text(title, 15.5f, ui.text), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (value != null) addView(value)
    }

    private fun smallButton(label: String, on: () -> Unit) = text(label, 12.5f, ui.accent, bold = true).apply {
        setPadding(px(10), px(6), px(10), px(6))
        background = round(ui.chip, 12f)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = px(6) }
        setOnClickListener { on() }
    }

    private fun arrow(label: String, on: () -> Unit) = text(label, 18f, ui.text, bold = true).apply {
        gravity = Gravity.CENTER
        background = round(ui.chip, 10f)
        layoutParams = LinearLayout.LayoutParams(px(34), px(34)).apply { marginStart = px(4); marginEnd = px(4) }
        setOnClickListener { on() }
    }

    /**
     * A number setting: − value + on the right (tap the value to type it) and a slider below.
     */
    private fun number(iconRes: Int, title: String, value: Int, min: Int, max: Int, step: Int, fmt: (Int) -> String, onSet: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var cur = value.coerceIn(min, max)
        val v = text(fmt(cur), 14f, ui.accent, bold = true).apply {
            gravity = Gravity.CENTER
            minWidth = px(58)
            setPadding(px(4), px(6), px(4), px(6))
        }
        lateinit var bar: SeekBar
        fun set(n: Int, fromBar: Boolean = false) {
            cur = n.coerceIn(min, max)
            v.text = fmt(cur)
            if (!fromBar) bar.progress = cur - min
            onSet(cur)
        }
        v.setOnClickListener {
            val input = EditText(this).apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(cur.toString())
                setTextColor(ui.text)
                selectAll()
            }
            val wrap = FrameLayout(this).apply { setPadding(px(22), px(8), px(22), 0); addView(input) }
            dialog().setTitle(title).setMessage("$min to $max").setView(wrap)
                .setPositiveButton("OK") { _, _ -> input.text.toString().toIntOrNull()?.let { set(it) } }
                .setNegativeButton("Cancel", null).show()
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(arrow("−") { set(cur - step) })
            addView(v)
            addView(arrow("+") { set(cur + step) })
        }
        box.addView(row(iconRes, title, controls))
        bar = SeekBar(this).apply {
            this.max = max - min
            progress = cur - min
            progressTintList = ColorStateList.valueOf(ui.accent)
            thumbTintList = ColorStateList.valueOf(ui.accent)
            progressBackgroundTintList = ColorStateList.valueOf(ui.line)
            setPadding(px(48), px(4), px(8), px(12))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) set(p + min, true) }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        box.addView(bar)
        return box
    }

    /** A setting with fixed steps (fps, pixel size): − value + and a slider over the steps. */
    private fun steps(iconRes: Int, title: String, values: List<Int>, value: Int, fmt: (Int) -> String, onSet: (Int) -> Unit): View {
        val start = values.indexOf(value).coerceAtLeast(0)
        return number(iconRes, title, start, 0, values.size - 1, 1, { fmt(values[it]) }) { onSet(values[it]) }
    }

    private fun segmented(iconRes: Int, title: String, options: List<String>, selected: Int, onSet: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(row(iconRes, title, null))
        val seg = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = round(ui.chip, 14f)
            setPadding(px(4), px(4), px(4), px(4))
        }
        val items = ArrayList<TextView>()
        fun paint(sel: Int) {
            items.forEachIndexed { i, t ->
                t.background = if (i == sel) round(ui.accent, 11f) else null
                t.setTextColor(if (i == sel) ui.onAccent else ui.text)
            }
        }
        options.forEachIndexed { i, o ->
            val t = text(o, 13.5f, ui.text, bold = true).apply {
                gravity = Gravity.CENTER
                setPadding(0, px(9), 0, px(9))
                setOnClickListener { paint(i); onSet(i) }
            }
            items.add(t)
            seg.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        paint(selected)
        box.addView(seg, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = px(48); bottomMargin = px(12)
        })
        return box
    }

    @Suppress("DEPRECATION")
    private fun toggle(iconRes: Int, title: String, on: Boolean, onSet: (Boolean) -> Unit): View {
        val sw = Switch(this).apply {
            isChecked = on
            thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(ui.accent, ui.sub))
            trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf((ui.accent and 0x00FFFFFF) or 0x66000000, ui.line))
            setOnCheckedChangeListener { _, v -> onSet(v) }
        }
        return row(iconRes, title, sw).apply {
            setPadding(0, px(10), 0, px(10))
            setOnClickListener { sw.toggle() }
        }
    }

    /** a beveled square color swatch (light top-left edge, dark bottom-right edge) */
    private class Swatch(ctx: Context, private val color: Int, private val edge: Int) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val r = RectF()
        override fun onDraw(c: Canvas) {
            val d = resources.displayMetrics.density
            val w = width.toFloat()
            val h = height.toFloat()
            val rad = 3.5f * d
            val bevel = maxOf(1.5f, w * 0.12f)
            p.style = Paint.Style.FILL
            p.color = Palettes.mix(color, Color.BLACK, 0.35f)
            r.set(0f, 0f, w, h); c.drawRoundRect(r, rad, rad, p)
            p.color = Palettes.mix(color, Color.WHITE, 0.45f)
            r.set(0f, 0f, w - bevel, h - bevel); c.drawRoundRect(r, rad, rad, p)
            p.color = color
            r.set(bevel, bevel, w - bevel, h - bevel); c.drawRoundRect(r, rad * 0.6f, rad * 0.6f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = maxOf(1f, d * 0.6f)
            p.color = edge
            r.set(0.5f, 0.5f, w - 0.5f, h - 0.5f); c.drawRoundRect(r, rad, rad, p)
        }
    }
}
