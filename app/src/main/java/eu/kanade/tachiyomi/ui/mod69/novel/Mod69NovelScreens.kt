package eu.kanade.tachiyomi.ui.mod69.novel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.hippo.unifile.UniFile
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.mod69.Mod69BookPicture
import eu.kanade.tachiyomi.ui.mod69.Mod69ChapterBar
import eu.kanade.tachiyomi.ui.mod69.Mod69ChapterSheet
import eu.kanade.tachiyomi.ui.mod69.Mod69Empty
import eu.kanade.tachiyomi.ui.mod69.Mod69Line
import eu.kanade.tachiyomi.ui.mod69.Mod69Look
import eu.kanade.tachiyomi.ui.mod69.Mod69Sheet
import eu.kanade.tachiyomi.ui.mod69.Mod69Tabs
import eu.kanade.tachiyomi.ui.mod69.Mod69TextLookSheet
import eu.kanade.tachiyomi.ui.mod69.anime.Mod69CategoryPicker
import eu.kanade.tachiyomi.ui.mod69.mod69Font
import eu.kanade.tachiyomi.ui.mod69.mod69Paper
import kotlinx.coroutines.launch
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/** 69 mod O1: light novels / EPUB / TXT from a folder you pick. */
private fun prefs(context: Context) = context.getSharedPreferences("mod69_novels", Context.MODE_PRIVATE)

/** CMP-UI-4: shared novel state, so the Library tab and More → Novels see the same folder and history. */
object Mod69Novels {
    var folder by mutableStateOf<String?>(null)
    private var loaded = false

    fun init(context: Context) {
        if (loaded) return
        folder = prefs(context).getString("folder", null)
        loaded = true
    }

    fun reload(context: Context) {
        folder = prefs(context).getString("folder", null)
        loaded = true
    }

    fun setFolder(context: Context, uri: Uri) {
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        prefs(context).edit { putString("folder", uri.toString()) }
        folder = uri.toString()
    }

    fun progress(context: Context, uri: String) = prefs(context).getInt("pct_$uri", 0)

    /** Books you opened, newest first: (uri, name, time). */
    fun recent(context: Context): List<Triple<String, String, Long>> =
        prefs(context).getString("recent", "").orEmpty().lines().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 3) null else Triple(parts[0], parts[1], parts[2].toLongOrNull() ?: 0L)
        }

    fun addRecent(context: Context, uri: String, name: String) {
        val list = listOf(Triple(uri, name, System.currentTimeMillis())) + recent(context).filterNot { it.first == uri }
        prefs(context).edit {
            putString("recent", list.take(100).joinToString("\n") { "${it.first}\t${it.second.replace('\t', ' ')}\t${it.third}" })
        }
    }

    fun removeRecent(context: Context, uri: String) {
        val list = recent(context).filterNot { it.first == uri }
        prefs(context).edit { putString("recent", list.joinToString("\n") { "${it.first}\t${it.second}\t${it.third}" }) }
    }

    fun clearRecent(context: Context) = prefs(context).edit { remove("recent") }
}

@Composable
internal fun rememberMod69NovelFolderPicker(): () -> Unit {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) Mod69Novels.setFolder(context, uri)
    }
    return { picker.launch(null) }
}

