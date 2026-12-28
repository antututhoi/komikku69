package tachiyomi.presentation.core.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

// KMK -->
/**
 * 69 mod: one picture of the Japanese look. The files hold no colours: "d" is the ink on dark themes, "l" the ink on
 * light themes (only when it differs) and "a" the part in the accent colour.
 *
 * @param code same code as on the design board; its letter tells the kind (I, L, S wallpapers, P patterns, E pictures
 * for empty screens, C single motifs)
 * @param tile width of one repeat of a pattern, on a screen that is 1080 wide
 */
data class Mod69ArtItem(
    val code: String,
    val layers: String,
    val title: String,
    val width: Int,
    val height: Int,
    val tile: Int,
) {
    val kind: Char get() = code.first()
    val isWallpaper: Boolean get() = kind in WALLPAPERS
    val isPattern: Boolean get() = kind == 'P'

    /** Brushed by hand: the old ink paintings, and the hand-drawn waves (P01 to P11), which go well with them. */
    val isReal: Boolean get() = kind == 'I' || kind == 'E' || (isPattern && code.drop(1).toInt() <= 11)

    /** The flat, clean ones. The hand-drawn waves belong to both styles. */
    val isModern: Boolean get() = kind != 'I' && kind != 'E'

    fun fits(style: String): Boolean = when (style) {
        MOD69_ART_MODERN -> isModern
        MOD69_ART_REAL -> isReal
        else -> true
    }
}

const val MOD69_ART_MODERN = "modern"
const val MOD69_ART_REAL = "real"
const val MOD69_ART_BOTH = "both"
private const val WALLPAPERS = "ILS"

/**
 * What the user chose in Settings → Appearance → Japanese look.
 *
 * @param show "wall", "pattern" or "both"
 * @param change when another picture comes: "screen", "start" or "day"
 * @param off codes of the pictures that are never used
 * @param fade how much of the picture is lost in the background colour, in percent
 * @param blur in dp
 * @param hasNames shows the name of each picture on the screen
 */
data class Mod69ArtLook(
    val style: String,
    val show: String,
    val change: String,
    val off: Set<String>,
    val fade: Int,
    val blur: Int,
    val hasNames: Boolean = false,
)

/** Null = switched off. */
val LocalMod69Art = staticCompositionLocalOf<Mod69ArtLook?> { null }

/** What a tap on the name of a picture does. */
val LocalMod69ArtTap = staticCompositionLocalOf<(Mod69ArtItem) -> Unit> { {} }

object Mod69ArtFiles {
    private const val FOLDER = "mod69art"
    private var list: List<Mod69ArtItem>? = null

    /** One number for the whole run of the app, for "change on every start". */
    private val startSeed = Random.nextInt(Int.MAX_VALUE)
    private val last = ConcurrentHashMap<String, String>()

    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    @Synchronized
    fun all(context: Context): List<Mod69ArtItem> = list ?: context.assets.open("$FOLDER/list.txt")
        .bufferedReader()
        .readLines()
        .map { it.split('|') }
        .filter { it.size >= 5 }
        .map { Mod69ArtItem(it[0], it[1], it[2], it[3].toInt(), it[4].toInt(), it.getOrNull(5)?.toInt() ?: 0) }
        .also { list = it }

    fun find(context: Context, code: String): Mod69ArtItem? = all(context).find { it.code == code }

    /** The pictures that can come up behind the screens. */
    fun backgrounds(context: Context, look: Mod69ArtLook): List<Mod69ArtItem> = all(context).filter {
        it.fits(look.style) && it.code !in look.off &&
            ((it.isWallpaper && look.show != "pattern") || (it.isPattern && look.show != "wall"))
    }

    /** The pictures for empty screens. */
    fun forEmpty(context: Context, look: Mod69ArtLook): List<Mod69ArtItem> = all(context).filter {
        it.fits(look.style) && it.code !in look.off && (it.kind == 'E' || it.kind == 'C')
    }

    fun pick(from: List<Mod69ArtItem>, change: String, slot: String): Mod69ArtItem? {
        if (from.isEmpty()) return null
        val item = when (change) {
            "start" -> from[startSeed % from.size]
            "day" -> from[Random(LocalDate.now().toEpochDay()).nextInt(from.size)]
            // not the same one twice in a row
            else -> from.filter { it.code != last[slot] }.ifEmpty { from }.random()
        }
        last[slot] = item.code
        return item
    }

    /** One layer as a mask, which is filled with a colour when it is drawn. */
    suspend fun load(context: Context, item: Mod69ArtItem, layer: Char, sample: Int, blur: Int): Bitmap? {
        val key = "${item.code}$layer/$sample/$blur"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                val picture = context.assets.open("$FOLDER/${item.code}_$layer.webp").use {
                    BitmapFactory.decodeStream(it, null, options)
                } ?: return@runCatching null
                val w = picture.width
                val h = picture.height
                val pixels = IntArray(w * h)
                picture.getPixels(pixels, 0, w, 0, 0, w, h)
                picture.recycle()
                var mask = ByteArray(w * h) { pixels[it].toByte() }
                if (blur > 0) {
                    // three times a box blur looks like a real soft blur
                    val radius = max(1, blur / 2)
                    repeat(3) {
                        mask = soften(mask, w, h, radius, item.isPattern)
                        mask = soften(mask, h, w, radius, item.isPattern)
                    }
                }
                val result = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
                val row = result.rowBytes
                val buffer = ByteBuffer.allocate(row * h)
                for (y in 0 until h) {
                    buffer.position(y * row)
                    buffer.put(mask, y * w, w)
                }
                buffer.position(0)
                buffer.limit(row * h)
                result.copyPixelsFromBuffer(buffer)
                result.also { cache.put(key, it) }
            }.getOrNull()
        }
    }

    /** Blurs along the rows and gives the picture back turned, so the second call does the columns. */
    private fun soften(from: ByteArray, w: Int, h: Int, radius: Int, isRepeating: Boolean): ByteArray {
        val to = ByteArray(from.size)
        val count = 2 * radius + 1
        for (y in 0 until h) {
            val start = y * w
            fun at(x: Int): Int {
                val i = if (isRepeating) ((x % w) + w) % w else x.coerceIn(0, w - 1)
                return from[start + i].toInt() and 255
            }
            var sum = 0
            for (x in -radius..radius) sum += at(x)
            for (x in 0 until w) {
                to[x * h + y] = (sum / count).toByte()
                sum += at(x + radius + 1) - at(x - radius)
            }
        }
        return to
    }
}

