package eu.kanade.tachiyomi.ui.reader

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.InsertPage
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import exh.log.xLogE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.io.InputStream
import kotlin.math.abs

// KMK -->
/** 69 mod FRK-03: a picture (credits, advert) hidden once is recognised and hidden in every other chapter too. */
object Mod69SamePicture {

    /** [look] is the picture as [COLUMNS] x [ROWS] grey values, [shape] its width divided by its height. */
    @Serializable
    data class Hidden(val id: String, val look: String, val shape: Float, val from: String = "", val at: Long = 0)

    class Look(val grey: IntArray, val shape: Float)

    enum class Result { DONE, TOO_EMPTY, FAILED }

    private const val COLUMNS = 32
    private const val ROWS = 32

    // Measured with 80 pages, each saved again in 5 sizes and formats: the same picture had no cell that differed by
    // more than 25, two different pages always had 6 or more
    private const val MAX_DIFFERENCE = 25
    private const val MAX_CELLS = 3
    private const val STEP = 6
    private const val MIN_DETAIL = 40

    private val json = Json { ignoreUnknownKeys = true }
    private val context by lazy { Injekt.get<Application>() }
    private val pref by lazy { Injekt.get<ReaderPreferences>().mod69HiddenPictures() }

    /** Pages where one of the pictures was found: "chapter id:page" to the picture's id, or to [SHOWN]. */
    private val found by lazy { context.getSharedPreferences("mod69_same_picture", Context.MODE_PRIVATE) }
    private const val SHOWN = "-"

    private val oneAtATime = Semaphore(1)

    @Volatile private var saved: String? = null

    @Volatile private var pictures: List<Pair<Hidden, Look>> = emptyList()

    private fun known(): List<Pair<Hidden, Look>> {
        val now = pref.get()
        if (now != saved) {
            pictures = parse(now).mapNotNull { hidden ->
                val bytes = runCatching { Base64.decode(hidden.look, Base64.NO_WRAP) }.getOrNull()
                    ?.takeIf { it.size == COLUMNS * ROWS } ?: return@mapNotNull null
                hidden to Look(IntArray(bytes.size) { bytes[it].toInt() and 0xFF }, hidden.shape)
            }
            saved = now
        }
        return pictures
    }

    fun parse(text: String): List<Hidden> = runCatching { json.decodeFromString<List<Hidden>>(text) }.getOrDefault(emptyList())

    fun thumb(id: String) = File(File(context.filesDir, "mod69_hidden_pictures"), "$id.jpg")

    /** How often each picture was found so far. */
    fun counts(): Map<String, Int> = found.all.values.filterIsInstance<String>().groupingBy { it }.eachCount()

    private fun key(chapterId: Long, index: Int) = "$chapterId:$index"

    fun isHidden(chapterId: Long, index: Int): Boolean {
        val id = found.getString(key(chapterId, index), null) ?: return false
        return id != SHOWN && known().any { it.first.id == id }
    }

    fun hiddenIn(chapterId: Long): List<Int> {
        val prefix = "$chapterId:"
        return found.all.keys.filter { it.startsWith(prefix) }
            .mapNotNull { it.substringAfter(':').toIntOrNull() }
            .filter { isHidden(chapterId, it) }
    }

    /** Shows this one page again; the picture stays hidden in the other chapters. */
    fun show(chapterId: Long, index: Int) {
        if (found.contains(key(chapterId, index))) found.edit().putString(key(chapterId, index), SHOWN).apply()
    }

    fun forget(id: String) {
        pref.set(json.encodeToString(parse(pref.get()).filterNot { it.id == id }))
        found.edit().apply { found.all.filterValues { it == id }.keys.forEach(::remove) }.apply()
        thumb(id).delete()
    }

    /** Hides the picture of this page here and wherever it comes up again. */
    suspend fun hide(page: ReaderPage, from: String): Result = withContext(Dispatchers.IO) {
        val chapterId = page.chapter.chapter.id ?: return@withContext Result.FAILED
        val real = (page as? InsertPage)?.parent ?: page
        val look = read(real) ?: return@withContext Result.FAILED
        // A nearly blank page looks like every other nearly blank page
        if (detail(look) < MIN_DETAIL) return@withContext Result.TOO_EMPTY
        val id = known().firstOrNull { isSame(it.second, look) }?.first?.id ?: run {
            val new = Hidden(
                id = System.currentTimeMillis().toString(36),
                look = Base64.encodeToString(ByteArray(look.grey.size) { look.grey[it].toByte() }, Base64.NO_WRAP),
                shape = look.shape,
                from = from,
                at = System.currentTimeMillis(),
            )
            runCatching { saveThumb(real, thumb(new.id)) }
            pref.set(json.encodeToString(parse(pref.get()) + new))
            new.id
        }
        found.edit().putString(key(chapterId, real.index), id).apply()
        Result.DONE
    }

