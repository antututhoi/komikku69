package eu.kanade.tachiyomi.network.interceptor

import okhttp3.Credentials
import okhttp3.OkHttpClient
import java.net.Authenticator
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy

// KMK -->
/**
 * 69 mod OT-5: sends the app's traffic through a proxy written as one line:
 * "socks5://host:port", "http://host:port", with an optional "user:password@" before the host.
 */
object Mod69Proxy {

    data class Parsed(val proxy: Proxy, val user: String?, val password: String?)

    fun parse(text: String): Parsed? {
        val line = text.trim()
        if (line.isEmpty()) return null
        val scheme = line.substringBefore("://", "http").lowercase()
        val rest = line.substringAfter("://")
        val login = rest.substringBefore('@', "").takeIf { '@' in rest }
        val hostPort = rest.substringAfter('@').trimEnd('/')
        val host = hostPort.substringBeforeLast(':')
        val port = hostPort.substringAfterLast(':', "").toIntOrNull() ?: return null
        if (host.isBlank()) return null
        val type = if (scheme.startsWith("socks")) Proxy.Type.SOCKS else Proxy.Type.HTTP
        val proxy = Proxy(type, InetSocketAddress.createUnresolved(host, port))
        return Parsed(proxy, login?.substringBefore(':'), login?.substringAfter(':', ""))
    }

    fun apply(builder: OkHttpClient.Builder, text: String) {
        val parsed = runCatching { parse(text) }.getOrNull() ?: return
        builder.proxy(parsed.proxy)
        val user = parsed.user ?: return
        val password = parsed.password.orEmpty()
        if (parsed.proxy.type() == Proxy.Type.HTTP) {
            builder.proxyAuthenticator { _, response ->
                if (response.request.header("Proxy-Authorization") != null) return@proxyAuthenticator null
                response.request.newBuilder()
                    .header("Proxy-Authorization", Credentials.basic(user, password))
                    .build()
            }
        } else {
            Authenticator.setDefault(
                object : Authenticator() {
                    override fun getPasswordAuthentication() = PasswordAuthentication(user, password.toCharArray())
                },
            )
        }
    }

    /** Tries one small page through the proxy. Returns null when it works, or the error. */
    fun test(text: String): String? {
        val parsed = parse(text) ?: return "Not a proxy address"
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        apply(builder, text)
        return try {
            builder.build().newCall(okhttp3.Request.Builder().url("https://www.google.com/generate_204").build())
                .execute().use { if (it.code in 200..399) null else "HTTP ${it.code}" }
        } catch (e: Exception) {
            e.message ?: e.javaClass.simpleName
        }
    }
}
// KMK <--
