package eu.kanade.presentation.more.settings.widget

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.model.TabletUiMode
import eu.kanade.presentation.more.settings.widget.Mod69Picture.Colours
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.service.LibraryPreferences.ChapterSwipeAction

// KMK -->
/** 69 mod: pictures for the library, the entry page and the look of the app. Positions are parts (0..1) of the picture. */
internal val mod69LibraryPictures: Map<String, Mod69Picture> = mapOf(
    "pref_display_mode_library" to Mod69Picture { value, c, _ -> displayMode(value, c) },
    "mod69_entry_look" to Mod69Picture { value, c, _ ->
        if (value == "kaisoku") {
            block(0f, 0f, 1f, 0.42f, c.page)
            block(0.1f, 0.24f, 0.4f, 0.54f, c.strong)
            block(0.48f, 0.3f, 0.9f, 0.36f, c.ink)
            block(0f, 0.62f, 0.7f, 0.68f, c.strong)
            block(0f, 0.62f, 1f, 0.68f, c.page.copy(alpha = 0.5f))
        } else {
            block(0f, 0.04f, 0.38f, 0.42f, c.strong)
            block(0.46f, 0.12f, 1f, 0.19f, c.ink)
            block(0.46f, 0.25f, 0.8f, 0.3f, c.page)
            repeat(3) { dot(0.18f + it * 0.32f, 0.56f, 0.07f, c.page) }
        }
        repeat(3) { block(0f, 0.74f + it * 0.095f, 1f, 0.79f + it * 0.095f, c.page) }
    },
    "mod69_frosted" to Mod69Picture { value, c, _ ->
        phone(c)
        val alpha = when (value) {
            1 -> 0.75f
            2 -> 0.4f
            else -> 1f
        }
        repeat(3) { row -> repeat(2) { block(0.12f + it * 0.4f, 0.08f + row * 0.31f, 0.48f + it * 0.4f, 0.36f + row * 0.31f, c.page) } }
        block(0.07f, 0.76f, 0.93f, 0.95f, c.frame)
        if (alpha < 1f) repeat(2) { block(0.12f + it * 0.4f, 0.76f, 0.48f + it * 0.4f, 0.95f, c.page.copy(alpha = 1f - alpha)) }
        block(0.07f, 0.76f, 0.93f, 0.95f, c.strong.copy(alpha = alpha * 0.55f))
    },
    "mod69_nav_bar_height" to Mod69Picture { value, c, _ ->
        phone(c)
        val height = when (value) {
            56 -> 0.12f
            64 -> 0.17f
            72 -> 0.22f
            else -> 0.27f
        }
        block(0.07f, 0.95f - height, 0.93f, 0.95f, c.page)
        repeat(4) { dot(0.2f + it * 0.2f, 0.95f - height / 2, 0.04f, c.strong) }
    },
    "mod69_start_screen" to Mod69Picture { value, c, _ ->
        phone(c)
        val tabs = listOf("library", "updates", "history", "browse", "more")
        when (value) {
            "library" -> repeat(4) { cover(0.16f + it % 2 * 0.36f, 0.1f + it / 2 * 0.34f, 0.32f, 0.3f, c.page) }
            "updates", "history" -> repeat(4) {
                block(0.16f, 0.1f + it * 0.17f, 0.3f, 0.22f + it * 0.17f, c.page)
                block(0.38f, 0.14f + it * 0.17f, if (value == "updates") 0.84f else 0.68f, 0.18f + it * 0.17f, c.page)
            }
            "browse", "more" -> repeat(5) {
                dot(0.22f, 0.14f + it * 0.135f, 0.045f, c.page)
                block(0.36f, 0.12f + it * 0.135f, if (value == "browse") 0.84f else 0.64f, 0.16f + it * 0.135f, c.page)
            }
            else -> {
                line(c.ink, 0.3f to 0.42f, 0.7f to 0.42f)
                line(c.ink, 0.44f to 0.32f, 0.3f to 0.42f, 0.44f to 0.52f)
            }
        }
        tabs.forEachIndexed { i, tab ->
            val x = 0.18f + i * 0.16f
            if (tab == value) block(x - 0.075f, 0.83f, x + 0.075f, 0.92f, c.strong) else dot(x, 0.875f, 0.03f, c.line)
        }
    },
    "tablet_ui_mode" to Mod69Picture { value, c, _ ->
        // upright on top, sideways below; a side rail means the tablet layout
        val isWideTablet = value != TabletUiMode.NEVER
        val isTallTablet = value == TabletUiMode.ALWAYS
        frame(0.26f, 0f, 0.74f, 0.5f, c)
        if (isTallTablet) block(0.31f, 0.05f, 0.39f, 0.45f, c.strong) else block(0.31f, 0.39f, 0.69f, 0.45f, c.strong)
        frame(0.06f, 0.6f, 0.94f, 0.98f, c)
        if (isWideTablet) block(0.12f, 0.65f, 0.21f, 0.93f, c.strong) else block(0.12f, 0.87f, 0.88f, 0.93f, c.strong)
        if (value == TabletUiMode.AUTOMATIC) line(c.ink, 0.4f to 0.79f, 0.52f to 0.88f, 0.76f to 0.68f)
    },
    "mod69_badge_style" to Mod69Picture { value, c, _ ->
        cover(0.06f, 0.02f, 0.88f, if (value == "bar") 0.84f else 0.96f, c.page)
        when (value) {
            "dot" -> dot(0.24f, 0.13f, 0.08f, c.strong)
            "bar" -> {
                block(0.06f, 0.92f, 0.94f, 0.98f, c.page)
                block(0.06f, 0.92f, 0.5f, 0.98f, c.strong)
            }
            "progress" -> label("12/30", 0.12f, 0.06f, 0.7f, c)
            "percent" -> label("40%", 0.12f, 0.06f, 0.54f, c)
            else -> label("18", 0.12f, 0.06f, 0.42f, c)
        }
    },
    "mod69_title_lines" to Mod69Picture { value, c, _ ->
        val lines = value as? Int ?: 0
        val shown = if (lines == 0) 2 else lines
        cover(0.1f, 0f, 0.8f, 0.92f - shown * 0.11f, c.page)
        repeat(shown) {
            val y = 0.97f - (shown - it) * 0.11f
            block(0.1f, y, if (it == shown - 1 && shown > 1) 0.6f else 0.9f, y + 0.05f, if (lines == 0) c.line.copy(alpha = 0.5f) else c.strong)
        }
    },
    "mod69_grid_spacing" to Mod69Picture { value, c, _ ->
        val gap = (value as? Int ?: 4) / 100f
        val w = (1f - gap) / 2
        repeat(4) { cover(it % 2 * (w + gap), it / 2 * (w + gap * 0.7f), w, (1f - gap * 0.7f) / 2, c.page) }
    },
    "mod69_chapter_grid_columns" to Mod69Picture { value, c, _ ->
        val columns = value as? Int ?: 0
        if (columns == 0) {
            repeat(5) {
                block(0f, 0.03f + it * 0.2f, 0.75f, 0.09f + it * 0.2f, c.strong)
                block(0f, 0.12f + it * 0.2f, 0.45f, 0.15f + it * 0.2f, c.page)
            }
        } else {
            val gap = 0.03f
            val w = (1f - gap * (columns - 1)) / columns
            repeat(columns * 5) {
                val x = it % columns * (w + gap)
                val y = it / columns * 0.205f
                block(x, y, x + w, y + 0.17f, if (it < columns * 2) c.page else c.strong)
            }
        }
    },
    "pref_chapter_swipe_end_action" to Mod69Picture { value, c, _ -> swipe(value, c, toLeft = true) },
    "pref_chapter_swipe_start_action" to Mod69Picture { value, c, _ -> swipe(value, c, toLeft = false) },
    "mod69_row_cover" to Mod69Picture { value, c, _ ->
        // two lines of a list; only the cover grows
        val scale = (value as? Int ?: 100) / 200f
        val w = 0.52f * scale
        val h = 0.44f * scale
        repeat(2) {
            val y = 0.25f + it * 0.5f
            cover(0f, y - h / 2, w, h, c.strong)
            block(w + 0.08f, y - 0.08f, 1f, y - 0.02f, c.page)
            block(w + 0.08f, y + 0.03f, 0.8f, y + 0.08f, c.page)
        }
    },
    "mod69_history_look" to Mod69Picture { value, c, _ ->
        when (value) {
            "detailed" -> repeat(2) {
                val y = it * 0.52f
                cover(0f, y, 0.32f, 0.46f, c.page)
                block(0.42f, y + 0.04f, 1f, y + 0.11f, c.strong)
                block(0.42f, y + 0.19f, 0.82f, y + 0.24f, c.page)
                block(0.42f, y + 0.34f, 0.72f, y + 0.42f, c.page)
            }
            "compact" -> repeat(5) {
                val y = 0.02f + it * 0.2f
                cover(0f, y, 0.16f, 0.15f, c.page)
                block(0.25f, y + 0.05f, if (it % 2 == 0) 1f else 0.8f, y + 0.1f, c.strong)
            }
            "grid" -> repeat(4) {
                val x = it % 2 * 0.52f
                val y = it / 2 * 0.52f
                cover(x, y, 0.48f, 0.36f, c.page)
                block(x, y + 0.4f, x + 0.4f, y + 0.45f, c.strong)
            }
            else -> repeat(4) { cover(it % 2 * 0.52f, it / 2 * 0.52f, 0.48f, 0.48f, c.page) }
        }
    },
    "mod69_duplicate_order" to Mod69Picture { value, c, _ ->
        val widths = when (value) {
            "chapters" -> listOf(1f, 0.75f, 0.5f, 0.25f)
            "az" -> listOf(0.6f, 0.6f, 0.6f, 0.6f)
            else -> listOf(0.6f, 0.9f, 0.4f, 0.75f)
        }
        widths.forEachIndexed { i, w ->
            val y = 0.06f + i * 0.25f
            if (value == "az") text("ACMZ"[i].toString(), 0.14f, y + 0.07f, 0.26f, c.ink)
            val start = if (value == "az") 0.32f else 0f
            block(start, y, start + w, y + 0.14f, c.page)
        }
    },
)

