package eu.kanade.tachiyomi.data.mod69.dict

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.util.JsonReader
import android.util.JsonToken
import eu.kanade.tachiyomi.data.notification.Mod69Progress
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.util.zip.ZipFile

// KMK -->
/**
 * 69 mod, Japanese study: dictionaries in the Yomitan format (.zip), kept in a database of their own.
 * The library database is never touched, and the file is not part of the backup (it can be downloaded again).
 */
object Mod69Dictionary {

    data class Dict(val id: Long, val title: String, val isOn: Boolean, val terms: Int, val frequencies: Int, val pitches: Int)

    data class Sense(val dictionary: String, val tags: String, val text: String)

    /** @param length how many letters of the text belong to this word */
    data class Entry(
        val word: String,
        val reading: String,
        val length: Int,
        val reasons: List<String>,
        val senses: List<Sense>,
        val isCommon: Boolean,
        val frequencies: List<Pair<String, String>> = emptyList(),
        val pitches: List<Int> = emptyList(),
        val rank: Int = Int.MAX_VALUE,
    )

    /** A free dictionary that can be fetched with one tap. */
    enum class Free(val url: String, val megabytes: Int) {
        MEANINGS("https://github.com/yomidevs/jmdict-yomitan/releases/latest/download/JMdict_english.zip", 16),
        PITCH(
            "https://github.com/toasted-nutbread/yomichan-pitch-accent-dictionary/releases/latest/download/kanjium_pitch_accents.zip",
            1,
        ),
        FREQUENCY(
            "https://github.com/MarvNC/jpdb-freq-list/releases/download/2022-05-09/Freq.JPDB_2022-05-10T03_27_02.930Z.zip",
            4,
        ),
    }

    /** What the import is doing, or null. */
    data class Progress(val text: String, val part: Float?)

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress = _progress.asStateFlow()

    /** Goes up when the list of dictionaries changes. */
    private val _version = MutableStateFlow(0)
    val version = _version.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val importing = Mutex()
    private val context: Context get() = Injekt.get<Application>()

