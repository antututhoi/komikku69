package com.gor69.aquarium

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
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
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/**
 * Settings screen: live preview at the top, then grouped cards with icons.
 * Every change is saved at once and shows in the preview and in the running aquarium.
 */
class MainActivity : Activity(), SharedPreferences.OnSharedPreferenceChangeListener {

    /** Colors of the screen (light or pure black). */
    private class Ui(
        val bg: Int, val card: Int, val text: Int, val sub: Int, val line: Int,
        val accent: Int, val onAccent: Int, val chip: Int,
    )

    private lateinit var ui: Ui
    private lateinit var prefs: SharedPreferences
    private lateinit var preview: AquariumView
    private lateinit var startBtn: LinearLayout
    private lateinit var startIcon: ImageView
    private lateinit var startText: TextView
    private lateinit var permText: TextView
    private lateinit var colorsBox: LinearLayout
    private var dp = 1f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        prefs = AquaSettings.prefs(this)
        dp = resources.displayMetrics.density
        ui = pickUi(AquaSettings.load(this).theme)
        build()
        // status bar style: only after the screen exists (it crashed when done before)
        window.statusBarColor = ui.bg
        window.navigationBarColor = ui.bg
        if (Build.VERSION.SDK_INT >= 30) {
            val light = ui.bg != Color.BLACK
            window.insetsController?.setSystemBarsAppearance(
                if (light) android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS else 0,
                android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
            )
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

    // ---------------------------------------------------------------- layout

    private fun build() {
        val s = AquaSettings.load(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(18), px(18), px(18), px(28))
        }

        // header
        col.addView(text("69-Aquarium", 26f, ui.text, bold = true))
        col.addView(text("Living fish on top of every app", 14f, ui.sub).apply { setPadding(0, 0, 0, px(14)) })

        // live preview
        val tank = FrameLayout(this).apply {
            background = round(0xFF0B1A22.toInt(), 22f)
            clipToOutline = true
        }
        preview = AquariumView(this).apply {
            settings = s
            alpha = s.opacity
        }
        tank.addView(preview, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        tank.addView(
            text("Preview", 12f, 0x99FFFFFF.toInt()).apply { setPadding(px(14), px(10), 0, 0) },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        col.addView(tank, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(230)))

        // start / stop
        startIcon = ImageView(this)
        startText = text("", 16f, ui.onAccent, bold = true)
        startBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = round(ui.accent, 28f)
            addView(startIcon, LinearLayout.LayoutParams(px(22), px(22)).apply { marginEnd = px(10) })
            addView(startText)
            setOnClickListener { toggle() }
        }
        col.addView(startBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(56)).apply { topMargin = px(14) })
        permText = text("", 13f, ui.sub).apply {
            gravity = Gravity.CENTER
            setPadding(0, px(8), 0, px(6))
        }
        col.addView(permText)

        // fish
        col.addView(section("Fish"))
        col.addView(card(
            slider(R.drawable.ic_fishline, "Number of fish", 1, 40, s.count, { "$it" }) { prefs.edit().putInt("count", it).apply() },
            divider(),
            slider(R.drawable.ic_size, "Size", 50, 200, (s.size * 100).toInt(), { "$it%" }) {
                prefs.edit().putFloat("size", it / 100f).apply()
            },
            divider(),
            slider(R.drawable.ic_opacity, "Visibility", 20, if (s.fullMode) 100 else 80,
                (s.opacity * 100).toInt().coerceAtMost(if (s.fullMode) 100 else 80), { "$it%" }) {
                prefs.edit().putFloat("opacity", it / 100f).apply()
            },
            divider(),
            speciesPicker(s),
        ))
        if (!s.fullMode) {
            col.addView(text("Up to 80% in normal mode. Turn on Full visibility below for 100%.", 12.5f, ui.sub).apply {
                setPadding(px(6), px(8), px(6), 0)
            })
        }

        // colors
        col.addView(section("Colors"))
        colorsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(card(colorsBox))
        fillColors()

        // shadow
        col.addView(section("Shadow"))
        col.addView(card(
            toggleRow(R.drawable.ic_shadow, "Shadow on the screen", s.shadowOn) {
                prefs.edit().putBoolean("shadowOn", it).apply()
            },
            divider(),
            slider(R.drawable.ic_size, "Distance", 0, 40, s.shadowDist.toInt(), { "$it" }) {
                prefs.edit().putFloat("shadowDist", it.toFloat()).apply()
            },
            divider(),
            slider(R.drawable.ic_blur, "Blur", 0, 20, s.shadowBlur.toInt(), { if (it == 0) "Sharp" else "$it" }) {
                prefs.edit().putFloat("shadowBlur", it.toFloat()).apply()
            },
            divider(),
            slider(R.drawable.ic_opacity, "Darkness", 0, 90, (s.shadowDark * 100).toInt(), { "$it%" }) {
                prefs.edit().putFloat("shadowDark", it / 100f).apply()
            },
        ))