private fun DrawScope.at(x: Float, y: Float) = Offset(x * size.width, y * size.height)

private fun DrawScope.block(l: Float, t: Float, r: Float, b: Float, colour: Color) {
    val box = Rect(at(l, t), at(r, b))
    if (box.width <= 0f || box.height <= 0f) return
    val corner = minOf(box.width, box.height) / 2
    drawRoundRect(colour, box.topLeft, box.size, CornerRadius(minOf(corner, 3.dp.toPx())))
}

private fun DrawScope.cover(x: Float, y: Float, w: Float, h: Float, colour: Color) = block(x, y, x + w, y + h, colour)

private fun DrawScope.dot(x: Float, y: Float, radius: Float, colour: Color) = drawCircle(colour, radius * size.width, at(x, y))

private fun DrawScope.frame(l: Float, t: Float, r: Float, b: Float, c: Colours) {
    val line = 1.5.dp.toPx()
    val box = Rect(at(l, t), at(r, b)).deflate(line / 2)
    drawRoundRect(c.line.copy(alpha = 0.6f), box.topLeft, box.size, CornerRadius(4.dp.toPx()), style = Stroke(line))
}

private fun DrawScope.phone(c: Colours) = frame(0f, 0f, 1f, 1f, c)

private fun DrawScope.line(colour: Color, vararg points: Pair<Float, Float>) {
    val path = Path()
    points.forEachIndexed { i, (x, y) ->
        val p = at(x, y)
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    drawPath(path, colour, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** [height] is a part of the width, so the text keeps its size in any frame. */
private fun DrawScope.text(text: String, x: Float, y: Float, height: Float, colour: Color) {
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = android.graphics.Paint.Align.CENTER
        textSize = height * size.width
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        color = android.graphics.Color.argb(colour.alpha, colour.red, colour.green, colour.blue)
    }
    val p = at(x, y)
    drawContext.canvas.nativeCanvas.drawText(text, p.x, p.y - (paint.ascent() + paint.descent()) / 2, paint)
}

private fun DrawScope.label(text: String, x: Float, y: Float, w: Float, c: Colours) {
    block(x, y, x + w, y + 0.19f, c.strong)
    text(text, x + w / 2, y + 0.095f, 0.21f, c.frame)
}

private fun DrawScope.displayMode(mode: Any?, c: Colours) {
    when (mode) {
        LibraryDisplayMode.CompactGrid -> repeat(4) {
            val x = it % 2 * 0.52f
            val y = it / 2 * 0.52f
            cover(x, y, 0.48f, 0.48f, c.page)
            block(x + 0.05f, y + 0.37f, x + 0.4f, y + 0.42f, c.strong)
        }
        LibraryDisplayMode.ComfortableGrid -> repeat(4) {
            val x = it % 2 * 0.52f
            val y = it / 2 * 0.52f
            cover(x, y, 0.48f, 0.36f, c.page)
            block(x, y + 0.4f, x + 0.4f, y + 0.45f, c.strong)
        }
        LibraryDisplayMode.ComfortableGridPanorama -> repeat(2) {
            val y = it * 0.52f
            cover(0f, y, 1f, 0.36f, c.page)
            block(0f, y + 0.4f, 0.7f, y + 0.45f, c.strong)
        }
        LibraryDisplayMode.List -> repeat(5) {
            val y = 0.02f + it * 0.2f
            cover(0f, y, 0.2f, 0.15f, c.page)
            block(0.3f, y + 0.05f, if (it % 2 == 0) 1f else 0.8f, y + 0.1f, c.strong)
        }
        else -> repeat(4) { cover(it % 2 * 0.52f, it / 2 * 0.52f, 0.48f, 0.48f, c.page) }
    }
}

/** A chapter pushed to one side, with the action that shows up behind it. */
private fun DrawScope.swipe(action: Any?, c: Colours, toLeft: Boolean) {
    listOf(0.02f, 0.8f).forEach { block(0f, it, 1f, it + 0.16f, c.page.copy(alpha = 0.35f)) }
    if (action == ChapterSwipeAction.Disabled) {
        block(0f, 0.3f, 1f, 0.68f, c.page)
        return
    }
    if (toLeft) {
        block(0f, 0.3f, 0.5f, 0.68f, c.page)
        block(0.56f, 0.3f, 1f, 0.68f, c.strong)
    } else {
        block(0f, 0.3f, 0.44f, 0.68f, c.strong)
        block(0.5f, 0.3f, 1f, 0.68f, c.page)
    }
    val x = if (toLeft) 0.78f else 0.22f
    val y = 0.49f
    val ink = c.frame
    when (action) {
        ChapterSwipeAction.ToggleRead -> line(ink, x - 0.1f to y, x - 0.03f to y + 0.06f, x + 0.11f to y - 0.06f)
        ChapterSwipeAction.ToggleBookmark -> line(
            ink,
            x - 0.08f to y - 0.09f,
            x + 0.08f to y - 0.09f,
            x + 0.08f to y + 0.09f,
            x to y + 0.03f,
            x - 0.08f to y + 0.09f,
            x - 0.08f to y - 0.09f,
        )
        else -> {
            line(ink, x to y - 0.1f, x to y + 0.05f)
            line(ink, x - 0.08f to y - 0.01f, x to y + 0.05f, x + 0.08f to y - 0.01f)
            line(ink, x - 0.1f to y + 0.1f, x + 0.1f to y + 0.1f)
        }
    }
}
// KMK <--
