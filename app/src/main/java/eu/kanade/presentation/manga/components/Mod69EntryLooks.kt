package eu.kanade.presentation.manga.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.hippo.unifile.UniFile
import eu.kanade.domain.chapter.mod69Name
import eu.kanade.domain.chapter.model.toSChapter
import eu.kanade.presentation.reader.Mod69PageBookmarks
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.system.copyToClipboard
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.clickableNoIndication
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.roundToInt

// KMK -->
/** 69 mod VIS-10: the cover, blurred and faded, behind the whole entry page. */
@Composable
fun Mod69EntryBackdrop(manga: Manga, modifier: Modifier = Modifier) {
    val bg = MaterialTheme.colorScheme.background
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current).data(manga).crossfade(true).build(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .fillMaxSize()
            .blur(24.dp)
            .alpha(0.35f)
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, bg.copy(alpha = 0.6f), bg),
                        startY = size.height * 0.15f,
                        endY = size.height * 0.8f,
                    ),
                )
            },
    )
}

/** Title that works like the normal entry page: tap = global search, hold = menu. */
@Composable
private fun Mod69SearchableTitle(
    title: String,
    style: TextStyle,
    maxLines: Int,
    doSearch: (query: String, global: Boolean) -> Unit,
    librarySearch: (query: String) -> Unit,
) {
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }
    Box {
        Text(
            text = title.ifBlank { stringResource(MR.strings.unknown_title) },
            style = style,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickableNoIndication(
                onLongClick = { if (title.isNotBlank()) showMenu = true },
                onClick = { if (title.isNotBlank()) doSearch(title, true) },
            ),
        )
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(KMR.strings.action_library_search)) },
                onClick = {
                    showMenu = false
                    librarySearch(title)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(MR.strings.action_global_search)) },
                onClick = {
                    showMenu = false
                    doSearch(title, true)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(MR.strings.action_copy_to_clipboard)) },
                onClick = {
                    showMenu = false
                    context.copyToClipboard(title, title)
                },
            )
        }
    }
}

