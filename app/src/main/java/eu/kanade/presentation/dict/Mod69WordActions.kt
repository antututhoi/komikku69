package eu.kanade.presentation.dict

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.tasks.Task
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import eu.kanade.tachiyomi.data.mod69.dict.Mod69Anki
import eu.kanade.tachiyomi.data.mod69.dict.Mod69Dictionary
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// KMK -->
/** What the "Add to Anki" button does, the same over a page and in the dictionary. */
class Mod69AnkiButton(private val context: android.content.Context, private val scope: CoroutineScope) {
    private val states = mutableStateMapOf<Pair<String, String>, Mod69AnkiState>()
    var isSetupOpen by mutableStateOf(false)

    fun state(entry: Mod69Dictionary.Entry) = states[entry.word to entry.reading] ?: Mod69AnkiState.NONE

    fun press(entry: Mod69Dictionary.Entry, sentence: String, wordInText: String, title: String, picture: Bitmap?) {
        if (!Mod69Anki.isReady(context)) {
            if (Mod69Anki.isInstalled(context)) isSetupOpen = true else context.toast(KMR.strings.mod69_jp_no_anki)
            return
        }
        val key = entry.word to entry.reading
        if (states[key] == Mod69AnkiState.BUSY) return
        states[key] = Mod69AnkiState.BUSY
        scope.launch {
            try {
                Mod69Anki.add(Mod69Anki.Card(entry, sentence, wordInText, title, picture))
                states[key] = Mod69AnkiState.DONE
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                states.remove(key)
                context.toast("Anki: ${e.message ?: e}")
                mod69ShareToAnki(context, entry, sentence)
            }
        }
    }
}

@Composable
fun rememberMod69AnkiButton(): Mod69AnkiButton {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val button = remember { Mod69AnkiButton(context, scope) }
    if (button.isSetupOpen) Mod69AnkiDialog { button.isSetupOpen = false }
    return button
}

/** Japanese to the language of the phone, on the phone itself; the first time it fetches a model of about 30 MB. */
suspend fun mod69TranslateSentence(text: String): String = withIOContext {
    val to = TranslateLanguage.fromLanguageTag(Locale.getDefault().language)
        ?.takeIf { it != TranslateLanguage.JAPANESE } ?: TranslateLanguage.ENGLISH
    val translator = Translation.getClient(
        TranslatorOptions.Builder().setSourceLanguage(TranslateLanguage.JAPANESE).setTargetLanguage(to).build(),
    )
    try {
        translator.downloadModelIfNeeded().await()
        translator.translate(text).await()
    } finally {
        translator.close()
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}

/** The website Jisho, used while no dictionary is on the phone. */
suspend fun mod69Jisho(query: String): List<Mod69Dictionary.Entry> = withIOContext {
    val url = "https://jisho.org/api/v1/search/words".toHttpUrl().newBuilder().addQueryParameter("keyword", query).build()
    val text = Injekt.get<NetworkHelper>().client.newCall(GET(url.toString())).awaitSuccess().use { it.body.string() }
    Json.parseToJsonElement(text).jsonObject["data"]!!.jsonArray.take(15).map { e ->
        val o = e.jsonObject
        val jp = o["japanese"]?.jsonArray?.firstOrNull()?.jsonObject
        val reading = jp?.get("reading")?.jsonPrimitive?.content.orEmpty()
        val word = jp?.get("word")?.jsonPrimitive?.content ?: reading
        val senses = o["senses"]?.jsonArray?.take(4).orEmpty().map { s ->
            Mod69Dictionary.Sense(
                dictionary = "Jisho",
                tags = "",
                text = s.jsonObject["english_definitions"]?.jsonArray?.joinToString("; ") { it.jsonPrimitive.content }.orEmpty(),
            )
        }
        Mod69Dictionary.Entry(word, reading.ifEmpty { word }, word.length, emptyList(), senses, isCommon = false)
    }
}
// KMK <--
