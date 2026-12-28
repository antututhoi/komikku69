package eu.kanade.tachiyomi.ui.mod69.anime

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.ui.mod69.Mod69CoverTile
import eu.kanade.tachiyomi.ui.mod69.Mod69Dot
import eu.kanade.tachiyomi.ui.mod69.Mod69Empty
import eu.kanade.tachiyomi.ui.mod69.Mod69Heading
import eu.kanade.tachiyomi.ui.mod69.Mod69Line
import eu.kanade.tachiyomi.ui.mod69.Mod69Look
import eu.kanade.tachiyomi.ui.mod69.Mod69Pill
import eu.kanade.tachiyomi.ui.mod69.Mod69SearchField
import eu.kanade.tachiyomi.ui.mod69.Mod69Sheet
import eu.kanade.tachiyomi.ui.mod69.Mod69Tabs
import eu.kanade.tachiyomi.ui.mod69.Mod69Toggle
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.Mod69Loading
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
@Composable
internal fun AnimeCover(url: String?, sourceId: Long, modifier: Modifier) {
    val context = LocalContext.current
    val source = remember(sourceId) { Mod69Anime.source(sourceId) as? AnimeHttpSource }
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(url)
            .apply {
                source?.headers?.let { h ->
                    httpHeaders(NetworkHeaders.Builder().apply { h.names().forEach { set(it, h[it].orEmpty()) } }.build())
                }
            }
            .build(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

/** Start screen: my saved anime and the anime sources. */
class Mod69AnimeHomeScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        var tab by rememberSaveable { mutableIntStateOf(0) }
        var loading by remember { mutableStateOf(true) }
        var reload by remember { mutableIntStateOf(0) }
        var extensions by remember { mutableStateOf<List<Mod69Anime.Extension>>(emptyList()) }
        LaunchedEffect(reload) {
            loading = true
            extensions = runCatching { Mod69Anime.load(context, force = reload > 0) }.getOrDefault(emptyList())
            loading = false
        }
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.mod69_anime),
                    navigateUp = navigator::pop,
                    actions = {
                        IconButton(onClick = { reload++ }) { Icon(Icons.Outlined.Refresh, contentDescription = null) }
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                Mod69Tabs(
                    options = listOf(
                        0 to stringResource(KMR.strings.mod69_anime_my),
                        1 to stringResource(KMR.strings.mod69_anime_sources),
                    ),
                    selected = tab,
                    onPick = { tab = it },
                    icon = { if (it == 0) Icons.Rounded.Favorite else Icons.Rounded.Extension },
                )
                if (loading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Mod69Loading() }
                    return@Column
                }
                if (tab == 0) {
                    Mod69AnimeSavedGrid(reload)
                } else {
                    Mod69AnimeSourcesList()
                }
            }
        }
    }
}

/** CMP-UI-4: my saved anime as a cover grid (used by More → Anime and the Library tab). */
@Composable
internal fun Mod69AnimeSavedGrid(reload: Int, modifier: Modifier = Modifier, contentPadding: PaddingValues = Mod69Look.gridPadding) {
    val navigator = LocalNavigator.currentOrThrow
    val context = LocalContext.current
    val saved = remember(reload) { Mod69Anime.saved(context) }
    if (saved.isEmpty()) {
        Mod69Empty(Icons.Rounded.FavoriteBorder, stringResource(KMR.strings.mod69_anime_my_empty), modifier)
        return
    }
    LazyVerticalGrid(
        columns = Mod69Look.coverCells,
        contentPadding = contentPadding,
        horizontalArrangement = Mod69Look.gap,
        verticalArrangement = Mod69Look.gap,
        modifier = modifier,
    ) {
        items(saved, key = { "${it.sourceId}${it.url}" }) { item ->
            Mod69CoverTile(
                title = item.title,
                onClick = {
                    val anime = SAnime.create().apply {
                        url = item.url
                        title = item.title
                        thumbnail_url = item.thumbnail
                    }
                    navigator.push(Mod69AnimeDetailsScreen(item.sourceId, anime))
                },
            ) { AnimeCover(item.thumbnail, item.sourceId, it) }
        }
    }
}

