package eu.kanade.tachiyomi.data

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import tachiyomi.data.DatabaseHandler
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// KMK -->
/** 69 mod CMP-OT-6: reading time and finished chapters per day and title. */
object Mod69ReadingLog {
    data class Entry(val day: LocalDate, val mangaId: Long, val ms: Long, val chapters: Int)

    private const val SINCE = "since"

    // one line per day and title: "2026-12-23|42" = "360000,2"
    private val prefs by lazy {
        Injekt.get<Application>().getSharedPreferences("mod69_reading_log", Context.MODE_PRIVATE).also {
            if (!it.contains(SINCE)) it.edit { putString(SINCE, LocalDate.now().toString()) }
        }
    }

    /** The first day that was counted exactly. */
    val since: LocalDate get() = LocalDate.parse(prefs.getString(SINCE, null) ?: LocalDate.now().toString())

    @Synchronized
    fun add(mangaId: Long, ms: Long, chapters: Int) {
        if (ms <= 0 && chapters <= 0) return
        val key = "${LocalDate.now()}|$mangaId"
        val (oldMs, oldChapters) = read(prefs.getString(key, null))
        prefs.edit { putString(key, "${oldMs + ms.coerceAtLeast(0)},${oldChapters + chapters}") }
    }

    private fun read(value: String?): Pair<Long, Int> {
        val parts = value?.split(",") ?: return 0L to 0
        return (parts[0].toLongOrNull() ?: 0L) to (parts.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    suspend fun all(): List<Entry> {
        val start = since
        val exact = prefs.all.mapNotNull { (key, value) ->
            if ("|" !in key) return@mapNotNull null
            val day = runCatching { LocalDate.parse(key.substringBefore("|")) }.getOrNull() ?: return@mapNotNull null
            val id = key.substringAfter("|").toLongOrNull() ?: return@mapNotNull null
            val (ms, chapters) = read(value as? String)
            Entry(day, id, ms, chapters)
        }
        // before that: the last time each chapter was read
        val zone = ZoneId.systemDefault()
        val estimated = Injekt.get<DatabaseHandler>()
            .awaitList { historyQueries.mod69ReadLog { mangaId, readAt, ms -> Triple(mangaId, readAt, ms) } }
            .mapNotNull { (mangaId, readAt, ms) ->
                val at = readAt?.time ?: return@mapNotNull null
                val day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
                if (day < start) Entry(day, mangaId, ms.coerceAtLeast(0), 1) else null
            }
        return exact + estimated
    }
}
// KMK <--