/** CMP-UI-4: the list of books in the novel folder (used by More → Novels and the Library tab). */
@Composable
internal fun Mod69NovelBookList(contentPadding: PaddingValues, modifier: Modifier = Modifier, query: String = "") {
    val navigator = LocalNavigator.currentOrThrow
    val context = LocalContext.current
    remember { Mod69Novels.init(context) }
    val folder = Mod69Novels.folder
    val pick = rememberMod69NovelFolderPicker()
    val store by Mod69NovelLibrary.state(context).collectAsState()
    var books by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(folder) {
        val f = folder ?: run {
            books = emptyList()
            return@LaunchedEffect
        }
        books = null
        books = withIOContext {
            runCatching {
                val dir = UniFile.fromUri(context, Uri.parse(f))
                fun walk(d: UniFile?, depth: Int): List<UniFile> = d?.listFiles().orEmpty().flatMap {
                    if (it.isDirectory && depth < 3) walk(it, depth + 1) else listOf(it)
                }
                walk(dir, 0)
                    .filter { it.name?.lowercase()?.let { n -> n.endsWith(".epub") || n.endsWith(".txt") } == true }
                    .sortedBy { it.name?.lowercase() }
                    .map { it.name.orEmpty() to it.uri.toString() }
            }.getOrDefault(emptyList())
        }
    }
    val all = books
    val s = store ?: Mod69NovelLibrary.Store()
    when {
        folder == null -> Mod69Empty(
            Icons.Rounded.Folder,
            stringResource(KMR.strings.mod69_novels_intro),
            modifier.padding(contentPadding),
            action = stringResource(KMR.strings.mod69_novels_pick),
            onAction = pick,
        )
        all == null -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        // after a restore or a new install Android forgets the folder permission: offer to pick it again
        all.isEmpty() -> Mod69Empty(
            Icons.Rounded.Folder,
            stringResource(KMR.strings.mod69_novels_empty),
            modifier.padding(contentPadding),
            action = stringResource(KMR.strings.mod69_novels_pick),
            onAction = pick,
        )
        else -> {
            val tabs = listOf<String?>(null) + s.categories
            if (tab >= tabs.size) tab = 0
            val category = tabs[tab]
            val recent = remember(all) { Mod69Novels.recent(context).associate { it.first to it.third } }
            val list = all
                .filter { (_, uri) -> category == null || category in s.books[uri].orEmpty() }
                .filter { (name, _) -> query.isBlank() || name.contains(query.trim(), ignoreCase = true) }
                .filter { (_, uri) ->
                    val pct = Mod69Novels.progress(context, uri)
                    when (s.filter) {
                        Mod69NovelLibrary.FILTER_UNREAD -> pct == 0
                        Mod69NovelLibrary.FILTER_READING -> pct in 1..97
                        Mod69NovelLibrary.FILTER_FINISHED -> pct >= 98
                        else -> true
                    }
                }
                .let { l ->
                    when (s.sort) {
                        Mod69NovelLibrary.SORT_RECENT -> l.sortedByDescending { recent[it.second] ?: 0L }
                        Mod69NovelLibrary.SORT_PROGRESS -> l.sortedByDescending { Mod69Novels.progress(context, it.second) }
                        else -> l
                    }
                }
            Column(modifier.padding(contentPadding).fillMaxSize()) {
                if (s.categories.isNotEmpty()) {
                    val everything = stringResource(KMR.strings.mod69_anime_all)
                    Mod69Tabs(
                        options = tabs.mapIndexed { i, name -> i to (name ?: everything) },
                        selected = tab,
                        onPick = { tab = it },
                        count = { i -> all.count { tabs[i] == null || tabs[i] in s.books[it.second].orEmpty() } },
                    )
                }
                if (list.isEmpty()) {
                    Mod69Empty(Icons.Rounded.SearchOff, stringResource(KMR.strings.mod69_anime_nothing_here))
                    return@Column
                }
                LazyColumn(contentPadding = Mod69Look.listPadding) {
                    itemsIndexed(list, key = { _, it -> it.second }) { i, (name, uri) ->
                        val progress = Mod69Novels.progress(context, uri)
                        val title = name.substringBeforeLast('.')
                        Mod69Line(
                            isFirst = i == 0,
                            isLast = i == list.lastIndex,
                            title = title,
                            titleLines = 2,
                            subtitle = s.books[uri].orEmpty().joinToString(" · "),
                            progress = (progress / 100f).takeIf { progress in 1..97 },
                            onClick = { navigator.push(Mod69NovelReaderScreen(uri, name)) },
                            onLongClick = { editing = name to uri },
                            end = {
                                if (progress >= 98) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = stringResource(KMR.strings.mod69_novels_filter_finished),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                } else if (progress > 0) {
                                    Text("$progress%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                }
                            },
                        ) { Mod69BookPicture(title) }
                    }
                }
            }
        }
    }
    editing?.let { (name, uri) ->
        Mod69Sheet(title = name.substringBeforeLast('.'), onDismissRequest = { editing = null }) {
            Mod69CategoryPicker(s.categories, s.books[uri].orEmpty(), stringResource(KMR.strings.mod69_novels_no_categories)) {
                Mod69NovelLibrary.setCategories(context, uri, it)
            }
        }
    }
}

class Mod69NovelLibraryScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val pick = rememberMod69NovelFolderPicker()
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.mod69_novels),
                    navigateUp = navigator::pop,
                    actions = {
                        IconButton(onClick = pick) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = stringResource(KMR.strings.mod69_novels_pick))
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { padding ->
            Mod69NovelBookList(padding)
        }
    }
}

class Mod69NovelReaderScreen(private val uri: String, private val name: String) : Screen() {

    override val key = "mod69-novel-$uri"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val p = remember { prefs(context) }
        var book by remember { mutableStateOf<Mod69Book?>(null) }
        var error by remember { mutableStateOf<String?>(null) }
        var chapter by remember { mutableIntStateOf(p.getInt("ch_$uri", 0)) }
        var fontSize by remember { mutableStateOf(p.getFloat("font_size", 18f)) }
        var lineHeight by remember { mutableStateOf(p.getFloat("line_height", 1.5f)) }
        var font by remember { mutableStateOf(p.getString("font", "serif")!!) }
        var theme by remember { mutableStateOf(p.getString("theme", "sepia")!!) }
        var showSettings by remember { mutableStateOf(false) }
        var showChapters by remember { mutableStateOf(false) }
        var speaking by remember { mutableStateOf(false) }
        val listState = rememberLazyListState()

