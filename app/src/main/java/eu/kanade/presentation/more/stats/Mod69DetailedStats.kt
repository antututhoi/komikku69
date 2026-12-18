package eu.kanade.presentation.more.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.source.model.SManga
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.ZoneId

// KMK -->
/** 69 mod OT-1: one library entry with everything the detailed statistics can count by. */
data class Mod69StatEntry(
    val type: String,
    val status: String,
    val tags: List<String>,
    val source: String,
    val language: String,
    val length: String,
    val startYear: String,
    val score: String,
    val trackers: List<String>,
    val categories: List<String>,
    val readChapters: Long,
    val readTimeMs: Long,
)

enum class Mod69StatBy(val label: StringResource) {
    Type(KMR.strings.mod69_stat_by_type),
    Status(KMR.strings.mod69_stat_by_status),
    Tag(KMR.strings.mod69_stat_by_tag),
    Source(KMR.strings.mod69_stat_by_source),
    Language(KMR.strings.mod69_stat_by_language),
    Length(KMR.strings.mod69_stat_by_length),
    StartYear(KMR.strings.mod69_stat_by_year),
    Score(KMR.strings.mod69_stat_by_score),
    Tracker(KMR.strings.mod69_stat_by_tracker),
    ;

    fun keys(e: Mod69StatEntry): List<String> = when (this) {
        Type -> listOf(e.type)
        Status -> listOf(e.status)
        Tag -> e.tags.ifEmpty { listOf("—") }
        Source -> listOf(e.source)
        Language -> listOf(e.language)
        Length -> listOf(e.length)
        StartYear -> listOf(e.startYear)
        Score -> listOf(e.score)
        Tracker -> e.trackers.ifEmpty { listOf("—") }
    }
}

internal val mod69StatusNames = mapOf(
    SManga.ONGOING to "Ongoing",
    SManga.COMPLETED to "Completed",
    SManga.LICENSED to "Licensed",
    SManga.PUBLISHING_FINISHED to "Publishing finished",
    SManga.CANCELLED to "Cancelled",
    SManga.ON_HIATUS to "On hiatus",
)

private fun lengthBucket(chapters: Long): String = when {
    chapters <= 0 -> "0"
    chapters <= 10 -> "1–10"
    chapters <= 50 -> "11–50"
    chapters <= 100 -> "51–100"
    chapters <= 200 -> "101–200"
    chapters <= 500 -> "201–500"
    else -> "500+"
}

private fun seriesType(tags: List<String>, lang: String): String {
    val t = tags.map { it.lowercase() }
    return when {
        t.any { "manhwa" in it } || lang.startsWith("ko") -> "Manhwa"
        t.any { "manhua" in it } || lang.startsWith("zh") -> "Manhua"
        t.any { "webtoon" in it } -> "Webtoon"
        t.any { it == "comic" || "western" in it } -> "Comic"
        else -> "Manga"
    }
}

suspend fun loadMod69StatEntries(): List<Mod69StatEntry> = withIOContext {
    val zone = ZoneId.systemDefault()
    val library = Injekt.get<GetLibraryManga>().await().distinctBy { it.id }
    val sourceManager = Injekt.get<SourceManager>()
    val getHistory = Injekt.get<GetHistory>()
    val getChapters = Injekt.get<GetChaptersByMangaId>()
    val trackerManager = Injekt.get<TrackerManager>()
    val tracks = runCatching { Injekt.get<GetTracks>().await() }.getOrDefault(emptyList()).groupBy { it.mangaId }
    val categoryNames = runCatching { Injekt.get<GetCategories>().await() }.getOrDefault(emptyList())
        .associate { it.id to it.name.ifBlank { "Default" } }
    library.map { item ->
        val manga = item.manga
        val source = sourceManager.getOrStub(manga.source)
        val tags = manga.genre.orEmpty().map(String::trim).filter(String::isNotEmpty).distinctBy(String::lowercase)
        val firstUpload = runCatching { getChapters.await(manga.id) }.getOrDefault(emptyList())
            .map { it.dateUpload }.filter { it > 0 }.minOrNull()
        val mangaTracks = tracks[manga.id].orEmpty()
        val scores = mangaTracks.mapNotNull { t ->
            trackerManager.get(t.trackerId)?.let { runCatching { it.get10PointScore(t) }.getOrNull() }
        }.filter { it > 0 }
        val time = runCatching { getHistory.await(manga.id) }.getOrDefault(emptyList())
            .sumOf { it.readDuration.coerceAtLeast(0) }
        Mod69StatEntry(
            type = seriesType(tags, source.lang),
            status = mod69StatusNames[manga.status.toInt()] ?: "Unknown",
            tags = tags,
            source = source.name,
            language = source.lang.ifBlank { "?" },
            length = lengthBucket(item.totalChapters),
            startYear = firstUpload?.let { Instant.ofEpochMilli(it).atZone(zone).year.toString() } ?: "?",
            score = if (scores.isEmpty()) "—" else scores.average().toInt().coerceIn(1, 10).toString(),
            trackers = mangaTracks.mapNotNull { trackerManager.get(it.trackerId)?.name }.distinct(),
            categories = item.categories.mapNotNull { categoryNames[it] }.ifEmpty { listOf("Default") },
            readChapters = item.readCount,
            readTimeMs = time,
        )
    }
}

