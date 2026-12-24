package eu.kanade.tachiyomi.data.backup

import android.content.Context
import androidx.core.content.edit
import eu.kanade.tachiyomi.jsplugin.JsPluginManager
import eu.kanade.tachiyomi.ui.mod69.anime.Mod69AnimeLibrary
import eu.kanade.tachiyomi.ui.mod69.novel.Mod69NovelLibrary
import eu.kanade.tachiyomi.ui.mod69.web.Mod69WebStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

// KMK -->
/**
 * 69 mod CMP-UI-4 (step 1d): anime and novel data in the .tachibk file. It goes in a field of its own that
 * Mihon, Komikku and other apps skip, so the backup still opens there.
 * Holds: the anime library (categories, counts, new episodes), watched marks, watch history, where you stopped,
 * the player choice, the novel library (categories, sort), novel folder, reading progress and history,
 * the novel plugins and the websites you added.
 */
object Mod69Backup {

    private val prefFiles = listOf("mod69_anime", "mod69_novels")
    private fun dataFiles(context: Context) = listOf(
        File(context.filesDir, "mod69_anime_library.json"),
        Mod69NovelLibrary.file(context),
        File(context.filesDir, "mod69_websites.json"),
    )

    /** The novel plugins themselves, small text files. */
    private fun pluginDir(context: Context) = File(context.filesDir, "lnreader_plugins")

    fun create(context: Context): String = runCatching {
        buildJsonObject {
            put("v", 1)
            put(
                "files",
                buildJsonObject {
                    dataFiles(context).filter { it.exists() }.forEach { put(it.name, it.readText()) }
                },
            )
            put(
                "plugins",
                buildJsonObject {
                    pluginDir(context).listFiles().orEmpty().filter { it.isFile && it.length() < 2_000_000 }
                        .forEach { put(it.name, it.readText()) }
                },
            )
            put(
                "prefs",
                buildJsonObject {
                    prefFiles.forEach { name ->
                        val all = context.getSharedPreferences(name, Context.MODE_PRIVATE).all
                        put(
                            name,
                            buildJsonObject {
                                all.forEach { (key, value) ->
                                    val entry: JsonObject? = when (value) {
                                        is Boolean -> typed("b", JsonPrimitive(value))
                                        is Int -> typed("i", JsonPrimitive(value))
                                        is Long -> typed("l", JsonPrimitive(value))
                                        is Float -> typed("f", JsonPrimitive(value))
                                        is String -> typed("s", JsonPrimitive(value))
                                        is Set<*> -> typed("set", JsonArray(value.map { JsonPrimitive(it.toString()) }))
                                        else -> null
                                    }
                                    if (entry != null) put(key, entry)
                                }
                            },
                        )
                    }
                },
            )
        }.toString()
    }.getOrDefault("")

    private fun typed(type: String, value: kotlinx.serialization.json.JsonElement) = buildJsonObject {
        put("t", type)
        put("v", value)
    }

    /** Puts the saved data back. Values in the backup replace the same ones on the phone; others stay. */
    fun restore(context: Context, data: String) {
        if (data.isBlank()) return
        runCatching {
            val root = Json.parseToJsonElement(data).jsonObject
            root["files"]?.jsonObject?.forEach { (name, text) ->
                val target = dataFiles(context).firstOrNull { it.name == name } ?: return@forEach
                target.writeText(text.jsonPrimitive.content)
            }
            root["plugins"]?.jsonObject?.forEach { (name, text) ->
                // a name only, never a path to somewhere else
                if (name != File(name).name || name.startsWith(".")) return@forEach
                pluginDir(context).mkdirs()
                File(pluginDir(context), name).writeText(text.jsonPrimitive.content)
            }
            root["prefs"]?.jsonObject?.forEach { (name, values) ->
                if (name !in prefFiles) return@forEach
                context.getSharedPreferences(name, Context.MODE_PRIVATE).edit {
                    values.jsonObject.forEach { (key, el) ->
                        val o = el.jsonObject
                        val v = o["v"] ?: return@forEach
                        when (o["t"]?.jsonPrimitive?.content) {
                            "b" -> putBoolean(key, v.jsonPrimitive.boolean)
                            "i" -> putInt(key, v.jsonPrimitive.int)
                            "l" -> putLong(key, v.jsonPrimitive.long)
                            "f" -> putFloat(key, v.jsonPrimitive.content.toFloat())
                            "s" -> putString(key, v.jsonPrimitive.content)
                            "set" -> putStringSet(key, v.jsonArray.map { it.jsonPrimitive.content }.toSet())
                        }
                    }
                }
            }
            Mod69AnimeLibrary.reload(context)
            Mod69NovelLibrary.reload(context)
            eu.kanade.tachiyomi.ui.mod69.novel.Mod69Novels.reload(context)
            Mod69AnimeLibrary.schedule(context)
            Mod69WebStore.reload()
            Injekt.get<JsPluginManager>().mod69Reload()
        }
    }
}
// KMK <--