        // display mode
        col.addView(section("Display"))
        col.addView(card(
            toggleRow(R.drawable.ic_eye, "Full visibility (100%)", s.fullMode) { on ->
                prefs.edit().putBoolean("fullMode", on).apply()
                if (!on && prefs.getFloat("opacity", 0.8f) > 0.8f) prefs.edit().putFloat("opacity", 0.8f).apply()
                if (on && !AquaAccessibilityService.isEnabled(this)) askAccessibility()
                if (!on && prefs.getBoolean("running", false)) startForegroundService(Intent(this, AquariumService::class.java))
                recreate()
            },
        ))
        col.addView(text(
            "Full visibility shows the fish at 100% and your touches still go through. It needs 69-Aquarium turned on in Accessibility. It reads nothing on your screen.",
            12.5f, ui.sub,
        ).apply { setPadding(px(6), px(8), px(6), 0) })

        // battery
        col.addView(section("Battery"))
        col.addView(card(
            segmented(R.drawable.ic_speed, "Smoothness", listOf("30 fps", "60 fps"), if (s.fps == 60) 1 else 0) {
                prefs.edit().putInt("fps", if (it == 1) 60 else 30).apply()
            },
            divider(),
            toggleRow(R.drawable.ic_battery, "Pause in battery saver", s.pauseInSaver) {
                prefs.edit().putBoolean("pauseInSaver", it).apply()
            },
        ))
        col.addView(text("The fish stop when the screen is off, so they use no battery then.", 12.5f, ui.sub).apply {
            setPadding(px(6), px(8), px(6), 0)
        })

        // look
        col.addView(section("Look"))
        val themes = listOf("System", "Light", "Black")
        col.addView(card(
            segmented(R.drawable.ic_theme, "App theme", themes, themes.indexOf(s.theme).coerceAtLeast(0)) {
                prefs.edit().putString("theme", themes[it]).apply()
                recreate()
            },
        ))