/** VIS-6: one wide "Start reading Ch. N" / "Continue reading Ch. N" button. */
@Composable
fun Mod69StartReadingButton(chapters: List<Chapter>, onClick: () -> Unit) {
    val started = chapters.any { it.read || it.lastPageRead > 0 }
    val next = chapters
        .filter { !it.read }
        .minByOrNull { it.sourceOrder.let { order -> -order } }
    if (chapters.isEmpty()) return
    val allRead = next == null
    val label = next?.let { mod69ShortChapterName(it) }.orEmpty()
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(52.dp),
        shape = RoundedCornerShape(14.dp),
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (allRead) {
                stringResource(KMR.strings.mod69_read_again)
            } else {
                stringResource(
                    if (started) KMR.strings.mod69_continue_reading else KMR.strings.mod69_start_reading,
                    label,
                ).trim()
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun mod69ShortChapterName(chapter: Chapter): String =
    if (chapter.chapterNumber >= 0) {
        "Ch. " + chapter.chapterNumber.toString().removeSuffix(".0")
    } else {
        chapter.mod69Name
    }

private val adultTags = setOf("hentai", "adult", "mature", "smut", "18+", "pornographic", "erotica", "sexual violence")
private val teenTags = setOf("ecchi", "suggestive", "16+")

/** VIS-10: age badge from the tags (18+ / 16+), or null. */
internal fun mod69AgeBadge(tags: List<String>?): String? {
    val t = tags.orEmpty().map { it.trim().lowercase() }
    return when {
        t.any { it in adultTags } -> "18+"
        t.any { it in teenTags } -> "16+"
        else -> null
    }
}

/**
 * 69 mod VIS-10: Kaisoku-style top of the entry page: cover with an age badge, big title, second title,
 * one library button with the category names, then an info grid and a reading progress bar.
 */
@Composable
fun Mod69KaisokuHeader(
    appBarPadding: androidx.compose.ui.unit.Dp,
    manga: Manga,
    sourceName: String,
    language: String,
    chapters: List<Chapter>,
    onCoverClick: () -> Unit,
    onLibraryClick: () -> Unit,
    onLibraryLongClick: (() -> Unit)?,
    onSourceClick: () -> Unit,
    onAuthorClick: (String) -> Unit,
    doSearch: (query: String, global: Boolean) -> Unit,
    librarySearch: (query: String) -> Unit,
) {
    val categories by remember(manga.id, manga.favorite) {
        if (!manga.favorite) {
            kotlinx.coroutines.flow.flowOf(emptyList())
        } else {
            Injekt.get<tachiyomi.domain.category.interactor.GetCategories>().subscribe(manga.id)
        }
    }.collectAsState(initial = emptyList())
    val categoryText = categories.filterNot { it.isSystemCategory }.joinToString { it.name }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = appBarPadding + 12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                modifier = Modifier
                    .width(110.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onCoverClick),
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current).data(manga).crossfade(true).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                mod69AgeBadge(manga.genre)?.let { badge ->
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .background(
                                if (badge == "18+") Color(0xFFD32F2F) else Color(0xFFF57C00),
                                RoundedCornerShape(4.dp),
                            )
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Mod69SearchableTitle(
                    title = manga.title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 4,
                    doSearch = doSearch,
                    librarySearch = librarySearch,
                )
                if (manga.ogTitle.isNotBlank() && !manga.ogTitle.equals(manga.title, ignoreCase = true)) {
                    Mod69SearchableTitle(
                        title = manga.ogTitle,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        maxLines = 2,
                        doSearch = doSearch,
                        librarySearch = librarySearch,
                    )
                }
                Spacer(Modifier.height(4.dp))
                // tap adds / removes, hold opens the categories: same as the default look
                val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .combinedClickable(
                            role = androidx.compose.ui.semantics.Role.Button,
                            onLongClick = onLibraryLongClick?.let {
                                {
                                    haptic.performHapticFeedback(
                                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress,
                                    )
                                    it()
                                }
                            },
                            onClick = onLibraryClick,
                        )
                        .heightIn(min = 40.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    val tint = MaterialTheme.colorScheme.onSecondaryContainer
                    Icon(
                        imageVector = if (manga.favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (manga.favorite) {
                            categoryText.ifBlank { stringResource(MR.strings.in_library) }
                        } else {
                            stringResource(KMR.strings.mod69_favorite_this)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        val total = chapters.size
        val read = chapters.count { it.read }
        val minutes = total * 4
        val authorText = manga.author?.takeIf { it.isNotBlank() }
        data class Cell(val icon: ImageVector, val label: String, val value: String, val onClick: (() -> Unit)?)
        val rows = listOf(
            Cell(Icons.Outlined.Public, stringResource(KMR.strings.mod69_info_source), sourceName, onSourceClick),
            Cell(Icons.Outlined.Language, stringResource(KMR.strings.mod69_info_language), language, null),
            Cell(
                Icons.Outlined.Person,
                stringResource(KMR.strings.mod69_info_author),
                authorText ?: stringResource(MR.strings.unknown_author),
                authorText?.let { a -> { onAuthorClick(a) } },
            ),
            Cell(Icons.Outlined.Schedule, stringResource(KMR.strings.mod69_info_state), mod69StatusText(manga.status), null),
            Cell(
                Icons.AutoMirrored.Outlined.MenuBook,
                stringResource(KMR.strings.mod69_info_chapters),
                stringResource(KMR.strings.mod69_info_chapters_value, total, minutes / 60, minutes % 60),
                null,
            ),
        )
        rows.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                pair.forEach { cell ->
                    InfoCell(
                        icon = cell.icon,
                        label = cell.label,
                        value = cell.value,
                        modifier = Modifier.weight(1f),
                        onClick = cell.onClick,
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (total > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(KMR.strings.mod69_info_progress),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinearProgressIndicator(
                    progress = { read.toFloat() / total },
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                )
                Text("$read / $total", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun InfoCell(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier,
    onClick: (() -> Unit)?,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (onClick != null) MaterialTheme.colorScheme.primary else Color.Unspecified,
            )
        }
    }
}

@Composable
private fun mod69StatusText(status: Long): String = stringResource(
    when (status.toInt()) {
        SManga.ONGOING -> MR.strings.ongoing
        SManga.COMPLETED -> MR.strings.completed
        SManga.LICENSED -> MR.strings.licensed
        SManga.PUBLISHING_FINISHED -> MR.strings.publishing_finished
        SManga.CANCELLED -> MR.strings.cancelled
        SManga.ON_HIATUS -> MR.strings.on_hiatus
        else -> MR.strings.unknown
    },
)

/** VIS-10: the source's language as a name ("English"), or the code. */
fun mod69LanguageName(code: String): String {
    if (code.isBlank() || code == "all" || code == "other") return code.ifBlank { "?" }
    val locale = Locale.forLanguageTag(code)
    return locale.getDisplayName(Locale.getDefault()).replaceFirstChar { it.titlecase() }.ifBlank { code }
}

// ---- VIS-7 Pages tab ----

/** One page picture: a file, an entry in a .cbz, or a link to load from the source. */
sealed interface Mod69PageRef {
    data class File(val file: UniFile) : Mod69PageRef
    data class Zip(val file: UniFile, val entry: String) : Mod69PageRef
    data class Online(val source: HttpSource, val page: eu.kanade.tachiyomi.source.model.Page) : Mod69PageRef
}

private val imageExt = setOf("jpg", "jpeg", "png", "webp", "gif", "avif", "jxl", "heif", "heic")

/** Pages of a chapter: from the download when there is one, else from the source (uses data). */
suspend fun mod69LoadPages(manga: Manga, chapter: Chapter, online: Boolean): List<Mod69PageRef> = withIOContext {
    val source = Injekt.get<SourceManager>().getOrStub(manga.source)
    val dir = runCatching {
        Injekt.get<DownloadProvider>()
            .findChapterDir(chapter.name, chapter.scanlator, chapter.url, manga.ogTitle, source)
    }.getOrNull()
    if (dir != null) {
        if (dir.isDirectory) {
            return@withIOContext dir.listFiles().orEmpty()
                .filter { it.isFile && it.name?.substringAfterLast('.')?.lowercase() in imageExt }
                .sortedBy { it.name.orEmpty() }
                .map { Mod69PageRef.File(it) }
        }
        return@withIOContext runCatching {
            ZipInputStream(dir.openInputStream()).use { zip ->
                generateSequence { zip.nextEntry }
                    .filter { !it.isDirectory && it.name.substringAfterLast('.').lowercase() in imageExt }
                    .map { it.name }
                    .sorted()
                    .map { Mod69PageRef.Zip(dir, it) }
                    .toList()
            }
        }.getOrDefault(emptyList())
    }
    if (!online) return@withIOContext emptyList()
    val http = source as? HttpSource ?: return@withIOContext emptyList()
    runCatching {
        http.getPageList(chapter.toSChapter()).map { Mod69PageRef.Online(http, it) }
    }.getOrDefault(emptyList())
}

private val onlineCache = android.util.LruCache<String, Bitmap>(80)

/** Downloads one page through the source (its own headers and rules) and makes a small picture. */
private suspend fun decodeOnline(ref: Mod69PageRef.Online): Bitmap? {
    val key = "${ref.source.id}|${ref.page.url}|${ref.page.index}"
    onlineCache.get(key)?.let { return it }
    return runCatching {
        if (ref.page.imageUrl == null) ref.page.imageUrl = ref.source.getImageUrl(ref.page)
        val bytes = ref.source.getImage(ref.page).use { it.body.bytes() }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 240) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()?.also { onlineCache.put(key, it) }
}

private fun decodeZipEntry(ref: Mod69PageRef.Zip): Bitmap? = runCatching {
    fun open(): ZipInputStream? {
        val zip = ZipInputStream(ref.file.openInputStream())
        while (true) {
            val entry = zip.nextEntry ?: break
            if (entry.name == ref.entry) return zip
        }
        zip.close()
        return null
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 240) sample *= 2
    open()?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}.getOrNull()

/** One small page picture, numbered. */
@Composable
fun Mod69PageThumb(ref: Mod69PageRef, number: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .aspectRatio(0.7f)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
    ) {
        when (ref) {
            is Mod69PageRef.File -> AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(ref.file.uri).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            is Mod69PageRef.Online, is Mod69PageRef.Zip -> {
                val bitmap by produceState<Bitmap?>(null, ref) {
                    value = withIOContext {
                        if (ref is Mod69PageRef.Zip) decodeZipEntry(ref) else decodeOnline(ref as Mod69PageRef.Online)
                    }
                }
                bitmap?.let {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        Text(
            text = number.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp),
        )
    }
}

private object Mod69PagesOpened {
    val state = mutableStateOf(setOf<Long>())
}

/** VIS-7 Pages tab: chapter by chapter, small pictures of every page, with a grid size slider. */
@Composable
fun Mod69PagesTab(
    manga: Manga,
    chapters: List<Chapter>,
    isDownloaded: (Chapter) -> Boolean,
    onOpenPage: (Chapter, Int) -> Unit,
) {
    var columns by remember { mutableStateOf(4f) }
    val opened = Mod69PagesOpened.state
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(KMR.strings.mod69_pages_size), style = MaterialTheme.typography.labelMedium)
            Slider(
                value = columns,
                onValueChange = { columns = it },
                valueRange = 2f..6f,
                steps = 3,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            )
        }
        val cols = columns.roundToInt()
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(chapters, key = { "pages-${it.id}" }) { chapter ->
                val downloaded = isDownloaded(chapter)
                val show = downloaded || chapter.id in opened.value
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = chapter.mod69Name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (!show) {
                            TextButton(onClick = { opened.value = opened.value + chapter.id }) {
                                Text(stringResource(KMR.strings.mod69_pages_load))
                            }
                        }
                    }
                    if (show) {
                        val pages by produceState<List<Mod69PageRef>?>(null, chapter.id) {
                            value = mod69LoadPages(manga, chapter, online = true)
                        }
                        val list = pages
                        when {
                            list == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            list.isEmpty() -> Text(
                                stringResource(KMR.strings.mod69_pages_none),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            else -> list.withIndex().chunked(cols).forEach { row ->
                                Row(
                                    modifier = Modifier.padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    row.forEach { (index, ref) ->
                                        Mod69PageThumb(
                                            ref = ref,
                                            number = index + 1,
                                            onClick = { onOpenPage(chapter, index) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** VIS-7 Bookmarks tab: your bookmarked pages, chapter by chapter. */
@Composable
fun Mod69BookmarksTab(mangaId: Long, onOpenPage: (Long, Int) -> Unit) {
    val bookmarks = remember(mangaId) { Mod69PageBookmarks.forManga(mangaId) }
    if (bookmarks.isEmpty()) {
        Text(
            text = stringResource(KMR.strings.mod69_bookmarks_none),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(24.dp),
        )
        return
    }
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
        items(bookmarks, key = { "bm-${it.chapterId}-${it.pageIndex}" }) { item ->
            Surface(
                onClick = { onOpenPage(item.chapterId, item.pageIndex) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                tonalElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = item.chapterName,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(KMR.strings.mod69_page_n, item.pageIndex + 1),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}
// KMK <--
