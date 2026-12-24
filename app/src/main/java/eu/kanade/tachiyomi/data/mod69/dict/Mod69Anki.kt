package eu.kanade.tachiyomi.data.mod69.dict

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.util.storage.getUriCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

// KMK -->
/** 69 mod, Japanese study: cards for AnkiDroid with a deck, note type and fields of your choice. */
object Mod69Anki {
    const val PACKAGE = "com.ichi2.anki"
    const val PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE"
    private const val PROVIDER = "content://com.ichi2.anki.flashcards"

    class NoteType(val id: Long, val name: String, val fields: List<String>)

    /** What can be put in a field. */
    enum class Content(val id: String, val title: StringResource) {
        NOTHING("none", KMR.strings.mod69_slot_none),
        WORD("word", KMR.strings.mod69_anki_word),
        READING("reading", KMR.strings.mod69_anki_reading),
        FURIGANA("furigana", KMR.strings.mod69_anki_furigana),
        MEANING("meaning", KMR.strings.mod69_anki_meaning),
        SENTENCE("sentence", KMR.strings.mod69_anki_sentence),
        PICTURE("picture", KMR.strings.mod69_anki_picture),
        FREQUENCY("frequency", KMR.strings.mod69_anki_frequency),
        PITCH("pitch", KMR.strings.mod69_anki_pitch),
        TITLE("title", KMR.strings.mod69_anki_manga),
        ALL("all", KMR.strings.mod69_anki_all),
    }

    class Card(val entry: Mod69Dictionary.Entry, val sentence: String, val wordInText: String, val title: String, val picture: Bitmap?)

    private val store by lazy { Injekt.get<PreferenceStore>() }

    fun deck() = store.getLong("mod69_anki_deck", 0L)

    fun noteType() = store.getLong("mod69_anki_note_type", 0L)

    /** {"note type": {"field": "content"}} */
    private fun fields() = store.getString("mod69_anki_fields", "{}")

    fun isInstalled(context: Context) =
        runCatching { context.packageManager.getPackageInfo(PACKAGE, 0) }.isSuccess

    fun isAllowed(context: Context) =
        ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun isReady(context: Context) = isInstalled(context) && isAllowed(context) && deck().get() != 0L && noteType().get() != 0L

    fun decks(context: Context): List<Pair<Long, String>> = query(context, "decks") { row ->
        row.getLong("deck_id") to row.getString("deck_name")
    }.sortedBy { it.second.lowercase() }

    fun noteTypes(context: Context): List<NoteType> = query(context, "models") { row ->
        NoteType(row.getLong("_id"), row.getString("name"), row.getString("field_names").split('\u001f'))
    }.sortedBy { it.name.lowercase() }

    private class Row(private val cursor: android.database.Cursor) {
        fun getLong(name: String) = cursor.getLong(cursor.getColumnIndexOrThrow(name))
        fun getString(name: String): String = cursor.getString(cursor.getColumnIndexOrThrow(name)).orEmpty()
    }

    private fun <T> query(context: Context, path: String, block: (Row) -> T): List<T> =
        context.contentResolver.query("$PROVIDER/$path".toUri(), null, null, null, null)?.use { cursor ->
            val row = Row(cursor)
            buildList { while (cursor.moveToNext()) add(block(row)) }
        }.orEmpty()

    fun contentOf(type: NoteType, field: String): Content {
        val saved = runCatching { JSONObject(fields().get()).optJSONObject(type.id.toString())?.optString(field) }.getOrNull()
        return Content.entries.firstOrNull { it.id == saved } ?: guess(type, field)
    }

    fun setContent(type: NoteType, field: String, content: Content) {
        val all = runCatching { JSONObject(fields().get()) }.getOrDefault(JSONObject())
        val own = all.optJSONObject(type.id.toString()) ?: JSONObject()
        fields().set(all.put(type.id.toString(), own.put(field, content.id)).toString())
    }

    private fun guess(type: NoteType, field: String): Content {
        val name = field.lowercase()

        fun has(vararg words: String) = words.any { it in name }
        return when {
            type.fields.size == 2 -> if (field == type.fields[0]) Content.WORD else Content.ALL
            has("audio", "sound") -> Content.NOTHING
            has("furigana") -> Content.FURIGANA
            has("reading", "kana") -> Content.READING
            has("sentence", "context", "example") -> Content.SENTENCE
            has("meaning", "definition", "glossary", "back", "english") -> Content.MEANING
            has("picture", "image", "screenshot") -> Content.PICTURE
            has("freq") -> Content.FREQUENCY
            has("pitch", "accent") -> Content.PITCH
            has("source", "title", "misc") -> Content.TITLE
            has("word", "expression", "vocab", "term", "front") || field == type.fields[0] -> Content.WORD
            else -> Content.NOTHING
        }
    }

