package eu.kanade.tachiyomi.jsplugin

import org.jsoup.Jsoup
import org.jsoup.nodes.TextNode

// KMK --> 69 mod CMP-OT-2: from Tsundoku's StringExtensions.kt (Apache-2.0)
/** Turns HTML-ish description text into clean plain text. */
internal fun normalizeHtmlDescription(rawDescription: String?): String? {
    if (rawDescription.isNullOrBlank()) return null
    val doc = Jsoup.parse(rawDescription)
    doc.outputSettings().prettyPrint(false)
    doc.select("br").forEach { it.replaceWith(TextNode("\n")) }
    doc.select("p, div, li, blockquote, h1, h2, h3, h4, h5, h6").forEach { it.appendText("\n\n") }
    val normalized = doc.body().wholeText()
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .lines()
        .map { it.trim() }
        .joinToString("\n")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
    return normalized.ifBlank { null }
}
// KMK <--