        val scroll = ScrollView(this).apply {
            setBackgroundColor(ui.bg)
            isVerticalScrollBarEnabled = false
            addView(col)
            setOnApplyWindowInsetsListener { v, insets ->
                val top = if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars()).top else 0
                val bottom = if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars()).bottom else 0
                v.setPadding(0, top, 0, bottom)
                insets
            }
        }
        setContentView(scroll)
    }

    /** Color chips + your own colors. */
    private fun fillColors() {
        colorsBox.removeAllViews()
        val s = AquaSettings.load(this)
        val head = row(R.drawable.ic_palette, "Color set")
        colorsBox.addView(head)
        val chips = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, px(4), 0, px(10))
        }
        var rowBox: LinearLayout? = null
        for ((idx, name) in Palettes.names.withIndex()) {
            if (idx % 3 == 0) {
                rowBox = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, px(3), 0, px(3)) }
                chips.addView(rowBox)
            }
            val cols = when (name) {
                "Custom" -> s.custom.toIntArray()
                else -> Palettes.colors(name)
            }
            val sel = name == s.palette
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(px(4), px(10), px(4), px(8))
                background = round(if (sel) ui.accent else ui.chip, 16f)
                val dots = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                for (c in cols.take(3)) dots.addView(dot(c, 11), LinearLayout.LayoutParams(px(11), px(11)).apply { marginStart = px(1); marginEnd = px(1) })
                addView(dots)
                addView(text(name, 12.5f, if (sel) ui.onAccent else ui.text, bold = sel).apply {
                    setPadding(0, px(6), 0, 0)
                    gravity = Gravity.CENTER
                })
                setOnClickListener {
                    prefs.edit().putString("palette", name).apply()
                    fillColors()
                }
            }
            // 3 per row, nothing hidden off the edge
            rowBox!!.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = px(3); marginEnd = px(3)
            })
        }
        colorsBox.addView(chips)

        if (s.palette == "Custom") {
            colorsBox.addView(divider())
            colorsBox.addView(text("Your colors · tap to change, hold to remove", 12.5f, ui.sub).apply { setPadding(0, px(10), 0, px(8)) })
            val swatches = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            s.custom.forEachIndexed { i, c ->
                swatches.addView(dot(c, 40).apply {
                    setOnClickListener { editColor(i, c) }
                    setOnLongClickListener {
                        val list = AquaSettings.load(this@MainActivity).custom.toMutableList()
                        if (list.size > 1) {
                            list.removeAt(i)
                            prefs.edit().putString("custom", AquaSettings.encode(list)).apply()
                            fillColors()
                        }
                        true
                    }
                }, LinearLayout.LayoutParams(px(40), px(40)).apply { marginEnd = px(10) })
            }
            if (s.custom.size < 8) {
                val add = ImageView(this).apply {
                    setImageResource(R.drawable.ic_plus)
                    imageTintList = ColorStateList.valueOf(ui.text)
                    setPadding(px(9), px(9), px(9), px(9))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setStroke(px(1), ui.sub)
                    }
                    setOnClickListener { editColor(-1, 0xFF7FD8E6.toInt()) }
                }
                swatches.addView(add, LinearLayout.LayoutParams(px(40), px(40)))
            }
            colorsBox.addView(HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(swatches)
                setPadding(0, 0, 0, px(6))
            })
        }
    }

    /** Color picker: hue, saturation, brightness sliders with a live swatch, or a hex code. */
    private fun editColor(index: Int, start: Int) {
        val hsv = FloatArray(3)
        Color.colorToHSV(start, hsv)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(22), px(18), px(22), px(4))
        }
        val swatch = View(this)
        box.addView(swatch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(56)))
        val hex = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setTextColor(ui.text)
            textSize = 15f
            hint = "#RRGGBB"
        }
        var syncing = false
        fun update(fromHex: Boolean = false) {
            val c = Color.HSVToColor(hsv)
            swatch.background = round(c, 14f)
            if (!fromHex) {
                syncing = true
                hex.setText(String.format("#%06X", 0xFFFFFF and c))
                syncing = false
            }
        }
        fun bar(label: String, max: Int, value: Int, track: GradientDrawable?, on: (Int) -> Unit): SeekBar {
            box.addView(text(label, 13f, ui.sub).apply { setPadding(0, px(12), 0, px(2)) })
            return SeekBar(this).apply {
                this.max = max
                progress = value
                if (track != null) {
                    progressDrawable = track
                    progressTintList = null
                }
                thumbTintList = ColorStateList.valueOf(ui.text)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        if (fromUser) { on(p); update() }
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
                box.addView(this, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(32)))
            }
        }
        val rainbow = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            IntArray(7) { Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f)) },
        ).apply { cornerRadius = px(6).toFloat(); setSize(0, px(10)) }
        val hueBar = bar("Color", 360, hsv[0].toInt(), rainbow) { hsv[0] = it.toFloat() }
        val satBar = bar("Strength", 100, (hsv[1] * 100).toInt(), null) { hsv[1] = it / 100f }
        val valBar = bar("Brightness", 100, (hsv[2] * 100).toInt(), null) { hsv[2] = it / 100f }
        for (b in listOf(satBar, valBar)) {
            b.progressTintList = ColorStateList.valueOf(ui.accent)
        }
        box.addView(text("Code", 13f, ui.sub).apply { setPadding(0, px(12), 0, 0) })
        box.addView(hex)
        hex.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(e: android.text.Editable?) {
                if (syncing) return
                val c = runCatching { Color.parseColor(e.toString().trim().let { if (it.startsWith("#")) it else "#$it" }) }.getOrNull() ?: return
                Color.colorToHSV(c, hsv)
                hueBar.progress = hsv[0].toInt()
                satBar.progress = (hsv[1] * 100).toInt()
                valBar.progress = (hsv[2] * 100).toInt()
                update(fromHex = true)
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        update()
        val black = ui.bg == Color.BLACK
        val d = AlertDialog.Builder(this, if (black) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
            .setTitle(if (index < 0) "Add a color" else "Change color")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val list = AquaSettings.load(this).custom.toMutableList()
                val c = Color.HSVToColor(hsv)
                if (index in list.indices) list[index] = c else list.add(c)
                prefs.edit().putString("custom", AquaSettings.encode(list)).apply()
                fillColors()
            }
            .setNegativeButton("Cancel", null)
            .create()
        d.show()
        d.window?.setBackgroundDrawable(round(ui.card, 24f))
    }

    // ---------------------------------------------------------------- state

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
            prefs.edit().putBoolean("running", false).apply()
            startService(Intent(this, AquariumService::class.java).setAction(AquariumService.ACTION_STOP))
            refresh()
            return
        }
        if (st.fullMode) {
            prefs.edit().putBoolean("running", true).apply()
            if (!AquaAccessibilityService.isEnabled(this)) askAccessibility()
        } else {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                return
            }
            prefs.edit().putBoolean("running", true).apply()
            startForegroundService(Intent(this, AquariumService::class.java))
        }
        refresh()
    }

    /** Explains and opens Accessibility settings (needed for full visibility). */
    private fun askAccessibility() {
        val black = ui.bg == Color.BLACK
        AlertDialog.Builder(this, if (black) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
            .setTitle("Turn on full visibility")
            .setMessage(
                "1. Tap Open settings\n" +
                    "2. Installed apps → 69-Aquarium → turn it on\n\n" +
                    "If Samsung says it's restricted: App info → ⋮ (top right) → Allow restricted settings, then try again.",
            )
            .setPositiveButton("Open settings") { _, _ ->
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .setNegativeButton("Later", null)
            .show()
    }

    /** Fish types: tap to switch each on or off (at least one stays on). */
    private fun speciesPicker(s: AquaSettings): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(row(R.drawable.ic_fishline, "Fish types"))
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, px(10))
        }
        val chosen = s.species.toMutableSet()
        var rowBox: LinearLayout? = null
        val all = Species.entries
        for ((idx, sp) in all.withIndex()) {
            if (idx % 3 == 0) {
                rowBox = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, px(3), 0, px(3)) }
                grid.addView(rowBox)
            }
            val t = text(sp.label, 13f, ui.text, bold = true).apply {
                gravity = Gravity.CENTER
                setPadding(px(4), px(10), px(4), px(10))
            }
            fun paint() {
                val on = sp in chosen
                t.background = round(if (on) ui.accent else ui.chip, 14f)
                t.setTextColor(if (on) ui.onAccent else ui.text)
            }
            paint()
            t.setOnClickListener {
                if (sp in chosen) {
                    if (chosen.size > 1) chosen.remove(sp)
                } else {
                    chosen.add(sp)
                }
                paint()
                prefs.edit().putString("species", all.filter { it in chosen }.joinToString(",") { it.name }).apply()
            }
            rowBox!!.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = px(3); marginEnd = px(3)
            })
        }
        // fill the last row so chips keep the same width
        while ((rowBox?.childCount ?: 3) < 3) rowBox!!.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = px(3); marginEnd = px(3) })
        box.addView(grid)
        return box
    }

    // ---------------------------------------------------------------- small parts

    private fun px(v: Int) = (v * dp).toInt()

    private fun round(color: Int, radiusDp: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusDp * dp
    }

    private fun dot(color: Int, sizeDp: Int) = View(this).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
            setStroke(px(1), ui.line)
        }
        minimumWidth = px(sizeDp)
        minimumHeight = px(sizeDp)
    }

    private fun text(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t
        textSize = size
        setTextColor(color)
        typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.create("sans-serif", Typeface.NORMAL)
        letterSpacing = 0.01f
    }

    private fun section(t: String) = text(t, 13f, ui.sub, bold = true).apply {
        setPadding(px(6), px(22), 0, px(8))
    }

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

    /** icon + title (+ value on the right) */
    private fun row(iconRes: Int, title: String, value: TextView? = null) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, px(10), 0, px(6))
        addView(icon(iconRes), LinearLayout.LayoutParams(px(36), px(36)).apply { marginEnd = px(12) })
        addView(text(title, 15.5f, ui.text), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (value != null) addView(value)
    }

    private fun slider(iconRes: Int, title: String, min: Int, max: Int, value: Int, fmt: (Int) -> String, onSet: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val v = text(fmt(value), 14f, ui.accent, bold = true)
        box.addView(row(iconRes, title, v))
        box.addView(SeekBar(this).apply {
            this.max = max - min
            progress = value - min
            progressTintList = ColorStateList.valueOf(ui.accent)
            thumbTintList = ColorStateList.valueOf(ui.accent)
            progressBackgroundTintList = ColorStateList.valueOf(ui.line)
            setPadding(px(48), px(4), px(8), px(12))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    v.text = fmt(p + min)
                    if (fromUser) onSet(p + min)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })
        return box
    }

    private fun segmented(iconRes: Int, title: String, options: List<String>, selected: Int, onSet: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(row(iconRes, title))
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
            val t = text(o, 14f, ui.text, bold = true).apply {
                gravity = Gravity.CENTER
                setPadding(0, px(9), 0, px(9))
                setOnClickListener {
                    paint(i)
                    onSet(i)
                }
            }
            items.add(t)
            seg.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        paint(selected)
        box.addView(seg, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = px(48)
            bottomMargin = px(12)
        })
        return box
    }

    @Suppress("DEPRECATION")
    private fun toggleRow(iconRes: Int, title: String, on: Boolean, onSet: (Boolean) -> Unit): View {
        val sw = Switch(this).apply {
            isChecked = on
            thumbTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(ui.accent, ui.sub),
            )
            trackTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf((ui.accent and 0x00FFFFFF) or 0x66000000, ui.line),
            )
            setOnCheckedChangeListener { _, v -> onSet(v) }
        }
        return row(iconRes, title).apply {
            addView(sw)
            setPadding(0, px(10), 0, px(10))
            setOnClickListener { sw.toggle() }
        }
    }
}