        LaunchedEffect(Unit) {
            Mod69Novels.addRecent(context, uri, name)
            runCatching { book = withIOContext { Mod69Book.load(context, Uri.parse(uri), name) } }
                .onFailure { error = it.message ?: it.toString() }
        }
        LaunchedEffect(book, chapter) {
            val b = book ?: return@LaunchedEffect
            chapter = chapter.coerceIn(0, b.chapters.lastIndex)
            val saved = if (p.getInt("ch_$uri", -1) == chapter) p.getInt("par_$uri", 0) else 0
            listState.scrollToItem(saved.coerceAtLeast(0))
        }
        // save the place
        LaunchedEffect(listState.firstVisibleItemIndex, chapter, book) {
            val b = book ?: return@LaunchedEffect
            p.edit {
                putInt("ch_$uri", chapter)
                putInt("par_$uri", listState.firstVisibleItemIndex)
                putInt("pct_$uri", ((chapter + 1) * 100 / b.chapters.size.coerceAtLeast(1)))
            }
        }

        val tts = remember { mutableStateOf<TextToSpeech?>(null) }
        DisposableEffect(Unit) {
            onDispose {
                tts.value?.stop()
                tts.value?.shutdown()
            }
        }
        fun speakFrom(index: Int) {
            val b = book ?: return
            val paragraphs = b.chapters[chapter].paragraphs.drop(index)
            val existing = tts.value
            if (existing != null) {
                existing.stop()
                paragraphs.forEachIndexed { i, text -> existing.speak(text, TextToSpeech.QUEUE_ADD, null, "p${index + i}") }
            } else {
                tts.value = TextToSpeech(context) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        paragraphs.forEachIndexed { i, text ->
                            tts.value?.speak(text, TextToSpeech.QUEUE_ADD, null, "p${index + i}")
                        }
                    }
                }
            }
            speaking = true
        }

        val (bg, fg) = mod69Paper(theme)
        val family = mod69Font(font)

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = book?.chapters?.getOrNull(chapter)?.title ?: name,
                    subtitle = book?.title,
                    navigateUp = navigator::pop,
                    actions = {
                        IconButton(onClick = { showChapters = true }) {
                            Icon(Icons.AutoMirrored.Outlined.List, contentDescription = null)
                        }
                        IconButton(onClick = {
                            if (speaking) {
                                tts.value?.stop()
                                speaking = false
                            } else {
                                speakFrom(listState.firstVisibleItemIndex)
                            }
                        }) {
                            Icon(if (speaking) Icons.Outlined.Stop else Icons.Outlined.RecordVoiceOver, contentDescription = null)
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Outlined.FormatSize, contentDescription = null)
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
            bottomBar = {
                val b = book
                if (b != null) {
                    Mod69ChapterBar(index = chapter, count = b.chapters.size, onGo = { chapter = it }, onList = { showChapters = true })
                }
            },
        ) { padding ->
            val b = book
            Box(Modifier.fillMaxSize().background(bg)) {
                when {
                    error != null -> Text(error!!, color = fg, modifier = Modifier.padding(padding).padding(16.dp))
                    b == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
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
                        itemsIndexed(b.chapters[chapter.coerceIn(0, b.chapters.lastIndex)].paragraphs) { index, text ->
                            Text(
                                text = text,
                                color = fg,
                                fontSize = fontSize.sp,
                                lineHeight = (fontSize * lineHeight).sp,
                                fontFamily = family,
                                fontWeight = if (index == 0 && text.length < 90) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.clickable { if (speaking) speakFrom(index) },
                            )
                        }
                    }
                }
            }
        }

        if (showChapters) {
            val b = book
            Mod69ChapterSheet(
                titles = b?.chapters.orEmpty().map { it.title },
                current = chapter,
                onPick = {
                    chapter = it
                    showChapters = false
                    scope.launch { listState.scrollToItem(0) }
                },
                onDismissRequest = { showChapters = false },
            )
        }

        if (showSettings) {
            Mod69TextLookSheet(
                size = fontSize,
                onSize = {
                    fontSize = it
                    p.edit { putFloat("font_size", it) }
                },
                spacing = lineHeight,
                onSpacing = {
                    lineHeight = it
                    p.edit { putFloat("line_height", it) }
                },
                font = font,
                onFont = {
                    font = it
                    p.edit { putString("font", it) }
                },
                theme = theme,
                onTheme = {
                    theme = it
                    p.edit { putString("theme", it) }
                },
                onDismissRequest = { showSettings = false },
            )
        }
    }
}
// KMK <--
