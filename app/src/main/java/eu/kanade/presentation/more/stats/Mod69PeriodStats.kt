package eu.kanade.presentation.more.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.data.Mod69ReadingLog
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.CheckboxItem
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

// KMK -->
/** 69 mod CMP-OT-6: reading time, chapters, speed and streak for a day, week, month, year or all time. */
@Composable
fun Mod69PeriodSection() {
    var period by rememberSaveable { mutableStateOf("week") }
    var back by rememberSaveable { mutableIntStateOf(0) }
    var onlyLibrary by rememberSaveable { mutableStateOf(false) }
    val log by produceState<List<Mod69ReadingLog.Entry>?>(null) { value = withIOContext { Mod69ReadingLog.all() } }
    val library by produceState<Set<Long>?>(null) {
        value = withIOContext { Injekt.get<GetLibraryManga>().await().map { it.id }.toSet() }
    }
    val medium = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val today = remember { LocalDate.now() }

    val entries = log.orEmpty().filter { !onlyLibrary || it.mangaId in library.orEmpty() }
    val start: LocalDate
    val end: LocalDate
    val label: String
    when (period) {
        "day" -> {
            start = today.minusDays(back.toLong())
            end = start
            label = start.format(medium)
        }
        "week" -> {
            start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(back.toLong())
            end = start.plusDays(6)
            label = "${start.format(medium)} – ${end.format(medium)}"
        }
        "month" -> {
            start = today.withDayOfMonth(1).minusMonths(back.toLong())
            end = start.plusMonths(1).minusDays(1)
            label = start.format(DateTimeFormatter.ofPattern("LLLL yyyy"))
        }
        "year" -> {
            start = today.withDayOfYear(1).minusYears(back.toLong())
            end = start.plusYears(1).minusDays(1)
            label = start.year.toString()
        }
        else -> {
            start = entries.minOfOrNull { it.day } ?: today
            end = today
            label = stringResource(KMR.strings.mod69_period_all)
        }
    }
    val shown = entries.filter { it.day in start..end }
    val ms = shown.sumOf { it.ms }
    val chapters = shown.sumOf { it.chapters }
    val streak = remember(entries, today) {
        val days = entries.map { it.day }.toSet()
        var cursor = if (today in days) today else today.minusDays(1)
        var count = 0
        while (cursor in days) {
            count++
            cursor = cursor.minusDays(1)
        }
        count
    }
    // the bars: weekdays, except for a year (months) and all time (years)
    val bars: List<Pair<String, Long>> = when (period) {
        "year" -> (1..12).map { month ->
            LocalDate.of(2000, month, 1).month.getDisplayName(TextStyle.NARROW, Locale.getDefault()) to
                shown.filter { it.day.monthValue == month }.sumOf { it.ms }
        }
        "all" -> (start.year..end.year).map { year ->
            year.toString() to shown.filter { it.day.year == year }.sumOf { it.ms }
        }
        "day" -> emptyList()
        else -> DayOfWeek.entries.map { day ->
            day.getDisplayName(TextStyle.SHORT, Locale.getDefault()) to
                shown.filter { it.day.dayOfWeek == day }.sumOf { it.ms }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(KMR.strings.mod69_period_title), style = MaterialTheme.typography.titleSmall)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            listOf(
                "day" to KMR.strings.mod69_period_day,
                "week" to KMR.strings.mod69_period_week,
                "month" to KMR.strings.mod69_period_month,
                "year" to KMR.strings.mod69_period_year,
                "all" to KMR.strings.mod69_period_all,
            ).forEach { (key, name) ->
                FilterChip(
                    selected = period == key,
                    onClick = {
                        period = key
                        back = 0
                    },
                    label = { Text(stringResource(name)) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { back++ }, enabled = period != "all") {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = stringResource(KMR.strings.mod69_period_back),
                )
            }
            Text(label, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            IconButton(onClick = { back-- }, enabled = period != "all" && back > 0) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = stringResource(KMR.strings.mod69_period_next),
                )
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val minutes = ms / 60_000
            Text(
                text = if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(stringResource(KMR.strings.mod69_period_time), modifier = Modifier.padding(bottom = 6.dp))
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            val hours = ms / 3_600_000f
            Number(chapters.toString(), stringResource(KMR.strings.mod69_period_chapters), Modifier.weight(1f))
            Number(
                if (hours < 0.05f) "–" else "%.1f".format(chapters / hours),
                stringResource(KMR.strings.mod69_period_speed),
                Modifier.weight(1f),
            )
            Number(streak.toString(), stringResource(KMR.strings.mod69_period_streak), Modifier.weight(1f))
        }
        if (bars.isNotEmpty()) {
            val highest = bars.maxOf { it.second }.coerceAtLeast(1)
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().height(110.dp),
            ) {
                bars.forEach { (name, value) ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) {
                        Box(contentAlignment = Alignment.BottomCenter, modifier = Modifier.weight(1f).fillMaxWidth()) {
                            Box(
                                Modifier
                                    .fillMaxWidth(0.8f)
                                    .fillMaxHeight((value / highest.toFloat()).coerceAtLeast(0.03f))
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        if (value > 0) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                    ),
                            )
                        }
                        Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }
    }
    CheckboxItem(
        label = stringResource(KMR.strings.mod69_period_library),
        checked = onlyLibrary,
        onClick = { onlyLibrary = !onlyLibrary },
    )
    Text(
        text = stringResource(KMR.strings.mod69_period_note, Mod69ReadingLog.since.format(medium)),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun Number(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
// KMK <--
