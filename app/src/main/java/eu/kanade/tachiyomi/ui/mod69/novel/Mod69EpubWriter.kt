package eu.kanade.tachiyomi.ui.mod69.novel

import java.io.OutputStream
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// KMK -->
/** 69 mod CMP-OT-2 (step 2d): writes chapters of plain paragraphs as an EPUB 3 book (with an EPUB 2 contents list). */
class Mod69EpubWriter(
    out: OutputStream,
    private val title: String,
    private val author: String?,
    private val language: String,
) : AutoCloseable {

    private val zip = ZipOutputStream(out)
    private val chapters = mutableListOf<String>()

    init {
        // the first file must be stored uncompressed, readers check it
        val type = "application/epub+zip".toByteArray()
        zip.putNextEntry(
            ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = type.size.toLong()
                compressedSize = size
                crc = CRC32().apply { update(type) }.value
            },
        )
        zip.write(type)
        zip.closeEntry()
        put(
            "META-INF/container.xml",
            """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles>
<rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
</rootfiles></container>""",
        )
    }

    fun chapter(name: String, paragraphs: List<String>) {
        chapters += name
        // sites often repeat the chapter name as the first line
        val body = if (paragraphs.firstOrNull()?.trim() == name.trim()) paragraphs.drop(1) else paragraphs
        put(
            "OEBPS/c${chapters.size}.xhtml",
            page(name, "<h2>${esc(name)}</h2>\n" + body.joinToString("\n") { "<p>${esc(it).replace("\n", "<br/>")}</p>" }),
        )
    }

    override fun close() {
        val id = UUID.nameUUIDFromBytes(title.toByteArray())
        put(
            "OEBPS/nav.xhtml",
            page(
                title,
                "<nav epub:type=\"toc\"><ol>" +
                    chapters.mapIndexed { i, name -> "<li><a href=\"c${i + 1}.xhtml\">${esc(name)}</a></li>" }.joinToString("") +
                    "</ol></nav>",
            ),
        )
        put(
            "OEBPS/toc.ncx",
            """<?xml version="1.0" encoding="UTF-8"?>
<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1"><head><meta name="dtb:uid" content="urn:uuid:$id"/></head>
<docTitle><text>${esc(title)}</text></docTitle><navMap>""" +
                chapters.mapIndexed { i, name ->
                    "<navPoint id=\"n${i + 1}\" playOrder=\"${i + 1}\"><navLabel><text>${esc(name)}</text></navLabel>" +
                        "<content src=\"c${i + 1}.xhtml\"/></navPoint>"
                }.joinToString("") + "</navMap></ncx>",
        )
        put(
            "OEBPS/content.opf",
            """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
<dc:identifier id="id">urn:uuid:$id</dc:identifier><dc:title>${esc(title)}</dc:title><dc:language>${esc(language)}</dc:language>
""" + (author?.takeIf { it.isNotBlank() }?.let { "<dc:creator>${esc(it)}</dc:creator>\n" }.orEmpty()) +
                "<meta property=\"dcterms:modified\">2020-01-01T00:00:00Z</meta></metadata><manifest>" +
                "<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>" +
                "<item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>" +
                chapters.indices.joinToString("") {
                    "<item id=\"c${it + 1}\" href=\"c${it + 1}.xhtml\" media-type=\"application/xhtml+xml\"/>"
                } + "</manifest><spine toc=\"ncx\">" +
                chapters.indices.joinToString("") { "<itemref idref=\"c${it + 1}\"/>" } + "</spine></package>",
        )
        zip.close()
    }

    private fun page(name: String, body: String) = """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>${esc(name)}</title></head><body>
$body
</body></html>"""

    private fun put(path: String, text: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(text.toByteArray())
        zip.closeEntry()
    }

    /** Escapes markup and drops control characters, which XML doesn't allow. */
    private fun esc(text: String) = text
        .filter { it >= ' ' || it == '\n' || it == '\t' }
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
// KMK <--
