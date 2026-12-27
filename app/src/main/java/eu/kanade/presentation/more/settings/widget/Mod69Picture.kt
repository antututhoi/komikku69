package eu.kanade.presentation.more.settings.widget

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.materialkolor.PaletteStyle
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.theme.colorscheme.CustomColorScheme
import eu.kanade.presentation.reader.mod69Cross
import eu.kanade.presentation.reader.mod69Zone
import eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import eu.kanade.tachiyomi.ui.reader.touch.Mod69TouchLayout
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation.NavigationRegion
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.DisabledNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.EdgeNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.KindlishNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.LNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.Mod69ZonesNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.RightAndLeftNavigation
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.abs

// KMK -->
/** 69 mod: draws the small picture of one option. Everything is measured from the size it gets. */
class Mod69Picture(
    /** Plays once when it is tapped. */
    val isMoving: Boolean = false,
    /** Shows touch zones, so the colours need an explanation. */
    val hasZones: Boolean = false,
    val draw: DrawScope.(value: Any?, colours: Colours, progress: Float) -> Unit,
) {
    class Colours(val frame: Color, val line: Color, val page: Color, val strong: Color, val ink: Color)

    companion object {
        val zoneNames = listOf(
            NavigationRegion.PREV to MR.strings.nav_zone_prev,
            NavigationRegion.MENU to MR.strings.action_menu,
            NavigationRegion.NEXT to MR.strings.nav_zone_next,
            NavigationRegion.LEFT to MR.strings.nav_zone_left,
            NavigationRegion.RIGHT to MR.strings.nav_zone_right,
        )

        /** The same colours as the zones over the page. */
        fun colourOf(region: NavigationRegion) = Color(region.color).copy(alpha = 1f)

        /** The picture for a setting, or null when it has none and stays a normal list. */
        @Composable
        fun of(key: String): Mod69Picture? {
            val preferences = remember { Injekt.get<ReaderPreferences>() }
            return when (key) {
                "reader_navigation_mode_pager", "reader_navigation_mode_webtoon" -> zones(preferences, key.endsWith("webtoon"))
                "reader_tapping_inverted", "reader_tapping_inverted_webtoon" -> invertedZones(preferences, key.endsWith("webtoon"))
                "mod69_background", "pref_reader_theme_key" -> background(preferences)
                "pref_custom_theme_style_key", "pref_theme_cover_based_style_key" -> palette()
                "mod69_app_font" -> font()
                else -> remember(key) { fixed[key] ?: mod69LibraryPictures[key] }
            }
        }

        @Composable
        private fun zones(preferences: ReaderPreferences, isStrip: Boolean): Mod69Picture {
            // drawn again when something about the zones changes
            val functions by preferences.mod69TouchFunctions().collectAsState()
            val grid by preferences.mod69TapGrid().collectAsState()
            val small by preferences.smallerTapZone.collectAsState()
            val invert by (if (isStrip) preferences.webtoonNavInverted else preferences.pagerNavInverted).collectAsState()
            return remember(functions, grid, small, invert, isStrip) {
                val made = mutableMapOf<Int, List<ViewerNavigation.Region>>()
                Mod69Picture(hasZones = true) { value, c, _ ->
                    val mode = value as? Int ?: 0
                    zones(made.getOrPut(mode) { navigation(mode, isStrip).apply { invertMode = invert }.getRegions() }, c)
                }
            }
        }

        @Composable
        private fun invertedZones(preferences: ReaderPreferences, isStrip: Boolean): Mod69Picture {
            val mode by (if (isStrip) preferences.navigationModeWebtoon else preferences.navigationModePager).collectAsState()
            return remember(mode, isStrip) {
                Mod69Picture { value, c, _ ->
                    val invert = value as? ReaderPreferences.TappingInvertMode ?: ReaderPreferences.TappingInvertMode.NONE
                    zones(navigation(mode, isStrip).apply { invertMode = invert }.getRegions(), c)
                }
            }
        }

        /** The colours a style really gives. */
        @Composable
        private fun palette(): Mod69Picture {
            val ui = remember { Injekt.get<UiPreferences>() }
            val seed by ui.colorTheme.collectAsState()
            val isDark = isSystemInDarkTheme()
            return remember(seed, isDark) {
                val made = mutableMapOf<PaletteStyle, ColorScheme>()
                Mod69Picture { value, c, _ ->
                    val style = value as? PaletteStyle ?: return@Mod69Picture
                    val scheme = made.getOrPut(style) {
                        CustomColorScheme.generateColorSchemeFromSeed(seed = Color(seed), style = style, dark = isDark)
                    }
                    val d = size.width
                    val at = Offset(0f, (size.height - d) / 2)
                    val box = Size(d, d)
                    drawArc(scheme.primary, 180f, 180f, true, at, box)
                    drawArc(scheme.secondary, 90f, 90f, true, at, box)
                    drawArc(scheme.tertiary, 0f, 90f, true, at, box)
                    val line = 2.dp.toPx()
                    drawLine(c.frame, Offset(0f, size.height / 2), Offset(d, size.height / 2), line)
                    drawLine(c.frame, Offset(d / 2, size.height / 2), Offset(d / 2, at.y + d), line)
                    drawCircle(scheme.primaryContainer, d * 0.17f, Offset(d / 2, size.height / 2))
                }
            }
        }

        @Composable
        private fun font(): Mod69Picture = remember {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
            Mod69Picture { value, c, _ ->
                paint.typeface = when (value) {
                    "serif" -> Typeface.SERIF
                    "mono" -> Typeface.MONOSPACE
                    "default" -> Typeface.DEFAULT
                    else -> Typeface.create(
                        when (value) {
                            "condensed" -> "sans-serif-condensed"
                            "light" -> "sans-serif-light"
                            "medium" -> "sans-serif-medium"
                            else -> value.toString()
                        },
                        Typeface.NORMAL,
                    )
                }
                paint.color = c.ink.toArgb()
                paint.textSize = size.width * 0.62f
                val middle = size.height / 2 - (paint.ascent() + paint.descent()) / 2
                drawContext.canvas.nativeCanvas.drawText("Aa", size.width / 2, middle, paint)
            }
        }

        @Composable
        private fun background(preferences: ReaderPreferences): Mod69Picture {
            val own by preferences.mod69Background().collectAsState()
            return remember(own) {
                Mod69Picture { value, c, _ ->
                    val light = Color.White
                    val dark = Color(0xFF202125)
                    val fill = when (value) {
                        0, 3 -> light
                        1 -> Color.Black
                        2 -> dark
                        else -> Color(own)
                    }
                    screen(c, fill)
                    if (value == 3) {
                        val half = Path().apply {
                            moveTo(size.width, 0f)
                            lineTo(size.width, size.height)
                            lineTo(0f, size.height)
                            close()
                        }
                        val r = inner()
                        clipRect(r.left, r.top, r.right, r.bottom) { drawPath(half, dark) }
                    }
                    page(centred(0.62f, 0.58f), c)
                }
            }
        }

        private fun navigation(mode: Int, isStrip: Boolean): ViewerNavigation = when (mode) {
            1 -> LNavigation()
            2 -> KindlishNavigation()
            3 -> EdgeNavigation()
            4 -> RightAndLeftNavigation()
            5 -> DisabledNavigation()
            else -> Mod69TouchLayout.of(mode)?.let { Mod69ZonesNavigation(it, rightToLeft = false) }
                ?: if (isStrip) LNavigation() else RightAndLeftNavigation()
        }

        private val fixed: Map<String, Mod69Picture> = mapOf(
            "pref_default_reading_mode_key" to Mod69Picture { value, c, _ -> readingMode(value as Int, c) },
            "pref_image_scale_type_key" to Mod69Picture { value, c, _ -> scaleType(value as Int, c) },
            "mod69_strip_fit" to Mod69Picture { value, c, _ -> scaleType(value as Int, c) },
            "pref_zoom_start_key" to Mod69Picture { value, c, _ -> zoomStart(value as Int, c) },
            "pref_default_orientation_type_key" to Mod69Picture { value, c, _ -> orientation(value as Int, c) },
            "page_layout" to Mod69Picture { value, c, _ -> pageLayout(value as Int, c) },
            "center_margin_type" to Mod69Picture { value, c, _ -> centreMargin(value as Int, c) },
            "pref_webtoon_scale_type_key" to Mod69Picture { value, c, _ ->
                screen(c)
                val r = inner()
                val ratio = (value as ReaderPreferences.WebtoonScaleType).ratio
                val width = if (ratio == 0f) r.width else (r.height * ratio * 0.72f).coerceAtMost(r.width)
                page(Rect(Offset(r.center.x - width / 2, r.top), Size(width, r.height)), c)
            },
            "mod69_page_transition" to Mod69Picture(isMoving = true) { value, c, t -> transition(value as String, c, t) },
            "mod69_sideways_strip" to Mod69Picture { value, c, _ -> sideways(value as String, c) },
            "mod69_zones_show" to Mod69Picture { value, c, _ ->
                screen(c)
                val r = inner()
                page(r, c)
                val style = value as String
                val side = r.width * 0.3f
                val zones = listOf(
                    Rect(r.left, r.top, r.left + side, r.bottom),
                    Rect(r.left + side, r.top, r.right - side, r.top + r.height / 2),
                    Rect(r.left + side, r.top + r.height / 2, r.right - side, r.bottom),
                    Rect(r.right - side, r.top, r.right, r.bottom),
                )
                zones.forEach { mod69Zone(it, style, gap = 1.5.dp.toPx(), corner = 4.dp.toPx()) }
                if (style == "crosses") {
                    zones.flatMap { listOf(it.topLeft, it.topRight, it.bottomLeft, it.bottomRight) }.distinct()
                        .forEach { mod69Cross(it, 3.dp.toPx()) }
                }
            },
            "mod69_menu_place" to Mod69Picture { value, c, _ -> menuPlace(value as String, c) },
            "mod69_full_kind" to Mod69Picture { value, c, _ ->
                screen(c)
                val r = inner()
                page(Rect(r.left, r.top + r.height * 0.14f, r.right, r.bottom - r.height * 0.14f), c)
                if (value == "nav") {
                    dot(Offset(r.left + r.width * 0.12f, r.top + r.height * 0.05f), r.width * 0.05f, c.strong)
                    bar(Rect(r.right - r.width * 0.3f, r.top + r.height * 0.02f, r.right, r.top + r.height * 0.08f), c.strong)
                }
                if (value == "status") {
                    val y = r.bottom - r.height * 0.05f
                    bar(Rect(r.center.x - r.width * 0.25f, y - r.height * 0.02f, r.center.x + r.width * 0.25f, y + r.height * 0.02f), c.strong)
                }
            },
            "mod69_walk" to Mod69Picture { value, c, _ -> walk(value as String, c) },
            "mod69_force_move" to Mod69Picture { value, c, _ ->
                screen(c)
                val r = inner()
                page(r, c)
                if (value != "v") doubleArrow(Offset(r.left + r.width * 0.12f, r.center.y), Offset(r.right - r.width * 0.12f, r.center.y), c.ink)
                if (value != "h") doubleArrow(Offset(r.center.x, r.top + r.height * 0.16f), Offset(r.center.x, r.bottom - r.height * 0.16f), c.ink)
            },
            "mod69_gesture" to Mod69Picture { value, c, _ -> gesture(value as String, c) },
            "mod69_text_colour" to Mod69Picture { value, c, _ ->
                screen(c, Color(0xFF777777))
                val r = inner()
                val colour = when (value) {
                    "white" -> Color.White
                    "black" -> Color.Black
                    "grey" -> Color(0xFFBDBDBD)
                    else -> c.strong
                }
                listOf(0.3f to 0.7f, 0.5f to 0.5f, 0.7f to 0.62f).forEach { (y, w) ->
                    val top = r.top + r.height * y - r.height * 0.045f
                    bar(Rect(r.center.x - r.width * w / 2, top, r.center.x + r.width * w / 2, top + r.height * 0.09f), colour)
                }
            },
            "pref_reader_flash_mode" to Mod69Picture { value, c, _ ->
                val first = if (value == ReaderPreferences.FlashColor.BLACK) Color.Black else Color.White
                screen(c, first)
                if (value == ReaderPreferences.FlashColor.WHITE_BLACK) {
                    val r = inner()
                    drawRect(Color.Black, Offset(r.left, r.center.y), Size(r.width, r.height / 2))
                }
            },
            "mod69_strip_gap" to Mod69Picture { value, c, _ ->
                val gap = size.height * (value as Int) / 100f
                val half = (size.height - gap) / 2
                page(Rect(0f, 0f, size.width, half), c)
                page(Rect(0f, half + gap, size.width, size.height), c)
            },
        )

        // ---- parts

        private val DrawScope.thin get() = 1.5.dp.toPx()

        /** The free area inside the drawn screen. */
        private fun DrawScope.inner(): Rect {
            val gap = 4.dp.toPx()
            return Rect(gap, gap, size.width - gap, size.height - gap)
        }

        private fun DrawScope.centred(w: Float, h: Float): Rect {
            val r = inner()
            val s = Size(r.width * w, r.height * h)
            return Rect(Offset(r.center.x - s.width / 2, r.center.y - s.height / 2), s)
        }

        private fun DrawScope.screen(c: Colours, fill: Color? = null) {
            val half = thin / 2
            val corner = CornerRadius(5.dp.toPx())
            val box = Size(size.width - thin, size.height - thin)
            if (fill != null) drawRoundRect(fill, Offset(half, half), box, corner)
            drawRoundRect(c.line.copy(alpha = 0.6f), Offset(half, half), box, corner, style = Stroke(thin))
        }

        private fun DrawScope.bar(r: Rect, colour: Color) =
            drawRoundRect(colour, r.topLeft, r.size, CornerRadius(minOf(r.width, r.height) / 2))

        private fun DrawScope.dot(at: Offset, radius: Float, colour: Color) = drawCircle(colour, radius, at)

        /** A manga page with three panels. */
        private fun DrawScope.page(r: Rect, c: Colours, colour: Color = c.page, alpha: Float = 1f) {
            if (r.width <= 0f || r.height <= 0f) return
            drawRoundRect(colour, r.topLeft, r.size, CornerRadius(2.dp.toPx()), alpha = alpha)
            val g = minOf(r.width, r.height) * 0.09f
            if (g < 1.dp.toPx()) return
            val ink = c.frame.copy(alpha = 0.55f)
            val middle = r.top + r.height * 0.42f
            val split = r.left + r.width * 0.55f
            listOf(
                Rect(r.left + g, r.top + g, r.right - g, middle),
                Rect(r.left + g, middle + g, split, r.bottom - g),
                Rect(split + g, middle + g, r.right - g, r.bottom - g),
            ).forEach { if (it.width > 0 && it.height > 0) drawRect(ink, it.topLeft, it.size, alpha = alpha) }
        }

        private fun DrawScope.dashed(r: Rect, colour: Color) = drawRoundRect(
            colour,
            r.topLeft,
            r.size,
            CornerRadius(3.dp.toPx()),
            style = Stroke(thin, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx()))),
        )

        private fun DrawScope.arrow(from: Offset, to: Offset, colour: Color) {
            val width = 2.dp.toPx()
            drawLine(colour, from, to, width, StrokeCap.Round)
            head(from, to, colour)
        }

        private fun DrawScope.head(from: Offset, to: Offset, colour: Color) {
            val length = (to - from).getDistance()
            if (length < 1f) return
            val dir = (to - from) / length
            val side = Offset(-dir.y, dir.x)
            val reach = 3.5.dp.toPx()
            val path = Path().apply {
                val a = to - dir * reach + side * reach
                val b = to - dir * reach - side * reach
                moveTo(a.x, a.y)
                lineTo(to.x, to.y)
                lineTo(b.x, b.y)
            }
            drawPath(path, colour, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        private fun DrawScope.doubleArrow(from: Offset, to: Offset, colour: Color) {
            arrow(from, to, colour)
            head(to, from, colour)
        }

        // ---- pictures

        private fun DrawScope.zones(regions: List<ViewerNavigation.Region>, c: Colours) {
            val gap = 1.dp.toPx()

            fun part(l: Float, t: Float, r: Float, b: Float, colour: Color) {
                val box = Rect(l * size.width, t * size.height, r * size.width, b * size.height)
                // the frame colour under it keeps a free line where one zone lies on top of another
                drawRect(c.frame, box.topLeft, box.size)
                val shown = box.deflate(gap)
                if (shown.width > 0 && shown.height > 0) drawRoundRect(colour, shown.topLeft, shown.size, CornerRadius(3.dp.toPx()))
            }
            part(0f, 0f, 1f, 1f, colourOf(NavigationRegion.MENU))
            // the first one wins, so it is drawn last
            regions.reversed().forEach {
                part(it.rectF.left, it.rectF.top, it.rectF.right.coerceAtMost(1f), it.rectF.bottom.coerceAtMost(1f), colourOf(it.type))
            }
        }

        private fun DrawScope.readingMode(flag: Int, c: Colours) {
            val w = size.width
            val h = size.height
            when (ReadingMode.fromPreference(flag)) {
                ReadingMode.DEFAULT -> dashed(Rect(w * 0.12f, h * 0.12f, w * 0.88f, h * 0.88f), c.line)
                ReadingMode.LEFT_TO_RIGHT, ReadingMode.RIGHT_TO_LEFT -> {
                    page(Rect(w * 0.12f, 0f, w * 0.88f, h * 0.74f), c)
                    val left = Offset(w * 0.18f, h * 0.9f)
                    val right = Offset(w * 0.82f, h * 0.9f)
                    if (flag == ReadingMode.LEFT_TO_RIGHT.flagValue) arrow(left, right, c.ink) else arrow(right, left, c.ink)
                }
                ReadingMode.VERTICAL -> {
                    page(Rect(0f, h * 0.12f, w * 0.68f, h * 0.88f), c)
                    arrow(Offset(w * 0.87f, h * 0.2f), Offset(w * 0.87f, h * 0.8f), c.ink)
                }
                ReadingMode.WEBTOON, ReadingMode.CONTINUOUS_VERTICAL -> {
                    val gap = if (flag == ReadingMode.WEBTOON.flagValue) 0f else h * 0.05f
                    val each = (h - gap * 2) / 3
                    repeat(3) {
                        val top = it * (each + gap)
                        val colour = if (gap == 0f && it == 1) c.page.copy(alpha = 0.7f) else c.page
                        drawRect(colour, Offset(0f, top), Size(w * 0.68f, each))
                    }
                    arrow(Offset(w * 0.87f, h * 0.2f), Offset(w * 0.87f, h * 0.8f), c.ink)
                }
            }
        }

        private fun DrawScope.scaleType(type: Int, c: Colours) {
            screen(c)
            val r = inner()
            clipRect(r.left, r.top, r.right, r.bottom) {
                when (type) {
                    2 -> {
                        page(r, c)
                        val x = r.width * 0.16f
                        val y = r.height * 0.13f
                        doubleArrow(Offset(r.left + x, r.top + y), Offset(r.right - x, r.bottom - y), c.ink)
                    }
                    3 -> {
                        page(centred(1f, 0.82f), c)
                        doubleArrow(Offset(r.left + r.width * 0.12f, r.center.y), Offset(r.right - r.width * 0.12f, r.center.y), c.ink)
                    }
                    4 -> {
                        page(centred(0.78f, 1f), c)
                        doubleArrow(Offset(r.center.x, r.top + r.height * 0.1f), Offset(r.center.x, r.bottom - r.height * 0.1f), c.ink)
                    }
                    5 -> page(centred(0.44f, 0.4f), c)
                    6 -> {
                        page(centred(1f, 0.82f), c)
                        doubleArrow(Offset(r.left + r.width * 0.12f, r.center.y), Offset(r.right - r.width * 0.12f, r.center.y), c.ink)
                        doubleArrow(Offset(r.center.x, r.top + r.height * 0.18f), Offset(r.center.x, r.bottom - r.height * 0.18f), c.ink)
                    }
                    else -> page(centred(0.8f, 0.76f), c)
                }
            }
        }

        /** A wide page, with the part that is seen first. */
        private fun DrawScope.zoomStart(start: Int, c: Colours) {
            val wide = Rect(0f, size.height * 0.24f, size.width, size.height * 0.76f)
            page(wide, c)
            val w = wide.width * 0.42f
            val left = when (start) {
                2 -> 0f
                3 -> wide.width - w
                else -> (wide.width - w) / 2
            }
            val half = 1.dp.toPx()
            val seen = Rect(left, wide.top, left + w, wide.bottom).deflate(half)
            if (start == 1) {
                doubleArrow(Offset(wide.width * 0.15f, size.height * 0.9f), Offset(wide.width * 0.85f, size.height * 0.9f), c.ink)
                dashed(seen, c.strong)
            } else {
                drawRoundRect(c.strong, seen.topLeft, seen.size, CornerRadius(3.dp.toPx()), style = Stroke(2.dp.toPx()))
            }
        }

        private fun DrawScope.orientation(flag: Int, c: Colours) {
            val kind = ReaderOrientation.fromPreference(flag)
            val isWide = kind == ReaderOrientation.LANDSCAPE || kind == ReaderOrientation.LOCKED_LANDSCAPE ||
                kind == ReaderOrientation.REVERSE_LANDSCAPE
            val long = size.height * 0.8f
            val short = size.width * 0.66f
            val box = if (isWide) Size(size.width, short) else Size(short, long)
            val r = Rect(Offset((size.width - box.width) / 2, (size.height - box.height) / 2), box).deflate(thin)
            if (kind == ReaderOrientation.DEFAULT) {
                dashed(r, c.line)
                return
            }
            drawRoundRect(c.page, r.topLeft, r.size, CornerRadius(5.dp.toPx()))
            drawRoundRect(c.line, r.topLeft, r.size, CornerRadius(5.dp.toPx()), style = Stroke(thin))
            val camera = 1.6.dp.toPx()
            val edge = 5.dp.toPx()
            val at = when (kind) {
                ReaderOrientation.REVERSE_PORTRAIT -> Offset(r.center.x, r.bottom - edge)
                ReaderOrientation.REVERSE_LANDSCAPE -> Offset(r.right - edge, r.center.y)
                else -> if (isWide) Offset(r.left + edge, r.center.y) else Offset(r.center.x, r.top + edge)
            }
            dot(at, camera, c.ink)
            when (kind) {
                ReaderOrientation.LOCKED_PORTRAIT, ReaderOrientation.LOCKED_LANDSCAPE -> {
                    val b = 9.dp.toPx()
                    drawRoundRect(c.ink, Offset(r.center.x - b / 2, r.center.y - b * 0.2f), Size(b, b * 0.8f), CornerRadius(b * 0.15f))
                    drawArc(
                        c.ink,
                        180f,
                        180f,
                        false,
                        Offset(r.center.x - b * 0.3f, r.center.y - b * 0.6f),
                        Size(b * 0.6f, b * 0.8f),
                        style = Stroke(thin),
                    )
                }
                ReaderOrientation.FREE -> {
                    val a = 6.dp.toPx()
                    // most of a circle, open at the bottom right, turning with the clock
                    drawArc(c.ink, 90f, 270f, false, r.center - Offset(a, a), Size(a * 2, a * 2), style = Stroke(thin, cap = StrokeCap.Round))
                    val end = r.center + Offset(a, 1.dp.toPx())
                    head(end - Offset(0f, a), end, c.ink)
                }
                else -> Unit
            }
        }

        private fun DrawScope.pageLayout(layout: Int, c: Colours) {
            val w = size.width
            val h = size.height
            val g = w * 0.04f
            when (layout) {
                0 -> page(Rect(w * 0.14f, h * 0.14f, w * 0.86f, h * 0.86f), c)
                1 -> {
                    page(Rect(0f, h * 0.25f, w / 2 - g / 2, h * 0.75f), c)
                    page(Rect(w / 2 + g / 2, h * 0.25f, w, h * 0.75f), c)
                }
                else -> {
                    page(Rect(w * 0.32f, 0f, w * 0.68f, h * 0.44f), c)
                    page(Rect(w * 0.14f, h * 0.56f, w / 2 - g / 2, h), c)
                    page(Rect(w / 2 + g / 2, h * 0.56f, w * 0.86f, h), c)
                }
            }
        }

        private fun DrawScope.centreMargin(type: Int, c: Colours) {
            val w = size.width
            val h = size.height
            val pages = Rect(0f, h * 0.02f, w, h * 0.46f)
            val wide = Rect(0f, h * 0.54f, w, h * 0.98f)
            listOf(pages to (type == 1 || type == 3), wide to (type == 2 || type == 3)).forEachIndexed { i, (r, hasGap) ->
                val g = if (hasGap) w * 0.2f else 0f
                val left = Rect(r.left, r.top, r.center.x - g / 2, r.bottom)
                val right = Rect(r.center.x + g / 2, r.top, r.right, r.bottom)
                if (i == 0) {
                    // two pages next to each other
                    page(left, c)
                    page(right, c)
                } else {
                    // one wide picture
                    drawRect(c.page, left.topLeft, left.size)
                    drawRect(c.page, right.topLeft, right.size)
                    if (!hasGap) dashed(Rect(r.center.x, r.top, r.center.x + 0.5f, r.bottom), c.line)
                }
            }
        }

        private fun DrawScope.transition(kind: String, c: Colours, t: Float) {
            screen(c)
            val r = inner()
            val old = c.page
            val new = c.strong
            fun moved(x: Float) = r.translate(x * r.width, 0f)
            fun scaled(s: Float) = Rect(r.center - Offset(r.width * s / 2, r.height * s / 2), Size(r.width * s, r.height * s))
            clipRect(r.left, r.top, r.right, r.bottom) {
                when (kind) {
                    "fade" -> {
                        page(r, c, old)
                        page(r, c, new, alpha = t)
                    }
                    "cover" -> {
                        page(r, c, old)
                        page(moved(1f - t), c, new)
                    }
                    "stack" -> {
                        page(scaled(0.7f + 0.3f * t), c, new)
                        page(moved(-t), c, old)
                    }
                    "zoom" -> {
                        page(moved(1f - t).let { b -> Rect(b.center - Offset(r.width * t / 2, r.height * t / 2), Size(r.width * t, r.height * t)) }, c, new)
                        page(
                            moved(-t).let { b ->
                                val s = 1f - t
                                Rect(b.center - Offset(r.width * s / 2, r.height * s / 2), Size(r.width * s, r.height * s))
                            },
                            c,
                            old,
                        )
                    }
                    "cube" -> {
                        val edge = r.right - r.width * t
                        val near = r.height * 0.12f
                        side(Offset(r.left, r.top + near * t), Offset(edge, r.top), Offset(edge, r.bottom), Offset(r.left, r.bottom - near * t), old)
                        side(Offset(edge, r.top), Offset(r.right, r.top + near * (1 - t)), Offset(r.right, r.bottom - near * (1 - t)), Offset(edge, r.bottom), new)
                    }
                    "curl" -> {
                        page(r, c, new)
                        val fold = r.right - r.width * t
                        clipRect(r.left, r.top, fold, r.bottom) { page(r, c, old) }
                        val edge = (fold - r.width * t).coerceAtLeast(r.left)
                        drawRect(c.line, Offset(edge, r.top), Size((fold - edge).coerceAtLeast(0f), r.height))
                    }
                    "flip" -> {
                        val turn = abs(1f - 2f * t).coerceAtLeast(0.06f)
                        val w = r.width * turn
                        page(Rect(Offset(r.center.x - w / 2, r.top), Size(w, r.height)), c, if (t < 0.5f) old else new)
                    }
                    else -> {
                        page(moved(-t), c, old)
                        page(moved(1f - t), c, new)
                    }
                }
            }
        }

        private fun DrawScope.side(a: Offset, b: Offset, d: Offset, e: Offset, colour: Color) = drawPath(
            Path().apply {
                moveTo(a.x, a.y)
                lineTo(b.x, b.y)
                lineTo(d.x, d.y)
                lineTo(e.x, e.y)
                close()
            },
            colour,
        )

        private fun DrawScope.sideways(kind: String, c: Colours) {
            val w = size.width
            val h = size.height
            if (kind == "off") {
                readingMode(ReadingMode.WEBTOON.flagValue, c)
                return
            }
            repeat(3) {
                val colour = if (it == 1) c.page.copy(alpha = 0.7f) else c.page
                drawRect(colour, Offset(w / 3 * it, h * 0.18f), Size(w / 3, h * 0.5f))
            }
            val left = Offset(w * 0.18f, h * 0.84f)
            val right = Offset(w * 0.82f, h * 0.84f)
            if (kind == "ltr") arrow(left, right, c.ink) else arrow(right, left, c.ink)
        }

        private fun DrawScope.menuPlace(place: String, c: Colours) {
            screen(c)
            val r = inner()
            page(r, c)
            val radius = r.width * 0.13f
            val gap = radius + r.width * 0.08f
            val x = when {
                "left" in place -> r.left + gap
                "right" in place -> r.right - gap
                else -> r.center.x
            }
            val y = when {
                "top" in place -> r.top + gap
                "bottom" in place -> r.bottom - gap
                else -> r.center.y
            }
            dot(Offset(x, y), radius, c.strong)
        }

        private fun DrawScope.walk(kind: String, c: Colours) {
            screen(c)
            val r = inner()
            page(r, c)
            fun at(x: Float, y: Float) = Offset(r.left + r.width * x, r.top + r.height * y)
            fun line(points: List<Offset>) {
                for (i in 0 until points.size - 2) drawLine(c.ink, points[i], points[i + 1], 2.dp.toPx(), StrokeCap.Round)
                arrow(points[points.size - 2], points.last(), c.ink)
            }
            when (kind) {
                "rows" -> line(listOf(at(0.2f, 0.25f), at(0.8f, 0.25f), at(0.2f, 0.75f), at(0.8f, 0.75f)))
                "cols" -> line(listOf(at(0.25f, 0.18f), at(0.25f, 0.82f), at(0.75f, 0.18f), at(0.75f, 0.82f)))
                "down" -> line(listOf(at(0.5f, 0.15f), at(0.5f, 0.85f)))
                else -> line(listOf(at(0.2f, 0.5f), at(0.8f, 0.5f)))
            }
        }

        private fun DrawScope.gesture(kind: String, c: Colours) {
            screen(c)
            val r = inner()
            val finger = r.width * 0.12f
            clipRect(r.left, r.top, r.right, r.bottom) {
                when (kind) {
                    "drag" -> {
                        page(r.translate(-r.width * 0.42f, 0f), c)
                        page(r.translate(r.width * 0.62f, 0f), c, c.strong)
                        dot(Offset(r.center.x, r.bottom - r.height * 0.22f), finger, c.ink)
                    }
                    "swipe" -> {
                        page(r, c)
                        val y = r.bottom - r.height * 0.22f
                        dot(Offset(r.right - r.width * 0.2f, y), finger, c.ink)
                        arrow(Offset(r.right - r.width * 0.4f, y), Offset(r.left + r.width * 0.14f, y), c.ink)
                    }
                    else -> {
                        page(r, c)
                        val m = Offset(r.width * 0.2f, r.width * 0.2f)
                        drawLine(c.ink, r.center - m, r.center + m, 2.dp.toPx(), StrokeCap.Round)
                        drawLine(c.ink, r.center - Offset(m.x, -m.y), r.center + Offset(m.x, -m.y), 2.dp.toPx(), StrokeCap.Round)
                    }
                }
            }
        }
    }
}
// KMK <--
