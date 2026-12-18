package eu.kanade.tachiyomi.network

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

class NetworkPreferences(
    // KMK --> 69 mod: kept as a property for the 69 settings
    private val preferenceStore: PreferenceStore,
    // KMK <--
) {

    /* KMK --> fun verboseLogging(): Preference<Boolean> {
        return preferenceStore.getBoolean("verbose_logging", verboseLogging)
    } KMK <-- */

    val dohProvider: Preference<Int> = preferenceStore.getInt("doh_provider", -1)

    // KMK --> 69 mod
    /** B7: address put in front of GitHub addresses, e.g. "https://ghproxy.net/". Empty = off. */
    fun mod69GithubMirror(): Preference<String> = preferenceStore.getString("mod69_github_mirror", "")

    /** B11: picture proxy address with {url} in it. Empty = off. */
    fun mod69ImageProxy(): Preference<String> = preferenceStore.getString("mod69_image_proxy", "")

    /** B2: address of a FlareSolverr server (e.g. http://192.168.1.5:8191). Empty = off. */
    fun mod69FlareSolverr(): Preference<String> = preferenceStore.getString("mod69_flaresolverr", "")

    /** OT-5: proxy like "socks5://host:port" or "http://user:password@host:port". Empty = off. */
    fun mod69Proxy(): Preference<String> = preferenceStore.getString("mod69_proxy", "")

    /** B3: block common ad / tracking hosts in the built-in browser. */
    fun mod69WebAdBlock(): Preference<Boolean> = preferenceStore.getBoolean("mod69_web_ad_block", true)
    // KMK <--

    val defaultUserAgent: Preference<String> = preferenceStore.getString(
        "default_user_agent",
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Mobile Safari/537.36",
    )
}