    /**
     * Looks at every page of [chapter] as soon as it is loaded. [onFound] gets the pages that show a hidden picture
     * and were not known before.
     */
    suspend fun scan(chapter: ReaderChapter, onFound: suspend (ReaderPage) -> Unit) {
        if (known().isEmpty()) return
        val chapterId = chapter.chapter.id ?: return
        val pages = (chapter.stateFlow.first { it is ReaderChapter.State.Loaded } as ReaderChapter.State.Loaded).pages
        coroutineScope {
            // Credits are mostly at the start or the end
            pages.sortedBy { minOf(it.index, pages.lastIndex - it.index) }.forEach { page ->
                if (found.contains(key(chapterId, page.index))) return@forEach
                launch(Dispatchers.Default) {
                    page.statusFlow.first { it == Page.State.Ready }
                    val hidden = oneAtATime.withPermit {
                        if (!hold(chapter)) return@withPermit null
                        try {
                            val shapes = known()
                            read(page) { shape -> shapes.any { isShape(it.second.shape, shape) } }
                                ?.let { look -> shapes.firstOrNull { isSame(it.second, look) } }
                        } finally {
                            withContext(NonCancellable + Dispatchers.Main) { chapter.unref() }
                        }
                    } ?: return@launch
                    found.edit().putString(key(chapterId, page.index), hidden.first.id).apply()
                    withContext(Dispatchers.Main) { onFound(page) }
                }
            }
        }
    }

    /** Keeps the chapter's file open while a page of it is read; false when the reader already closed it. */
    private suspend fun hold(chapter: ReaderChapter): Boolean = withContext(NonCancellable + Dispatchers.Main) {
        if (chapter.pageLoader == null) false else true.also { chapter.ref() }
    }

    private fun isShape(a: Float, b: Float) = abs(a - b) <= 0.04f * maxOf(a, b)

    fun isSame(a: Look, b: Look): Boolean {
        if (!isShape(a.shape, b.shape)) return false
        return a.grey.indices.count { abs(a.grey[it] - b.grey[it]) > MAX_DIFFERENCE } <= MAX_CELLS
    }

    /** How often the grey changes clearly from one cell to the one right of it. */
    fun detail(look: Look): Int = look.grey.indices.count {
        it % COLUMNS != COLUMNS - 1 && abs(look.grey[it + 1] - look.grey[it]) > STEP
    }

    private fun read(page: ReaderPage, wanted: (Float) -> Boolean = { true }): Look? = try {
        page.stream?.let { open ->
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open().use { BitmapFactory.decodeStream(it, null, size) }
            when {
                size.outWidth <= 0 || size.outHeight <= 0 -> null
                !wanted(size.outWidth.toFloat() / size.outHeight) -> null
                else -> decode(open, size, 340)?.let { bitmap ->
                    look(bitmap, size.outWidth.toFloat() / size.outHeight).also { bitmap.recycle() }
                }
            }
        }
    } catch (e: Throwable) {
        xLogE("Page ${page.index} could not be compared with the hidden pictures", e)
        null
    }

    /** The picture made smaller while it is read, each side still at least [side]. */
    private fun decode(open: () -> InputStream, size: BitmapFactory.Options, side: Int): Bitmap? {
        var sample = 1
        while (minOf(size.outWidth, size.outHeight) / (sample * 2) >= side) sample *= 2
        return open().use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }

    private fun look(bitmap: Bitmap, shape: Float): Look {
        val width = bitmap.width
        val height = bitmap.height
        val sum = LongArray(COLUMNS * ROWS)
        val count = IntArray(COLUMNS * ROWS)
        val row = IntArray(width)
        for (y in 0 until height) {
            bitmap.getPixels(row, 0, width, 0, y, width, 1)
            val line = y * ROWS / height * COLUMNS
            for (x in 0 until width) {
                val colour = row[x]
                val cell = line + x * COLUMNS / width
                sum[cell] += (
                    (colour shr 16 and 0xFF) * 299 + (colour shr 8 and 0xFF) * 587 + (colour and 0xFF) * 114
                    ) / 1000L
                count[cell]++
            }
        }
        return Look(IntArray(sum.size) { (sum[it] / count[it].coerceAtLeast(1)).toInt() }, shape)
    }

    private fun saveThumb(page: ReaderPage, file: File) {
        val open = page.stream ?: return
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, size) }
        val bitmap = decode(open, size, 240) ?: return
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        bitmap.recycle()
    }
}
// KMK <--