/** CMP-UI-4: the anime sources from installed Aniyomi extensions (used by More → Anime and the Browse tab). */
@Composable
internal fun Mod69AnimeSourcesList(modifier: Modifier = Modifier, contentPadding: PaddingValues = Mod69Look.listPadding) {
    val navigator = LocalNavigator.currentOrThrow
    val sources = Mod69Anime.sources()
    if (sources.isEmpty()) {
        Mod69Empty(Icons.Rounded.Extension, stringResource(KMR.strings.mod69_anime_no_ext), modifier)
        return
    }
    LazyColumn(contentPadding = contentPadding, modifier = modifier) {
        itemsIndexed(sources, key = { _, it -> it.id }) { i, source ->
            Mod69Line(
                isFirst = i == 0,
                isLast = i == sources.lastIndex,
                title = source.name,
                subtitle = LocaleHelper.getLocalizedDisplayName(source.lang),
                onClick = { navigator.push(Mod69AnimeBrowseScreen(source.id)) },
                end = { Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = null) },
            ) { Mod69Dot(name = source.name) }
        }
    }
}

/** Popular / latest / search of one anime source. */
class Mod69AnimeBrowseScreen(private val sourceId: Long) : Screen() {

    override val key = "mod69-anime-browse-$sourceId"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        var source by remember { mutableStateOf(Mod69Anime.source(sourceId)) }
        var query by remember { mutableStateOf("") }
        var mode by remember { mutableStateOf("popular") }
        var page by remember { mutableIntStateOf(1) }
        var items by remember { mutableStateOf<List<SAnime>>(emptyList()) }
        var hasNext by remember { mutableStateOf(false) }
        var loading by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        var searchText by remember { mutableStateOf("") }
        var attempt by remember { mutableIntStateOf(0) }
        LaunchedEffect(mode, query, page, attempt) {
            loading = true
            if (source == null) {
                runCatching { Mod69Anime.load(context) }
                source = Mod69Anime.source(sourceId)
            }
            val s = source ?: run {
                error = context.stringResource(KMR.strings.mod69_anime_no_ext)
                loading = false
                return@LaunchedEffect
            }
            error = null
            if (page == 1) items = emptyList()
            runCatching {
                withIOContext {
                    when {
                        query.isNotBlank() -> s.getSearchAnime(page, query, s.getFilterList())
                        mode == "latest" && s.supportsLatest -> s.getLatestUpdates(page)
                        else -> s.getPopularAnime(page)
                    }
                }
            }.onSuccess {
                // some sites repeat an entry on the next page
                items = (if (page == 1) it.animes else items + it.animes).distinctBy { anime -> anime.url }
                hasNext = it.hasNextPage
            }.onFailure { error = it.message ?: it.toString() }
            loading = false
        }
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(title = source?.name ?: "?", navigateUp = navigator::pop, scrollBehavior = scrollBehavior)
            },
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                Mod69SearchField(
                    value = searchText,
                    onValueChange = {
                        searchText = it
                        if (it.isEmpty() && query.isNotEmpty()) {
                            page = 1
                            query = ""
                        }
                    },
                    placeholder = stringResource(KMR.strings.mod69_anime_search),
                    onSearch = {
                        page = 1
                        query = searchText.trim()
                    },
                )
                if (query.isBlank()) {
                    Mod69Tabs(
                        options = listOfNotNull(
                            "popular" to stringResource(MR.strings.popular),
                            ("latest" to stringResource(MR.strings.latest)).takeIf { source?.supportsLatest == true },
                        ),
                        selected = mode,
                        onPick = {
                            page = 1
                            mode = it
                        },
                        icon = { if (it == "popular") Icons.Rounded.LocalFireDepartment else Icons.Rounded.NewReleases },
                    )
                }
                val problem = error
                when {
                    items.isEmpty() && loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Mod69Loading() }
                    items.isEmpty() && problem != null -> Mod69Empty(
                        Icons.Rounded.CloudOff,
                        problem,
                        action = stringResource(MR.strings.action_retry),
                        onAction = { attempt++ },
                    )
                    items.isEmpty() -> Mod69Empty(Icons.Rounded.SearchOff, stringResource(KMR.strings.mod69_anime_nothing_here))
                    else -> LazyVerticalGrid(
                        columns = Mod69Look.coverCells,
                        contentPadding = Mod69Look.gridPadding,
                        horizontalArrangement = Mod69Look.gap,
                        verticalArrangement = Mod69Look.gap,
                    ) {
                        items(items, key = { it.url }) { anime ->
                            Mod69CoverTile(
                                title = anime.title,
                                onClick = { navigator.push(Mod69AnimeDetailsScreen(sourceId, anime)) },
                            ) { AnimeCover(anime.thumbnail_url, sourceId, it) }
                        }
                        if (hasNext || loading || problem != null) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                                    when {
                                        loading -> Mod69Loading()
                                        problem != null -> FilledTonalButton(onClick = { attempt++ }) { Text(stringResource(MR.strings.action_retry)) }
                                        else -> FilledTonalButton(onClick = { page++ }) { Text(stringResource(KMR.strings.mod69_anime_more)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val HALFWAY = 0.01f..0.95f

/** How far an episode was played, 0 to 1. */
private fun mod69Watched(context: android.content.Context, sourceId: Long, episode: SEpisode): Float {
    val (at, length) = Mod69Anime.position(context, sourceId, episode.url)
    return if (length > 0) at.toFloat() / length else 0f
}

/** Details and episodes of one anime. Tap an episode to pick a video and play it. */
class Mod69AnimeDetailsScreen private constructor(
    private val sourceId: Long,
    private val url: String,
    private val title: String,
    private val thumbnail: String?,
) : Screen() {

    // Android saves the open screens when you leave the app: only plain texts survive that, an SAnime crashes it
    constructor(sourceId: Long, anime: SAnime) : this(sourceId, anime.url, anime.title, anime.thumbnail_url)

    override val key = "mod69-anime-$sourceId-$url"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val start = remember {
            SAnime.create().also {
                it.url = url
                it.title = title
                it.thumbnail_url = thumbnail
            }
        }
        var source by remember { mutableStateOf(Mod69Anime.source(sourceId)) }
        var anime by remember { mutableStateOf(start) }
        var episodes by remember { mutableStateOf<List<SEpisode>?>(null) }
        var error by remember { mutableStateOf<String?>(null) }
        var saved by remember { mutableStateOf(Mod69Anime.isSaved(context, sourceId, start.url)) }
        var videos by remember { mutableStateOf<Pair<SEpisode, List<Video>>?>(null) }
        // the address of the episode whose videos are being looked for
        var loadingVideos by remember { mutableStateOf<String?>(null) }
        var watchedTick by remember { mutableIntStateOf(0) }
        LaunchedEffect(Unit) {
            // after Android closed the app in the background the extensions aren't loaded yet
            if (source == null) {
                runCatching { Mod69Anime.load(context) }
                source = Mod69Anime.source(sourceId)
            }
            val s = source ?: run {
                error = context.stringResource(KMR.strings.mod69_anime_no_ext)
                episodes = emptyList()
                return@LaunchedEffect
            }
            runCatching { withIOContext { s.getAnimeDetails(start) } }.onSuccess { details ->
                details.url = start.url
                if (details.title.isBlank()) details.title = start.title
                if (details.thumbnail_url.isNullOrBlank()) details.thumbnail_url = start.thumbnail_url
                anime = details
            }
            runCatching { withIOContext { s.getEpisodeList(start) } }
                .onSuccess { episodes = it }
                .onFailure {
                    error = it.message
                    episodes = emptyList()
                }
        }
        // CMP-UI-4 step 1b: keep the library's unwatched count right
        LaunchedEffect(episodes, watchedTick, saved) {
            episodes?.takeIf { it.isNotEmpty() }?.let { Mod69AnimeLibrary.setCounts(context, sourceId, start.url, it) }
        }
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = anime.title,
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { padding ->
            val list = episodes
            // playing marks an episode as watched, so one stopped halfway comes first; else the oldest that isn't watched
            // (sites list the newest first)
            val next = remember(list, watchedTick) {
                list?.firstOrNull { Mod69Anime.isWatched(context, sourceId, it.url) }
                    ?.takeIf { mod69Watched(context, sourceId, it) in HALFWAY }
                    ?: list?.lastOrNull { !Mod69Anime.isWatched(context, sourceId, it.url) }
            }
            val started = remember(list, watchedTick) { list.orEmpty().any { Mod69Anime.isWatched(context, sourceId, it.url) } }

            fun open(episode: SEpisode) {
                val s = source ?: return
                if (loadingVideos != null) return
                loadingVideos = episode.url
                scope.launch {
                    val found = runCatching { Mod69Anime.videos(s, episode) }.getOrDefault(emptyList())
                    loadingVideos = null
                    if (found.isEmpty()) context.toast(KMR.strings.mod69_anime_no_video) else videos = episode to found
                }
            }
            LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxSize()) {
                item {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimeCover(
                            anime.thumbnail_url,
                            sourceId,
                            Modifier
                                .size(width = 120.dp, height = 176.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(anime.title, style = MaterialTheme.typography.titleLarge, maxLines = 4, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(source?.name, list?.let { stringResource(KMR.strings.mod69_anime_episode_count, it.size) }).joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item {
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (next != null) {
                            Button(onClick = { open(next) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Text(
                                    if (started) {
                                        stringResource(KMR.strings.mod69_anime_continue, next.name)
                                    } else {
                                        stringResource(MR.strings.action_start)
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                Mod69Anime.toggleSaved(context, sourceId, anime)
                                saved = !saved
                            },
                            modifier = if (next == null) Modifier.weight(1f) else Modifier,
                        ) {
                            Icon(if (saved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, contentDescription = null, modifier = Modifier.size(20.dp))
                            Text(
                                stringResource(if (saved) MR.strings.in_library else MR.strings.add_to_library),
                                maxLines = 1,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
                val genres = anime.genre.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
                if (genres.isNotEmpty()) {
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp),
                        ) { genres.forEach { Mod69Pill(it) } }
                    }
                }
                anime.description?.takeIf { it.isNotBlank() }?.let { text ->
                    item {
                        var isWhole by remember { mutableStateOf(false) }
                        Text(
                            text.trim(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (isWhole) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { isWhole = !isWhole }
                                .animateContentSize()
                                .padding(8.dp),
                        )
                    }
                }
                error?.let { item { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) } }
                if (list == null) {
                    item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { Mod69Loading() } }
                } else if (list.isNotEmpty()) {
                    item { Mod69Heading(stringResource(KMR.strings.mod69_anime_episodes)) }
                }
                itemsIndexed(list.orEmpty(), key = { _, it -> it.url }) { i, episode ->
                    val watched = remember(watchedTick) { Mod69Anime.isWatched(context, sourceId, episode.url) }
                    val part = remember(watchedTick) { mod69Watched(context, sourceId, episode) }
                    Mod69Line(
                        isFirst = i == 0,
                        isLast = i == list.orEmpty().lastIndex,
                        title = episode.name,
                        titleLines = 2,
                        note = episode.date_upload.takeIf { it > 0 }
                            ?.let { java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(it)) },
                        isFaded = watched && part !in HALFWAY,
                        isMarked = episode === next && started,
                        progress = part.takeIf { it in HALFWAY },
                        onClick = { open(episode) },
                        onLongClick = {
                            Mod69Anime.setWatched(context, sourceId, episode.url, !watched)
                            watchedTick++
                        },
                    ) {
                        if (loadingVideos == episode.url) {
                            Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 3.dp) }
                        } else {
                            Mod69Dot(if (watched) Icons.Rounded.Check else Icons.Rounded.PlayArrow, isStrong = episode === next)
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
        videos?.let { (episode, list) ->
            // CMP-OT-4: built-in player or a video app; long-press a video for the other one this time
            var builtIn by remember { mutableStateOf(Mod69Anime.builtInPlayer(context)) }

            fun playVideo(index: Int, useBuiltIn: Boolean) {
                videos = null
                Mod69Anime.addHistory(context, sourceId, anime, episode)
                Mod69Anime.setWatched(context, sourceId, episode.url, true)
                watchedTick++
                runCatching {
                    Mod69Anime.playWith(
                        context,
                        useBuiltIn,
                        sourceId,
                        "${anime.title} - ${episode.name}",
                        list,
                        index,
                        anime,
                        episode,
                        episodes.orEmpty(),
                    )
                }.onFailure { context.toast(KMR.strings.mod69_anime_no_player) }
            }
            Mod69Sheet(title = episode.name, subtitle = anime.title, onDismissRequest = { videos = null }) {
                Mod69Heading(stringResource(KMR.strings.mod69_player_play_in))
                Mod69Tabs(
                    options = listOf(
                        true to stringResource(KMR.strings.mod69_player_builtin),
                        false to stringResource(KMR.strings.mod69_player_external),
                    ),
                    selected = builtIn,
                    onPick = {
                        builtIn = it
                        Mod69Anime.setBuiltInPlayer(context, it)
                    },
                    icon = { if (it) Icons.Rounded.SmartDisplay else Icons.AutoMirrored.Rounded.OpenInNew },
                )
                if (builtIn) {
                    var autoNext by remember { mutableStateOf(Mod69Anime.autoNext(context)) }
                    Mod69Toggle(stringResource(KMR.strings.mod69_player_auto_next), autoNext, {
                        autoNext = it
                        Mod69Anime.setAutoNext(context, it)
                    })
                }
                Mod69Heading(stringResource(KMR.strings.mod69_player_quality))
                list.forEachIndexed { index, video ->
                    Mod69Line(
                        isFirst = index == 0,
                        isLast = index == list.lastIndex,
                        title = video.videoTitle.ifBlank { video.videoUrl.take(50) },
                        titleLines = 2,
                        onClick = { playVideo(index, builtIn) },
                        onLongClick = { playVideo(index, !builtIn) },
                    ) { Mod69Dot(Icons.Rounded.PlayArrow) }
                }
                Text(
                    stringResource(KMR.strings.mod69_player_long_press),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }
    }
}
// KMK <--
