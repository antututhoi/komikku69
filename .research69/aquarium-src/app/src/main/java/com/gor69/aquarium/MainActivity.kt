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
import android.widget.Toast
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
        // the Shizuku "Allow" answer arrives while this screen is paused, so listen for the whole life of the screen
        runCatching { rikka.shizuku.Shizuku.addRequestPermissionResultListener(shizukuListener) }
        ui = pickUi(AquaSettings.load(this).theme).let { withAccent(it) }
        build()
        // a setting that rebuilds the screen (Full visibility, links, colors) keeps your place
        savedInstanceState?.getInt("scrollY", -1)?.takeIf { it > 0 }?.let { y ->
            scroll.viewTreeObserver.addOnGlobalLayoutListener(object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
                override fun onGlobalLayout() {
                    scroll.viewTreeObserver.removeOnGlobalLayoutListener(this)
                    scroll.scrollTo(0, y)
                }
            })
        }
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

    /** the app's accent color: default, one of the fish color set, or your own */
    private fun withAccent(u: Ui): Ui {
        val mode = prefs.getInt("accentMode", 0)
        if (mode == 0) return u
        val st = AquaSettings.load(this)
        var a = if (mode == 2) prefs.getInt("accentColor", u.accent)
        else (st.colors ?: Palettes.colors("Natural")).let { it[prefs.getInt("accentPick", 0).coerceIn(0, it.size - 1)] }
        a = a or 0xFF000000.toInt()
        val dark = u.bg == Color.BLACK
        val lum = (0.299 * Color.red(a) + 0.587 * Color.green(a) + 0.114 * Color.blue(a)) / 255.0
        // keep it readable on the background
        if (dark && lum < 0.35) a = Palettes.mix(a, Color.WHITE, 0.35f)
        if (!dark && lum > 0.75) a = Palettes.mix(a, Color.BLACK, 0.35f)
        val l2 = (0.299 * Color.red(a) + 0.587 * Color.green(a) + 0.114 * Color.blue(a)) / 255.0
        val on = if (l2 > 0.6) 0xFF101415.toInt() else Color.WHITE
        val chip = Palettes.mix(u.chip, a, if (dark) 0.12f else 0.08f)
        return Ui(u.bg, u.card, u.text, u.sub, u.line, a, on, chip)
    }

    private fun put(k: String, v: Any) {
        val e = prefs.edit()
        when (v) {
            is Int -> e.putInt(k, v)
            is Float -> e.putFloat(k, v)
            is Boolean -> e.putBoolean(k, v)
            is Long -> e.putLong(k, v)
            is String -> e.putString(k, v)
        }
        e.apply()
    }

    // ================================================================ layout

    private lateinit var tank: FrameLayout
    private lateinit var tankBox: FrameLayout
    private lateinit var eye: ImageView
    private lateinit var pauseBtn: ImageView
    private lateinit var presetBox: LinearLayout

    // ---------------------------------------------------------------- presets (10 slots)

    /** things that are not settings: never saved in a preset */
    private val notSaved = setOf("running", "paused", "appOpen", "tab2", "foodPing", "scatterPing", "touchMode", "plantBorn", "dbgJump", "scrollY")

    private fun snapshot(): String {
        val o = org.json.JSONObject()
        for ((k, v) in prefs.all) {
            if (k in notSaved || k.startsWith("preset") || k.startsWith("fold_")) continue
            val e = org.json.JSONObject()
            when (v) {
                is Boolean -> e.put("b", v)
                is Int -> e.put("i", v)
                is Long -> e.put("l", v)
                is Float -> e.put("f", v.toDouble())
                is String -> e.put("s", v)
                is Set<*> -> e.put("ss", org.json.JSONArray(v.map { it.toString() }))
                else -> continue
            }
            o.put(k, e)
        }
        return o.toString()
    }

    private fun restore(json: String) {
        val o = runCatching { org.json.JSONObject(json) }.getOrNull() ?: return
        val ed = prefs.edit()
        // settings the preset doesn't have go back to their defaults
        for (k in prefs.all.keys) if (k !in notSaved && !k.startsWith("preset") && !k.startsWith("fold_") && !o.has(k)) ed.remove(k)
        for (k in o.keys()) {
            val e = o.getJSONObject(k)
            when {
                e.has("b") -> ed.putBoolean(k, e.getBoolean("b"))
                e.has("i") -> ed.putInt(k, e.getInt("i"))
                e.has("l") -> ed.putLong(k, e.getLong("l"))
                e.has("f") -> ed.putFloat(k, e.getDouble("f").toFloat())
                e.has("s") -> ed.putString(k, e.getString("s"))
                e.has("ss") -> { val a = e.getJSONArray("ss"); ed.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
            }
        }
        ed.apply()
    }

    // ---------------------------------------------------------------- undo (the last 50 changes)

    private val stepSaver = Runnable { saveStep() }

    /** remember how it was before the last change (many small moves of one slider count as one) */
    private fun saveStep() {
        ticker.removeCallbacks(stepSaver)
        val now = snapshot()
        val was = Past.last
        if (was != null && was != now) { Past.steps.add(was); if (Past.steps.size > 50) Past.steps.removeAt(0) }
        Past.last = now
        paintUndo()
    }

    private fun undo() {
        saveStep()
        if (Past.steps.isEmpty()) { Toast.makeText(this, "Nothing to undo", Toast.LENGTH_SHORT).show(); return }
        val back = Past.steps.removeAt(Past.steps.size - 1)
        val wasFull = prefs.getBoolean("fullMode", false)
        restore(back)
        // how it is shown (normal or full visibility) needs permissions: undo leaves that alone
        if (prefs.getBoolean("fullMode", false) != wasFull) put("fullMode", wasFull)
        Past.last = snapshot()
        ticker.removeCallbacks(stepSaver)
        Toast.makeText(this, "Undone · ${Past.steps.size} left", Toast.LENGTH_SHORT).show()
        recreate()
    }

    private fun paintUndo() { if (::undoBtn.isInitialized) undoBtn.alpha = if (Past.steps.isEmpty()) 0.4f else 1f }

    private lateinit var undoBtn: ImageView
    private lateinit var soundBtn: ImageView
    private var typeView: TypeView? = null

    /** lives as long as the app is open, also when the screen is rebuilt */
    private object Past {
        val steps = ArrayList<String>()
        var last: String? = null
    }

    // ---------------------------------------------------------------- search

    /** every setting and group on this screen, to be found by name */
    private val findable = ArrayList<Pair<String, View>>()

    private fun tabOf(v: View): Int {
        var p: Any? = v
        while (p is View) { val i = tabs.indexOf(p); if (i >= 0) return i; p = p.parent }
        return -1
    }

    private fun search() {
        val names = listOf("Plants", "Fish", "Pond floor", "Water & touch", "Settings")
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(18), px(14), px(18), 0) }
        val input = EditText(this).apply { hint = "Search settings"; setSingleLine(); textSize = 16f; setTextColor(ui.text); setHintTextColor(ui.sub) }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(input)
        box.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (screenH * 0.36f).toInt()))
        val dlg = dialog().setView(box).setNegativeButton("Close", null).create()
        fun fill(q: String) {
            list.removeAllViews()
            val words = q.trim().lowercase().split(' ').filter { it.isNotEmpty() }
            if (words.isEmpty()) { list.addView(text("Type a word, like: size, rain, color, battery", 13f, ui.sub).apply { setPadding(0, px(12), 0, 0) }); return }
            val hits = findable.filter { it.second.isAttachedToWindow && tabOf(it.second) >= 0 }.mapNotNull { (t, v) ->
                val title = t.lowercase()
                val more = (Help.text(t) ?: "").lowercase()
                val tab = names[tabOf(v)].lowercase()
                // names that match come first, then the ones whose explanation matches
                val s = when { words.all { title.contains(it) } -> 2; words.all { title.contains(it) || more.contains(it) || tab.contains(it) } -> 1; else -> 0 }
                if (s == 0) null else Triple(s, t, v)
            }.sortedByDescending { it.first }.take(25)
            if (hits.isEmpty()) list.addView(text("Nothing found", 13f, ui.sub).apply { setPadding(0, px(12), 0, 0) })
            for ((_, t, v) in hits) list.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(px(4), px(9), px(4), px(9))
                addView(text(t, 15f, ui.text)); addView(text(names[tabOf(v)], 12f, ui.sub))
                setOnClickListener { dlg.dismiss(); goTo(v) }
            })
        }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(e: android.text.Editable) = fill(e.toString())
            override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
            override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
        })
        fill("")
        dlg.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dlg.show()
        input.requestFocus()
    }

    /** open its tab, scroll to it and blink it */
    private fun goTo(v: View) {
        showTab(tabOf(v))
        scroll.post {
            val r = android.graphics.Rect()
            v.getDrawingRect(r)
            scroll.offsetDescendantRectToMyCoords(v, r)
            scroll.smoothScrollTo(0, (r.top - px(70)).coerceAtLeast(0))
            v.animate().alpha(0.25f).setDuration(250).setStartDelay(250).withEndAction { v.animate().alpha(1f).setDuration(500).setStartDelay(0).start() }.start()
        }
    }

    // ---------------------------------------------------------------- reset one group

    private fun resetGroup(title: String, keys: List<String>) {
        saveStep()
        val e = prefs.edit()
        for (k in keys) e.remove(k)
        e.apply()
        saveStep()
        Toast.makeText(this, "$title is back to normal · tap undo to take it back", Toast.LENGTH_LONG).show()
        recreate()
    }

    /** one line about a preset: how many fish of which groups, plants, view, layout */
    private fun presetSummary(json: String): String {
        // read it through the normal loader on a scratch copy
        val tmp = getSharedPreferences("preset_peek", MODE_PRIVATE)
        tmp.edit().clear().apply()
        val o = runCatching { org.json.JSONObject(json) }.getOrNull() ?: return ""
        val ed = tmp.edit()
        for (k in o.keys()) { val e = o.getJSONObject(k)
            when { e.has("b") -> ed.putBoolean(k, e.getBoolean("b")); e.has("i") -> ed.putInt(k, e.getInt("i")); e.has("l") -> ed.putLong(k, e.getLong("l"))
                e.has("f") -> ed.putFloat(k, e.getDouble("f").toFloat()); e.has("s") -> ed.putString(k, e.getString("s"))
                e.has("ss") -> { val a = e.getJSONArray("ss"); ed.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) } } }
        ed.commit()
        val st = AquaSettings.from(tmp)
        val groups = st.species.map { it.group }.distinct().take(3).joinToString(", ").ifEmpty { "no fish types" }
        val view = if (st.viewMode == 1) "Side view" else "Top view"
        val lay = if (st.edgeRing) "Edges" else if (st.fullArea) "Full screen" else "Area"
        return "${st.count} fish · $groups · ${st.plantCount} plants · $view · $lay"
    }

    private fun paintPresets() {
        if (!::presetBox.isInitialized) return
        presetBox.removeAllViews()
        for (i in 1..10) {
            val data = prefs.getString("preset_$i", null)
            val name = prefs.getString("presetName_$i", null) ?: "Slot $i"
            if (i > 1) presetBox.addView(divider())
            val title = text(name, 15f, if (data != null) ui.text else ui.sub, bold = data != null)
            val sub = text(if (data != null) presetSummary(data) else "Empty", 12f, ui.sub)
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(title); addView(sub)
                setOnLongClickListener {
                    val input = android.widget.EditText(this@MainActivity).apply { setText(name); setSingleLine() }
                    dialog().setTitle("Name of slot $i").setView(input)
                        .setPositiveButton("Save") { _, _ -> prefs.edit().putString("presetName_$i", input.text.toString().trim().ifEmpty { "Slot $i" }).apply(); paintPresets() }
                        .setNegativeButton("Cancel", null).show()
                    true
                }
            }
            val rowV = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(px(14), px(10), px(10), px(10))
                addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(smallButton("Save") {
                    prefs.edit().putString("preset_$i", snapshot()).apply()
                    Toast.makeText(this@MainActivity, "Saved in $name", Toast.LENGTH_SHORT).show()
                    paintPresets()
                })
                if (data != null) {
                    addView(smallButton("Load") { restore(data); Toast.makeText(this@MainActivity, "Loaded $name", Toast.LENGTH_SHORT).show(); recreate() })
                    addView(smallButton("✕") {
                        dialog().setTitle("Empty $name?").setPositiveButton("Empty it") { _, _ -> prefs.edit().remove("preset_$i").remove("presetName_$i").apply(); paintPresets() }
                            .setNegativeButton("Cancel", null).show()
                    })
                }
            }
            presetBox.addView(rowV)
        }
    }
    private lateinit var shizukuText: TextView
    private lateinit var swimText: TextView
    private lateinit var notifText: TextView
    private var screenW = 1
    private var screenH = 1
    private val tabs = ArrayList<View>()
    private val tabButtons = ArrayList<ImageView>()
    private lateinit var scroll: ScrollView
    private val ticker = android.os.Handler(android.os.Looper.getMainLooper())
    private val tickRun = object : Runnable {
        override fun run() {
            paintShizuku()
            paintSwim()
            ticker.postDelayed(this, 1000)
        }
    }

    private fun build() {
        val s = AquaSettings.load(this)
        val full = s.fullMode
        val dm = resources.displayMetrics
        // the whole screen with its bars, like the overlay uses
        val real = android.graphics.Point()
        @Suppress("DEPRECATION")
        (getSystemService(DISPLAY_SERVICE) as android.hardware.display.DisplayManager).getDisplay(android.view.Display.DEFAULT_DISPLAY)?.getRealSize(real)
        if (real.x <= 0) real.set(dm.widthPixels, dm.heightPixels)
        screenW = minOf(real.x, real.y)
        screenH = maxOf(real.x, real.y)

        // ---- live preview: a small copy of the screen (same shape), drag the handle to resize
        tank = FrameLayout(this).apply {
            background = round(s.previewBg, 14f)
            clipToOutline = true
        }
        preview = AquariumView(this, preview = true)
        preview.screenW = screenW
        preview.screenH = screenH
        preview.settings = s
        preview.alpha = s.opacity
        tank.addView(preview, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        tank.addView(text("Touch · tap to feed", 10.5f, 0x99FFFFFF.toInt()).apply { setPadding(px(8), px(6), 0, 0) },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        tankBox = FrameLayout(this)
        sizeTank((screenH * s.previewFrac).toInt())
        // small buttons beside the preview
        fun side(icon: Int, label: String, on: () -> Unit) = ImageView(this).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(ui.text)
            background = round(ui.chip, 13f)
            setPadding(px(10), px(10), px(10), px(10))
            contentDescription = label
            setOnClickListener { on() }
            setOnLongClickListener { Toast.makeText(this@MainActivity, label, Toast.LENGTH_SHORT).show(); true }
        }
        undoBtn = side(R.drawable.ic_undo, "Undo the last change") { undo() }
        soundBtn = side(if (s.sound) R.drawable.ic_sound else R.drawable.ic_sound_off, "Water sound on or off") {
            put("sound", !prefs.getBoolean("sound", false))
            soundSwitch?.isChecked = prefs.getBoolean("sound", false)
            paintSound()
        }
        val sideBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            for (b in listOf(side(R.drawable.ic_search, "Search settings") { search() }, undoBtn, side(R.drawable.ic_scatter, "Scatter the fish") { preview.scatter() }, soundBtn))
                addView(b, LinearLayout.LayoutParams(px(42), px(42)).apply { bottomMargin = px(8) })
        }
        tankBox.addView(sideBar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.TOP))
        if (Past.last == null) Past.last = snapshot()
        paintUndo()

        val handle = FrameLayout(this).apply {
            addView(View(context).apply { background = round(ui.sub, 3f) }, FrameLayout.LayoutParams(px(44), px(5), Gravity.CENTER))
        }
        var startY = 0f
        var startH = 0
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { startY = e.rawY; startH = tank.height }
                android.view.MotionEvent.ACTION_MOVE -> sizeTank((startH + e.rawY - startY).toInt().coerceIn((screenH * 0.25f).toInt(), (screenH * 0.5f).toInt()))
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> put("previewFrac", tank.height.toFloat() / screenH)
            }
            true
        }

        // ---- tabs
        val names = listOf("Plants", "Fish", "Pond floor", "Water & touch", "Settings")
        val icons = listOf(R.drawable.ic_leaf, R.drawable.ic_fishline, R.drawable.ic_rock, R.drawable.ic_ripple, R.drawable.ic_gear)
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = round(ui.chip, 14f)
            setPadding(px(4), px(4), px(4), px(4))
        }
        names.forEachIndexed { i, n ->
            val t = ImageView(this).apply {
                setImageResource(icons[i])
                setPadding(px(9), px(9), px(9), px(9))
                contentDescription = n
                setOnClickListener { showTab(i) }
                setOnLongClickListener { android.widget.Toast.makeText(this@MainActivity, n, android.widget.Toast.LENGTH_SHORT).show(); true }
            }
            tabButtons.add(t)
            tabBar.addView(t, LinearLayout.LayoutParams(0, px(42), 1f))
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(14), px(8), px(14), 0)
            setBackgroundColor(ui.bg)
            addView(tankBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(handle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(20)))
            addView(tabBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = px(4) })
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(18), 0, px(18), px(24))
            isFocusableInTouchMode = true
        }
        val fishTab = tabColumn(); val plantTab = tabColumn(); val floorTab = tabColumn(); val waterTab = tabColumn(); val setTab = tabColumn()
        for (t in listOf(plantTab, fishTab, floorTab, waterTab, setTab)) { tabs.add(t); col.addView(t) }

        // ================= FISH
        swimText = text("", 12.5f, ui.sub).apply { setPadding(px(48), 0, 0, px(10)) }
        fishTab.addView(section("Fish"))
        fishTab.addView(card(
            number(R.drawable.ic_opacity, "Fish visibility", (s.fishOpacity * 100).roundToInt(), 10, 100, 5, { "$it%" }, battery = 1) { put("fishOpacity", it / 100f) },
        ))
        fishTab.addView(space())
        fishTab.addView(card(
            number(R.drawable.ic_fishline, "Number of fish", s.count, 1, 60, 1, { "$it" }, battery = 1) { put("count", it) },
            divider(),
            *sizeControls(s),
            divider(),
            segmented(R.drawable.ic_size, "Sizes of the types", listOf("Real", "Similar"), s.sizeStyle, battery = 0) { put("sizeStyle", it) },
            divider(),
            segmented(R.drawable.ic_palette, "Mix of types", listOf("Even", "Natural"), s.mix, battery = 0) {
                prefs.edit().putInt("mix", it).putBoolean("randomShares", false).apply()
            },
            row(R.drawable.ic_fishline, "Swimming now", diceButton("New random fish") {
                prefs.edit().putLong("fishSeed", kotlin.random.Random.nextLong()).putBoolean("randomShares", true).apply()
            }),
            swimText,
            divider(),
            speciesPicker(s),
        ))
        fishTab.addView(note("Even: groups take turns (koi, goldfish, tropical, bottom, fantasy), then the types inside each group. Natural: common types more often, fantasy ones rare.\nSimilar sizes: small types like neon and guppy are drawn bigger so you can see them."))
        fishTab.addView(section("Schools of tiny fish"))
        schoolColorBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fishTab.addView(card(
            number(R.drawable.ic_fishline, "Number of schools", s.schools, 0, Schools.SCHOOLS, 1, { if (it == 0) "Off" else "$it" }, battery = 1) { put("schools", it) },
            divider(),
            number(R.drawable.ic_fishline, "Fish in each school", s.schoolSize, 5, Schools.PER_SCHOOL, 1, { "$it" }, battery = 1) { put("schoolSize", it) },
            divider(),
            number(R.drawable.ic_size, "Size of the tiny fish", (s.schoolScale * 100).roundToInt(), 50, 200, 10, { "$it%" }, battery = 0) { put("schoolScale", it / 100f) },
            divider(),
            toggle(R.drawable.ic_fishline, "They steal food", s.foodThief, battery = 0) { put("foodThief", it) },
            divider(),
            row(R.drawable.ic_palette, "Colors of the schools", null),
            schoolColorBox,
        ))
        fillSchoolColors()
        fishTab.addView(note("They swim together like one cloud, make room for the big fish and flee from your tap in a wave. Each school gets one of the colors you turn on."))
        fishTab.addView(section("Fish details"))
        fishTab.addView(card(
            toggle(R.drawable.ic_eye, "Eyes", s.eyes, battery = 1) { put("eyes", it) },
            divider(),
            toggle(R.drawable.ic_fishline, "Mouth & breathing", s.mouth, battery = 1) { put("mouth", it) },
            divider(),
            halfDp(R.drawable.ic_outline, "Fish outline", s.fishOutline, battery = 1) { put("fishOutline", it) },
            colorRow("Outline color", "fishOutlineColor", s.fishOutlineColor),
        ))
        fishTab.addView(section("Behaviour"))
        fishTab.addView(card(
            toggle(R.drawable.ic_speed, "Play & chase each other", s.chase, battery = 1) { put("chase", it) },
            divider(),
            toggle(R.drawable.ic_ripple, "Come up for air", s.surface, battery = 1) { put("surface", it) },
            divider(),
            toggle(R.drawable.ic_ripple, "Tiny gulps at the surface", s.kiss, battery = 1) { put("kiss", it) },
            divider(),
            toggle(R.drawable.ic_leaf, "Nibble at plants", s.nibble, battery = 0) { put("nibble", it) },
            divider(),
            toggle(R.drawable.ic_theme, "Rest & hide under leaves", s.rest, battery = 0) { put("rest", it) },
        ))
        fishTab.addView(section("How they move"))
        fishTab.addView(card(
            toggle(R.drawable.ic_fishline, "Calm waves & turns on the spot", s.motLively, battery = 0) { put("motLively", it) },
            divider(),
            toggle(R.drawable.ic_mood, "Personality per fish", s.motPersonality, battery = 0) { put("motPersonality", it) },
            divider(),
            toggle(R.drawable.ic_fishline, "Each type swims its own way", s.motStyle, battery = 0) { put("motStyle", it) },
            divider(),
            toggle(R.drawable.ic_ripple, "Curved paths & banking turns", s.motCurves, battery = 0) { put("motCurves", it) },
            divider(),
            toggle(R.drawable.ic_eye, "Small idle moves", s.motIdle, battery = 0) { put("motIdle", it) },
            divider(),
            toggle(R.drawable.ic_touch, "Fish meet each other", s.motSocial, battery = 1) { put("motSocial", it) },
            divider(),
            toggle(R.drawable.ic_leaf, "Favorite spots", s.motHome, battery = 0) { put("motHome", it) },
            divider(),
            toggle(R.drawable.ic_theme, "Energy through the day", s.motEnergy, battery = 0) { put("motEnergy", it) },
        ))
        fishTab.addView(note("Hold an icon to see what each one does. Turn them all off for the old simple swimming."))
        fishTab.addView(section("Colors"))
        colorsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fishTab.addView(card(colorsBox))
        fillColors()
        fishTab.addView(section("Colors of one type"))
        typeBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fishTab.addView(card(typeBox))
        fillType()
        fishTab.addView(note("Pick a type, then tap a color to change it. Every fish of that type gets your colors, whatever the color set is. Auto puts one color back."))

        // ================= PLANTS
        plantTab.addView(section("Plants"))
        plantTab.addView(card(
            number(R.drawable.ic_opacity, "Plant visibility", (s.plantOpacity * 100).roundToInt(), 10, 100, 5, { "$it%" }, battery = 1) { put("plantOpacity", it / 100f) },
        ))
        plantTab.addView(space())
        plantTab.addView(card(
            row(R.drawable.ic_leaf, "New random plants", diceButton("New random plants") { put("plantSeed", kotlin.random.Random.nextLong()) }),
            divider(),
            number(R.drawable.ic_leaf, "Number of plants", s.plantCount, 0, 40, 1, { "$it" }, battery = 1) { put("plantCount", it) },

            divider(),
            number(R.drawable.ic_size, "Plant size", (s.plantSize * 100).roundToInt(), 30, 300, 5, { "$it%" }, battery = 1) { put("plantSize", it / 100f) },
            divider(),
            plantPicker(s),
            divider(),
            segmented(R.drawable.ic_grow, "Grow in real time", listOf("Off", "Slow", "Normal", "Fast"), s.growth, battery = 0) { put("growth", it) },
            divider(),
            number(R.drawable.ic_speed, "Drift speed", s.plantDrift, 0, 10, 1, { if (it == 0) "Still" else "$it" }, battery = 1) { put("plantDrift", it) },
            divider(),
            segmented(R.drawable.ic_area, "Where they grow", listOf("Anywhere", "Along the edges"), s.plantPlace, battery = 0) { put("plantPlace", it) },
            divider(),
            segmented(R.drawable.ic_leaf, "How plants move", listOf("Natural", "Stay", "Roam", "Random"), s.driftStyle, battery = 0) { put("driftStyle", it) },
            divider(),
            toggle(R.drawable.ic_shadow, "Plants shade the fish and floor", s.plantShade, battery = 2) { put("plantShade", it) },
            divider(),
            halfDp(R.drawable.ic_outline, "Plant outline", s.plantOutline, battery = 1) { put("plantOutline", it) },
            colorRow("Outline color", "plantOutlineColor", s.plantOutlineColor),
        ))
        plantTab.addView(note("Natural: floating plants (duckweed, lettuce, petals) roam, rooted ones (lily, lotus, clover, reeds) stay near their spot. Stay / Roam: all the same. Random: each plant picks.\n\nFrom below to top: duckweed, lily pads, petals, clover and lettuce, reeds, lotus leaves, lotus flowers. Lily pads and lotus leaves sit close but never on each other."))

        // ================= FLOOR
        floorTab.addView(section("Pond floor"))
        floorTab.addView(card(
            number(R.drawable.ic_opacity, "Floor visibility", (s.floorOpacity * 100).roundToInt(), 10, 100, 5, { "$it%" }, battery = 1) { put("floorOpacity", it / 100f) },
        ))
        floorTab.addView(space())
        floorTab.addView(card(
            row(R.drawable.ic_rock, "New random floor", diceButton("New random floor") { put("floorSeed", kotlin.random.Random.nextLong()) }),
            divider(),
            number(R.drawable.ic_area, "Number of things", s.decorCount, 0, 30, 1, { if (it == 0) "Off" else "$it" }, battery = 1) { put("decorCount", it) },

            divider(),
            number(R.drawable.ic_size, "Size", (s.decorSize * 100).roundToInt(), 30, 300, 5, { "$it%" }, battery = 0) { put("decorSize", it / 100f) },
            divider(),
            decorPicker(s),
            divider(),
            segmented(R.drawable.ic_area, "Where", listOf("Along the edges", "Anywhere"), s.decorPlace, battery = 0) { put("decorPlace", it) },
            number(R.drawable.ic_area, "Past the edge", s.decorHang, 0, 50, 5, { if (it == 0) "Inside" else "$it%" }, battery = 0) { put("decorHang", it) },
        ))
        floorTab.addView(note("Along the edges: things sit around the edges that are on (Settings → Layout), a little past them at most. They are never cut by the layout; only the real screen edge can hide a part."))
        floorTab.addView(section("Deep under water"))
        floorTab.addView(card(
            row(R.drawable.ic_palette, "Water color", swatchButton("waterColor", 0xFF1E5A64.toInt(), "Water color")),
            divider(),
            number(R.drawable.ic_palette, "Water color over them", s.floorTint, 0, 10, 1, { if (it == 0) "Off" else "$it" }, battery = 0) { put("floorTint", it) },
            divider(),
            number(R.drawable.ic_blur, "Out of focus", s.floorBlur, 0, 10, 1, { if (it == 0) "Off" else "$it" }, battery = 0) { put("floorBlur", it) },
            divider(),
            number(R.drawable.ic_ripple, "Wobble (moving water)", s.floorWobble, 0, 10, 1, { if (it == 0) "Off" else "$it" }, battery = 1) { put("floorWobble", it) },
            divider(),
            number(R.drawable.ic_theme, "Light patterns", s.caustics, 0, 10, 1, { if (it == 0) "Off" else "$it" }, battery = 3) { put("caustics", it) },
            divider(),
            number(R.drawable.ic_ripple, "Bubbles", s.bubbles, 0, 10, 1, { if (it == 0) "Off" else "$it" }, battery = 1) { put("bubbles", it) },
        ))
        fishTab.addView(section("Deep look on the fish"))
        fishTab.addView(card(
            toggle(R.drawable.ic_fishline, "Deep water look on the fish", s.fishFx, battery = 0) { put("fishFx", it) },
            divider(),
            toggle(R.drawable.ic_ripple, "Deep fish wobble", s.deepWobble, battery = 0) { put("deepWobble", it) },
            divider(),
            toggle(R.drawable.ic_link, "Same as the floor (lighter)", s.fishLink, battery = 0) { on ->
                // unlinking starts the fish's own values from the floor's, so nothing jumps
                if (!on) prefs.edit().putInt("fishTint", s.floorTint).putInt("fishBlur", 0).putInt("fishLight", s.caustics).putInt("fishWater", s.waterColor).apply()
                put("fishLink", on); recreate()
            },
            *(if (s.fishLink) emptyArray() else arrayOf(
                divider(),
                row(R.drawable.ic_palette, "Water color on the fish", swatchButton("fishWater", 0xFF1E5A64.toInt(), "Water color on the fish")),
                divider(),
                number(R.drawable.ic_palette, "Water color over them", s.fishTint, 0, 10, 1, { if (it == 0) "Off" else "$it" }, battery = 0) { put("fishTint", it) },
                divider(),
                number(R.drawable.ic_blur, "Out of focus", s.fishBlur, 0, 10, 1, { if (it == 0) "Off" else "$it" }, battery = 4) { put("fishBlur", it) },
                divider(),
                number(R.drawable.ic_theme, "Light patterns", s.fishLight, 0, 10, 1, { if (it == 0) "Off" else "$it" }, battery = 3) { put("fishLight", it) },
            )),
        ))
        fishTab.addView(note(if (s.fishLink) "Linked: the fish get a little of the floor's water color (they swim near the surface), without blur. Turn the link off to set the fish on their own."
            else "The fish have their own deep water look now."))

        // ================= WATER
        waterTab.addView(section("Ripples"))
        waterTab.addView(card(
            toggle(R.drawable.ic_ripple, "Ripples", s.ripples, battery = 1) { put("ripples", it) },
            divider(),
            toggle(R.drawable.ic_ripple, "Ripples bend what is under them", s.rippleBend, battery = 1) { put("rippleBend", it) },
            divider(),
            number(R.drawable.ic_ripple, "Random ripples", s.rippleRate, 0, 60, 1, { "$it / min" }, battery = 1) { put("rippleRate", it) },
            divider(),
            number(R.drawable.ic_speed, "Ripple speed", s.rippleSpeed, 1, 10, 1, { "$it" }, battery = 0) { put("rippleSpeed", it) },
            divider(),
            toggle(R.drawable.ic_fishline, "Fish swim up to ripples to breathe", s.fishToRipple, battery = 1) { put("fishToRipple", it) },
        ))
        waterTab.addView(section("Touch"))
        waterTab.addView(card(
            toggle(R.drawable.ic_touch, "React to your touches", s.reactTouch, battery = 1) { put("reactTouch", it) },
            divider(),
            segmented(R.drawable.ic_fishline, "Fish", listOf("Mixed", "Swim away", "Come to you"), s.touchStyle, battery = 0) { put("touchStyle", it) },
            divider(),
            toggle(R.drawable.ic_touch, "Your tap calls the fish", s.tapCall, battery = 1) { put("tapCall", it) },
            divider(),
            toggle(R.drawable.ic_ripple, "Ripple where you touch", s.touchRipple, battery = 1) { put("touchRipple", it) },
            divider(),
            toggle(R.drawable.ic_leaf, "Plants drift away from your finger", s.plantPush, battery = 1) { put("plantPush", it) },
            number(R.drawable.ic_speed, "Push strength", s.plantPushPower, 1, 10, 1, { "$it" }, battery = 0) { put("plantPushPower", it) },
            divider(),
            number(R.drawable.ic_battery, "Touch cooldown", s.touchCooldown / 50, 0, 20, 1, { if (it == 0) "Off" else "${it * 50} ms" }, battery = 0) { put("touchCooldown", it * 50) },
        ))
        waterTab.addView(note("Cooldown: the least time between two touch effects (ripple, scare, push). Longer = lighter on the phone."))

        waterTab.addView(section("Weather"))
        waterTab.addView(card(
            number(R.drawable.ic_rain, "Weather now", s.weather, 0, Weather.AUTO, 1, { Weather.NAMES[it] }, battery = 1) { put("weather", it) },
            divider(),
            number(R.drawable.ic_rain, "How much rain", s.rainAmount, 1, 10, 1, { "$it" }, battery = 1) { put("rainAmount", it) },
            divider(),
            number(R.drawable.ic_wind, "Wind", s.wind, 0, 10, 1, { if (it == 0) "Off" else "$it" }, battery = 0) { put("wind", it) },
            divider(),
            number(R.drawable.ic_theme, "Light lines over all the water", s.waterLight, 0, 10, 1, { if (it == 0) "Off" else "$it" }, battery = 2) { put("waterLight", it) },
        ))
        waterTab.addView(note("The weather colors the pond, not the app behind it. Rain falls with Rain, Storm, and sometimes with Auto (a new weather every few minutes)."))

        waterTab.addView(section("Water sound"))
        waterTab.addView(card(
            toggle(R.drawable.ic_sound, "Sound of the water", s.sound, battery = 2) { put("sound", it); paintSound() }.also { r ->
                val g = r as ViewGroup
                for (k in 0 until g.childCount) (g.getChildAt(k) as? Switch)?.let { soundSwitch = it }
            },
            number(R.drawable.ic_sound, "Loudness", s.soundVol, 1, 10, 1, { "$it" }, battery = 0) { put("soundVol", it) },
        ))
        waterTab.addView(note("A quiet stream, and rain when it rains. It plays while the fish swim on your screen and goes silent while music, a video or a game plays."))

        waterTab.addView(section("Life around the pond"))
        val seasons = listOf("Auto (from the date)", "Spring: sakura petals", "Summer: more dragonflies", "Autumn: falling leaves", "Winter: snow", "Off")
        waterTab.addView(card(
            segmented(R.drawable.ic_palette, "Look", listOf("2.5D detailed", "2D minimal"), s.style, battery = 0) { put("style", it) },
            divider(),
            toggle(R.drawable.ic_area, "3D movement", s.depth25, battery = 1) { put("depth25", it) },
            number(R.drawable.ic_area, "3D strength", s.persp, 1, 10, 1, { "$it" }, battery = 0) { put("persp", it) },
            divider(),
            number(R.drawable.ic_theme, "Sunbeams in the water", s.rays, 0, 10, 1, { if (it == 0) "Off" else "$it" }, battery = 1) { put("rays", it) },
            divider(),
            toggle(R.drawable.ic_ripple, "Sunlight glints on the water", s.glints, battery = 1) { put("glints", it) },
            divider(),
            toggle(R.drawable.ic_theme, "Day and night colors", s.dayCycle, battery = 1) { put("dayCycle", it) },
            divider(),
            number(R.drawable.ic_leaf, "Season", s.season, 0, 5, 1, { seasons[it] }, battery = 1) { put("season", it) },
            number(R.drawable.ic_leaf, "Petals, leaves, snow", s.seasonAmount, 1, 10, 1, { "$it" }, battery = 1) { put("seasonAmount", it) },
            divider(),
            number(R.drawable.ic_butterfly, "Butterflies that live here", s.butterflies, 0, 6, 1, { if (it == 0) "Off" else "$it" }, battery = 1) { put("butterflies", it) },
            divider(),
            toggle(R.drawable.ic_butterfly, "A bird flies over sometimes", s.bird, battery = 0) { put("bird", it) },
            divider(),
            toggle(R.drawable.ic_butterfly, "Visitors (dragonflies, butterflies, frog, fireflies)", s.visitors, battery = 1) { put("visitors", it) },
            divider(),
            toggle(R.drawable.ic_fishline, "Koi jump out of the water", s.koiJump, battery = 0) { put("koiJump", it) },
            divider(),
            toggle(R.drawable.ic_fishline, "A rare fish visits sometimes", s.rareVisitor, battery = 0) { put("rareVisitor", it) },
        ))
        waterTab.addView(note("Day and night follow your clock: warm sunrise and sunset, blue moonlight, glowing fish and fireflies at night. Lotus flowers close at night."))
        waterTab.addView(section("Fun"))
        waterTab.addView(card(
            toggle(R.drawable.ic_touch, "Tilt the phone: the water moves", s.tilt, battery = 2) { put("tilt", it) },
            divider(),
            toggle(R.drawable.ic_fishline, "New notification = food", s.notifFood, battery = 0) { on ->
                put("notifFood", on)
                if (on && !foodAccess()) {
                    Toast.makeText(this, "Turn on \"69-Aquarium food\" in the next screen", Toast.LENGTH_LONG).show()
                    runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                }
            },
        ))
        waterTab.addView(note("New notification = food: when a notification comes in, a few pellets fall into the water and the fish rush to them. It needs notification access only to notice that one came; it reads nothing in it."))

        // ================= SETTINGS
        setTab.addView(section("View"))
        setTab.addView(card(
            segmented(R.drawable.ic_eye, "Look at the water from", listOf("Top (pond)", "Side (tank)"), s.viewMode, battery = 0) { put("viewMode", it); fillArea() },
            divider(),
            number(R.drawable.ic_ripple, "Water surface (side view)", s.waterLevel, 0, 60, 2, { "$it% down" }, battery = 0) { put("waterLevel", it) },
            divider(),
            number(R.drawable.ic_palette, "Water in the tank (side view)", s.tankTint, 0, 10, 1, { if (it == 0) "Off" else "$it" }, battery = 1) { put("tankTint", it) },
        ))
        setTab.addView(note("Side view: an aquarium seen through the glass. Plants float on the water surface, lotus and reeds grow up from the bottom, floor things stack on the bottom. Turning the phone re-arranges the tank."))
        setTab.addView(section("Layout"))
        areaBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        setTab.addView(card(areaBox))
        fillArea()
        setTab.addView(note("Fish and plants stay inside this area and may hang over its edge a little (nothing is cut). A smaller area also uses less battery. Sideways, the picture stays the same; only the shadow turns."))

        setTab.addView(section("Touch over other apps"))
        shizukuText = text("", 12.5f, ui.sub).apply { setPadding(px(48), 0, 0, px(10)) }
        setTab.addView(card(
            toggle(R.drawable.ic_touch, "Exact touches with Shizuku", s.shizukuTouch, battery = 2) { on ->
                if (on && !TouchReader.ready()) askShizuku()
                put("shizukuTouch", on)
                paintShizuku()
            },
            shizukuText.apply { setOnClickListener { askShizuku() } },
            divider(),
            toggle(R.drawable.ic_touch, "Touch mode (play with the fish)", s.touchMode, battery = 0) { put("touchMode", it) },
            steps(R.drawable.ic_speed, "Touch mode turns off after", AquaSettings.AUTO_OFF_STEPS, s.touchModeAuto,
                { if (it < 60) "${it}s" else "${it / 60} min" }, battery = 0) { put("touchModeAuto", it) },
        ))
        setTab.addView(note("Shizuku: the fish see exactly where you touch, and your touches still reach the apps.\n\nTouch mode: the aquarium area takes your touches (never the status bar or the gesture bar). To leave it: hold 2 s on the water, touch with two fingers, turn the screen off, the Touch off button in the notification, or the \"Fish touch\" quick tile. It also ends by itself."))

        setTab.addView(section("Shadow"))
        setTab.addView(card(
            toggle(R.drawable.ic_shadow, "Shadow on the screen", s.shadowOn, battery = 3) { put("shadowOn", it) },
            divider(),
            segmented(R.drawable.ic_shadow, "Shadow in the side view", listOf("Drop shadow", "On the bottom"), s.sideShadow, battery = 0) { put("sideShadow", it) },
            divider(),
            number(R.drawable.ic_size, "Distance", s.shadowDist.roundToInt(), 0, 40, 1, { "$it" }, battery = 0) { put("shadowDist", it.toFloat()) },
            divider(),
            number(R.drawable.ic_shadow, "Direction", s.shadowAngle / 15, 0, 23, 1, { "${it * 15}° ${arrowFor(it * 15)}" }, battery = 0) { put("shadowAngle", it * 15) },
            divider(),
            number(R.drawable.ic_blur, "Blur", s.shadowBlur.roundToInt(), 0, 20, 1, { if (it == 0) "Sharp" else "$it" }, battery = 2) { put("shadowBlur", it.toFloat()) },
            divider(),
            number(R.drawable.ic_opacity, "Darkness", (s.shadowDark * 100).roundToInt(), 0, 90, 5, { "$it%" }, battery = 0) { put("shadowDark", it / 100f) },
        ))

        setTab.addView(section("Display"))
        val pixStyle = if (s.pixel == 0) 0 else s.pixelMode + 1
        setTab.addView(card(
            number(R.drawable.ic_opacity, "Visibility", (s.opacity * 100).roundToInt().coerceAtMost(if (full) 100 else 80), 20, if (full) 100 else 80, 5, { "$it%" }, battery = 0) {
                put("opacity", it / 100f)
            },
            divider(),
            toggle(R.drawable.ic_eye, "Full visibility (100%)", full, battery = 0) { on ->
                put("fullMode", on)
                if (!on && prefs.getFloat("opacity", 0.8f) > 0.8f) put("opacity", 0.8f)
                if (on && !AquaAccessibilityService.isEnabled(this)) askAccessibility()
                if (!on && prefs.getBoolean("running", false)) startForegroundService(Intent(this, AquariumService::class.java))
                recreate()
            },
            divider(),
            toggle(R.drawable.ic_theme, "Show on Always On Display & charging screen", s.aodShow, battery = 3) { on ->
                put("aodShow", on)
                if (on && !full) Toast.makeText(this, "This needs Full visibility (100%) on", Toast.LENGTH_LONG).show()
            },
            number(R.drawable.ic_opacity, "Brightness there", s.aodDim, 10, 100, 5, { "$it%" }, battery = 1) { put("aodDim", it) },
            divider(),
            segmented(R.drawable.ic_pixel, "Pixel style", listOf("Off", "Pixel filter", "Real pixels"), pixStyle, battery = 2) {
                val size = prefs.getInt("pixelSize", 4)
                if (it == 0) put("pixel", 0) else { prefs.edit().putInt("pixelMode", it - 1).putInt("pixel", size).apply() }
            },
            steps(R.drawable.ic_pixel, "Pixel size", AquaSettings.PIXEL_STEPS.drop(1), prefs.getInt("pixelSize", if (s.pixel > 0) s.pixel else 4), { "$it px" }, battery = 0) {
                val e = prefs.edit().putInt("pixelSize", it)
                if (prefs.getInt("pixel", 0) > 0) e.putInt("pixel", it)
                e.apply()
            },
        ))
        setTab.addView(note((if (full) "Full visibility: the fish can be 100% visible and touches still go through. It needs 69-Aquarium turned on in Accessibility. It reads nothing on your screen."
        else "Up to 80% in normal mode (Android's limit for layers you can touch through). Turn on Full visibility for 100%.") +
            "\n\nPixel filter: the normal picture made blocky. Real pixels: fish and plants redrawn in clean dots, with flat solid colors and no outline (4 px looks best)."))

        setTab.addView(section("Presets"))
        presetBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        setTab.addView(card(presetBox))
        paintPresets()
        setTab.addView(note("Save: keeps every setting in that slot. Load: puts them all back. Hold a name to rename it."))

        setTab.addView(section("Wallpaper & screen saver"))
        setTab.addView(card(
            row(R.drawable.ic_wallpaper, "Set as live wallpaper", smallButton("Set") {
                val i = Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                    .putExtra(android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, android.content.ComponentName(this, AquaWallpaper::class.java))
                runCatching { startActivity(i) }.onFailure { runCatching { startActivity(Intent(android.app.WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) } }
            }),
            divider(),
            row(R.drawable.ic_theme, "Screen saver while charging", smallButton("Open") {
                runCatching { startActivity(Intent(Settings.ACTION_DREAM_SETTINGS)) }.onFailure {
                    Toast.makeText(this, "Your phone has no screen saver setting", Toast.LENGTH_LONG).show()
                }
            }),
            divider(),
            toggle(R.drawable.ic_ripple, "Real pond water there", s.sceneWater, battery = 1) { put("sceneWater", it) },
            divider(),
            row(R.drawable.ic_palette, "Background there", swatchButton("sceneBg", 0xFF0A1C22.toInt(), "Background")),
        ))
        setTab.addView(note("Live wallpaper: the pond is your home and lock screen picture. Touch the water to play with the fish and tap to feed them (no Shizuku needed). Screen saver: choose 69-Aquarium in Screen saver, it shows while charging.\n\nAlways On Display: with Full visibility on, the fish keep swimming dimly on the AOD / charging screen, like Power Line does. It uses more battery while the screen is off."))

        setTab.addView(section("Battery"))
        setTab.addView(card(
            toggle(R.drawable.ic_speed, "Smart speed", s.smartFps, battery = 0) { put("smartFps", it) },
            divider(),
            toggle(R.drawable.ic_battery, "Low battery rule (under 30% and 15%)", s.lowBattery, battery = 0) { put("lowBattery", it) },
            divider(),
            toggle(R.drawable.ic_battery, "Pause in full-screen apps (videos, games)", s.pauseFullscreen, battery = 0) { put("pauseFullscreen", it) },
            divider(),
            steps(R.drawable.ic_speed, "Frames per second", AquaSettings.FPS_STEPS, s.fps, { "$it fps" }, battery = 4) { put("fps", it) },
            divider(),
            toggle(R.drawable.ic_battery, "Pause in battery saver", s.pauseInSaver, battery = 0) { put("pauseInSaver", it) },
        ))
        setTab.addView(note("Smart speed: about 40% fewer frames when you have not touched the phone for 10 seconds, full speed again when you touch it.\n\nLow battery rule: under 30% the simple flat look with fewer frames, under 15% the fish rest. Charging brings everything back.\n\nLower fps = less battery (20 is a good balance). The fish stop when the screen is off. Every setting shows how much battery it costs."))

        setTab.addView(section("Look"))
        val themes = listOf("System", "Light", "Black")
        notifText = text("", 12.5f, ui.sub).apply {
            setPadding(px(48), px(4), 0, px(10))
            setOnClickListener {
                runCatching { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) }
            }
        }
        setTab.addView(card(
            segmented(R.drawable.ic_theme, "App theme", themes, themes.indexOf(s.theme).coerceAtLeast(0)) {
                put("theme", themes[it])
                recreate()
            },
            divider(),
            segmented(R.drawable.ic_palette, "App color", listOf("Default", "Fish colors", "Custom"), prefs.getInt("accentMode", 0)) {
                prefs.edit().putInt("accentMode", it).apply()
                if (it == 1) prefs.edit().putInt("accentPick", (prefs.getInt("accentPick", -1) + 1) % 8).apply()
                if (it == 2) editColor("App color", prefs.getInt("accentColor", ui.accent)) { c -> prefs.edit().putInt("accentColor", c).apply(); recreate() }
                else recreate()
            },
            row(R.drawable.ic_palette, "App color now", Swatch(this, ui.accent, ui.line).apply {
                layoutParams = LinearLayout.LayoutParams(px(38), px(38))
                setOnClickListener {
                    editColor("App color", ui.accent) { c -> prefs.edit().putInt("accentColor", c).putInt("accentMode", 2).apply(); recreate() }
                }
            }),
            divider(),
            row(R.drawable.ic_palette, "Preview background", swatchButton("previewBg", 0xFF0B1A22.toInt(), "Preview background") { c -> tank.background = round(c, 14f) }),
            divider(),
            row(R.drawable.ic_theme, "Notification", null),
            notifText,
        ))

        setTab.addView(section("Thanks"))
        setTab.addView(card(
            row(R.drawable.ic_fishline, "Nagomi by Mayank Kadam", smallButton("Page") {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/msk1039/nagomi"))) }
            }),
            row(R.drawable.ic_leaf, "Its license", smallButton("Read") {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://polyformproject.org/licenses/noncommercial/1.0.0"))) }
            }),
        ))
        setTab.addView(note("The real pixel look, the schools of tiny fish, the calm swimming and the bending ripples are adapted from Nagomi. The weather looks, the rain and the butterflies follow its ideas. The water sounds were made for this app.\n\nRequired Notice: Copyright 2026 Mayank Kadam (https://github.com/msk1039)\nPolyForm Noncommercial License 1.0.0: for personal use only, this app may not be sold."))

        scroll = ScrollView(this).apply {
            setBackgroundColor(ui.bg)
            isVerticalScrollBarEnabled = false
            addView(col)
        }

        // ---- bottom bar: start / stop and the eye stay here while scrolling
        startIcon = ImageView(this)
        startText = text("", 15.5f, ui.onAccent, bold = true)
        permText = text("", 11.5f, ui.sub).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, px(4)) }
        eye = ImageView(this).apply {
            imageTintList = ColorStateList.valueOf(ui.text)
            background = round(ui.chip, 26f)
            setPadding(px(14), px(14), px(14), px(14))
            setOnClickListener {
                put("hideInApp", !prefs.getBoolean("hideInApp", false))
                paintEye()
            }
        }
        paintEye()
        pauseBtn = ImageView(this).apply {
            imageTintList = ColorStateList.valueOf(ui.text)
            background = round(ui.chip, 26f)
            setPadding(px(14), px(14), px(14), px(14))
            setOnClickListener { put("paused", !prefs.getBoolean("paused", false)); refresh() }
        }
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ui.bg)
            setPadding(px(14), px(6), px(14), px(8))
            addView(permText)
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    background = round(ui.accent, 26f)
                    addView(startIcon, LinearLayout.LayoutParams(px(20), px(20)).apply { marginEnd = px(10) })
                    addView(startText)
                    setOnClickListener { toggle() }
                }, LinearLayout.LayoutParams(0, px(52), 1f))
                addView(pauseBtn, LinearLayout.LayoutParams(px(52), px(52)).apply { marginStart = px(10) })
                addView(eye, LinearLayout.LayoutParams(px(52), px(52)).apply { marginStart = px(10) })
            })
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ui.bg)
            addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(bottom, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            setOnApplyWindowInsetsListener { v, insets ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                    v.setPadding(0, b.top, 0, b.bottom)
                }
                insets
            }
        }
        setContentView(root)
        showTab(prefs.getInt("tab2", 1).coerceIn(0, tabs.size - 1))
        col.requestFocus()
        paintSwim()
        paintNotif()
    }

    private fun space() = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, px(12)) }

    private fun tabColumn() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun showTab(i: Int) {
        tabs.forEachIndexed { k, v -> v.visibility = if (k == i) View.VISIBLE else View.GONE }
        tabButtons.forEachIndexed { k, t ->
            t.background = if (k == i) round(ui.accent, 11f) else null
            t.imageTintList = ColorStateList.valueOf(if (k == i) ui.onAccent else ui.text)
        }
        if (prefs.getInt("tab2", 1) != i) prefs.edit().putInt("tab2", i).apply()
        if (::scroll.isInitialized) scroll.scrollTo(0, 0)
    }

    /** the preview keeps the screen's shape: height h, width from the screen ratio */
    private fun sizeTank(h: Int) {
        val w = (h.toFloat() * screenW / screenH).toInt()
        tank.layoutParams = FrameLayout.LayoutParams(w, h, Gravity.CENTER_HORIZONTAL)
        if (tank.parent == null) tankBox.addView(tank)
    }

    private fun arrowFor(deg: Int): String = listOf("→", "↘", "↓", "↙", "←", "↖", "↑", "↗")[((deg + 22) % 360) / 45]

    private fun paintSwim() {
        if (::swimText.isInitialized) swimText.text = preview.pond.summary().ifEmpty { "…" }
    }

    private fun paintNotif() {
        if (!::notifText.isInitialized) return
        notifText.text = if (Notif.allowed(this)) "On · shows Pause, Touch on/off and Stop" else "Off · tap to turn on (needed for the Pause and Touch off buttons)"
    }

    private fun paintEye() {
        val hidden = prefs.getBoolean("hideInApp", false)
        eye.setImageResource(if (hidden) R.drawable.ic_eye_off else R.drawable.ic_eye)
        eye.contentDescription = if (hidden) "Show fish over this screen" else "Hide fish over this screen"
    }

    private fun paintShizuku() {
        if (!::shizukuText.isInitialized) return
        val on = prefs.getBoolean("shizukuTouch", false)
        val running = prefs.getBoolean("running", false)
        shizukuText.text = if (on) "Shizuku: ${TouchReader.status()}\nReader: ${if (running) TouchReader.state else "off (aquarium not running)"} · touches seen: ${TouchReader.touches} · events: ${TouchReader.events}" +
            TouchReader.lastSteps().let { if (it.isEmpty()) "" else "\n$it" }
        else "Off · ${TouchReader.status()}"
    }

    private val shizukuListener = rikka.shizuku.Shizuku.OnRequestPermissionResultListener { _, result ->
        runOnUiThread {
            if (result == android.content.pm.PackageManager.PERMISSION_GRANTED) put("shizukuTouch", true)
            paintShizuku()
        }
    }

    private fun askShizuku() {
        val ok = runCatching { rikka.shizuku.Shizuku.pingBinder() }.getOrDefault(false)
        if (!ok) {
            dialog().setTitle("Start Shizuku first")
                .setMessage("1. Open the Shizuku app\n2. Start it (wireless debugging)\n3. Come back and turn this on again")
                .setPositiveButton("OK", null).show()
            return
        }
        if (rikka.shizuku.Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            runCatching { rikka.shizuku.Shizuku.requestPermission(69) }
        }
        paintShizuku()
    }

    /** a focused number box loses focus (and saves) when you tap somewhere else */
    override fun dispatchTouchEvent(e: android.view.MotionEvent): Boolean {
        if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            val f = currentFocus
            if (f is EditText) {
                val r = android.graphics.Rect()
                f.getGlobalVisibleRect(r)
                if (!r.contains(e.rawX.toInt(), e.rawY.toInt())) {
                    f.clearFocus()
                    (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(f.windowToken, 0)
                }
            }
        }
        return super.dispatchTouchEvent(e)
    }

    // ================================================================ fish types / plants / colors / area

    /** buttons with a small icon on top and a name below; 3 per row */
    private fun iconGrid(items: List<Pair<String, Any>>, isOn: (Int) -> Boolean, onTap: (Int, View) -> Unit): LinearLayout {
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var row: LinearLayout? = null
        for ((i, item) in items.withIndex()) {
            if (i % 3 == 0) {
                row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, px(3), 0, px(3)) }
                grid.addView(row)
            }
            val icon = ThingIcon(item.second, ui.accent, ui.chip)
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(px(4), px(8), px(4), px(8))
                addView(ImageView(context).apply { setImageDrawable(icon) }, LinearLayout.LayoutParams(px(34), px(34)))
                addView(text(item.first, 12f, ui.text, bold = true).apply { gravity = Gravity.CENTER; maxLines = 2; setPadding(0, px(3), 0, 0) })
                tag = icon
            }
            paintChip(chip, isOn(i))
            chip.setOnClickListener { onTap(i, chip) }
            chip.minimumHeight = px(88)
            row!!.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = px(3); marginEnd = px(3) })
        }
        while ((row?.childCount ?: 3) < 3) row!!.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = px(3); marginEnd = px(3) })
        return grid
    }

    private fun paintChip(v: View, on: Boolean) {
        v.background = round(if (on) ui.accent else ui.chip, 14f)
        val ic = v.tag as? ThingIcon
        if (ic != null) { ic.color = if (on) ui.onAccent else ui.accent; ic.mark = if (on) ui.accent else ui.chip; ic.invalidateSelf() }
        if (v is LinearLayout) (v.getChildAt(1) as? TextView)?.setTextColor(if (on) ui.onAccent else ui.text)
        if (v is TextView) v.setTextColor(if (on) ui.onAccent else ui.text)
    }

    private fun chipGrid(items: List<String>, isOn: (Int) -> Boolean, onTap: (Int, TextView) -> Unit): LinearLayout {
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
            paintChip(t, isOn(i))
            t.setOnClickListener { onTap(i, t) }
            row!!.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = px(3); marginEnd = px(3) })
        }
        while ((row?.childCount ?: 3) < 3) row!!.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = px(3); marginEnd = px(3) })
        return grid
    }

    /** fish types, grouped; tap to switch each on or off (at least one stays on). Groups fold up. */
    private fun speciesPicker(s: AquaSettings): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, px(10)) }
        val chosen = s.species.map { it.id }.toMutableSet()
        val chips = HashMap<String, View>()
        val counts = HashMap<String, TextView>()
        fun paintCounts() {
            for ((g, t) in counts) {
                val list = Fishes.all.filter { it.group == g }
                val fold = prefs.getBoolean("fold_$g", false)
                t.text = "${if (fold) "▸" else "▾"}  ${if (g == "Fantasy") "Fantasy ✦" else g}  ·  ${list.count { it.id in chosen }}/${list.size}"
            }
        }
        fun save() { put("species2", Fishes.all.filter { it.id in chosen }.joinToString(",") { it.id }); paintCounts() }
        val all = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val head = row(R.drawable.ic_fishline, "Fish types", null).apply {
            addView(smallButton("All") { chosen.addAll(Fishes.all.map { it.id }); chips.forEach { (id, t) -> paintChip(t, id in chosen) }; save() })
            addView(smallButton("None") {
                chosen.clear(); chosen.add(Fishes.all[0].id); chips.forEach { (id, t) -> paintChip(t, id in chosen) }; save()
            })
        }
        // fold / unfold every group at once (the group names stay)
        val grids = HashMap<String, View>()
        val foldAll = ImageView(this).apply {
            imageTintList = ColorStateList.valueOf(ui.accent)
            background = round(ui.chip, 12f)
            setPadding(px(7), px(7), px(7), px(7))
            layoutParams = LinearLayout.LayoutParams(px(34), px(34)).apply { marginStart = px(6) }
        }
        fun allFolded() = Fishes.groups.all { prefs.getBoolean("fold_$it", false) }
        fun paintFold() { foldAll.setImageResource(if (allFolded()) R.drawable.ic_unfold else R.drawable.ic_fold) }
        head.addView(foldAll)
        box.addView(head)
        box.addView(all)
        for (g in Fishes.groups) {
            val list = Fishes.all.filter { it.group == g }
            val label = text("", 13.5f, ui.text, bold = true).apply { setPadding(px(6), px(12), 0, px(4)) }
            counts[g] = label
            all.addView(label)
            val grid = iconGrid(list.map { it.label to it }, { list[it].id in chosen }) { i, v ->
                val id = list[i].id
                if (id in chosen) { if (chosen.size > 1) chosen.remove(id) } else chosen.add(id)
                paintChip(v, id in chosen)
                save()
            }
            var k = 0
            for (r in 0 until grid.childCount) {
                val rowV = grid.getChildAt(r) as LinearLayout
                for (c in 0 until rowV.childCount) if (rowV.getChildAt(c).tag is ThingIcon && k < list.size) { chips[list[k].id] = rowV.getChildAt(c); k++ }
            }
            grid.visibility = if (prefs.getBoolean("fold_$g", false)) View.GONE else View.VISIBLE
            grids[g] = grid
            label.setOnClickListener {
                val f = !prefs.getBoolean("fold_$g", false)
                put("fold_$g", f)
                grid.visibility = if (f) View.GONE else View.VISIBLE
                paintCounts()
                paintFold()
            }
            all.addView(grid)
        }
        foldAll.setOnClickListener {
            val f = !allFolded()
            val e = prefs.edit()
            for (g in Fishes.groups) { e.putBoolean("fold_$g", f); grids[g]?.visibility = if (f) View.GONE else View.VISIBLE }
            e.apply()
            paintCounts()
            paintFold()
        }
        paintFold()
        paintCounts()
        return box
    }

    private fun plantPicker(s: AquaSettings): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, px(10)) }
        box.addView(row(R.drawable.ic_leaf, "Plant types", null))
        val chosen = s.plantTypes.toMutableSet()
        val all = PlantType.entries
        box.addView(iconGrid(all.map { it.label to it }, { all[it] in chosen }) { i, v ->
            val p = all[i]
            if (p in chosen) chosen.remove(p) else chosen.add(p)
            paintChip(v, p in chosen)
            put("plantTypes", all.filter { it in chosen }.joinToString(",") { it.name })
        })
        return box
    }

    private fun decorPicker(s: AquaSettings): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, px(10)) }
        box.addView(row(R.drawable.ic_area, "Types", null))
        val chosen = s.decorTypes.toMutableSet()
        val all = DecorType.entries
        box.addView(iconGrid(all.map { it.label to it }, { all[it] in chosen }) { i, v ->
            val d = all[i]
            if (d in chosen) chosen.remove(d) else chosen.add(d)
            paintChip(v, d in chosen)
            put("decorTypes", all.filter { it in chosen }.joinToString(",") { it.name })
        })
        return box
    }

    /** outline color: Auto or a color (tap + to pick your own) */
    private fun colorRow(title: String, key: String, current: Int): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(48), 0, 0, px(12)) }
        box.addView(text(title, 13f, ui.sub).apply { setPadding(0, 0, 0, px(6)) })
        val rowV = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        box.addView(rowV)
        fun fill(cur: Int) {
            rowV.removeAllViews()
            val auto = text("Auto", 12f, if (cur == 0) ui.onAccent else ui.text, bold = true).apply {
                gravity = Gravity.CENTER
                background = round(if (cur == 0) ui.accent else ui.chip, 10f)
                setOnClickListener { put(key, 0); fill(0) }
            }
            rowV.addView(auto, LinearLayout.LayoutParams(px(48), px(32)).apply { marginEnd = px(6) })
            val list = OUTLINE_COLORS.toMutableList()
            if (cur != 0 && cur !in list) list.add(cur)
            for (c in list) {
                val sw = Swatch(this, c, if (c == cur) ui.accent else ui.line)
                sw.setOnClickListener { put(key, c); fill(c) }
                if (c == cur) sw.setPadding(px(2), px(2), px(2), px(2))
                rowV.addView(FrameLayout(this).apply {
                    background = if (c == cur) round(ui.accent, 8f) else null
                    setPadding(px(3), px(3), px(3), px(3))
                    addView(sw, FrameLayout.LayoutParams(px(26), px(26)))
                }, LinearLayout.LayoutParams(px(32), px(32)).apply { marginEnd = px(4) })
            }
            rowV.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_plus)
                imageTintList = ColorStateList.valueOf(ui.text)
                setPadding(px(6), px(6), px(6), px(6))
                background = GradientDrawable().apply { cornerRadius = px(8).toFloat(); setStroke(px(1), ui.sub) }
                setOnClickListener { editColor("Outline color", if (cur != 0) cur else Color.BLACK) { c -> put(key, c); fill(c) } }
            }, LinearLayout.LayoutParams(px(32), px(32)))
        }
        fill(current)
        return android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(box) }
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
                    setOnClickListener { editColor("Change color", c) { nc -> saveCustom(i, nc) } }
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
                    setOnClickListener { editColor("Add a color", 0xFF7FD8E6.toInt()) { nc -> saveCustom(-1, nc) } }
                }, LinearLayout.LayoutParams(px(38), px(38)))
            }
            colorsBox.addView(sw)
        }
    }

    private lateinit var schoolColorBox: LinearLayout
    private lateinit var typeBox: LinearLayout

    /** own colors for one fish type, with a big live picture of it */
    private fun fillType() {
        typeBox.removeAllViews()
        val s = AquaSettings.load(this)
        val pick = s.species.firstOrNull { it.id == prefs.getString("fold_type", null) } ?: s.species[0]
        val names = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, px(8), 0, px(10)) }
        lateinit var strip: android.widget.HorizontalScrollView
        for (sp in s.species) names.addView(text((if (sp.id in s.typeColors) "● " else "") + sp.label, 12.5f, ui.text, bold = true).apply {
            setPadding(px(12), px(9), px(12), px(9))
            paintChip(this, sp === pick)
            setOnClickListener { put("fold_type", sp.id); val x = strip.scrollX; fillType(); typeStrip?.post { typeStrip?.scrollTo(x, 0) } }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = px(6) })
        strip = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(names) }
        typeStrip = strip
        typeBox.addView(strip)
        typeView = TypeView(this, pick).apply { background = round(s.previewBg, 14f); clipToOutline = true }
        typeBox.addView(typeView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(130)))
        val own = s.typeColors[pick.id] ?: listOf(0, 0, 0, 0)
        val look = typeView!!.plainLook()
        val now = listOf(look.body, look.mark, look.mark2, look.fin)
        val parts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, px(12), 0, px(12)) }
        fun set(k: Int, c: Int) {
            val m = AquaSettings.load(this).typeColors.toMutableMap()
            m[pick.id] = (m[pick.id] ?: listOf(0, 0, 0, 0)).toMutableList().also { it[k] = c }
            put("typeColors", AquaSettings.encodeTypes(m))
            fillType()
        }
        for ((k, n) in listOf("Body", "Spots", "2nd spots", "Fins").withIndex()) {
            // a part this type doesn't have can't be colored
            val has = now[k] != 0 || k == 0 || k == 3
            val col = (if (own[k] != 0) own[k] else now[k]) or 0xFF000000.toInt()
            parts.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                alpha = if (has) 1f else 0.3f
                addView(Swatch(context, if (has) col else ui.chip, if (own[k] != 0) ui.accent else ui.line).apply {
                    contentDescription = n
                    if (has) setOnClickListener { editColor("$n of ${pick.label}", col) { c -> set(k, c or 0xFF000000.toInt()) } }
                }, LinearLayout.LayoutParams(px(40), px(40)))
                addView(text(n, 12f, ui.text).apply { gravity = Gravity.CENTER; setPadding(0, px(5), 0, px(5)) })
                addView(text("Auto", 12f, if (own[k] != 0) ui.accent else ui.sub, bold = true).apply {
                    gravity = Gravity.CENTER; setPadding(px(10), px(5), px(10), px(5)); background = round(ui.chip, 10f)
                    alpha = if (own[k] != 0) 1f else 0.4f
                    if (own[k] != 0) setOnClickListener { set(k, 0) }
                })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        typeBox.addView(parts)
    }
    private var typeStrip: android.widget.HorizontalScrollView? = null

    /** the colors the schools take turns with: tap to turn one on or off (at least one stays on) */
    private fun fillSchoolColors() {
        schoolColorBox.removeAllViews()
        val on = AquaSettings.load(this).schoolColors
        var rowBox: LinearLayout? = null
        for (i in Schools.COLORS.indices) {
            if (i % 3 == 0) {
                rowBox = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, px(3), 0, px(3)) }
                schoolColorBox.addView(rowBox)
            }
            val sel = i in on
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(px(4), px(10), px(4), px(9))
                background = round(if (sel) ui.accent else ui.chip, 16f)
                val dots = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
                for (k in 0..2) dots.addView(Swatch(context, Schools.COLORS[i][k], ui.line), LinearLayout.LayoutParams(px(16), px(16)).apply { marginStart = px(2); marginEnd = px(2) })
                addView(dots)
                addView(text(Schools.NAMES[i], 12.5f, if (sel) ui.onAccent else ui.text, bold = sel).apply { gravity = Gravity.CENTER; setPadding(0, px(6), 0, 0) })
                contentDescription = Schools.NAMES[i] + (if (sel) ", on" else ", off")
                setOnClickListener {
                    val now = AquaSettings.load(this@MainActivity).schoolColors.toMutableList()
                    if (i in now) { if (now.size > 1) now.remove(i) } else now.add(i)
                    put("schoolColors", now.sorted().joinToString(","))
                    fillSchoolColors()
                }
            }
            rowBox!!.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = px(3); marginEnd = px(3) })
        }
    }

    private fun saveCustom(index: Int, c: Int) {
        val list = AquaSettings.load(this).custom.toMutableList()
        if (index in list.indices) list[index] = c else list.add(c)
        put("custom", AquaSettings.encode(list))
        fillColors()
    }

    /**
     * Layout buttons placed like the screen itself: top row = top of the screen, corners in the
     * corners, full screen in the middle, the edge frame below.
     */
    private fun fillArea() {
        areaBox.removeAllViews()
        val s = AquaSettings.load(this)
        areaBox.addView(row(R.drawable.ic_area, "Where the fish swim", null))
        // top, bottom, left, right kept free
        val grid = listOf(
            "Top left" to floatArrayOf(0.03f, 0.6f, 0.03f, 0.45f), "Top" to floatArrayOf(0f, 0.55f, 0f, 0f), "Top right" to floatArrayOf(0.03f, 0.6f, 0.45f, 0.03f),
            "Left" to floatArrayOf(0f, 0f, 0f, 0.5f), "Full" to floatArrayOf(0f, 0f, 0f, 0f), "Right" to floatArrayOf(0f, 0f, 0.5f, 0f),
            "Bottom left" to floatArrayOf(0.6f, 0.03f, 0.03f, 0.45f), "Bottom" to floatArrayOf(0.55f, 0f, 0f, 0f), "Bottom right" to floatArrayOf(0.6f, 0.03f, 0.45f, 0.03f),
        )
        val cur = floatArrayOf(s.areaTop, s.areaBottom, s.areaLeft, s.areaRight)
        fun cell(label: String, area: FloatArray, ring: Boolean, on: Boolean, tap: () -> Unit) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(px(2), px(6), px(2), px(6))
            background = round(if (on) ui.accent else ui.chip, 14f)
            addView(AreaThumb(context, area, ring).apply {
                fg = if (on) ui.onAccent else ui.accent
                bg = if (on) (ui.accent and 0x00FFFFFF) or 0x33000000 else ui.card
                line = if (on) ui.onAccent else ui.sub
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(54)))
            addView(text(label, 11.5f, if (on) ui.onAccent else ui.text, bold = true).apply { gravity = Gravity.CENTER; maxLines = 1 })
            setOnClickListener { tap() }
        }
        for (r in 0 until 3) {
            val rowV = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, px(3), 0, px(3)) }
            for (c in 0 until 3) {
                val (label, v) = grid[r * 3 + c]
                rowV.addView(cell(label, v, false, !s.frame && v.contentEquals(cur)) {
                    prefs.edit().putBoolean("edgeRing", false).putFloat("areaTop", v[0]).putFloat("areaBottom", v[1]).putFloat("areaLeft", v[2]).putFloat("areaRight", v[3]).apply()
                    fillArea()
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = px(3); marginEnd = px(3) })
            }
            areaBox.addView(rowV)
        }
        // the edge frame is only for the top view (hidden while the side view is on)
        if (!s.side) areaBox.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, px(3), 0, px(8))
            addView(cell("Edges (frame)", floatArrayOf(0f, 0f, 0f, 0f), true, s.edgeRing) {
                prefs.edit().putBoolean("edgeRing", true).putFloat("areaTop", 0f).putFloat("areaBottom", 0f).putFloat("areaLeft", 0f).putFloat("areaRight", 0f).apply()
                fillArea()
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = px(3); marginEnd = px(3) })
        })
        if (s.frame) {
            areaBox.addView(divider())
            areaBox.addView(number(R.drawable.ic_size, "Frame thickness", s.edgeThick, 5, 45, 1, { "$it%" }, battery = 0) { put("edgeThick", it) })
        }
        if (!s.side) {
            areaBox.addView(divider())
            areaBox.addView(text(if (s.frame) "Edges that are on (the frame has only these sides)" else "Edges that are on (plants and floor things gather only along these)", 13f, ui.sub, bold = true)
                .apply { setPadding(px(6), px(12), 0, px(4)) })
            // the four edges placed like the screen: top, then left + right, then bottom
            val keys = listOf("edgeTop", "edgeLeft", "edgeRight", "edgeBottom")
            fun edgeChip(key: String, label: String) = text(label, 13f, ui.text, bold = true).apply {
                gravity = Gravity.CENTER
                setPadding(px(4), px(10), px(4), px(10))
                val on = prefs.getBoolean(key, true)
                paintChip(this, on)
                setOnClickListener {
                    val now = prefs.getBoolean(key, true)
                    if (now && keys.count { prefs.getBoolean(it, true) } <= 1) {
                        android.widget.Toast.makeText(this@MainActivity, "At least one edge stays on", android.widget.Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    prefs.edit().putBoolean(key, !now).commit()
                    fillArea()
                }
            }
            val lp = { LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = px(3); marginEnd = px(3) } }
            areaBox.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(0, px(3), 0, px(3))
                addView(View(context), lp()); addView(edgeChip("edgeTop", "Top"), lp()); addView(View(context), lp())
            })
            areaBox.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(0, px(3), 0, px(3))
                addView(edgeChip("edgeLeft", "Left"), lp()); addView(View(context), lp()); addView(edgeChip("edgeRight", "Right"), lp())
            })
            areaBox.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(0, px(3), 0, px(10))
                addView(View(context), lp()); addView(edgeChip("edgeBottom", "Bottom"), lp()); addView(View(context), lp())
            })
        }
        if (!s.frame) {
            areaBox.addView(text("Fine-tune", 13f, ui.sub, bold = true).apply { setPadding(px(6), px(12), 0, px(2)) })
            for ((key, label) in listOf("areaTop" to "Keep free at top", "areaBottom" to "Keep free at bottom", "areaLeft" to "Keep free at left", "areaRight" to "Keep free at right")) {
                areaBox.addView(divider())
                areaBox.addView(number(R.drawable.ic_area, label, (prefs.getFloat(key, 0f) * 100).roundToInt(), 0, 90, 5, { "$it%" }) { put(key, it / 100f) })
            }
        }
    }

    /** Color picker: hue, strength, brightness sliders with a live swatch, or a hex code. */
    private fun editColor(title: String, start: Int, onSave: (Int) -> Unit) {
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
            .setTitle(title)
            .setView(box)
            .setPositiveButton("Save") { _, _ -> onSave(Color.HSVToColor(hsv)) }
            .setNegativeButton("Cancel", null)
            .create()
        d.show()
        d.window?.setBackgroundDrawable(round(ui.card, 24f))
    }

    private fun dialog() = AlertDialog.Builder(this, if (ui.bg == Color.BLACK) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)

    // ================================================================ state

    override fun onResume() {
        super.onResume()
        put("appOpen", true)
        // after an app update (or Android closing it) the fish are gone but the switch still says on: bring them back
        AquaSettings.load(this).let { st ->
            if (st.running && !st.fullMode && Settings.canDrawOverlays(this)) runCatching { startForegroundService(Intent(this, AquariumService::class.java)) }
        }
        paintShizuku()
        prefs.registerOnSharedPreferenceChangeListener(this)
        preview.settings = AquaSettings.load(this)
        preview.start()
        refresh()
        paintNotif()
        ticker.post(tickRun)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        if (::scroll.isInitialized) out.putInt("scrollY", scroll.scrollY)
    }

    override fun onDestroy() {
        runCatching { rikka.shizuku.Shizuku.removeRequestPermissionResultListener(shizukuListener) }
        super.onDestroy()
    }

    override fun onPause() {
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        put("appOpen", false)
        ticker.removeCallbacks(tickRun)
        saveStep()
        preview.stop()
        super.onPause()
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        val s = AquaSettings.load(this)
        preview.settings = s
        preview.alpha = s.opacity
        if (key == "running" || key == "fullMode" || key == "paused" || key == "touchMode") refresh()
        paintSwim()
        if (key == null || key == "species2") { if (key != null && ::typeBox.isInitialized) typeBox.post { if (!isDestroyed) fillType() } }
        if (key != null && key !in notSaved && !key.startsWith("preset") && !key.startsWith("fold_")) {
            ticker.removeCallbacks(stepSaver)
            ticker.postDelayed(stepSaver, 700)
        }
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
        val paused = prefs.getBoolean("paused", false)
        if (::pauseBtn.isInitialized) {
            pauseBtn.visibility = if (on) View.VISIBLE else View.GONE
            pauseBtn.setImageResource(if (paused) R.drawable.ic_play else R.drawable.ic_pause)
            pauseBtn.contentDescription = if (paused) "Resume the fish" else "Pause the fish"
        }
        startIcon.imageTintList = ColorStateList.valueOf(ui.onAccent)
        permText.text = when {
            on && !can && st.fullMode -> "Waiting for 69-Aquarium to be turned on in Accessibility"
            on && !paused && OverlayController.powerState == 2 -> "Resting · battery under 15%, charge to bring the fish back"
            on && paused -> "Paused · tap ▶ to bring the fish back"
            on && st.touchMode -> "Touch mode on · hold 2 s on the water to leave"
            on && OverlayController.powerState == 1 -> "Battery under 30%: simple look until you charge"
            on -> "Swimming over your apps · touches go through"
            !can && st.fullMode -> "Needs 69-Aquarium turned on in Accessibility"
            !can -> "Needs the \"Display over other apps\" permission"
            else -> if (st.fullMode) "Ready · full visibility" else "Ready"
        }
    }

    private fun toggle() {
        val st = AquaSettings.load(this)
        put("paused", false)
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

    private fun foodAccess(): Boolean {
        val list = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return list.contains(packageName)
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

    /** group header: big and bold, with room above, so each group of settings stands out */
    private fun section(t: String): View {
        val title = text(t, 20f, ui.text, bold = true).apply { typeface = Typeface.create("sans-serif", Typeface.BOLD) }
        val keys = GROUPS[t]
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(6), px(34), 0, px(10))
            addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (keys != null) addView(smallButton("Reset") { resetGroup(t, keys) }.apply { contentDescription = "Reset $t" })
            findable.add(t to this)
        }
    }

    private fun subsection(t: String) = text(t, 14.5f, ui.text, bold = true).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        setPadding(px(6), px(18), 0, px(8))
    }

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

    /** [battery]: -1 = don't show, 0 none, 1 tiny, 2 low, 3 medium, 4 high */
    private fun row(iconRes: Int, title: String, value: View?, battery: Int = -1) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, px(10), 0, px(6))
        addView(icon(iconRes).apply {
            setOnLongClickListener { explain(title); true }
        }, LinearLayout.LayoutParams(px(36), px(36)).apply { marginEnd = px(12) })
        val titles = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(title, 15.5f, ui.text))
            if (battery >= 0) addView(batteryTag(battery))
        }
        addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (value != null) addView(value)
        findable.add(title to this)
    }

    private var soundSwitch: Switch? = null
    private fun paintSound() { if (::soundBtn.isInitialized) soundBtn.setImageResource(if (prefs.getBoolean("sound", false)) R.drawable.ic_sound else R.drawable.ic_sound_off) }

    /** long press on a setting's icon: what it does */
    private fun explain(title: String) {
        val text = Help.text(title) ?: "No more to say about this one."
        dialog().setTitle(title).setMessage(text).setPositiveButton("OK", null).show()
    }

    private fun batteryTag(level: Int): TextView {
        val (label, col) = when (level) {
            0 -> "Battery: none" to 0xFF2E9E6A.toInt()
            1 -> "Battery: tiny" to 0xFF2E9E6A.toInt()
            2 -> "Battery: low" to 0xFF8FA83A.toInt()
            3 -> "Battery: medium" to 0xFFD9902B.toInt()
            else -> "Battery: high" to 0xFFD9573B.toInt()
        }
        return text(label, 11.5f, col, bold = true)
    }

    /** smallest and biggest fish: the smallest is never above the biggest; the link moves both together */
    private fun sizeControls(s: AquaSettings): Array<View> {
        var mn = (s.sizeMin * 100).roundToInt()
        var mx = (s.sizeMax * 100).roundToInt()
        lateinit var minV: View
        lateinit var maxV: View
        fun set(a: Int, b: Int) {
            mn = a.coerceIn(20, 300); mx = b.coerceIn(mn, 300)
            prefs.edit().putFloat("sizeMin", mn / 100f).putFloat("sizeMax", mx / 100f).apply()
            @Suppress("UNCHECKED_CAST")
            (minV.tag as? (Int) -> Unit)?.invoke(mn)
            @Suppress("UNCHECKED_CAST")
            (maxV.tag as? (Int) -> Unit)?.invoke(mx)
        }
        minV = number(R.drawable.ic_size, "Smallest fish", mn, 20, 300, 5, { "$it%" }, battery = 0) { v ->
            if (prefs.getBoolean("sizeLink", false)) { val d = v - mn; set(v, mx + d) } else set(v.coerceAtMost(mx), mx)
        }
        maxV = number(R.drawable.ic_size, "Biggest fish", mx, 20, 300, 5, { "$it%" }, battery = 0) { v ->
            if (prefs.getBoolean("sizeLink", false)) { val d = v - mx; set(mn + d, v) } else set(mn, v.coerceAtLeast(mn))
        }
        val link = toggle(R.drawable.ic_link, "Link smallest and biggest", prefs.getBoolean("sizeLink", false), battery = 0) { put("sizeLink", it) }
        return arrayOf(minV, divider(), link, divider(), maxV)
    }

    /** a small round button with the dice icon (long press: what it does) */
    private fun diceButton(label: String, on: () -> Unit) = ImageView(this).apply {
        setImageResource(R.drawable.ic_dice)
        imageTintList = ColorStateList.valueOf(ui.accent)
        background = round(ui.chip, 12f)
        setPadding(px(8), px(8), px(8), px(8))
        contentDescription = label
        layoutParams = LinearLayout.LayoutParams(px(40), px(40))
        setOnClickListener {
            on()
            android.widget.Toast.makeText(this@MainActivity, label, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    /** a color square showing the color in use; tap to change it */
    private fun swatchButton(key: String, def: Int, title: String, after: ((Int) -> Unit)? = null): View {
        val sw = Swatch(this, prefs.getInt(key, def), ui.line)
        sw.layoutParams = LinearLayout.LayoutParams(px(38), px(38))
        sw.setOnClickListener {
            editColor(title, prefs.getInt(key, def)) { c ->
                put(key, c)
                sw.color = c
                sw.invalidate()
                after?.invoke(c)
            }
        }
        return sw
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
     * A number setting: − value + on the right and a slider below. Tap the value to type a new
     * one right there (the cursor stays in the box, no popup); Done or tapping elsewhere saves it.
     * [raw] is what you type (the number without its unit), [parse] reads it back.
     */
    private fun number(
        iconRes: Int, title: String, value: Int, min: Int, max: Int, step: Int, fmt: (Int) -> String,
        raw: (Int) -> String = { it.toString() },
        parse: (String) -> Int? = { it.trim().replace(',', '.').toFloatOrNull()?.roundToInt() },
        battery: Int = -1,
        onSet: (Int) -> Unit,
    ): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var cur = value.coerceIn(min, max)
        lateinit var bar: SeekBar
        val v = EditText(this).apply {
            setText(fmt(cur))
            textSize = 14f
            setTextColor(ui.accent)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            minWidth = px(64)
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            background = round(ui.chip, 10f)
            setPadding(px(6), px(6), px(6), px(6))
            highlightColor = (ui.accent and 0x00FFFFFF) or 0x55000000
        }
        fun show() { if (v.hasFocus()) v.setText(raw(cur)) else v.setText(fmt(cur)) }
        fun set(n: Int, fromBar: Boolean = false) {
            cur = n.coerceIn(min, max)
            show()
            if (!fromBar) bar.progress = cur - min
            onSet(cur)
        }
        fun commit() {
            parse(v.text.toString())?.let { if (it != cur) set(it) }
            show()
        }
        v.setOnFocusChangeListener { _, has ->
            if (has) { v.setText(raw(cur)); v.post { v.selectAll() } } else commit()
        }
        v.setOnEditorActionListener { _, a, ev ->
            val enter = ev != null && ev.keyCode == android.view.KeyEvent.KEYCODE_ENTER && ev.action == android.view.KeyEvent.ACTION_DOWN
            if (a == android.view.inputmethod.EditorInfo.IME_ACTION_DONE || enter) {
                commit()
                v.clearFocus()
                (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(v.windowToken, 0)
                true
            } else false
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(arrow("−") { set(cur - step) })
            addView(v)
            addView(arrow("+") { set(cur + step) })
        }
        box.addView(row(iconRes, title, controls, battery))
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
        // lets other settings move this one (size link) without calling onSet again
        box.tag = { n: Int -> cur = n.coerceIn(min, max); show(); bar.progress = cur - min }
        return box
    }

    /** outline width in half dp steps (typed as e.g. 1.5) */
    private fun halfDp(iconRes: Int, title: String, value: Float, battery: Int = -1, onSet: (Float) -> Unit): View =
        number(iconRes, title, (value * 2).roundToInt(), 0, 8, 1, { if (it == 0) "Off" else "${it / 2f} dp" },
            raw = { (it / 2f).toString().removeSuffix(".0") },
            parse = { t -> t.trim().replace(',', '.').toFloatOrNull()?.let { (it * 2).roundToInt() } }, battery = battery) { onSet(it / 2f) }

    /** A setting with fixed steps (fps, pixel size): − value + and a slider over the steps. */
    private fun steps(iconRes: Int, title: String, values: List<Int>, value: Int, fmt: (Int) -> String, battery: Int = -1, onSet: (Int) -> Unit): View {
        val start = values.indexOf(value).coerceAtLeast(0)
        return number(iconRes, title, start, 0, values.size - 1, 1, { fmt(values[it]) },
            raw = { values[it].toString() },
            parse = { t -> t.trim().toFloatOrNull()?.let { typed -> values.indices.minByOrNull { kotlin.math.abs(values[it] - typed) } } }, battery = battery) { onSet(values[it]) }
    }

    private fun segmented(iconRes: Int, title: String, options: List<String>, selected: Int, battery: Int = -1, onSet: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(row(iconRes, title, null, battery))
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
    private fun toggle(iconRes: Int, title: String, on: Boolean, battery: Int = -1, onSet: (Boolean) -> Unit): View {
        val sw = Switch(this).apply {
            isChecked = on
            thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(ui.accent, ui.sub))
            trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf((ui.accent and 0x00FFFFFF) or 0x66000000, ui.line))
            setOnCheckedChangeListener { _, v -> onSet(v) }
        }
        return row(iconRes, title, sw, battery).apply {
            setPadding(0, px(10), 0, px(10))
            setOnClickListener { sw.toggle() }
        }
    }

    companion object {
        /** what the Reset button of each group puts back */
        private val GROUPS = mapOf(
            "Fish" to listOf("fishOpacity", "count", "sizeMin", "sizeMax", "sizeLink", "sizeStyle", "mix", "randomShares", "species2"),
            "Schools of tiny fish" to listOf("schools", "schoolSize", "schoolScale", "schoolColors", "foodThief"),
            "Fish details" to listOf("eyes", "mouth", "fishOutline", "fishOutlineColor"),
            "Behaviour" to listOf("chase", "surface", "kiss", "nibble", "rest"),
            "How they move" to listOf("motLively", "motPersonality", "motStyle", "motCurves", "motIdle", "motSocial", "motHome", "motEnergy"),
            "Colors" to listOf("palette", "custom"),
            "Colors of one type" to listOf("typeColors"),
            "Deep look on the fish" to listOf("fishFx", "fishLink", "fishTint", "fishBlur", "fishLight", "fishWater", "deepWobble"),
            "Plants" to listOf("plantOpacity", "plantCount", "plantSize", "plantTypes", "growth", "plantDrift", "driftStyle", "plantPlace", "plantShade", "plantOutline", "plantOutlineColor"),
            "Pond floor" to listOf("floorOpacity", "decorCount", "decorSize", "decorTypes", "decorPlace", "decorHang"),
            "Deep under water" to listOf("waterColor", "floorTint", "floorBlur", "floorWobble", "caustics", "bubbles"),
            "Ripples" to listOf("ripples", "rippleBend", "rippleRate", "rippleSpeed", "fishToRipple"),
            "Touch" to listOf("reactTouch", "touchStyle", "tapCall", "touchRipple", "plantPush", "plantPushPower", "touchCooldown"),
            "Weather" to listOf("weather", "rainAmount", "wind", "waterLight"),
            "Water sound" to listOf("sound", "soundVol"),
            "Life around the pond" to listOf("style", "depth25", "persp", "rays", "glints", "dayCycle", "season", "seasonAmount", "butterflies", "bird", "visitors", "koiJump", "rareVisitor"),
            "View" to listOf("viewMode", "waterLevel", "tankTint"),
            "Layout" to listOf("areaTop", "areaBottom", "areaLeft", "areaRight", "edgeRing", "edgeThick", "edgeTop", "edgeBottom", "edgeLeft", "edgeRight"),
            "Shadow" to listOf("shadowOn", "sideShadow", "shadowDist", "shadowAngle", "shadowBlur", "shadowDark"),
            "Display" to listOf("opacity", "aodShow", "aodDim", "pixel", "pixelMode", "pixelSize"),
            "Battery" to listOf("smartFps", "lowBattery", "pauseFullscreen", "fps", "pauseInSaver"),
        )
        private val OUTLINE_COLORS = listOf(0xFF111111.toInt(), 0xFFFFFFFF.toInt(), 0xFF1F3B1F.toInt(), 0xFF4A3426.toInt(), 0xFF1C2A4A.toInt(), 0xFFE0B040.toInt())
    }

    /** a beveled square color swatch (light top-left edge, dark bottom-right edge) */
    private class Swatch(ctx: Context, var color: Int, private val edge: Int) : View(ctx) {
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
