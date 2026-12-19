package eu.kanade.tachiyomi.ui.mod69.novel

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.theme.TachiyomiTheme
import eu.kanade.tachiyomi.jsplugin.source.JsSource
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.base.activity.BaseActivity
import eu.kanade.tachiyomi.ui.webview.WebViewActivity
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import org.jsoup.Jsoup
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.interactor.UpdateChapter
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.ChapterUpdate
import tachiyomi.domain.history.interactor.UpsertHistory
import tachiyomi.domain.history.model.HistoryUpdate
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.util.Date

// KMK -->
/**
 * 69 mod CMP-OT-2 (steps 2b + 2c): reads chapters of novels from novel plugins (and downloaded ones offline).
 * Read marks, place in the chapter and history go to the normal database, like manga.
 */
class Mod69NovelChapterActivity : BaseActivity() {

    companion object {
        fun newIntent(context: Context, mangaId: Long, chapterId: Long?): Intent =
            Intent(context, Mod69NovelChapterActivity::class.java)
                .putExtra("manga", mangaId)
                .putExtra("chapter", chapterId ?: -1L)

        /** True when this library entry comes from a novel plugin. */
        fun isNovel(mangaId: Long?): Boolean {
            if (mangaId == null) return false
            return runCatching {
                val manga = kotlinx.coroutines.runBlocking { Injekt.get<GetManga>().await(mangaId) } ?: return false
                isNovelSource(manga.source)
            }.getOrDefault(false)
        }

        fun isNovelSource(sourceId: Long): Boolean = Injekt.get<SourceManager>().get(sourceId) is JsSource ||
            Injekt.get<eu.kanade.tachiyomi.jsplugin.JsPluginManager>().getSource(sourceId) != null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mangaId = intent.getLongExtra("manga", -1L)
        val chapterId = intent.getLongExtra("chapter", -1L).takeIf { it >= 0 }
        setContent {
            TachiyomiTheme {
                Mod69WebChapterReader(mangaId, chapterId, onClose = { finish() })
            }
        }
    }
}

/** Downloaded chapters: plain files in the app's storage, one per chapter. */
object Mod69NovelDownloads {
    fun file(context: Context, mangaId: Long, chapterId: Long) =
        File(context.filesDir, "mod69_novel_chapters/$mangaId/$chapterId.html")

    fun isDownloaded(context: Context, mangaId: Long, chapterId: Long) = file(context, mangaId, chapterId).exists()

    fun save(context: Context, mangaId: Long, chapterId: Long, html: String) {
        val f = file(context, mangaId, chapterId)
        f.parentFile?.mkdirs()
        f.writeText(html)
    }

    fun delete(context: Context, mangaId: Long, chapterId: Long) = file(context, mangaId, chapterId).delete()

    suspend fun fetch(source: JsSource, chapter: Chapter): String =
        source.fetchPageText(Page(0, chapter.url))
}

/** Turns a chapter's HTML into paragraphs. */
internal fun mod69Paragraphs(html: String): List<String> {
    val doc = Jsoup.parse(html)
    val blocks = doc.select("p, h1, h2, h3, h4, h5, h6, li, blockquote, pre")
        .filter { el -> el.parents().none { it.tagName() in setOf("p", "li", "blockquote") } }
        .map { it.wholeText().trim() }
        .filter { it.isNotBlank() }
    if (blocks.size >= 3) return blocks
    // no paragraph tags: split the plain text on empty lines / line breaks
    doc.select("br").forEach { it.after("\n") }
    return doc.body().wholeText().split(Regex("\\n\\s*\\n|\\n")).map { it.trim() }.filter { it.isNotBlank() }
}