internal val mod69PieColors = listOf(
    Color(0xFF4E79A7),
    Color(0xFFF28E2B),
    Color(0xFFE15759),
    Color(0xFF76B7B2),
    Color(0xFF59A14F),
    Color(0xFFEDC948),
    Color(0xFFB07AA1),
    Color(0xFFFF9DA7),
    Color(0xFF9C755F),
    Color(0xFFBAB0AC),
)

/** A ring chart: one slice per (name, count), with a small legend. Shows the 9 biggest, the rest as "Other". */
@Composable
fun Mod69Pie(rows: List<Pair<String, Int>>, size: Dp = 140.dp, percentOf: Int? = null) {
    if (rows.isEmpty()) return
    val sorted = rows.sortedByDescending { it.second }
    val shown = if (sorted.size > 10) {
        sorted.take(9) + ("Other" to sorted.drop(9).sumOf { it.second })
    } else {
        sorted
    }
    val total = shown.sumOf { it.second }.coerceAtLeast(1)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = this.size.minDimension * 0.22f
            val inset = stroke / 2
            var start = -90f
            shown.forEachIndexed { i, (_, count) ->
                val sweep = 360f * count / total
                drawArc(
                    color = mod69PieColors[i % mod69PieColors.size],
                    startAngle = start,
                    sweepAngle = (sweep - 1.5f).coerceAtLeast(0.5f),
                    useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = Size(this.size.width - stroke, this.size.height - stroke),
                    style = Stroke(width = stroke),
                )
                start += sweep
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            shown.forEachIndexed { i, (name, count) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(mod69PieColors[i % mod69PieColors.size], CircleShape),
                    )
                    Text(
                        text = " $name · $count (${count * 100 / (percentOf ?: total).coerceAtLeast(1)}%)",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun hours(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}

/** OT-1: pick what to count by, filter by category / source / status, see a ring chart and a card per group. */
@Composable
fun Mod69DetailedStatsContent(padding: PaddingValues) {
    val entries by produceState<List<Mod69StatEntry>?>(null) {
        value = runCatching { loadMod69StatEntries() }.getOrDefault(emptyList())
    }
    val all = entries
    if (all == null) {
        LoadingScreen(Modifier.padding(padding))
        return
    }
    var by by remember { mutableStateOf(Mod69StatBy.Type) }
    var category by remember { mutableStateOf<String?>(null) }
    var source by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }

    val filtered = all.filter {
        (category == null || category in it.categories) &&
            (source == null || it.source == source) &&
            (status == null || it.status == status)
    }
    val groups = filtered
        .flatMap { e -> by.keys(e).map { it to e } }
        .groupBy({ it.first }, { it.second })
        .entries
        .sortedByDescending { it.value.size }

    LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp)) {
        item(key = "by") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                items(Mod69StatBy.entries) { option ->
                    FilterChip(
                        selected = by == option,
                        onClick = { by = option },
                        label = { Text(stringResource(option.label)) },
                    )
                }
            }
        }
        item(key = "filters") {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterMenu(
                    label = stringResource(KMR.strings.mod69_stat_category),
                    value = category,
                    options = all.flatMap { it.categories }.distinct().sorted(),
                    onPick = { category = it },
                )
                FilterMenu(
                    label = stringResource(KMR.strings.mod69_stat_source),
                    value = source,
                    options = all.map { it.source }.distinct().sorted(),
                    onPick = { source = it },
                )
                FilterMenu(
                    label = stringResource(KMR.strings.mod69_stat_status),
                    value = status,
                    options = all.map { it.status }.distinct().sorted(),
                    onPick = { status = it },
                )
            }
        }
        item(key = "pie") {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(KMR.strings.mod69_stat_entries, filtered.size),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                // tags and trackers: one entry can be in many groups, so % is of the entries
                Mod69Pie(groups.map { it.key to it.value.size }, size = 150.dp, percentOf = filtered.size)
            }
        }
        items(groups, key = { "g-${by.name}-${it.key}" }) { (name, list) ->
            val index = groups.indexOfFirst { it.key == name }
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(
                                if (index in 0..8) mod69PieColors[index] else mod69PieColors.last(),
                                CircleShape,
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                    ) {
                        Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = stringResource(
                                KMR.strings.mod69_stat_group_line,
                                list.sumOf { it.readChapters }.toInt(),
                                hours(list.sumOf { it.readTimeMs }),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = list.size.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterMenu(label: String, value: String?, options: List<String>, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = value != null,
            onClick = { open = true },
            label = { Text(value ?: label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(KMR.strings.mod69_stat_any, label)) },
                onClick = {
                    open = false
                    onPick(null)
                },
            )
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        open = false
                        onPick(option)
                    },
                )
            }
        }
    }
}
// KMK <--