/** The picture behind a screen, another one each time (as chosen in the settings). Returns the one it shows. */
@Composable
fun mod69ArtBackground(modifier: Modifier = Modifier): Mod69ArtItem? {
    val look = LocalMod69Art.current ?: return null
    val context = LocalContext.current
    val usable = remember(look.style, look.show, look.off) { Mod69ArtFiles.backgrounds(context, look) }
    var code by rememberSaveable { mutableStateOf("") }
    val item = remember(usable, look.change) {
        val kept = usable.find { it.code == code }?.takeIf { look.change == "screen" }
        (kept ?: Mod69ArtFiles.pick(usable, look.change, "back")).also { code = it?.code.orEmpty() }
    } ?: return null
    Mod69ArtPicture(item, modifier, fade = look.fade, blur = look.blur)
    return item
}

/** The small name of a picture. Tapping it offers to never show that picture again. */
@Composable
fun Mod69ArtName(item: Mod69ArtItem, modifier: Modifier = Modifier) {
    if (LocalMod69Art.current?.hasNames != true) return
    val onTap = LocalMod69ArtTap.current
    val scheme = MaterialTheme.colorScheme
    Text(
        item.title,
        style = MaterialTheme.typography.labelSmall,
        color = scheme.onSurfaceVariant,
        maxLines = 1,
        modifier = modifier
            .clip(CircleShape)
            .background(scheme.background.copy(alpha = 0.7f))
            .clickable { onTap(item) }
            .padding(horizontal = 10.dp, vertical = 2.dp),
    )
}

/**
 * One picture in the colours of the theme. Wallpapers fill the room, patterns repeat, the others are shown whole.
 *
 * @param isSmall true for a thumbnail: loads a smaller file, and patterns get smaller too
 */
@Composable
fun Mod69ArtPicture(
    item: Mod69ArtItem,
    modifier: Modifier = Modifier,
    fade: Int = 0,
    blur: Int = 0,
    isSmall: Boolean = false,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    val ink = lerp(scheme.onSurface, scheme.primary, 0.45f)
    val accent = lerp(ink, scheme.primary, 0.7f)
    // a blurred picture has no fine lines left, so half the size is enough
    val sample = when {
        isSmall -> if (item.isPattern) 1 else 4
        blur >= 4 && !item.isPattern -> 2
        else -> 1
    }
    val blurInPicture = if (item.isPattern) {
        val dpPerTile = item.tile * MOD69_SCREEN_DP / 1080f
        (blur * item.width / dpPerTile).roundToInt()
    } else {
        (blur * density * 1080f / context.resources.displayMetrics.widthPixels.coerceAtMost(1440) / sample).roundToInt()
    }
    val layers by produceState<List<Pair<Bitmap, Boolean>>?>(null, item, isDark, sample, blurInPicture) {
        val main = if (!isDark && 'l' in item.layers) 'l' else 'd'
        value = listOfNotNull(
            Mod69ArtFiles.load(context, item, main, sample, blurInPicture)?.let { it to false },
            if ('a' in item.layers) Mod69ArtFiles.load(context, item, 'a', sample, blurInPicture)?.let { it to true } else null,
        )
    }
    val shown by animateFloatAsState(if (layers == null) 0f else 1f, tween(if (isSmall) 0 else 350), label = "art")
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
    // a pattern is everywhere, also behind text, so it has to be calmer than a wallpaper as soon as it is faded
    val calm = if (item.isPattern) 1f - 0.45f * (fade / 50f).coerceAtMost(1f) else 1f
    val strength = (1f - fade / 100f).coerceIn(0f, 1f) * calm
    Canvas(modifier = modifier.fillMaxSize().clipToBounds()) {
        val masks = layers ?: return@Canvas
        drawIntoCanvas { canvas ->
            masks.forEach { (mask, isAccent) ->
                val colour: Color = if (isAccent) accent else ink
                paint.color = colour.copy(alpha = strength * shown).toArgb()
                if (item.isPattern) {
                    val tileWidth = item.tile * MOD69_SCREEN_DP / 1080f * density * if (isSmall) 0.5f else 1f
                    val scale = tileWidth / mask.width
                    paint.shader = BitmapShader(mask, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
                        setLocalMatrix(Matrix().apply { setScale(scale, scale) })
                    }
                    canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
                } else {
                    paint.shader = null
                    val across = size.width / mask.width
                    val down = size.height / mask.height
                    val scale = if (item.isWallpaper) max(across, down) else minOf(across, down)
                    val w = mask.width * scale
                    val h = mask.height * scale
                    val left = (size.width - w) / 2
                    val top = (size.height - h) / 2
                    canvas.nativeCanvas.drawBitmap(
                        mask,
                        Rect(0, 0, mask.width, mask.height),
                        RectF(left, top, left + w, top + h),
                        paint,
                    )
                }
            }
        }
    }
}

/** The patterns were drawn for a screen that is this wide. */
private const val MOD69_SCREEN_DP = 411f
// KMK <--