@OptIn(kotlinx.coroutines.FlowPreview::class)
@Composable
private fun Mod69WebChapterReader(mangaId: Long, startChapterId: Long?, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = remember { context.getSharedPreferences("mod69_novels", Context.MODE_PRIVATE) }
    var manga by remember { mutableStateOf<Manga?>(null) }
    var chapters by remember { mutableStateOf<List<Chapter>>(emptyList()) }
    var index by remember { mutableIntStateOf(-1) }
    var paragraphs by remember { mutableStateOf<List<String>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var fontSize by remember { mutableStateOf(p.getFloat("font_size", 18f)) }
    var lineHeight by remember { mutableStateOf(p.getFloat("line_height", 1.5f)) }
    var font by remember { mutableStateOf(p.getString("font", "serif")!!) }
    var theme by remember { mutableStateOf(p.getString("theme", "sepia")!!) }
    var showSettings by remember { mutableStateOf(false) }
    var showChapters by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val opened = remember { System.currentTimeMillis() }

    // load the entry and its chapters in reading order (oldest first)
    LaunchedEffect(Unit) {
        withIOContext {
            manga = Injekt.get<GetManga>().await(mangaId)
            chapters = Injekt.get<GetChaptersByMangaId>().await(mangaId).sortedByDescending { it.sourceOrder }
        }
        index = chapters.indexOfFirst { it.id == startChapterId }.takeIf { it >= 0 }
            ?: chapters.indexOfFirst { !it.read }.takeIf { it >= 0 } ?: 0
        if (chapters.isEmpty()) error = context.stringResource(KMR.strings.mod69_novels_no_chapters)
    }

    val chapter = chapters.getOrNull(index)

    // load the text: the downloaded copy first, else from the plugin
    LaunchedEffect(chapter?.id, reload) {
        val c = chapter ?: return@LaunchedEffect
        val m = manga ?: return@LaunchedEffect
        paragraphs = null
        error = null
        val result = runCatching {
            withIOContext {
                val f = Mod69NovelDownloads.file(context, m.id, c.id)
                val html = if (f.exists()) {
                    f.readText()
                } else {
                    val source = Injekt.get<SourceManager>().get(m.source) as? JsSource
                        ?: error(context.stringResource(KMR.strings.mod69_novels_plugin_missing))
                    Mod69NovelDownloads.fetch(source, c)
                }
                mod69Paragraphs(html)
            }
        }
        result.onSuccess { list ->
            paragraphs = list.ifEmpty { listOf("…") }
            // back to where you stopped in this chapter
            val saved = c.lastPageRead.toInt().coerceIn(0, (list.size - 1).coerceAtLeast(0))
            listState.scrollToItem(if (c.read) 0 else saved)
            Injekt.get<UpsertHistory>().await(HistoryUpdate(c.id, Date(), 0L))
        }.onFailure { error = it.message ?: it.toString() }
    }

    // save the place; mark read at the end
    LaunchedEffect(chapter?.id, paragraphs) {
        val c = chapter ?: return@LaunchedEffect
        val list = paragraphs ?: return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex to listState.canScrollForward }
            .debounce(600)
            .collect { (first, more) ->
                val done = !more && list.isNotEmpty()
                Injekt.get<UpdateChapter>().await(
                    ChapterUpdate(
                        id = c.id,
                        lastPageRead = first.toLong(),
                        read = if (done) true else null,
                    ),
                )
                if (done) chapters = chapters.map { if (it.id == c.id) it.copy(read = true) else it }
            }
    }

    DisposableEffect(Unit) {
        onDispose {
            val c = chapter ?: return@onDispose
            scope.launch {
                Injekt.get<UpsertHistory>().await(HistoryUpdate(c.id, Date(), System.currentTimeMillis() - opened))
            }
        }
    }

    val tts = remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            tts.value?.stop()
            tts.value?.shutdown()
        }
    }
    fun speakFrom(from: Int) {
        val list = paragraphs?.drop(from) ?: return
        val existing = tts.value
        if (existing != null) {
            existing.stop()
            list.forEachIndexed { i, text -> existing.speak(text, TextToSpeech.QUEUE_ADD, null, "p${from + i}") }
        } else {
            tts.value = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    list.forEachIndexed { i, text -> tts.value?.speak(text, TextToSpeech.QUEUE_ADD, null, "p${from + i}") }
                }
            }
        }
        speaking = true
    }

    fun go(to: Int) {
        if (to !in chapters.indices) return
        // leaving forward counts the chapter as read
        if (to > index) chapter?.let { c -> scope.launch { Injekt.get<UpdateChapter>().await(ChapterUpdate(id = c.id, read = true)) } }
        tts.value?.stop()
        speaking = false
        index = to
    }

    val (bg, fg) = when (theme) {
        "light" -> Color(0xFFFFFFFF) to Color(0xFF1B1B1B)
        "dark" -> Color(0xFF1E1E1E) to Color(0xFFDADADA)
        "black" -> Color(0xFF000000) to Color(0xFFBDBDBD)
        else -> Color(0xFFF4ECD8) to Color(0xFF3B2F2F)
    }
    val family = when (font) {
        "sans" -> FontFamily.SansSerif
        "mono" -> FontFamily.Monospace
        else -> FontFamily.Serif
    }

    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                title = chapter?.name ?: manga?.title.orEmpty(),
                subtitle = manga?.title,
                navigateUp = onClose,
                actions = {
                    IconButton(onClick = { showChapters = true }) { Icon(Icons.AutoMirrored.Outlined.List, contentDescription = null) }
                    IconButton(onClick = {
                        if (speaking) {
                            tts.value?.stop()
                            speaking = false
                        } else {
                            speakFrom(listState.firstVisibleItemIndex)
                        }
                    }) { Icon(if (speaking) Icons.Outlined.Stop else Icons.Outlined.RecordVoiceOver, contentDescription = null) }
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Outlined.FormatSize, contentDescription = null) }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            if (chapters.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { go(index - 1) }, enabled = index > 0) {
                        Icon(Icons.AutoMirrored.Outlined.NavigateBefore, contentDescription = null)
                    }
                    Text("${index + 1} / ${chapters.size}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    IconButton(onClick = { go(index + 1) }, enabled = index < chapters.lastIndex) {
                        Icon(Icons.AutoMirrored.Outlined.NavigateNext, contentDescription = null)
                    }
                }
            }
        },
    ) { padding ->
        val list = paragraphs
        Box(Modifier.fillMaxSize().background(bg)) {
            when {
                error != null -> Column(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(KMR.strings.mod69_novels_chapter_error, error!!), color = fg)
                    TextButton(onClick = { reload++ }) { Text(stringResource(KMR.strings.mod69_novels_retry)) }
                    chapter?.url?.let { url ->
                        val m = manga
                        val source = m?.let { Injekt.get<SourceManager>().get(it.source) as? JsSource }
                        if (source != null) {
                            TextButton(onClick = {
                                val base = source.baseUrl.ifBlank { source.plugin.site }
                                val full = if (url.startsWith("http")) url else base.trimEnd('/') + "/" + url.trimStart('/')
                                context.startActivity(WebViewActivity.newIntent(context, full, source.id, m.title))
                            }) {
                                Icon(Icons.Outlined.OpenInBrowser, contentDescription = null)
                                Text(stringResource(KMR.strings.mod69_novels_open_web), modifier = Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                }
                list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = padding.calculateTopPadding() + 12.dp,
                        bottom = padding.calculateBottomPadding() + 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy((fontSize * 0.6f).dp),
                ) {
                    itemsIndexed(list) { i, text ->
                        Text(
                            text = text,
                            color = fg,
                            fontSize = fontSize.sp,
                            lineHeight = (fontSize * lineHeight).sp,
                            fontFamily = family,
                            fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.clickable { if (speaking) speakFrom(i) },
                        )
                    }
                    if (index < chapters.lastIndex) {
                        item {
                            TextButton(onClick = { go(index + 1) }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(KMR.strings.mod69_novels_next_chapter, chapters[index + 1].name))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showChapters) {
        val chapterListState = rememberLazyListState(initialFirstVisibleItemIndex = (index - 3).coerceAtLeast(0))
        AlertDialog(
            onDismissRequest = { showChapters = false },
            title = { Text(stringResource(KMR.strings.mod69_novels_chapters)) },
            text = {
                LazyColumn(state = chapterListState) {
                    itemsIndexed(chapters) { i, c ->
                        Text(
                            (if (Mod69NovelDownloads.isDownloaded(context, mangaId, c.id)) "⬇ " else "") + c.name,
                            color = when {
                                i == index -> MaterialTheme.colorScheme.primary
                                c.read -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> Color.Unspecified
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showChapters = false
                                    go(i)
                                }
                                .padding(vertical = 8.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showChapters = false }) { Text("OK") } },
        )
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text(stringResource(KMR.strings.mod69_novels_look)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(KMR.strings.mod69_novels_size, fontSize.toInt()))
                    Slider(value = fontSize, onValueChange = {
                        fontSize = it
                        p.edit { putFloat("font_size", it) }
                    }, valueRange = 12f..32f)
                    Text(stringResource(KMR.strings.mod69_novels_spacing, "%.1f".format(lineHeight)))
                    Slider(value = lineHeight, onValueChange = {
                        lineHeight = it
                        p.edit { putFloat("line_height", it) }
                    }, valueRange = 1.1f..2.2f)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("serif" to "Serif", "sans" to "Sans", "mono" to "Mono").forEach { (k, label) ->
                            FilterChip(selected = font == k, onClick = {
                                font = k
                                p.edit { putString("font", k) }
                            }, label = { Text(label) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("light" to "Light", "sepia" to "Sepia", "dark" to "Dark", "black" to "Black").forEach { (k, label) ->
                            FilterChip(selected = theme == k, onClick = {
                                theme = k
                                p.edit { putString("theme", k) }
                            }, label = { Text(label) })
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("OK") } },
        )
    }
}
// KMK <--
