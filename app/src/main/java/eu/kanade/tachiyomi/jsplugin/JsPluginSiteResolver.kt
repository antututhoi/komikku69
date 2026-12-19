package eu.kanade.tachiyomi.jsplugin

// KMK --> 69 mod CMP-OT-2: LNReader novel plugins, ported from Tsundoku (Apache-2.0, tsundoku-otaku/tsundoku @513e6c6)

internal fun resolveJsPluginSite(metadataSite: String?, code: String): String {
    val siteFromMetadata = metadataSite.orEmpty().trim()
    if (siteFromMetadata.isNotBlank()) {
        return siteFromMetadata.trimEnd('/')
    }

    // Direct single-source pattern: this.site = "https://example.com"
    val directSite = """this\.site\s*=\s*[\"']([^\"']+)[\"']""".toRegex()
        .find(code)
        ?.groupValues
        ?.getOrNull(1)
        ?.trim()
        ?.trimEnd('/')
    if (!directSite.isNullOrBlank()) {
        return directSite
    }

    // Multisrc pattern: new Source({ sourceSite: "https://example.com/", ... })
    val sourceSite = """sourceSite\s*:\s*[\"']([^\"']+)[\"']""".toRegex()
        .find(code)
        ?.groupValues
        ?.getOrNull(1)
        ?.trim()
        ?.trimEnd('/')
    if (!sourceSite.isNullOrBlank()) {
        return sourceSite
    }

    return ""
}
// KMK <--