    /** Adds the card; an exception says why it did not work. */
    suspend fun add(card: Card) = withContext(Dispatchers.IO) {
        val context = Injekt.get<Application>()
        val resolver = context.contentResolver
        val type = noteTypes(context).firstOrNull { it.id == noteType().get() } ?: error("The note type is gone from AnkiDroid")
        val contents = type.fields.map { contentOf(type, it) }
        val picture = card.picture?.takeIf { contents.any { it == Content.PICTURE || it == Content.ALL } }?.let { addPicture(context, it) }
        val values = ContentValues().apply {
            put("mid", type.id)
            put("flds", contents.joinToString("\u001f") { html(it, card, picture) })
            put("tags", "69-Komikku")
        }
        val note = resolver.insert("$PROVIDER/notes".toUri(), values) ?: error("AnkiDroid did not take the card")
        // a new note starts in the default deck, its cards are moved to the chosen one
        val cards = Uri.withAppendedPath(note, "cards")
        val places = resolver.query(cards, null, null, null, null)?.use { c ->
            val ord = c.getColumnIndexOrThrow("ord")
            buildList { while (c.moveToNext()) add(c.getInt(ord)) }
        }.orEmpty()
        places.forEach { ord ->
            resolver.update(Uri.withAppendedPath(cards, ord.toString()), ContentValues().apply { put("deck_id", deck().get()) }, null, null)
        }
    }

    private fun addPicture(context: Context, picture: Bitmap): String? {
        val file = File(context.cacheDir, "mod69_anki_${System.currentTimeMillis()}.jpg")
        return try {
            file.outputStream().use { withoutBars(picture).compress(Bitmap.CompressFormat.JPEG, 88, it) }
            val uri = file.getUriCompat(context)
            context.grantUriPermission(PACKAGE, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.contentResolver.insert(
                "$PROVIDER/media".toUri(),
                ContentValues().apply {
                    put("file_uri", uri.toString())
                    put("preferred_name", "komikku69_${System.currentTimeMillis()}")
                },
            )?.lastPathSegment
        } finally {
            file.delete()
        }
    }

    /** Cuts off the plain bars above, below and beside the page. */
    private fun withoutBars(picture: Bitmap): Bitmap {
        val w = picture.width
        val h = picture.height
        val pixels = IntArray(w * h)
        picture.getPixels(pixels, 0, w, 0, 0, w, h)
        val bar = pixels[w / 2]

        // a page number may stand in the bar, so a few other pixels are fine
        fun rowIsBar(y: Int) = (0 until w step 4).count { pixels[y * w + it] != bar } < w / 40
        fun columnIsBar(x: Int) = (0 until h step 4).count { pixels[it * w + x] != bar } < h / 40
        val top = (0 until h).firstOrNull { !rowIsBar(it) } ?: return picture
        val bottom = (h - 1 downTo top).first { !rowIsBar(it) }
        val left = (0 until w).firstOrNull { !columnIsBar(it) } ?: return picture
        val right = (w - 1 downTo left).first { !columnIsBar(it) }
        if (bottom - top < h / 5 || right - left < w / 5) return picture
        return Bitmap.createBitmap(picture, left, top, right - left + 1, bottom - top + 1)
    }

    private fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>")

    private fun html(content: Content, card: Card, picture: String?): String {
        val entry = card.entry
        return when (content) {
            Content.NOTHING -> ""
            Content.WORD -> escape(entry.word)
            Content.READING -> escape(entry.reading)
            Content.FURIGANA -> if (entry.reading == entry.word) escape(entry.word) else "${escape(entry.word)}[${escape(entry.reading)}]"
            Content.MEANING -> entry.senses.map { escape(it.text) }.distinct().let { list ->
                if (list.size == 1) list[0] else list.take(12).joinToString("", "<ol>", "</ol>") { "<li>$it</li>" }
            }
            Content.SENTENCE -> {
                val i = card.sentence.indexOf(card.wordInText)
                if (i < 0 || card.wordInText.isEmpty()) {
                    escape(card.sentence)
                } else {
                    escape(card.sentence.take(i)) + "<b>" + escape(card.wordInText) + "</b>" + escape(card.sentence.drop(i + card.wordInText.length))
                }
            }
            Content.PICTURE -> picture?.let { "<img src=\"$it\">" }.orEmpty()
            Content.FREQUENCY -> entry.frequencies.joinToString("<br>") { escape("${it.first}: ${it.second}") }
            Content.PITCH -> entry.pitches.joinToString(", ") { "[$it]" }
            Content.TITLE -> escape(card.title)
            Content.ALL -> listOf(Content.READING, Content.MEANING, Content.SENTENCE, Content.PICTURE)
                .map { html(it, card, picture) }.filter { it.isNotEmpty() }.joinToString("<br><br>")
        }
    }
}
// KMK <--
