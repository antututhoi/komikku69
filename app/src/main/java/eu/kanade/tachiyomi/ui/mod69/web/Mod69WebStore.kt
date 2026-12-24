package eu.kanade.tachiyomi.ui.mod69.web

import android.app.Application
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

// KMK -->
/** 69 mod CMP-SR-6: the websites you added and the chapters you opened from them. */
object Mod69WebStore {

    @Serializable
    data class Site(val name: String, val url: String)

    @Serializable
    data class Chapter(val url: String, val name: String, val images: List<String>, val addedAt: Long)

    @Serializable
    data class Entry(val key: String, val title: String, val cover: String?, val chapters: List<Chapter>)

    @Serializable
    data class Data(val sites: List<Site> = emptyList(), val entries: List<Entry> = emptyList())

    private val json = Json { ignoreUnknownKeys = true }
    private val file get() = File(Injekt.get<Application>().filesDir, "mod69_websites.json")

    private val _data by lazy {
        MutableStateFlow(runCatching { json.decodeFromString<Data>(file.readText()) }.getOrDefault(Data()))
    }
    val data get() = _data.asStateFlow()

    /** After a backup was restored. */
    fun reload() {
        _data.value = runCatching { json.decodeFromString<Data>(file.readText()) }.getOrDefault(Data())
    }

    @Synchronized
    private fun change(block: (Data) -> Data) {
        _data.value = block(_data.value)
        // written next to it first, so a crash never leaves half a file
        val temp = File(file.path + ".tmp")
        temp.writeText(json.encodeToString(_data.value))
        temp.renameTo(file)
    }

    fun host(url: String): String = runCatching { java.net.URI(url).host }.getOrNull().orEmpty().removePrefix("www.")

    fun addSite(address: String, name: String) {
        val url = address.trim().let { if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
        if (host(url).isEmpty()) return
        val site = Site(name.trim().ifEmpty { host(url) }, url)
        change { d -> d.copy(sites = d.sites.filterNot { it.url == url } + site) }
    }

    fun removeSite(site: Site) = change { it.copy(sites = it.sites - site) }

    fun entry(key: String): Entry? = data.value.entries.firstOrNull { it.key == key }

    fun chapter(url: String): Chapter? =
        data.value.entries.firstNotNullOfOrNull { e -> e.chapters.firstOrNull { it.url == url } }

    /** Entries already read from the same website, newest first. */
    fun entriesOf(host: String): List<Entry> = data.value.entries
        .filter { it.key.startsWith("$host/") }
        .sortedByDescending { e -> e.chapters.maxOf { it.addedAt } }

    fun addChapter(pageUrl: String, title: String, chapterName: String, cover: String?, images: List<String>): Entry {
        val key = "${host(pageUrl)}/${title.trim()}"
        val chapter = Chapter(pageUrl, chapterName.trim().ifEmpty { pageUrl }, images, System.currentTimeMillis())
        change { d ->
            val old = d.entries.firstOrNull { it.key == key }
            val entry = old?.copy(chapters = old.chapters.filterNot { it.url == pageUrl } + chapter)
                ?: Entry(key, title.trim(), cover, listOf(chapter))
            d.copy(entries = d.entries.filterNot { it.key == key } + entry)
        }
        return entry(key)!!
    }
}
// KMK <--
