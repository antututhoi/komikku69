package eu.kanade.tachiyomi.ui.reader.touch

import android.graphics.RectF
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import eu.kanade.tachiyomi.ui.reader.touch.Mod69ReaderFunction as Fn

// KMK -->
enum class Mod69TouchGesture(val id: String, val titleRes: StringResource, val defaultRes: StringResource) {
    TAP("tap", KMR.strings.mod69_touch_tap, KMR.strings.mod69_touch_default_tap),
    LONG("long", KMR.strings.mod69_touch_long, KMR.strings.mod69_touch_default_long),
    DOUBLE("double", KMR.strings.mod69_touch_double, KMR.strings.mod69_touch_default_double),
}

/**
 * 69 mod P2: ways to divide the screen into touch zones (the five of Perfect Viewer, and the user's own 3 x 3 grid).
 * [mode] is the number saved in the "Tap zones" settings. The first zone that contains the finger counts.
 */
enum class Mod69TouchLayout(
    val mode: Int,
    val id: String,
    val titleRes: StringResource,
    val zones: List<RectF>,
    private val defaults: List<Fn>,
) {
    ZONES_11(
        7,
        "s1",
        KMR.strings.mod69_zones_1,
        listOf(
            RectF(0f, 0f, A, T), RectF(A, 0f, B, T), RectF(B, 0f, 1f, T),
            RectF(0f, T, A, U),
            RectF(A, T, B, 0.4f), RectF(A, 0.4f, B, 0.6f), RectF(A, 0.6f, B, U),
            RectF(B, T, 1f, U),
            RectF(0f, U, A, 1f), RectF(A, U, B, 1f), RectF(B, U, 1f, 1f),
        ),
        listOf(
            Fn.FIT_WIDTH, Fn.CHAPTER_LIST, Fn.FIT_HEIGHT,
            Fn.PREV,
            Fn.ZOOM_IN, Fn.MENU, Fn.ZOOM_OUT,
            Fn.NEXT,
            Fn.PREV_CHAPTER, Fn.ALL_PAGES, Fn.NEXT_CHAPTER,
        ),
    ),
    ZONES_5(
        8,
        "s2",
        KMR.strings.mod69_zones_2,
        listOf(
            RectF(0f, 0f, 1f, T),
            RectF(0f, T, A, U),
            RectF(A, T, B, U),
            RectF(B, T, 1f, U),
            RectF(0f, U, 1f, 1f),
        ),
        listOf(Fn.CHAPTER_LIST, Fn.PREV, Fn.MENU, Fn.NEXT, Fn.ALL_PAGES),
    ),
    COLUMNS(
        9,
        "s3",
        KMR.strings.mod69_zones_3,
        listOf(RectF(0f, 0f, A, 1f), RectF(A, 0f, B, 1f), RectF(B, 0f, 1f, 1f)),
        listOf(Fn.PREV, Fn.MENU, Fn.NEXT),
    ),
    MIDDLE_SIDES(
        10,
        "s4",
        KMR.strings.mod69_zones_4,
        listOf(RectF(A, 0.25f, B, 0.75f), RectF(0f, 0f, 0.5f, 1f), RectF(0.5f, 0f, 1f, 1f)),
        listOf(Fn.MENU, Fn.PREV, Fn.NEXT),
    ),
    MIDDLE_HALVES(
        11,
        "s5",
        KMR.strings.mod69_zones_5,
        listOf(RectF(A, 0.25f, B, 0.75f), RectF(0f, 0f, 1f, 0.5f), RectF(0f, 0.5f, 1f, 1f)),
        listOf(Fn.MENU, Fn.PREV, Fn.NEXT),
    ),
    GRID(
        6,
        "grid",
        KMR.strings.mod69_custom_nav,
        List(9) {
            RectF((it % 3) / 3f, (it / 3) / 3f, (it % 3 + 1) / 3f, (it / 3 + 1) / 3f)
        },
        emptyList(),
    ),
    ;

    /** What a tap does when the user hasn't chosen anything for [zone]. */
    fun defaultTap(zone: Int): Fn {
        if (this != GRID) return defaults[zone]
        // the grid used to be saved as nine letters, which still count until a zone is changed
        val letters = Injekt.get<ReaderPreferences>().mod69TapGrid().get().uppercase().padEnd(9, 'M')
        return when (letters[zone]) {
            'P' -> Fn.PREV
            'N' -> Fn.NEXT
            'L' -> Fn.LEFT
            'R' -> Fn.RIGHT
            else -> Fn.MENU
        }
    }

    companion object {
        fun of(mode: Int): Mod69TouchLayout? = entries.find { it.mode == mode }
    }
}

/** Saves the chosen functions as "layout.gesture.zone=function" separated by ";". */
object Mod69TouchFunctions {

    private fun key(layout: Mod69TouchLayout, gesture: Mod69TouchGesture, zone: Int) = "${layout.id}.${gesture.id}.$zone"

    fun parse(saved: String): Map<String, String> = saved.split(";")
        .mapNotNull { part -> part.split("=").takeIf { it.size == 2 }?.let { it[0] to it[1] } }
        .toMap()

    /** The chosen function, or null when the zone does its normal thing. */
    fun chosen(saved: Map<String, String>, layout: Mod69TouchLayout, gesture: Mod69TouchGesture, zone: Int): Fn? =
        Fn.of(saved[key(layout, gesture, zone)])

    fun set(
        preferences: ReaderPreferences,
        layout: Mod69TouchLayout,
        gesture: Mod69TouchGesture,
        zone: Int,
        function: Fn?,
    ) {
        val map = parse(preferences.mod69TouchFunctions().get()).toMutableMap()
        if (function == null) map.remove(key(layout, gesture, zone)) else map[key(layout, gesture, zone)] = function.id
        preferences.mod69TouchFunctions().set(map.entries.joinToString(";") { "${it.key}=${it.value}" })
    }

    fun reset(preferences: ReaderPreferences, layout: Mod69TouchLayout) {
        val map = parse(preferences.mod69TouchFunctions().get()).filterKeys { !it.startsWith("${layout.id}.") }
        preferences.mod69TouchFunctions().set(map.entries.joinToString(";") { "${it.key}=${it.value}" })
        if (layout == Mod69TouchLayout.GRID) preferences.mod69TapGrid().delete()
    }
}

// where Perfect Viewer draws its lines: side columns 28 %, top and bottom strips 16 / 19 %
private const val A = 0.28f
private const val B = 0.72f
private const val T = 0.16f
private const val U = 0.81f
// KMK <--