    private class Helper(context: Context) : SQLiteOpenHelper(context, "mod69_dictionary.db", null, 1) {
        override fun onConfigure(db: SQLiteDatabase) {
            db.enableWriteAheadLogging()
        }

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE dict(_id INTEGER PRIMARY KEY, title TEXT, is_on INTEGER, place INTEGER, " +
                    "terms INTEGER, freqs INTEGER, pitches INTEGER)",
            )
            db.execSQL("CREATE TABLE term(d INTEGER, w TEXT, r TEXT, tags TEXT, types TEXT, score INTEGER, x TEXT, marks TEXT)")
            db.execSQL("CREATE TABLE freq(d INTEGER, w TEXT, r TEXT, v INTEGER, shown TEXT)")
            db.execSQL("CREATE TABLE pitch(d INTEGER, w TEXT, r TEXT, p TEXT)")
            db.execSQL("CREATE INDEX term_w ON term(w)")
            db.execSQL("CREATE INDEX term_r ON term(r)")
            db.execSQL("CREATE INDEX freq_w ON freq(w)")
            db.execSQL("CREATE INDEX pitch_w ON pitch(w)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    private val helper by lazy { Helper(context) }

    // ---- the list

    fun all(): List<Dict> = helper.readableDatabase
        .rawQuery("SELECT _id, title, is_on, terms, freqs, pitches FROM dict ORDER BY place, _id", null)
        .rows { Dict(getLong(0), getString(1), getInt(2) == 1, getInt(3), getInt(4), getInt(5)) }

    suspend fun setOn(id: Long, on: Boolean) = change { update("dict", ContentValues().apply { put("is_on", if (on) 1 else 0) }, "_id=$id", null) }

    suspend fun moveUp(id: Long) = change {
        val ids = all().map { it.id }.toMutableList()
        val i = ids.indexOf(id)
        if (i > 0) ids.add(i - 1, ids.removeAt(i))
        ids.forEachIndexed { place, dict -> execSQL("UPDATE dict SET place=$place WHERE _id=$dict") }
    }

    suspend fun delete(id: Long) = importing.withLock { change { remove(id) } }

    private fun SQLiteDatabase.remove(id: Long) {
        listOf("term", "freq", "pitch").forEach { execSQL("DELETE FROM $it WHERE d=$id") }
        execSQL("DELETE FROM dict WHERE _id=$id")
    }

    private suspend fun change(block: SQLiteDatabase.() -> Unit) = withContext(Dispatchers.IO) {
        helper.writableDatabase.run {
            beginTransaction()
            try {
                block()
                setTransactionSuccessful()
            } finally {
                endTransaction()
            }
        }
        _version.value++
    }

    // ---- getting dictionaries

    fun download(list: List<Free>) {
        scope.launch {
            importing.withLock {
                list.forEach { free ->
                    work(free.name.lowercase()) { file ->
                        _progress.value = Progress("Downloading…", null)
                        val client = Injekt.get<NetworkHelper>().client.newBuilder()
                            .callTimeout(20, java.util.concurrent.TimeUnit.MINUTES)
                            .build()
                        client.newCall(GET(free.url)).awaitSuccess().use { response ->
                            val total = response.body.contentLength().takeIf { it > 0 } ?: (free.megabytes * 1_000_000L)
                            var done = 0L
                            file.outputStream().use { out ->
                                val input = response.body.byteStream()
                                val buffer = ByteArray(128 * 1024)
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    out.write(buffer, 0, n)
                                    done += n
                                    _progress.value = Progress(
                                        "Downloading… ${done / 1_000_000} / ${total / 1_000_000} MB",
                                        (done.toFloat() / total).coerceAtMost(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun import(uris: List<Uri>) {
        scope.launch {
            importing.withLock {
                uris.forEach { uri ->
                    work(uri.lastPathSegment.orEmpty().substringAfterLast('/')) { file ->
                        context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
                    }
                }
            }
        }
    }

    private suspend fun work(name: String, fill: suspend (File) -> Unit) {
        val file = File(context.cacheDir, "mod69_dictionary.zip")
        val id = Mod69Progress.ID_DICTIONARY
        try {
            _progress.value = Progress("…", null)
            fill(file)
            val dict = read(file)
            _version.value++
            Mod69Progress.finish(context, id, "Dictionary added", listOf(dict))
        } catch (e: Exception) {
            Mod69Progress.finish(context, id, "Could not add the dictionary", listOf(name, e.message ?: e.toString()))
        } finally {
            file.delete()
            _progress.value = null
        }
    }

    private fun read(file: File): String = ZipFile(file).use { zip ->
        val index = zip.getEntry("index.json") ?: error("This .zip is not a Yomitan dictionary (no index.json)")
        var title = ""
        var format = 0
        JsonReader(zip.getInputStream(index).reader()).use { json ->
            json.beginObject()
            while (json.hasNext()) {
                when (json.nextName()) {
                    "title" -> title = json.nextString()
                    "format", "version" -> format = json.nextInt()
                    else -> json.skipValue()
                }
            }
        }
        if (format != 3) error("Only dictionaries of format 3 work (this one: $format)")
        val banks = zip.entries().asSequence().map { it.name }
            .filter { it.startsWith("term_bank_") || it.startsWith("term_meta_bank_") }.toList()
        if (banks.isEmpty()) error("No words in this dictionary (kanji-only dictionaries don't work)")

        val db = helper.writableDatabase
        // a newer copy of the same dictionary replaces the old one: "JMdict [2026-12-23]" and "JMdict [2027-01-05]"
        val plain = title.substringBefore(" [").trim()
        val old = all().filter { it.title.substringBefore(" [").trim() == plain }
        db.beginTransaction()
        try {
            old.forEach { db.remove(it.id) }
            val id = db.insertOrThrow(
                "dict",
                null,
                ContentValues().apply {
                    put("title", title)
                    put("is_on", 1)
                    put("place", 1000)
                },
            )
            val counts = IntArray(3)
            banks.forEachIndexed { i, name ->
                _progress.value = Progress("$plain: ${i + 1} / ${banks.size}", i.toFloat() / banks.size)
                JsonReader(zip.getInputStream(zip.getEntry(name)).buffered(1 shl 16).reader()).use { json ->
                    json.isLenient = true
                    if (name.startsWith("term_bank_")) counts[0] += db.addTerms(id, json) else db.addMeta(id, json, counts)
                }
            }
            db.execSQL("UPDATE dict SET terms=${counts[0]}, freqs=${counts[1]}, pitches=${counts[2]} WHERE _id=$id")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        title
    }

    private fun SQLiteDatabase.addTerms(id: Long, json: JsonReader): Int {
        var count = 0
        compileStatement("INSERT INTO term VALUES(?,?,?,?,?,?,?,?)").use { insert ->
            json.beginArray()
            while (json.hasNext()) {
                json.beginArray()
                val word = json.text()
                val reading = json.text().ifEmpty { word }
                val tags = json.text()
                val types = json.text()
                val score = json.nextDouble().toLong()
                val meaning = StringBuilder()
                json.beginArray()
                while (json.hasNext()) {
                    val part = glossary(json)
                    if (part.isNotEmpty()) {
                        if (meaning.isNotEmpty()) meaning.append(if ('\n' in part) "\n" else "; ")
                        meaning.append(part)
                    }
                }
                json.endArray()
                if (json.hasNext()) json.skipValue()
                val marks = if (json.hasNext()) json.text() else ""
                while (json.hasNext()) json.skipValue()
                json.endArray()
                if (meaning.isEmpty() || tags == "forms") continue
                insert.bindLong(1, id)
                insert.bindString(2, word)
                insert.bindString(3, reading)
                insert.bindString(4, tags)
                insert.bindString(5, types)
                insert.bindLong(6, score)
                insert.bindString(7, meaning.toString())
                insert.bindString(8, marks)
                insert.executeInsert()
                count++
            }
        }
        return count
    }

    private fun SQLiteDatabase.addMeta(id: Long, json: JsonReader, counts: IntArray) {
        val freq = compileStatement("INSERT INTO freq VALUES(?,?,?,?,?)")
        val pitch = compileStatement("INSERT INTO pitch VALUES(?,?,?,?)")
        json.beginArray()
        while (json.hasNext()) {
            json.beginArray()
            val word = json.text()
            when (json.text()) {
                "freq" -> {
                    val found = Frequency()
                    frequency(json, found)
                    freq.bindLong(1, id)
                    freq.bindString(2, word)
                    freq.bindString(3, found.reading)
                    freq.bindLong(4, found.value)
                    freq.bindString(5, found.shown.ifEmpty { found.value.toString() })
                    freq.executeInsert()
                    counts[1]++
                }
                "pitch" -> {
                    var reading = ""
                    val places = mutableListOf<Int>()
                    json.beginObject()
                    while (json.hasNext()) {
                        when (json.nextName()) {
                            "reading" -> reading = json.text()
                            "pitches" -> {
                                json.beginArray()
                                while (json.hasNext()) {
                                    json.beginObject()
                                    while (json.hasNext()) {
                                        if (json.nextName() == "position" && json.peek() == JsonToken.NUMBER) {
                                            places += json.nextInt()
                                        } else {
                                            json.skipValue()
                                        }
                                    }
                                    json.endObject()
                                }
                                json.endArray()
                            }
                            else -> json.skipValue()
                        }
                    }
                    json.endObject()
                    if (places.isNotEmpty()) {
                        pitch.bindLong(1, id)
                        pitch.bindString(2, word)
                        pitch.bindString(3, reading)
                        pitch.bindString(4, places.distinct().joinToString(","))
                        pitch.executeInsert()
                        counts[2]++
                    }
                }
                else -> json.skipValue()
            }
            while (json.hasNext()) json.skipValue()
            json.endArray()
        }
        freq.close()
        pitch.close()
    }

    private class Frequency(var reading: String = "", var value: Long = 0, var shown: String = "")

    /** 123, "123", {value, displayValue} or {reading, frequency: any of these}. */
    private fun frequency(json: JsonReader, into: Frequency) {
        when (json.peek()) {
            JsonToken.NUMBER -> into.value = json.nextDouble().toLong()
            JsonToken.STRING -> {
                into.shown = json.nextString()
                into.value = Regex("\\d+").find(into.shown)?.value?.toLongOrNull() ?: 0
            }
            JsonToken.BEGIN_OBJECT -> {
                json.beginObject()
                while (json.hasNext()) {
                    when (json.nextName()) {
                        "reading" -> into.reading = json.text()
                        "value" -> into.value = json.nextDouble().toLong()
                        "displayValue" -> into.shown = json.text()
                        "frequency" -> frequency(json, into)
                        else -> json.skipValue()
                    }
                }
                json.endObject()
            }
            else -> json.skipValue()
        }
    }

    private fun JsonReader.text(): String = when (peek()) {
        JsonToken.STRING, JsonToken.NUMBER -> nextString()
        else -> {
            skipValue()
            ""
        }
    }

    private const val ITEM = '\u0001'
    private val hiddenParts = setOf("references", "antonyms", "formsTable", "forms", "attribution", "attribution-footnote", "graphic")

    private fun glossary(json: JsonReader): String {
        // [word, [rules]] only points to another word
        if (json.peek() == JsonToken.BEGIN_ARRAY) {
            json.skipValue()
            return ""
        }
        return plain(json).split(ITEM).map { it.trim() }.filter { it.isNotEmpty() }.joinToString("; ")
            .replace(Regex(" *\\n[\\s;]*"), "\n").trim()
    }

    /** The text of a formatted meaning; what a part is only becomes known after its content was read. */
    private fun plain(json: JsonReader): String = when (json.peek()) {
        JsonToken.STRING, JsonToken.NUMBER -> json.nextString()
        JsonToken.BEGIN_ARRAY -> buildString {
            json.beginArray()
            while (json.hasNext()) append(plain(json))
            json.endArray()
        }
        JsonToken.BEGIN_OBJECT -> {
            var content = ""
            var tag = ""
            var kind = ""
            json.beginObject()
            while (json.hasNext()) {
                when (json.nextName()) {
                    "content", "text" -> content = plain(json)
                    "tag" -> tag = json.text()
                    "type" -> if (json.text() == "image") tag = "img"
                    "data" -> if (json.peek() == JsonToken.BEGIN_OBJECT) {
                        json.beginObject()
                        while (json.hasNext()) if (json.nextName() == "content") kind = json.text() else json.skipValue()
                        json.endObject()
                    } else {
                        json.skipValue()
                    }
                    else -> json.skipValue()
                }
            }
            json.endObject()
            when {
                kind in hiddenParts || tag in setOf("rt", "rp", "img") -> ""
                kind in setOf("notes", "infoGlossary", "sourceLanguages") -> "$ITEM(${content.trim(ITEM).replace(ITEM.toString(), "; ")})$ITEM"
                tag == "li" -> "$content$ITEM"
                tag == "br" -> "\n"
                tag in setOf("div", "p", "tr", "table") -> "$content\n"
                tag in setOf("td", "th") -> "$content "
                else -> content
            }
        }
        else -> {
            json.skipValue()
            ""
        }
    }

    // ---- looking up

    private class Row(val dict: Long, val word: String, val reading: String, val tags: String, val types: String, val text: String, val marks: String)

    /** The short marks of JMdict in plain words; marks of other dictionaries stay as they are. */
    private fun kinds(tags: String): String = tags.split(' ').filterNot { it.isEmpty() || it.all(Char::isDigit) }
        .map { tag ->
            when {
                tag in kindNames -> kindNames.getValue(tag)
                tag.startsWith("v1") || tag.startsWith("v5") || tag == "vk" || tag == "vz" -> "verb"
                else -> tag
            }
        }
        .distinct().joinToString(", ")

    private val kindNames = mapOf(
        "n" to "noun",
        "pn" to "pronoun",
        "vs" to "verb with する",
        "vs-i" to "verb",
        "vs-s" to "verb",
        "vt" to "takes を",
        "vi" to "without を",
        "adj-i" to "い adjective",
        "adj-ix" to "い adjective",
        "adj-na" to "な adjective",
        "adj-no" to "with の",
        "adj-pn" to "before a noun",
        "adj-t" to "たる adjective",
        "adj-f" to "before a noun",
        "adv" to "adverb",
        "adv-to" to "adverb with と",
        "aux" to "helper",
        "aux-v" to "helper verb",
        "aux-adj" to "helper adjective",
        "conj" to "conjunction",
        "cop" to "copula",
        "ctr" to "counter",
        "exp" to "expression",
        "int" to "interjection",
        "num" to "number",
        "pref" to "prefix",
        "prt" to "particle",
        "suf" to "suffix",
        "n-suf" to "suffix",
        "n-pref" to "prefix",
        "uk" to "mostly in kana",
        "col" to "casual",
        "sl" to "slang",
        "vulg" to "vulgar",
        "derog" to "insulting",
        "hon" to "respectful",
        "hum" to "humble",
        "pol" to "polite",
        "arch" to "old",
        "dated" to "dated",
        "rare" to "rare",
        "abbr" to "short form",
        "id" to "idiom",
        "on-mim" to "sound word",
        "fam" to "familiar",
        "chn" to "children's word",
        "male" to "male speech",
        "fem" to "female speech",
        "form" to "formal",
        "joc" to "joking",
    )

    private const val COLUMNS = "d, w, r, tags, types, x, marks"

    private fun Cursor.toRow() = Row(getLong(0), getString(1), getString(2), getString(3), getString(4), getString(5), getString(6))

    private fun <T> Cursor.rows(block: Cursor.() -> T): List<T> = use { c -> buildList { while (c.moveToNext()) add(c.block()) } }

    private fun SQLiteDatabase.find(table: String, columns: String, column: String, values: Collection<String>): List<Cursor> =
        values.chunked(400).map { part ->
            rawQuery("SELECT $columns FROM $table WHERE $column IN (${part.joinToString(",") { "?" }})", part.toTypedArray())
        }

    /** The words that start at the beginning of [text], the longest first. */
    suspend fun lookUp(text: String): List<Entry> = withContext(Dispatchers.IO) {
        val start = Mod69Deinflect.clean(text).takeWhile { Mod69Deinflect.isJapanese(it) || it.isLetterOrDigit() }.take(18)
        if (start.isEmpty()) return@withContext emptyList()
        // every beginning of the text, each in all its possible dictionary forms
        val wanted = LinkedHashMap<String, MutableList<Pair<Int, Mod69Deinflect.Form>>>()
        for (length in start.length downTo 1) {
            val part = start.substring(0, length)
            setOf(part, Mod69Deinflect.hiragana(part)).forEach { variant ->
                Mod69Deinflect.forms(variant).forEach { wanted.getOrPut(it.term) { mutableListOf() } += length to it }
            }
        }
        val dicts = all().filter { it.isOn }
        val db = helper.readableDatabase
        val rows = listOf("w", "r").flatMap { column ->
            db.find("term", COLUMNS, column, wanted.keys).flatMap { c -> c.rows { toRow() } }.map { row ->
                (if (column == "w") row.word else row.reading) to row
            }
        }
        val found = rows.mapNotNull { (key, row) ->
            val best = wanted[key].orEmpty().filter { Mod69Deinflect.fits(it.second, row.types) }
                .maxWithOrNull(compareBy({ it.first }, { -it.second.reasons.size })) ?: return@mapNotNull null
            row to best
        }
        entries(found.distinctBy { (row, _) -> listOf(row.dict, row.word, row.reading, row.text) }, dicts)
            .sortedWith(
                compareByDescending<Entry> { it.length }
                    .thenBy { it.reasons.size }
                    // kana in the text: a word that is normally written in kanji comes after common ones
                    .thenByDescending { it.word == start.take(it.length) }
                    .thenByDescending { it.isCommon }
                    .thenBy { it.rank },
            )
            .take(24)
    }

    /** For the search box: Japanese, romaji or English. */
    suspend fun search(query: String): List<Entry> = withContext(Dispatchers.IO) {
        val text = Mod69Deinflect.clean(query)
        if (text.isEmpty()) return@withContext emptyList()
        val japanese = if (text.any(Mod69Deinflect::isJapanese)) text else Mod69Deinflect.fromRomaji(text)
        val dicts = all().filter { it.isOn }
        val db = helper.readableDatabase
        val result = mutableListOf<Entry>()
        if (japanese != null) {
            result += lookUp(japanese).filter { it.length == japanese.length }
            val rows = listOf("w", "r").flatMap { column ->
                db.rawQuery(
                    "SELECT $COLUMNS FROM term WHERE $column > ? AND $column < ? LIMIT 300",
                    arrayOf(japanese, japanese + '\uFFFF'),
                ).rows { toRow() }
            }
            result += entries(rows.map { it to (0 to Mod69Deinflect.Form(it.word, emptySet(), emptyList())) }, dicts)
                .sortedWith(compareByDescending<Entry> { it.isCommon }.thenBy { it.rank }.thenBy { it.reading.length })
                .take(40)
        }
        if (japanese != text) {
            val word = query.trim()
            val rows = db.rawQuery(
                "SELECT $COLUMNS FROM term WHERE x LIKE ? ORDER BY " +
                    "CASE WHEN x LIKE ? OR x LIKE ? OR x LIKE ? OR x LIKE ? THEN 0 ELSE 1 END, marks LIKE '%⭐%' DESC, score DESC LIMIT 200",
                arrayOf("%$word%", word, "$word;%", "to $word", "to $word;%"),
            ).rows { toRow() }
            result += entries(rows.map { it to (0 to Mod69Deinflect.Form(it.word, emptySet(), emptyList())) }, dicts)
                .sortedWith(compareByDescending<Entry> { it.answers(word) }.thenByDescending { it.isCommon }.thenBy { it.rank })
                .take(60)
        }
        result.distinctBy { it.word to it.reading }
    }

    /** Is the English [word] one of the meanings itself, not just part of a longer one? */
    private fun Entry.answers(word: String) = senses.any { sense ->
        sense.text.split("; ", "\n").any { it.equals(word, ignoreCase = true) || it.equals("to $word", ignoreCase = true) }
    }

    private fun entries(rows: List<Pair<Row, Pair<Int, Mod69Deinflect.Form>>>, dicts: List<Dict>): List<Entry> {
        val names = dicts.associate { it.id to it.title.substringBefore(" [").trim() }
        val place = dicts.withIndex().associate { it.value.id to it.index }
        val db = helper.readableDatabase
        val groups = rows.filter { it.first.dict in names }.groupBy { it.first.word to it.first.reading }
        val words = groups.keys.flatMap { listOf(it.first, it.second) }.toSet()
        val frequencies = db.find("freq", "d, w, r, v, shown", "w", words)
            .flatMap { c -> c.rows { listOf(getLong(0), getString(1), getString(2), getLong(3), getString(4)) } }
            .groupBy { it[1] as String }
        val pitches = db.find("pitch", "d, w, r, p", "w", words)
            .flatMap { c -> c.rows { listOf(getLong(0), getString(1), getString(2), getString(3)) } }
            .groupBy { it[1] as String }

        fun sameReading(stored: Any, reading: String) =
            stored == "" || Mod69Deinflect.hiragana(stored as String) == Mod69Deinflect.hiragana(reading)

        return groups.map { (key, list) ->
            val (word, reading) = key
            val (length, form) = list.map { it.second }.maxWith(compareBy({ it.first }, { -it.second.reasons.size }))
            val counts = frequencies[word].orEmpty().filter { it[0] in names && sameReading(it[2], reading) }
                // how often the word is written in kana says nothing about its kanji form
                .let { list -> list.filterNot { '㋕' in (it[4] as String) }.ifEmpty { list } }
            Entry(
                word = word,
                reading = reading,
                length = length,
                reasons = form.reasons,
                senses = list.sortedBy { place[it.first.dict] }.map { (row, _) ->
                    Sense(names.getValue(row.dict), kinds(row.tags), row.text)
                },
                isCommon = list.any { '⭐' in it.first.marks || "news" in it.first.marks || "ichi" in it.first.marks },
                frequencies = counts.sortedBy { place[it[0]] }
                    .map { (names.getValue(it[0] as Long)) to it[4] as String }.distinct(),
                pitches = pitches[word].orEmpty().filter { it[0] in names && sameReading(it[2], reading) }
                    .flatMap { (it[3] as String).split(',') }.mapNotNull(String::toIntOrNull).distinct(),
                rank = counts.minOfOrNull { it[3] as Long }?.takeIf { it in 1..Int.MAX_VALUE }?.toInt() ?: Int.MAX_VALUE,
            )
        }
    }
}
// KMK <--
