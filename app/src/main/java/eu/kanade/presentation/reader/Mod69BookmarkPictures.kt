package eu.kanade.presentation.reader

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

// KMK -->
/** 69 mod: a small picture of every bookmarked page, kept so it can also be shown while the chapter is not open. */
object Mod69BookmarkPictures {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val folder get() = File(Injekt.get<Application>().filesDir, "mod69_bookmarks")

    /** The page of the open reader, if it has this chapter open. */
    var findPage: ((chapterId: Long, pageIndex: Int) -> ReaderPage?)? = null

    private fun file(chapterId: Long, pageIndex: Int) = File(folder, "${chapterId}_$pageIndex.webp")

    fun keep(chapterId: Long, pageIndex: Int) {
        scope.launch { load(chapterId, pageIndex) }
    }

    fun drop(chapterId: Long, pageIndex: Int) {
        scope.launch { file(chapterId, pageIndex).delete() }
    }

    /** The kept picture; made now if the page is open. */
    suspend fun load(chapterId: Long, pageIndex: Int): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val file = file(chapterId, pageIndex)
            if (file.exists()) return@runCatching BitmapFactory.decodeFile(file.path)
            val bitmap = findPage?.invoke(chapterId, pageIndex)?.let { Mod69Thumbs.load(it) } ?: return@runCatching null
            folder.mkdirs()
            @Suppress("DEPRECATION")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.WEBP, 75, it) }
            bitmap
        }.getOrNull()
    }
}

/** The picture of a bookmarked page, or the cover of the entry ([cover]) while there is none. */
@Composable
fun Mod69BookmarkPicture(item: Mod69PageBookmarks.Item, cover: Any?, modifier: Modifier = Modifier) {
    val picture by produceState<ImageBitmap?>(null, item) {
        value = Mod69BookmarkPictures.load(item.chapterId, item.pageIndex)?.asImageBitmap()
    }
    when (val it = picture) {
        null -> MangaCover.Book(data = cover, modifier = modifier)
        else -> Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier.clip(RoundedCornerShape(6.dp)))
    }
}
// KMK <--
